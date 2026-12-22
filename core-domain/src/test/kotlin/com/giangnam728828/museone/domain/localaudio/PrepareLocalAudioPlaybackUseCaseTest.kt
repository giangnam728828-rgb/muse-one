package com.giangnam728828.museone.domain.localaudio

import com.giangnam728828.museone.domain.model.MusicTrack
import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.playback.LocalAudioPlaybackResourceReleaser
import com.giangnam728828.museone.domain.playback.PlaybackCapability
import com.giangnam728828.museone.domain.playback.PlaybackRequest
import com.giangnam728828.museone.domain.playback.PlaybackSnapshot
import com.giangnam728828.museone.domain.playback.PlaybackSource
import com.giangnam728828.museone.domain.playback.PlaybackStatus
import com.giangnam728828.museone.domain.playback.StoppablePlaybackController
import com.giangnam728828.museone.domain.repository.LocalAudioRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本地播放准备用例与播放资源协调的 JVM 测试矩阵。
 * 使用可控 Fake 播放器验证领域逻辑、共享锁、原子释放与身份切换，不依赖 Media3/设备。
 */
class PrepareLocalAudioPlaybackUseCaseTest {

    private val contentUri = "content://muse.test/audio/1"

    private fun audioFile(
        audioId: String = "audio-1",
        uri: String = contentUri,
    ): LocalAudioFile = LocalAudioFile(
        audioId = audioId,
        contentUri = uri,
        displayName = "$audioId.flac",
        mimeType = "audio/flac",
        durationMs = 225_000L,
        titleFallback = "Track $audioId",
        importedAtEpochMs = 100L,
    )

    private class Harness(
        val repository: FakeLocalAudioRepository,
        val gateway: FakeUriPermissionGateway,
        val controller: FakePlaybackController,
        val coordinator: LocalAudioOperationCoordinator,
    ) {
        val useCase: PrepareLocalAudioPlaybackUseCase = PrepareLocalAudioPlaybackUseCase(
            localAudioRepository = repository,
            uriPermissionGateway = gateway,
            playbackController = controller,
            playbackResourceReleaser = controller,
            coordinator = coordinator,
        )

        fun removeUseCase(): RemoveLocalAudioUseCase = RemoveLocalAudioUseCase(
            localAudioRepository = repository,
            uriPermissionGateway = gateway,
            playbackResourceReleaser = controller,
            coordinator = coordinator,
        )
    }

    private fun harness(vararg files: LocalAudioFile): Harness {
        val repository = FakeLocalAudioRepository().apply {
            files.forEach { this.files[it.audioId] = it }
        }
        val gateway = FakeUriPermissionGateway().apply {
            files.forEach { held += it.contentUri }
        }
        return Harness(repository, gateway, FakePlaybackController(), LocalAudioOperationCoordinator())
    }

    // 1. localAudioId 正常解析；5. prepare 成功
    @Test
    fun prepare_localAudioId_resolvesLatestUriAndPreparesExistingRequestShape() = runBlocking {
        val file = audioFile(uri = "content://muse.test/audio/latest")
        val h = harness(file)

        val result = h.useCase("audio-1", startPositionMs = 1_000L, autoPlay = false)

        assertEquals(DomainResult.Success(Unit), result)
        assertEquals(1, h.repository.getCalls.size)
        assertEquals("audio-1", h.repository.getCalls.single())
        assertEquals(1, h.controller.requests.size)
        val request = h.controller.requests.single()
        assertEquals(file.audioId, request.track.id)
        assertEquals("Track audio-1", request.track.title)
        assertEquals(file.durationMs, request.track.durationMs)
        assertEquals(null, request.track.providerId)
        val source = request.source as PlaybackSource.LocalAudio
        assertEquals("audio-1", source.localAudioId)
        assertEquals(file.contentUri, source.uri)
        assertEquals(1_000L, request.startPositionMs)
        assertFalse(request.autoPlay)
        assertEquals(0, h.gateway.takeCalls)
        assertEquals("audio-1", h.controller.currentLocalAudioIdValue)
    }

    // 2. 数据库无记录
    @Test
    fun prepare_missingLocalAudioId_returnsNotFoundWithoutPreparing() = runBlocking {
        val h = harness()

        val result = h.useCase("missing")

        assertTrue(result is DomainResult.Failure)
        assertTrue((result as DomainResult.Failure).error is DomainError.NotFound)
        assertTrue(h.controller.requests.isEmpty())
        assertEquals(0, h.gateway.hasCalls)
    }

