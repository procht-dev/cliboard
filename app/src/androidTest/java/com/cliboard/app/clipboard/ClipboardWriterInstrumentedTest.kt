package com.cliboard.app.clipboard

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cliboard.app.data.model.CaptureFormat
import com.cliboard.app.data.model.EphemeralCapture
import com.cliboard.app.storage.EphemeralFileProvider
import com.cliboard.app.storage.EphemeralFileStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ClipboardWriterInstrumentedTest {

    private lateinit var context: Context
    private lateinit var fileStore: EphemeralFileStore
    private lateinit var clipboardWriter: ClipboardWriter
    private var previousGate = EphemeralFileProvider.ttlGate

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fileStore = EphemeralFileStore(context.filesDir)
        clipboardWriter = ClipboardWriter(context, fileStore)
        previousGate = EphemeralFileProvider.ttlGate
        // Bypass DB check in isolated clipboard test
        EphemeralFileProvider.ttlGate = null
    }

    @After
    fun tearDown() {
        EphemeralFileProvider.ttlGate = previousGate
        fileStore.deleteAll()
    }

    @Test
    fun writeCapture_placesReadablePngUriOnClipboard_withoutIndexingMediaStore() {
        val fileName = "clip-test-${UUID.randomUUID()}.png"
        val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.CYAN)
        }
        val stored = fileStore.writeBitmapAtomic(fileName, bitmap, CaptureFormat.PNG)
        bitmap.recycle()

        val capture = EphemeralCapture(
            id = "clip-1",
            fileName = stored.fileName,
            filePath = stored.file.absolutePath,
            mimeType = CaptureFormat.PNG.mimeType,
            width = 128,
            height = 128,
            sizeBytes = stored.sizeBytes,
            createdAtMillis = System.currentTimeMillis(),
            expiresAtMillis = System.currentTimeMillis() + 86_400_000L
        )

        val uri = clipboardWriter.writeCapture(capture, maskSystemPreview = true)

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val primaryClip = clipboard.primaryClip
        assertNotNull(primaryClip)
        assertEquals(uri, primaryClip!!.getItemAt(0).uri)
        assertTrue(primaryClip.description.hasMimeType("image/png"))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            assertTrue(
                primaryClip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true
            )
        }

        // Verify URI decodes back to valid 128x128 image
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
        assertNotNull(decoded)
        assertEquals(128, decoded!!.width)
        assertEquals(128, decoded.height)
        decoded.recycle()

        // Verify zero MediaStore indexing occurred
        val cursor = context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Images.Media.DISPLAY_NAME),
            "${MediaStore.Images.Media.DISPLAY_NAME} = ?",
            arrayOf(fileName),
            null
        )
        cursor?.use {
            assertEquals("Ephemeral file leaked into MediaStore!", 0, it.count)
        }

        // Verify selective clear clears Cliboard URI but preserves unrelated text
        assertTrue(clipboardWriter.clearIfHoldingCliboardUri())
        clipboard.setPrimaryClip(ClipData.newPlainText("user", "unrelated text"))
        assertFalse(clipboardWriter.clearIfHoldingCliboardUri())
    }
}
