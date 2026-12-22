package com.giangnam728828.museone.domain.localaudio

import com.giangnam728828.museone.domain.playback.LocalAudioPlaybackResourceReleaser
import com.giangnam728828.museone.domain.playback.PlaybackSnapshot
import com.giangnam728828.museone.domain.playback.PlaybackStatus
import com.giangnam728828.museone.domain.repository.LocalAudioRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本地音频播放准备、播放资源释放与移除的共享协调边界测试。
 * 所有交错场景都使用 [CompletableDeferred] 可控挂起点验证真实执行顺序，而非只检查调用次数。
 */
class LocalAudioPlaybackCoordinationTest {

    private val contentUri = "content://muse.test/audio/1"
    private val validSelection = LocalAudioSelection(
        contentUri = contentUri,
        hasReadGrant = true,
        isPersistable = true,
    )

    private fun existingFile(audioId: String = "audio-1"): LocalAudioFile = LocalAudioFile(
        audioId = audioId,
        contentUri = contentUri,
        displayName = "$audioId.flac",
        mimeType = "audio/flac",
        durationMs = 180_000L,
        titleFallback = "Track $audioId",
        importedAtEpochMs = 100L,
    )

    private fun newHarness(
        seed: List<LocalAudioFile> = listOf(existingFile()),
        permissionHeld: Boolean = true,
    ): Harness {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline).apply {
            seed.forEach { file -> files[file.audioId] = file }
        }
        val gateway = FakeUriPermissionGateway(timeline).apply {
            if (permissionHeld) seed.forEach { file -> held += file.contentUri }
        }
        val releaser = FakePlaybackResourceReleaser(timeline)
        val coordinator = LocalAudioOperationCoordinator()
        return Harness(timeline, repository, gateway, releaser, coordinator)
    }

    // ---------- 1. 同一协调器实例确实串行执行 ----------

    @Test
    fun sameCoordinator_serializesPlaybackPreparationAndGenericEntries() = runBlocking {
        val coordinator = LocalAudioOperationCoordinator()
        val firstEntered = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val order = mutableListOf<String>()

        val first = async {
            coordinator.runPlaybackPreparationExclusive {
                order += "prep-start"
                firstEntered.complete(Unit)
                gate.await()
                order += "prep-end"
            }
        }
        firstEntered.await()

        val secondEntered = CompletableDeferred<Unit>()
        val second = async {
            coordinator.runExclusive {
                order += "generic"
                secondEntered.complete(Unit)
            }
        }
        repeat(5) { yield() }
        assertFalse("Second entry must wait for the same mutex", secondEntered.isCompleted)
        assertEquals(listOf("prep-start"), order)

        gate.complete(Unit)
        first.await()
        second.await()

        assertEquals(listOf("prep-start", "prep-end", "generic"), order)
    }

    // ---------- 2. 播放准备持锁期间，移除不能进入关键区 ----------

    @Test
    fun playbackPreparationHoldingLock_blocksRemoveUntilPreparationReleases() = runBlocking {
        val harness = newHarness()
        harness.releaser.activeLocalAudioId = "audio-1"
        harness.releaser.currentStatus = PlaybackStatus.PLAYING
        harness.releaser.currentTrackId = "track-1"
        val prepStarted = CompletableDeferred<Unit>()
        val prepGate = CompletableDeferred<Unit>()
        val prepTimeline = harness.timeline

        val prep = async {
            harness.coordinator.runPlaybackPreparationExclusive {
                prepTimeline += "prep-start"
                prepStarted.complete(Unit)
                prepGate.await()
                prepTimeline += "prep-end"
                "prepared"
            }
        }
        prepStarted.await()

        val remove = async { harness.removeUseCase("audio-1") }
        try {
            repeat(5) { yield() }
            assertFalse("Remove must not query repository while preparation holds lock", harness.timeline.contains("get:audio-1"))
            assertTrue(harness.releaser.currentChecks == 0)
            assertEquals(0, harness.gateway.releaseCalls)
            assertTrue(harness.repository.removeCalls.isEmpty())
        } finally {
            prepGate.complete(Unit)
        }

        assertEquals("prepared", prep.await())
        assertEquals(DomainResult.Success(Unit), remove.await())

        val prepEndIndex = harness.timeline.indexOf("prep-end")
        val getIndex = harness.timeline.indexOf("get:audio-1")
        val playbackCheckIndex = harness.timeline.indexOf("playbackCheck:audio-1")
        val permissionReleaseIndex = harness.timeline.indexOf("release:$contentUri")
        val removeIndex = harness.timeline.indexOf("remove:audio-1")
        assertTrue(harness.timeline.toString(), prepEndIndex >= 0 && prepEndIndex < getIndex)
        assertTrue(harness.timeline.toString(), getIndex < playbackCheckIndex)
        assertTrue(harness.timeline.toString(), playbackCheckIndex < permissionReleaseIndex)
        assertTrue(harness.timeline.toString(), permissionReleaseIndex < removeIndex)
        assertTrue(harness.repository.files.isEmpty())
        assertFalse(harness.gateway.held.contains(contentUri))
        assertEquals(PlaybackStatus.IDLE, harness.releaser.currentStatus)
        assertEquals(null, harness.releaser.activeLocalAudioId)
    }

    // ---------- 3. 移除持锁期间，播放准备不能进入关键区 ----------

    @Test
    fun removeHoldingLock_blocksPlaybackPreparationUntilRemovalReleases() = runBlocking {
        val harness = newHarness()
        harness.releaser.activeLocalAudioId = "audio-1"
        harness.releaser.currentStatus = PlaybackStatus.PLAYING
        harness.releaser.currentTrackId = "track-1"
        val removeStarted = CompletableDeferred<Unit>()
        val removeGate = CompletableDeferred<Unit>()
        harness.repository.onRemoveStarted = removeStarted
        harness.repository.removeGate = removeGate

        val remove = async { harness.removeUseCase("audio-1") }
        removeStarted.await()
        assertEquals(1, harness.releaser.currentChecks)
        assertEquals(1, harness.releaser.stopCalls)
        assertEquals(null, harness.releaser.activeLocalAudioId)
        assertFalse(harness.gateway.held.contains(contentUri))

        val prepEntered = CompletableDeferred<Unit>()
        val prep = async {
            harness.coordinator.runPlaybackPreparationExclusive {
                harness.timeline += "prep-enter"
                prepEntered.complete(Unit)
                "prepared"
            }
        }
        try {
            repeat(5) { yield() }
            assertFalse("Preparation must block while removal is in its critical section", prepEntered.isCompleted)
            assertFalse(harness.timeline.contains("prep-enter"))
        } finally {
            removeGate.complete(Unit)
        }

        assertEquals(DomainResult.Success(Unit), remove.await())
        assertEquals("prepared", prep.await())

        val removedIndex = harness.timeline.indexOf("removed:audio-1")
        val prepIndex = harness.timeline.indexOf("prep-enter")
        assertTrue(harness.timeline.toString(), removedIndex >= 0 && removedIndex < prepIndex)
        assertTrue(harness.repository.files.isEmpty())
        assertFalse(harness.gateway.held.contains(contentUri))
    }

    // ---------- 4. 移除前释放匹配的当前播放资源 ----------

    @Test
    fun remove_releasesMatchingCurrentPlaybackResourceBeforePermissionAndDatabaseChanges() = runBlocking {
        val harness = newHarness()
        harness.releaser.activeLocalAudioId = "audio-1"
        harness.releaser.currentStatus = PlaybackStatus.PLAYING
        harness.releaser.currentTrackId = "track-1"

        val result = harness.removeUseCase("audio-1")

        assertEquals(DomainResult.Success(Unit), result)
        assertEquals(1, harness.releaser.currentChecks)
        assertEquals(1, harness.releaser.stopCalls)
        assertTrue(harness.releaser.mediaItemCleared)
        assertEquals(null, harness.releaser.activeLocalAudioId)
        assertEquals(null, harness.releaser.currentTrackId)
        assertEquals(PlaybackStatus.IDLE, harness.releaser.currentStatus)
        assertEquals(
            PlaybackSnapshot(status = PlaybackStatus.IDLE, currentTrackId = null),
            harness.releaser.snapshot,
        )

        val playbackCheckIndex = harness.timeline.indexOf("playbackCheck:audio-1")
        val playbackStoppedIndex = harness.timeline.indexOf("playbackStopped:audio-1")
        val permissionReleaseIndex = harness.timeline.indexOf("release:$contentUri")
        val removeIndex = harness.timeline.indexOf("remove:audio-1")
        assertTrue(harness.timeline.toString(), playbackCheckIndex >= 0 && playbackCheckIndex < playbackStoppedIndex)
        assertTrue(harness.timeline.toString(), playbackStoppedIndex < permissionReleaseIndex)
        assertTrue(harness.timeline.toString(), permissionReleaseIndex < removeIndex)
        assertTrue(harness.repository.files.isEmpty())
        assertFalse(harness.gateway.held.contains(contentUri))
    }

    // ---------- 5. 移除非当前播放资源时不影响当前曲目 ----------

    @Test
    fun remove_nonCurrentResource_doesNotAffectCurrentPlayback() = runBlocking {
        val harness = newHarness()
        harness.releaser.activeLocalAudioId = "audio-other"
        harness.releaser.currentStatus = PlaybackStatus.PREPARING
        harness.releaser.currentTrackId = "track-other"

        val result = harness.removeUseCase("audio-1")

        assertEquals(DomainResult.Success(Unit), result)
        assertEquals(1, harness.releaser.currentChecks)
        assertEquals(0, harness.releaser.stopCalls)
        assertFalse(harness.releaser.mediaItemCleared)
        assertEquals("audio-other", harness.releaser.activeLocalAudioId)
        assertEquals("track-other", harness.releaser.currentTrackId)
        assertEquals(PlaybackStatus.PREPARING, harness.releaser.currentStatus)
        assertTrue(harness.repository.files.isEmpty())
        assertFalse(harness.gateway.held.contains(contentUri))
    }

    // ---------- 6. 重复释放同一资源幂等 ----------

    @Test
    fun repeatedReleaseOfSameLocalAudio_isIdempotentAndDoesNotThrow() = runBlocking {
        val harness = newHarness()
        harness.releaser.activeLocalAudioId = "audio-1"
        harness.releaser.currentStatus = PlaybackStatus.PLAYING
        harness.releaser.currentTrackId = "track-1"

        val first = harness.releaser.releaseCurrentLocalAudio("audio-1")
        val second = harness.releaser.releaseCurrentLocalAudio("audio-1")

        assertEquals(DomainResult.Success(Unit), first)
        assertEquals(DomainResult.Success(Unit), second)
        assertEquals(2, harness.releaser.currentChecks)
        assertEquals(1, harness.releaser.stopCalls)
        assertEquals(PlaybackStatus.IDLE, harness.releaser.currentStatus)
        assertEquals(null, harness.releaser.activeLocalAudioId)
        assertEquals(
            DomainResult.Success(Unit),
            harness.removeUseCase("audio-1"),
        )
    }

    // ---------- 7. 等待锁期间协程取消正确传播 ----------

    @Test
    fun cancellationWhileWaitingForLock_propagatesAndDoesNotEnterCriticalSection() = runBlocking {
        val harness = newHarness()
        val prepStarted = CompletableDeferred<Unit>()
        val prepGate = CompletableDeferred<Unit>()

        val holder = async {
            harness.coordinator.runPlaybackPreparationExclusive {
                prepStarted.complete(Unit)
                prepGate.await()
                "holding"
            }
        }
        prepStarted.await()
        assertEquals(0, harness.releaser.currentChecks)

        val remove = async { harness.removeUseCase("audio-1") }
        try {
            repeat(5) { yield() }
            remove.cancel()
            val thrown = runCatching { remove.await() }.exceptionOrNull()
            assertTrue("Expected CancellationException but was $thrown", thrown is CancellationException)
        } finally {
            prepGate.complete(Unit)
        }
        assertEquals("holding", holder.await())

        assertFalse(harness.timeline.contains("get:audio-1"))
        assertTrue(harness.releaser.currentChecks == 0)
        assertTrue(harness.repository.removeCalls.isEmpty())
        assertTrue(harness.gateway.held.contains(contentUri))
        assertEquals("audio-1", harness.repository.files.keys.single())
    }

    // ---------- 8. 操作异常后锁仍会释放，后续操作正常执行 ----------

    @Test
    fun lockIsReleasedAfterOperationThrows_subsequentRemovalSucceeds() = runBlocking {
        val harness = newHarness()

        val thrown = runCatching {
            harness.coordinator.runPlaybackPreparationExclusive {
                throw IllegalStateException("preparation failed")
            }
        }.exceptionOrNull()
        assertTrue(thrown is IllegalStateException)

        val result = harness.removeUseCase("audio-1")

        assertEquals(DomainResult.Success(Unit), result)
        assertTrue(harness.repository.files.isEmpty())
        assertFalse(harness.gateway.held.contains(contentUri))
    }

    // ---------- 9. 不同操作入口共享同一协调器互斥锁 ----------

    @Test
    fun differentOperationEntryPoints_shareSameCoordinatorMutex() = runBlocking {
        val coordinator = LocalAudioOperationCoordinator()
        val holderStarted = CompletableDeferred<Unit>()
        val holderGate = CompletableDeferred<Unit>()
        val entered = mutableListOf<String>()

        val holder = async {
            coordinator.runPlaybackPreparationExclusive {
                entered += "prep"
                holderStarted.complete(Unit)
                holderGate.await()
            }
        }
        holderStarted.await()

        val importEntry = async { coordinator.runImportExclusive { entered += "import" } }
        val removalEntry = async { coordinator.runRemovalExclusive { entered += "removal" } }
        val genericEntry = async { coordinator.runExclusive { entered += "generic" } }
        try {
            repeat(5) { yield() }
            assertEquals(listOf("prep"), entered)
        } finally {
            holderGate.complete(Unit)
        }

        holder.await()
        importEntry.await()
        removalEntry.await()
        genericEntry.await()

        assertEquals("prep", entered.first())
        assertEquals(setOf("import", "removal", "generic"), entered.drop(1).toSet())
        assertEquals(4, entered.size)
    }

    // ---------- 附加：播放资源释放失败不得删除记录或释放授权 ----------

    @Test
    fun remove_playbackReleaseFailure_keepsRecordAndPermission() = runBlocking {
        val harness = newHarness()
        harness.releaser.activeLocalAudioId = "audio-1"
        harness.releaser.currentStatus = PlaybackStatus.PLAYING
        harness.releaser.currentTrackId = "track-1"
        harness.releaser.stopThrows = IllegalStateException("raw failure with $contentUri")

        val result = harness.removeUseCase("audio-1")

        assertTrue(result is DomainResult.Failure)
        val error = (result as DomainResult.Failure).error
        assertTrue(error is DomainError.Unavailable)
        assertEquals("Unable to release audio playback resource", error.message)
        assertFalse(error.message.contains(contentUri))
        assertFalse(error.message.contains("raw failure"))
        assertEquals(1, harness.releaser.currentChecks)
        assertEquals(0, harness.releaser.stopCalls)
        assertEquals("audio-1", harness.releaser.activeLocalAudioId)
        assertFalse(harness.gateway.held.isEmpty())
        assertEquals(0, harness.gateway.releaseCalls)
        assertTrue(harness.repository.removeCalls.isEmpty())
        assertEquals("audio-1", harness.repository.files.keys.single())
    }

    private data class Harness(
        val timeline: MutableList<String>,
        val repository: FakeLocalAudioRepository,
        val gateway: FakeUriPermissionGateway,
        val releaser: FakePlaybackResourceReleaser,
        val coordinator: LocalAudioOperationCoordinator,
    ) {
        suspend fun removeUseCase(audioId: String): DomainResult<Unit> =
            RemoveLocalAudioUseCase(repository, gateway, releaser, coordinator)(audioId)
    }

    private class FakeLocalAudioRepository(
        private val timeline: MutableList<String>,
    ) : LocalAudioRepository {
        val files = linkedMapOf<String, LocalAudioFile>()
        val removeCalls = mutableListOf<String>()
        var onRemoveStarted: CompletableDeferred<Unit>? = null
        var removeGate: CompletableDeferred<Unit>? = null

        override suspend fun registerAudioFile(audioFile: LocalAudioFile): DomainResult<LocalAudioFile> {
            files[audioFile.audioId] = audioFile
            return DomainResult.Success(audioFile)
        }

        override suspend fun getAudioFile(audioId: String): DomainResult<LocalAudioFile> {
            timeline += "get:$audioId"
            val file = files[audioId]
            return if (file != null) {
                DomainResult.Success(file)
            } else {
                DomainResult.Failure(DomainError.NotFound("Audio file not found"))
            }
        }

        override suspend fun findAudioFileByContentUri(contentUri: String): DomainResult<LocalAudioFile?> {
            timeline += "findByUri:$contentUri"
            return DomainResult.Success(files.values.firstOrNull { it.contentUri == contentUri })
        }

        override fun observeAudioFiles(): Flow<DomainResult<List<LocalAudioFile>>> =
            flowOf(DomainResult.Success(files.values.toList()))

        override suspend fun removeAudioFile(audioId: String): DomainResult<Unit> {
            timeline += "remove:$audioId"
            removeCalls += audioId
            onRemoveStarted?.complete(Unit)
            removeGate?.await()
            return if (files.remove(audioId) != null) {
                timeline += "removed:$audioId"
                DomainResult.Success(Unit)
            } else {
                DomainResult.Failure(DomainError.NotFound("Audio file not found"))
            }
        }
    }

    private class FakeUriPermissionGateway(
        private val timeline: MutableList<String>,
    ) : UriPermissionGateway {
        val held = mutableSetOf<String>()
        var releaseCalls = 0

        override fun hasPersistedReadPermission(contentUri: String): DomainResult<Boolean> {
            timeline += "has:$contentUri"
            return DomainResult.Success(contentUri in held)
        }

        override fun takePersistedReadPermission(contentUri: String): DomainResult<Unit> {
            timeline += "take:$contentUri"
            held += contentUri
            return DomainResult.Success(Unit)
        }

        override fun releasePersistedReadPermission(contentUri: String): DomainResult<Unit> {
            releaseCalls += 1
            timeline += "release:$contentUri"
            held -= contentUri
            return DomainResult.Success(Unit)
        }
    }

    private class FakePlaybackResourceReleaser(
        private val timeline: MutableList<String>,
    ) : LocalAudioPlaybackResourceReleaser() {
        var activeLocalAudioId: String? = null
        var currentStatus: PlaybackStatus = PlaybackStatus.IDLE
        var currentTrackId: String? = null
        var stopCalls = 0
        var mediaItemCleared = false
        var currentChecks = 0
        var stopThrows: Throwable? = null

        val snapshot: PlaybackSnapshot
            get() = PlaybackSnapshot(
                status = currentStatus,
                currentTrackId = currentTrackId,
                positionMs = if (currentStatus == PlaybackStatus.IDLE) 0L else 1_000L,
            )

        override suspend fun currentLocalAudioId(): String? {
            currentChecks += 1
            timeline += "playbackCheck:${activeLocalAudioId ?: "idle"}"
            return activeLocalAudioId
        }

        override suspend fun stopAndClearCurrentLocalAudio() {
            timeline += "playbackStopRequest:${activeLocalAudioId ?: "none"}"
            stopThrows?.let { throw it }
            val stoppedId = activeLocalAudioId
            stopCalls += 1
            activeLocalAudioId = null
            currentTrackId = null
            currentStatus = PlaybackStatus.IDLE
            mediaItemCleared = true
            timeline += "playbackStopped:$stoppedId"
        }
    }
}
