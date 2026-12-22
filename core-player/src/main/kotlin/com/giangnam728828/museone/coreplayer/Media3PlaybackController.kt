package com.giangnam728828.museone.coreplayer

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.giangnam728828.museone.domain.playback.LocalAudioPlaybackResourceReleaser
import com.giangnam728828.museone.domain.playback.PlaybackCapability
import com.giangnam728828.museone.domain.playback.PlaybackController
import com.giangnam728828.museone.domain.playback.PlaybackRequest
import com.giangnam728828.museone.domain.playback.PlaybackSnapshot
import com.giangnam728828.museone.domain.playback.PlaybackSource
import com.giangnam728828.museone.domain.playback.PlaybackStatus
import com.giangnam728828.museone.domain.playback.StoppablePlaybackController
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * 基于 Media3 ExoPlayer 的真实本地音频播放控制器。
 *
 * - 由应用级容器持有唯一实例，构造时使用 [context.applicationContext]，不在 Activity/Composable 中创建；
 * - 同时实现 [PlaybackController]、[StoppablePlaybackController] 与 [LocalAudioPlaybackResourceReleaser]，
 *   三者操作同一 ExoPlayer 实例；
 * - 所有播放器命令通过内部 [commandMutex] 串行化，与本地音频资源协调器形成
 *   “资源锁 → 播放器命令锁”单向嵌套，不在播放器回调中再次获取资源协调器；
 * - `stopAndClearCurrentLocalAudioIfMatches` 在同一命令临界区内完成身份检查与停止清理，
 *   避免检查后被其他切换操作插入；
 * - 只支持应用内前台播放，不创建 MediaSession、通知或后台服务。
 */
