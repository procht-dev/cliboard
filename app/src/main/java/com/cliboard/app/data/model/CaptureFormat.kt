package com.cliboard.app.data.model

import android.graphics.Bitmap

/**
 * Clipboard-safe output formats.
 * WebP is intentionally omitted as a default because some chat clients misclassify
 * pasted WebP images as stickers rather than standard photos.
 */
enum class CaptureFormat(
    val extension: String,
    val mimeType: String,
    val compressFormat: Bitmap.CompressFormat,
    val quality: Int
) {
    PNG(
        extension = "png",
        mimeType = "image/png",
        compressFormat = Bitmap.CompressFormat.PNG,
        quality = 100
    ),
    JPEG_90(
        extension = "jpg",
        mimeType = "image/jpeg",
        compressFormat = Bitmap.CompressFormat.JPEG,
        quality = 90
    );

    companion object {
        fun fromNameOrDefault(value: String?): CaptureFormat =
            entries.firstOrNull { it.name == value } ?: PNG
    }
}

enum class PostCaptureMode {
    INSTANT_COPY_WITH_CHIP,
    ALWAYS_OPEN_EDITOR,
    SILENT_COPY_ONLY;

    companion object {
        fun fromNameOrDefault(value: String?): PostCaptureMode =
            entries.firstOrNull { it.name == value } ?: INSTANT_COPY_WITH_CHIP
    }
}