    // 3. 授权 false
    @Test
    fun prepare_permissionFalse_returnsUnavailableWithoutPreparingOrRetakingPermission() = runBlocking {
        val h = harness(audioFile()).apply { gateway.hasResult = DomainResult.Success(false) }

        val result = h.useCase("audio-1")

        assertTrue(result is DomainResult.Failure)
        val error = (result as DomainResult.Failure).error
        assertTrue(error is DomainError.Unavailable)
        assertEquals("Audio file is not accessible", error.message)
        assertTrue(h.controller.requests.isEmpty())
        assertEquals(0, h.gateway.takeCalls)
        assertEquals(null, h.controller.currentLocalAudioIdValue)
    }

    // 4. 授权检查 Failure
    @Test
    fun prepare_permissionCheckFailure_returnsSafeErrorWithoutPreparing() = runBlocking {
        val h = harness(audioFile()).apply {
            gateway.hasResult = DomainResult.Failure(
                DomainError.Unavailable("raw failure with $contentUri"),
            )
        }

        val result = h.useCase("audio-1")

        assertTrue(result is DomainResult.Failure)
        val error = (result as DomainResult.Failure).error
        assertTrue(error is DomainError.Unavailable)
        assertEquals("Unable to check audio read permission", error.message)
        assertFalse(error.message.contains(contentUri))
        assertFalse(error.message.contains("raw failure"))
        assertTrue(h.controller.requests.isEmpty())
        assertEquals(0, h.gateway.takeCalls)
    }

    // 6. prepare 失败；7. 播放准备失败清理身份
    @Test
    fun prepare_failure_clearsTemporaryIdentityAndDoesNotForgeReady() = runBlocking {
        val h = harness(audioFile()).apply {
            controller.prepareResult = DomainResult.Failure(
                DomainError.Unavailable("decode failed with $contentUri"),
            )
            controller.setCurrentLocalAudioForTest("audio-1")
        }

        val result = h.useCase("audio-1")

        assertTrue(result is DomainResult.Failure)
        assertEquals(null, h.controller.currentLocalAudioIdValue)
        assertEquals(PlaybackStatus.ERROR, h.controller.snapshot.status)
        assertEquals(1, h.controller.releaseMatchCalls)
        assertEquals(null, h.controller.snapshot.currentTrackId)
    }

    @Test
    fun prepare_unexpectedException_cleansIdentityAndReturnsGenericError() = runBlocking {
        val h = harness(audioFile()).apply {
            controller.prepareThrows = IllegalStateException("raw exception $contentUri")
        }

        val result = h.useCase("audio-1")

        assertTrue(result is DomainResult.Failure)
        val error = (result as DomainResult.Failure).error
        assertTrue(error is DomainError.Unavailable)
        assertEquals("Local audio playback preparation failed", error.message)
        assertFalse(error.message.contains(contentUri))
        assertEquals(null, h.controller.currentLocalAudioIdValue)
    }

    // 13. 播放准备与移除共享锁
    @Test
    fun prepareCancellation_cleansTemporaryIdentityAndPropagatesCancellation() = runBlocking {
        val h = harness(audioFile())
        val prepareStarted = CompletableDeferred<Unit>()
        val prepareGate = CompletableDeferred<Unit>()
        h.controller.prepareStarted = prepareStarted
        h.controller.prepareGate = prepareGate

        val preparing = async { h.useCase("audio-1") }
        prepareStarted.await()
        assertEquals("audio-1", h.controller.currentLocalAudioIdValue)

        preparing.cancel()
        val thrown = runCatching { preparing.await() }.exceptionOrNull()
        assertTrue("Expected CancellationException but was $thrown", thrown is CancellationException)

        assertTrue("Cleanup must actually run", h.controller.releaseMatchCalls > 0)
        assertNull(h.controller.currentLocalAudioIdValue)
        assertEquals(PlaybackStatus.IDLE, h.controller.snapshot.status)
        assertTrue(h.repository.removeCalls.isEmpty())

        // 共享协调锁在取消清理后已释放：后续移除可正常继续。
        assertEquals(DomainResult.Success(Unit), h.removeUseCase()("audio-1"))
        assertTrue(h.repository.removeCalls.contains("audio-1"))
    }

