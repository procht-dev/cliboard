package com.cliboard.app.data.preferences

import com.cliboard.app.data.model.CaptureFormat
import com.cliboard.app.data.model.PostCaptureMode

data class UserPreferences(
    val ttlHours: Int = DEFAULT_TTL_HOURS,
    val maxCacheBytes: Long = DEFAULT_MAX_CACHE_BYTES,
    val captureFormat: CaptureFormat = CaptureFormat.PNG,
    val postCaptureMode: PostCaptureMode = PostCaptureMode.INSTANT_COPY_WITH_CHIP,
    val maskClipboardPreview: Boolean = false,
    val edgeHandleEnabled: Boolean = false,
    val edgeHandleOpacity: Float = 0.55f,
    val previewChipDurationMs: Long = 3_500L,
    val onboardingCompleted: Boolean = false,
    val lastPurgeTimestampMillis: Long = 0L
) {
    val ttlMillis: Long
        get() = ttlHours.toLong() * MILLIS_PER_HOUR

    companion object {
        const val MILLIS_PER_HOUR: Long = 60L * 60L * 1_000L
        const val DEFAULT_TTL_HOURS: Int = 24
        const val DEFAULT_MAX_CACHE_BYTES: Long = 150L * 1024L * 1024L // 150 MB
        val ALLOWED_TTL_HOURS: List<Int> = listOf(1, 6, 12, 24)
        val ALLOWED_CACHE_CAPS_MB: List<Int> = listOf(50, 100, 150, 300)
    }
}
