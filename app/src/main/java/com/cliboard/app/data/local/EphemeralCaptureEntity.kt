package com.cliboard.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.cliboard.app.data.model.EphemeralCapture

@Entity(
    tableName = "ephemeral_captures",
    indices = [
        Index(value = ["expires_at_millis"]),
        Index(value = ["created_at_millis"]),
        Index(value = ["file_name"], unique = true)
    ]
)
data class EphemeralCaptureEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "file_path")
    val filePath: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "width")
    val width: Int,
    @ColumnInfo(name = "height")
    val height: Int,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long,
    @ColumnInfo(name = "expires_at_millis")
    val expiresAtMillis: Long,
    @ColumnInfo(name = "promoted_to_gallery")
    val promotedToGallery: Boolean = false
) {
    fun toDomain(): EphemeralCapture = EphemeralCapture(
        id = id,
        fileName = fileName,
        filePath = filePath,
        mimeType = mimeType,
        width = width,
        height = height,
        sizeBytes = sizeBytes,
        createdAtMillis = createdAtMillis,
        expiresAtMillis = expiresAtMillis,
        promotedToGallery = promotedToGallery
    )

    companion object {
        fun fromDomain(capture: EphemeralCapture): EphemeralCaptureEntity = EphemeralCaptureEntity(
            id = capture.id,
            fileName = capture.fileName,
            filePath = capture.filePath,
            mimeType = capture.mimeType,
            width = capture.width,
            height = capture.height,
            sizeBytes = capture.sizeBytes,
            createdAtMillis = capture.createdAtMillis,
            expiresAtMillis = capture.expiresAtMillis,
            promotedToGallery = capture.promotedToGallery
        )
    }
}