    @Test
    fun prepareCancellation_doesNotStopOtherTrackAndKeepsItsIdentity() = runBlocking {
        val h = harness(audioFile(), audioFile("audio-2", "content://muse.test/audio/2"))
        val prepareStarted = CompletableDeferred<Unit>()
        val prepareGate = CompletableDeferred<Unit>()
        h.controller.prepareStarted = prepareStarted
        h.controller.prepareGate = prepareGate

        val preparing = async { h.useCase("audio-1") }
        prepareStarted.await()
        assertEquals("audio-1", h.controller.currentLocalAudioIdValue)

        // 模拟准备过程中播放器已切换到其他曲目。
        h.controller.setPlaying("audio-2")
        val stopCallsBefore = h.controller.stopCalls

        preparing.cancel()
        val thrown = runCatching { preparing.await() }.exceptionOrNull()
        assertTrue(thrown is CancellationException)

        assertTrue("Cleanup entry must still be invoked", h.controller.releaseMatchCalls > 0)
        assertEquals("audio-2", h.controller.currentLocalAudioIdValue)
        assertEquals(stopCallsBefore, h.controller.stopCalls)
        assertEquals(PlaybackStatus.PLAYING, h.controller.snapshot.status)
        assertEquals("audio-2", h.controller.snapshot.currentTrackId)
    }

    @Test
    fun playbackPreparationHoldingLock_blocksRemovalFromEnteringCriticalSection() = runBlocking {
        val h = harness(audioFile())
        val prepareStarted = CompletableDeferred<Unit>()
        val prepareGate = CompletableDeferred<Unit>()
        h.controller.prepareStarted = prepareStarted
        h.controller.prepareGate = prepareGate

        val preparing = async { h.useCase("audio-1") }
        prepareStarted.await()

        val removing = async { h.removeUseCase()("audio-1") }
        try {
            repeat(5) { yield() }
            assertEquals(1, h.repository.getCalls.size)
            assertEquals(0, h.releaserReleaseCalls(h))
            assertEquals(0, h.gateway.releaseCalls)
            assertTrue(h.repository.removeCalls.isEmpty())
        } finally {
            prepareGate.complete(Unit)
        }

        assertEquals(DomainResult.Success(Unit), preparing.await())
        assertEquals(DomainResult.Success(Unit), removing.await())
        assertTrue(h.repository.removeCalls.contains("audio-1"))
    }

    // 14. 当前曲目移除后停止并清理；15. 非当前曲目移除不影响播放
    @Test
    fun removeCurrentTrack_stopsAndClearsPlaybackBeforeDeleting() = runBlocking {
        val h = harness(audioFile())
        h.controller.setPlaying("audio-1")

        val result = h.removeUseCase()("audio-1")

        assertEquals(DomainResult.Success(Unit), result)
        assertEquals(null, h.controller.currentLocalAudioIdValue)
        assertEquals(PlaybackStatus.IDLE, h.controller.snapshot.status)
        assertEquals(null, h.controller.snapshot.currentTrackId)
        assertEquals(1, h.releaserReleaseCalls(h))
        assertTrue(h.repository.files.isEmpty())
    }

    @Test
    fun removeNonCurrentTrack_doesNotAffectCurrentPlayback() = runBlocking {
        val h = harness(audioFile(), audioFile("audio-2", "content://muse.test/audio/2"))
        h.controller.setPlaying("audio-1")

        val result = h.removeUseCase()("audio-2")

        assertEquals(DomainResult.Success(Unit), result)
        assertEquals("audio-1", h.controller.currentLocalAudioIdValue)
        assertEquals(PlaybackStatus.PLAYING, h.controller.snapshot.status)
        assertEquals("audio-1", h.controller.snapshot.currentTrackId)
        assertTrue(h.repository.files.keys.toList() == listOf("audio-1"))
    }

