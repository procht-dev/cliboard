package com.cliboard.app

/**
 * Play Store flavor capabilities.
 * Strictly excludes AccessibilityService to maintain Google Play policy compliance.
 */
object FlavorCapabilities {
    const val distributionChannel: String = "play"
    const val supportsAccessibilityEngine: Boolean = false
    const val supportsShizukuEngine: Boolean = true
    const val supportsMediaProjectionEngine: Boolean = true
}
