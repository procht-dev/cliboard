package com.cliboard.app.data.model

/**
 * Domain representation of a single capture stored in the app-private ephemeral vault.
 */
data class EphemeralCapture(
    val id: String,
    val fileName: String,
    val filePath: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
    val promotedToGallery: Boolean = false
) {
    fun isExpired(nowMillis: Long): Boolean = nowMillis >= expiresAtMillis

    fun remainingMillis(nowMillis: Long): Long = (expiresAtMillis - nowMillis).coerceAtLeast(0L)
}