    // 16. 资源释放幂等；17. 身份检查与停止清理原子化
    @Test
    fun repeatedRelease_isIdempotentAndAtomicGate_blocksSwitchUntilCleanupDone() = runBlocking {
        val h = harness(audioFile())
        h.controller.setPlaying("audio-1")

        val first = h.controller.releaseCurrentLocalAudio("audio-1")
        val second = h.controller.releaseCurrentLocalAudio("audio-1")
        assertEquals(DomainResult.Success(Unit), first)
        assertEquals(DomainResult.Success(Unit), second)
        assertEquals(1, h.controller.stopCalls)

        h.controller.setPlaying("audio-1")
        val releaseStarted = CompletableDeferred<Unit>()
        val releaseGate = CompletableDeferred<Unit>()
        h.controller.atomicGate = releaseGate
        h.controller.atomicStarted = releaseStarted
        val releasing = async { h.controller.releaseCurrentLocalAudio("audio-1") }
        releaseStarted.await()

        val switching = async {
            h.controller.prepare(
                PlaybackRequest(
                    track = MusicTrack(id = "audio-2", title = "Track audio-2", artist = "本地音频"),
                    source = PlaybackSource.LocalAudio("audio-2", "content://muse.test/audio/2"),
                ),
            )
        }
        try {
            repeat(5) { yield() }
            assertFalse("Switch must wait for atomic release", h.controller.prepareStartedFor("audio-2"))
            assertEquals("audio-1", h.controller.currentLocalAudioIdValue)
        } finally {
            releaseGate.complete(Unit)
        }
        assertEquals(DomainResult.Success(Unit), releasing.await())
        assertEquals(DomainResult.Success(Unit), switching.await())
        assertEquals("audio-2", h.controller.currentLocalAudioIdValue)
    }

    // 18. 本地播放切换为平台播放时身份正确清理
    @Test
    fun switchFromLocalToProvider_clearsLocalIdentity() = runBlocking {
        val h = harness(audioFile())
        h.controller.setPlaying("audio-1")

        val result = h.controller.prepare(
            PlaybackRequest(
                track = MusicTrack(
                    id = "provider-track",
                    title = "Provider Track",
                    artist = "Provider",
                    providerId = ProviderId("test-provider"),
                ),
                source = PlaybackSource.Provider(ProviderId("test-provider"), "provider-track"),
            ),
        )

        assertTrue(result is DomainResult.Failure)
        assertEquals(null, h.controller.currentLocalAudioIdValue)
        assertEquals(PlaybackStatus.IDLE, h.controller.snapshot.status)
    }

    // 19. 平台播放切换为本地播放时身份正确建立
    @Test
    fun switchFromProviderToLocal_establishesLocalIdentity() = runBlocking {
        val h = harness(audioFile())

        val result = h.useCase("audio-1")

        assertEquals(DomainResult.Success(Unit), result)
        assertEquals("audio-1", h.controller.currentLocalAudioIdValue)
        assertEquals("audio-1", h.controller.snapshot.currentTrackId)
        assertEquals(PlaybackStatus.PLAYING, h.controller.snapshot.status)
    }

    // 20. 播放器释放后禁止继续使用
    @Test
    fun afterRelease_playAndSeekAreRejected() = runBlocking {
        val h = harness(audioFile())
        h.controller.release()

        var playThrown: Throwable? = null
        try {
            h.controller.play()
        } catch (throwable: Throwable) {
            playThrown = throwable
        }
        assertTrue(playThrown is IllegalStateException)

        var seekThrown: Throwable? = null
        try {
            h.controller.seekTo(1_000L)
        } catch (throwable: Throwable) {
            seekThrown = throwable
        }
        assertTrue(seekThrown is IllegalStateException)
    }

    // 8/9/10/11/12: 播放控制与 Flow 状态变化（Fake 播放器级别的契约验证）
    @Test
    fun playbackControls_updateSnapshotAndFlowInOrder() = runBlocking {
        val h = harness(audioFile())
        assertEquals(DomainResult.Success(Unit), h.useCase("audio-1", autoPlay = false))
        assertEquals(PlaybackStatus.READY, h.controller.snapshot.status)

        h.controller.play()
        assertEquals(PlaybackStatus.PLAYING, h.controller.snapshot.status)
        h.controller.pause()
        assertEquals(PlaybackStatus.PAUSED, h.controller.snapshot.status)
        h.controller.play()
        assertEquals(PlaybackStatus.PLAYING, h.controller.snapshot.status)
        h.controller.seekTo(30_000L)
        assertEquals(30_000L, h.controller.snapshot.positionMs)

        val flowed = h.controller.observeSnapshot().first()
        assertEquals(PlaybackStatus.PLAYING, flowed.status)
        assertEquals("audio-1", flowed.currentTrackId)
        assertEquals(30_000L, flowed.positionMs)

        // 曲目切换直接替换当前身份与快照
        assertEquals(
            DomainResult.Success(Unit),
            h.controller.prepare(
                PlaybackRequest(
                    track = MusicTrack(id = "audio-2", title = "Track audio-2", artist = "本地音频"),
                    source = PlaybackSource.LocalAudio("audio-2", "content://muse.test/audio/2"),
                ),
            ),
        )
        assertEquals("audio-2", h.controller.snapshot.currentTrackId)

        h.controller.stopAndClear()
        assertEquals(PlaybackStatus.IDLE, h.controller.snapshot.status)
        assertEquals(null, h.controller.snapshot.currentTrackId)
    }