class Media3PlaybackController internal constructor(
    private val player: ExoPlayer,
) : StoppablePlaybackController,
    LocalAudioPlaybackResourceReleaser() {

    constructor(context: Context) : this(
        ExoPlayer.Builder(context.applicationContext ?: context).build(),
    )

    override val capability: PlaybackCapability = PlaybackCapability(
        supportsSeek = true,
        supportsQueue = false,
        supportsBackgroundPlayback = false,
        supportsOfflinePlayback = false,
    )

    private val _snapshot = MutableStateFlow(PlaybackSnapshot())
    private val commandMutex = Mutex()
    private val errorRetention = PlaybackErrorRetention()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val observerCount = AtomicInteger(0)

    private var currentLocalAudioId: String? = null
    private var currentTrackId: String? = null
    private var hasStartedPlayback = false
    private var released = false
    private var progressJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (released) return
            when (playbackState) {
                Player.STATE_ENDED -> publishFromPlayer(forceStatus = PlaybackStatus.ENDED)
                Player.STATE_BUFFERING -> publishFromPlayer(forceStatus = PlaybackStatus.PREPARING)
                Player.STATE_IDLE -> publishFromPlayer(forceStatus = PlaybackStatus.IDLE)
                else -> publishFromPlayer()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (released) return
            if (isPlaying) hasStartedPlayback = true
            publishFromPlayer()
        }

        override fun onPlayerError(error: PlaybackException) {
            if (released) return
            publishPlaybackError()
        }
    }

    init {
        player.setAudioAttributes(AUDIO_ATTRIBUTES, true)
        player.addListener(listener)
    }

    override val snapshot: PlaybackSnapshot
        get() = _snapshot.value

    override fun observeSnapshot(): Flow<PlaybackSnapshot> = flow {
        observerCount.incrementAndGet()
        ensureProgressPolling()
        emit(_snapshot.value)
        try {
            emitAll(_snapshot)
        } finally {
            if (observerCount.decrementAndGet() == 0) {
                stopProgressPolling()
            }
        }
    }

    override suspend fun prepare(request: PlaybackRequest): DomainResult<Unit> =
        commandMutex.withLock {
            withContext(Dispatchers.Main.immediate) {
                ensureActive()

                val localSource = request.source as? PlaybackSource.LocalAudio
                if (localSource == null) {
                    // 平台播放未实现；若从本地身份切换为平台请求，先清理本地身份，避免残留。
                    clearCurrentLocked(publishIdle = true)
                    return@withContext DomainResult.Failure(
                        DomainError.InvalidInput("Only local audio playback is available"),
                    )
                }
                val contentUri = localSource.uri
                if (contentUri.isNullOrBlank()) {
                    clearCurrentLocked(publishIdle = true)
                    return@withContext DomainResult.Failure(
                        DomainError.InvalidInput("Local audio content URI is unavailable"),
                    )
                }

                clearCurrentLocked(publishIdle = false)
                errorRetention.onNewPreparation()
                currentLocalAudioId = localSource.localAudioId
                currentTrackId = request.track.id
                hasStartedPlayback = false
                _snapshot.value = PlaybackSnapshot(
                    status = PlaybackStatus.PREPARING,
                    currentTrackId = currentTrackId,
                    positionMs = request.startPositionMs.coerceAtLeast(0L),
                    durationMs = request.track.durationMs,
                )

                val mediaItem = MediaItem.Builder()
                    .setUri(Uri.parse(contentUri))
                    .setMediaId(localSource.localAudioId)
                    .build()
                player.setMediaItem(mediaItem, request.startPositionMs.coerceAtLeast(0L))
                player.prepare()

                val awaited = try {
                    withTimeout(PREPARE_TIMEOUT_MS) { awaitReadyLocked() }
                } catch (_: TimeoutCancellationException) {
                    DomainResult.Failure(DomainError.Unavailable("Local audio playback preparation timed out"))
                }
                when (awaited) {
                    is DomainResult.Failure -> {
                        clearCurrentLocked(publishIdle = false)
                        errorRetention.onPrepareFailure()
                        _snapshot.value = PlaybackSnapshot(
                            status = PlaybackStatus.ERROR,
                            currentTrackId = null,
                        )
                        awaited
                    }
                    is DomainResult.Success -> {
                        if (request.autoPlay) {
                            hasStartedPlayback = true
                            player.play()
                        }
                        publishFromPlayer()
                        DomainResult.Success(Unit)
                    }
                }
            }
        }

    override suspend fun play() = commandMutex.withLock {
        withContext(Dispatchers.Main.immediate) {
            ensureActive()
            if (player.mediaItemCount == 0) return@withContext
            val replayFromStart = PlaybackRecoveryPolicy.shouldReplayFromStart(_snapshot.value.status)
            if (replayFromStart) {
                // ENDED 后直接 play 会残留结束态展示；先回到默认位置再播放。
                player.seekTo(PlaybackRecoveryPolicy.replayPositionMs())
                hasStartedPlayback = false
            }
            hasStartedPlayback = true
            player.play()
            if (replayFromStart) {
                val duration = player.duration
                _snapshot.value = PlaybackSnapshot(
                    status = PlaybackStatus.PLAYING,
                    currentTrackId = currentTrackId,
                    positionMs = PlaybackRecoveryPolicy.replayPositionMs(),
                    durationMs = duration.takeIf { it != C.TIME_UNSET && it >= 0L },
                )
            } else {
                publishFromPlayer()
            }
        }
    }

    override suspend fun pause() = commandMutex.withLock {
        withContext(Dispatchers.Main.immediate) {
            ensureActive()
            if (player.mediaItemCount == 0) return@withContext
            player.pause()
            publishFromPlayer()
        }
    }

    override suspend fun seekTo(positionMs: Long) = commandMutex.withLock {
        withContext(Dispatchers.Main.immediate) {
            ensureActive()
            if (player.mediaItemCount == 0) return@withContext
            val duration = player.duration
            val target = positionMs.coerceAtLeast(0L).let { requested ->
                if (duration != C.TIME_UNSET && duration >= 0L) requested.coerceAtMost(duration) else requested
            }
            player.seekTo(target)
            publishFromPlayer()
        }
    }

    override suspend fun stopAndClear() = commandMutex.withLock {
        withContext(Dispatchers.Main.immediate) {
            ensureActive()
            clearCurrentLocked(publishIdle = true)
        }
    }

    override suspend fun release() = commandMutex.withLock {
        withContext(Dispatchers.Main.immediate) {
            if (released) return@withContext
            clearCurrentLocked(publishIdle = false)
            player.removeListener(listener)
            player.release()
            released = true
            stopProgressPolling()
            _snapshot.value = PlaybackSnapshot()
        }
    }

    override suspend fun currentLocalAudioId(): String? = commandMutex.withLock {
        withContext(Dispatchers.Main.immediate) {
            if (released) null else currentLocalAudioId
        }
    }

    override suspend fun stopAndClearCurrentLocalAudio() {
        stopAndClear()
    }

    /**
     * 真实播放器的原子释放入口：身份检查、停止播放、清除 MediaItem、身份清理与 IDLE 发布
     * 全部在同一 [commandMutex] 临界区内完成，其他 prepare/切换/release 无法插入。
     */
    override suspend fun stopAndClearCurrentLocalAudioIfMatches(localAudioId: String) =
        commandMutex.withLock {
            withContext(Dispatchers.Main.immediate) {
                ensureActive()
                if (currentLocalAudioId == localAudioId || errorRetention.matches(localAudioId)) {
                    clearCurrentLocked(publishIdle = true)
                }
            }
        }

    private suspend fun awaitReadyLocked(): DomainResult<Unit> =
        suspendCancellableCoroutine { continuation ->
            val waiter = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_READY -> finish(DomainResult.Success(Unit))
                        Player.STATE_ENDED -> finish(
                            DomainResult.Failure(DomainError.Unavailable("Local audio playback ended before ready")),
                        )
                        else -> Unit
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    finish(DomainResult.Failure(DomainError.Unavailable("Local audio playback failed")))
                }

                private fun finish(result: DomainResult<Unit>) {
                    player.removeListener(this)
                    if (continuation.isActive) continuation.resume(result)
                }
            }
            player.addListener(waiter)
            continuation.invokeOnCancellation { player.removeListener(waiter) }
        }

    private fun clearCurrentLocked(publishIdle: Boolean) {
        player.stop()
        player.clearMediaItems()
        currentLocalAudioId = null
        currentTrackId = null
        hasStartedPlayback = false
        errorRetention.onCleared()
        if (publishIdle) {
            _snapshot.value = PlaybackSnapshot()
        }
    }

    private fun publishFromPlayer(forceStatus: PlaybackStatus? = null) {
        val status = forceStatus ?: PlaybackStatusMapper.map(
            kind = when (player.playbackState) {
                Player.STATE_IDLE -> PlayerStateKind.NO_MEDIA
                Player.STATE_BUFFERING -> PlayerStateKind.BUFFERING
                Player.STATE_READY -> PlayerStateKind.READY
                Player.STATE_ENDED -> PlayerStateKind.ENDED
                else -> PlayerStateKind.ERROR
            },
            hasStartedPlayback = hasStartedPlayback,
            isPlaying = player.isPlaying,
        )
        val duration = player.duration
        _snapshot.value = PlaybackSnapshot(
            status = status,
            currentTrackId = currentTrackId.takeIf { status != PlaybackStatus.IDLE && status != PlaybackStatus.ERROR },
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = duration.takeIf { it != C.TIME_UNSET && it >= 0L },
        )
    }

    private fun publishPlaybackError() {
        // 运行时错误时 MediaItem 可能仍在播放器队列中；保留内部 localAudioId 供原子释放匹配，
        // 对外快照不暴露当前曲目身份，也不发布 READY/PLAYING。
        errorRetention.onRuntimeError(currentLocalAudioId)
        currentTrackId = null
        hasStartedPlayback = false
        _snapshot.value = PlaybackSnapshot(status = PlaybackStatus.ERROR)
    }

    private fun ensureActive() {
        check(!released) { "Playback controller has been released" }
    }

    private fun ensureProgressPolling() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                if (!released && _snapshot.value.status == PlaybackStatus.PLAYING) {
                    publishFromPlayer()
                }
                delay(PROGRESS_INTERVAL_MS)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    private companion object {
        val AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        const val PREPARE_TIMEOUT_MS = 10_000L
        const val PROGRESS_INTERVAL_MS = 250L
    }
}
