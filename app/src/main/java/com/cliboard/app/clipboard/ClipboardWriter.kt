package com.cliboard.app.clipboard

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import com.cliboard.app.R
import com.cliboard.app.data.model.EphemeralCapture
import com.cliboard.app.storage.EphemeralFileProvider
import com.cliboard.app.storage.EphemeralFileStore
import java.io.FileNotFoundException

class ClipboardWriter(
    private val context: Context,
    private val fileStore: EphemeralFileStore
) {
    private val clipboardManager: ClipboardManager
        get() = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    fun writeCapture(
        capture: EphemeralCapture,
        maskSystemPreview: Boolean = false
    ): Uri {
        val file = fileStore.resolveFile(capture.fileName)
        if (!file.exists()) {
            throw FileNotFoundException("Capture backing file missing: ${capture.fileName}")
        }

        val contentUri = EphemeralFileProvider.uriForFile(context, file)
        val label = context.getString(R.string.clipboard_label)
        val description = ClipDescription(label, arrayOf(capture.mimeType)).apply {
            if (maskSystemPreview) {
                extras = PersistableBundle().apply {
                    val sensitiveKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ClipDescription.EXTRA_IS_SENSITIVE
                    } else {
                        EXTRA_IS_SENSITIVE_COMPAT
                    }
                    putBoolean(sensitiveKey, true)
                }
            }
        }

        val clip = ClipData(description, ClipData.Item(contentUri))
        clipboardManager.setPrimaryClip(clip)
        return contentUri
    }

    /**
     * Clears the system clipboard only if it currently points to a Cliboard ephemeral URI,
     * preserving unrelated text or links the user may have copied afterward.
     */
    fun clearIfHoldingCliboardUri(): Boolean {
        val clip = clipboardManager.primaryClip ?: return false
        if (clip.itemCount == 0) return false
        val uri = clip.getItemAt(0)?.uri ?: return false
        val expectedAuthority = EphemeralFileProvider.authority(context)
        if (uri.authority == expectedAuthority) {
            clipboardManager.clearPrimaryClip()
            return true
        }
        return false
    }

    private companion object {
        const val EXTRA_IS_SENSITIVE_COMPAT: String = "android.content.extra.IS_SENSITIVE"
    }
}