    private fun Harness.releaserReleaseCalls(h: Harness): Int {
        // 通过仓库/网关副作用与控制器清理计数间接确认释放入口未被提前调用
        assertNotNull(h.controller)
        return h.controller.releaseMatchCalls
    }

    private class FakeLocalAudioRepository : LocalAudioRepository {
        val files = linkedMapOf<String, LocalAudioFile>()
        val getCalls = mutableListOf<String>()
        val removeCalls = mutableListOf<String>()

        override suspend fun registerAudioFile(audioFile: LocalAudioFile): DomainResult<LocalAudioFile> {
            files[audioFile.audioId] = audioFile
            return DomainResult.Success(audioFile)
        }

        override suspend fun getAudioFile(audioId: String): DomainResult<LocalAudioFile> {
            getCalls += audioId
            return files[audioId]?.let { DomainResult.Success(it) }
                ?: DomainResult.Failure(DomainError.NotFound("Audio file not found"))
        }

        override suspend fun findAudioFileByContentUri(contentUri: String): DomainResult<LocalAudioFile?> =
            DomainResult.Success(files.values.firstOrNull { it.contentUri == contentUri })

        override fun observeAudioFiles(): Flow<DomainResult<List<LocalAudioFile>>> =
            flowOf(DomainResult.Success(files.values.toList()))

        override suspend fun removeAudioFile(audioId: String): DomainResult<Unit> {
            removeCalls += audioId
            return if (files.remove(audioId) != null) {
                DomainResult.Success(Unit)
            } else {
                DomainResult.Failure(DomainError.NotFound("Audio file not found"))
            }
        }
    }

    private class FakeUriPermissionGateway : UriPermissionGateway {
        val held = mutableSetOf<String>()
        var hasCalls = 0
        var takeCalls = 0
        var releaseCalls = 0
        var hasResult: DomainResult<Boolean>? = null

        override fun hasPersistedReadPermission(contentUri: String): DomainResult<Boolean> {
            hasCalls += 1
            return hasResult ?: DomainResult.Success(contentUri in held)
        }

        override fun takePersistedReadPermission(contentUri: String): DomainResult<Unit> {
            takeCalls += 1
            held += contentUri
            return DomainResult.Success(Unit)
        }

        override fun releasePersistedReadPermission(contentUri: String): DomainResult<Unit> {
            releaseCalls += 1
            held -= contentUri
            return DomainResult.Success(Unit)
        }
    }

