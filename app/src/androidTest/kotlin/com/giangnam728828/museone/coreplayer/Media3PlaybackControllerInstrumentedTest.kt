package com.giangnam728828.museone.coreplayer

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giangnam728828.museone.MuseOneApplication
import com.giangnam728828.museone.domain.playback.PlaybackStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Media3 播放器真实 Android 环境测试（当前 CI 无设备，仅编译，不执行）。
 * 构造/释放使用 Application Context，不创建 Activity 或 Composable 播放器实例。
 */
@RunWith(AndroidJUnit4::class)
class Media3PlaybackControllerInstrumentedTest {

    @Test
    fun controller_startsIdleAndPublishesIdleSnapshot() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<MuseOneApplication>()
        val controller = Media3PlaybackController(app)
        try {
            assertEquals(PlaybackStatus.IDLE, controller.snapshot.status)
            assertNull(controller.snapshot.currentTrackId)
            assertEquals(PlaybackStatus.IDLE, controller.observeSnapshot().first().status)
        } finally {
            controller.release()
        }
    }

    @Test
    fun release_isIdempotentAndBlocksFurtherPlaybackCommands() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<MuseOneApplication>()
        val controller = Media3PlaybackController(app)
        controller.release()
        controller.release()

        val thrown = runCatching { controller.play() }.exceptionOrNull()
        assertTrue(thrown is IllegalStateException)
        assertEquals(PlaybackStatus.IDLE, controller.snapshot.status)
    }

    @Test
    fun stopAndClearCurrentLocalAudioIfMatches_isIdempotentWhenIdle() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<MuseOneApplication>()
        val controller = Media3PlaybackController(app)
        try {
            val result = controller.releaseCurrentLocalAudio("audio-not-current")
            assertTrue(result is com.giangnam728828.museone.domain.result.DomainResult.Success)
            assertEquals(PlaybackStatus.IDLE, controller.snapshot.status)
            assertNull(controller.snapshot.currentTrackId)
        } finally {
            controller.release()
        }
    }
}
