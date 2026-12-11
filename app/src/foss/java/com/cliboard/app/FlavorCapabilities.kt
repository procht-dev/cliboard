package com.cliboard.app

/**
 * FOSS / Direct Release flavor capabilities (GitHub Releases / F-Droid).
 * Enables Android 11+ AccessibilityService.takeScreenshot() alongside MediaProjection and Shizuku.
 */
object FlavorCapabilities {
    const val distributionChannel: String = "foss"
    const val supportsAccessibilityEngine: Boolean = true
    const val supportsShizukuEngine: Boolean = true
    const val supportsMediaProjectionEngine: Boolean = true
}