    private class FakePlaybackController :
        StoppablePlaybackController,
        LocalAudioPlaybackResourceReleaser() {

        private val commandMutex = Mutex()
        private val snapshotFlow = MutableStateFlow(PlaybackSnapshot())
        private val preparedAudioIds = mutableSetOf<String>()

        val requests = mutableListOf<PlaybackRequest>()
        var prepareResult: DomainResult<Unit> = DomainResult.Success(Unit)
        var prepareThrows: Throwable? = null
        var prepareGate: CompletableDeferred<Unit>? = null
        var prepareStarted: CompletableDeferred<Unit>? = null
        var currentLocalAudioIdValue: String? = null
            private set
        var stopCalls = 0
            private set
        var releaseMatchCalls = 0
            private set
        var atomicGate: CompletableDeferred<Unit>? = null
        var atomicStarted: CompletableDeferred<Unit>? = null
        private var released = false

        override val capability: PlaybackCapability = PlaybackCapability()
        override val snapshot: PlaybackSnapshot
            get() = snapshotFlow.value

        override fun observeSnapshot(): Flow<PlaybackSnapshot> = snapshotFlow.asStateFlow()

        fun setCurrentLocalAudioForTest(audioId: String?) {
            currentLocalAudioIdValue = audioId
            snapshotFlow.value = if (audioId == null) {
                PlaybackSnapshot()
            } else {
                PlaybackSnapshot(status = PlaybackStatus.READY, currentTrackId = audioId)
            }
        }

        fun setPlaying(audioId: String) {
            currentLocalAudioIdValue = audioId
            snapshotFlow.value = PlaybackSnapshot(status = PlaybackStatus.PLAYING, currentTrackId = audioId)
        }

        fun prepareStartedFor(audioId: String): Boolean = audioId in preparedAudioIds

        override suspend fun prepare(request: PlaybackRequest): DomainResult<Unit> =
            commandMutex.withLock {
                ensureActive()
                preparedAudioIds += when (val source = request.source) {
                    is PlaybackSource.LocalAudio -> source.localAudioId
                    is PlaybackSource.Provider -> source.providerTrackId
                }
                requests += request
                if (request.source is PlaybackSource.LocalAudio) {
                    // 模拟真实播放器：进入准备阶段即建立临时身份，并在可控挂起点等待结果。
                    currentLocalAudioIdValue = request.source.localAudioId
                    snapshotFlow.value = PlaybackSnapshot(
                        status = PlaybackStatus.PREPARING,
                        currentTrackId = request.source.localAudioId,
                        positionMs = request.startPositionMs,
                        durationMs = request.track.durationMs,
                    )
                }
                prepareStarted?.complete(Unit)
                prepareGate?.await()
                prepareThrows?.let { throw it }
                when (request.source) {
                    is PlaybackSource.Provider -> {
                        currentLocalAudioIdValue = null
                        snapshotFlow.value = PlaybackSnapshot()
                        return@withLock DomainResult.Failure(
                            DomainError.InvalidInput("Only local audio playback is available"),
                        )
                    }
                    is PlaybackSource.LocalAudio -> Unit
                }
                when (prepareResult) {
                    is DomainResult.Failure -> {
                        currentLocalAudioIdValue = null
                        snapshotFlow.value = PlaybackSnapshot(status = PlaybackStatus.ERROR)
                    }
                    is DomainResult.Success -> {
                        currentLocalAudioIdValue = (request.source as PlaybackSource.LocalAudio).localAudioId
                        snapshotFlow.value = PlaybackSnapshot(
                            status = if (request.autoPlay) PlaybackStatus.PLAYING else PlaybackStatus.READY,
                            currentTrackId = currentLocalAudioIdValue,
                            positionMs = request.startPositionMs,
                            durationMs = request.track.durationMs,
                        )
                    }
                }
                prepareResult
            }

        override suspend fun play() {
            commandMutex.withLock {
                ensureActive()
                currentLocalAudioIdValue?.let {
                    snapshotFlow.value = PlaybackSnapshot(
                        status = PlaybackStatus.PLAYING,
                        currentTrackId = it,
                        positionMs = snapshotFlow.value.positionMs,
                        durationMs = snapshotFlow.value.durationMs,
                    )
                }
            }
        }

        override suspend fun pause() {
            commandMutex.withLock {
                ensureActive()
                currentLocalAudioIdValue?.let {
                    snapshotFlow.value = PlaybackSnapshot(
                        status = PlaybackStatus.PAUSED,
                        currentTrackId = it,
                        positionMs = snapshotFlow.value.positionMs,
                        durationMs = snapshotFlow.value.durationMs,
                    )
                }
            }
        }

        override suspend fun seekTo(positionMs: Long) = commandMutex.withLock {
            ensureActive()
            snapshotFlow.value = snapshotFlow.value.copy(positionMs = positionMs.coerceAtLeast(0L))
        }

        override suspend fun stopAndClear() = commandMutex.withLock {
            ensureActive()
            clearLocked()
        }

        override suspend fun release() = commandMutex.withLock {
            released = true
            clearLocked()
        }

        override suspend fun currentLocalAudioId(): String? = commandMutex.withLock {
            currentLocalAudioIdValue
        }

        override suspend fun stopAndClearCurrentLocalAudio() = stopAndClear()

        override suspend fun stopAndClearCurrentLocalAudioIfMatches(localAudioId: String) =
            commandMutex.withLock {
                ensureActive()
                releaseMatchCalls += 1
                atomicStarted?.complete(Unit)
                atomicGate?.await()
                if (currentLocalAudioIdValue == localAudioId) clearLocked()
            }

        private fun clearLocked() {
            currentLocalAudioIdValue = null
            stopCalls += 1
            snapshotFlow.value = PlaybackSnapshot()
        }

        private fun ensureActive() {
            check(!released) { "Playback controller has been released" }
        }
    }
}
