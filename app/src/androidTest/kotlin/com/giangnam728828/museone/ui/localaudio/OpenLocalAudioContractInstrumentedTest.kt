package com.giangnam728828.museone.ui.localaudio

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OpenLocalAudioContractInstrumentedTest {

    private val contract = OpenLocalAudioContract()
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun createIntent_requestsSingleOpenableAudioDocumentWithReadFlagsOnly() {
        val intent = contract.createIntent(context, Unit)

        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE))
        assertEquals("*/*", intent.type)

        val mimeTypes = intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)
        assertNotNull(mimeTypes)
        assertTrue(
            mimeTypes!!.toSet().containsAll(
                setOf("audio/mpeg", "audio/mp4", "audio/aac", "audio/flac", "audio/ogg", "audio/wav"),
            ),
        )
        assertTrue(mimeTypes.all { it.startsWith("audio/") })
        assertFalse(intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))

        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertTrue((intent.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0)
        assertEquals(0, intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }

    @Test
    fun parseResult_ok_preservesContentUriAndGrantFlags() {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        val data = Intent().apply {
            setData(Uri.parse("content://muse.test/audio/1"))
            this.flags = flags
        }

        val result = contract.parseResult(Activity.RESULT_OK, data)

        assertNotNull(result)
        assertEquals("content://muse.test/audio/1", result!!.contentUri)
        assertEquals(flags, result.grantFlags)
        val selection = result.toSelection()
        assertTrue(selection.hasReadGrant)
        assertTrue(selection.isPersistable)
    }

    @Test
    fun parseResult_okWithoutGrantFlags_keepsMissingFlagsVisibleToUseCase() {
        val data = Intent().apply {
            setData(Uri.parse("content://muse.test/audio/1"))
            flags = 0
        }

        val result = contract.parseResult(Activity.RESULT_OK, data)

        assertNotNull(result)
        assertEquals(0, result!!.grantFlags)
        val selection = result.toSelection()
        assertFalse(selection.hasReadGrant)
        assertFalse(selection.isPersistable)
    }

    @Test
    fun parseResult_cancelOrInvalidData_returnsNull() {
        assertNull(contract.parseResult(Activity.RESULT_CANCELED, Intent()))
        assertNull(contract.parseResult(Activity.RESULT_OK, null))
        assertNull(
            contract.parseResult(
                Activity.RESULT_OK,
                Intent().apply { flags = Intent.FLAG_GRANT_READ_URI_PERMISSION },
            ),
        )
        assertNull(
            contract.parseResult(
                Activity.RESULT_OK,
                Intent().apply { setData(Uri.parse("file:///storage/music/a.flac")) },
            ),
        )
    }
}
