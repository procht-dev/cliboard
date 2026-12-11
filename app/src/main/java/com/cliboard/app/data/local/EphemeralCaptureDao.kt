package com.cliboard.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EphemeralCaptureDao {

    @Query(
        """
        SELECT * FROM ephemeral_captures
        WHERE expires_at_millis > :nowMillis
        ORDER BY created_at_millis DESC
        """
    )
    fun observeActive(nowMillis: Long): Flow<List<EphemeralCaptureEntity>>

    @Query("SELECT * FROM ephemeral_captures ORDER BY created_at_millis DESC")
    fun observeAll(): Flow<List<EphemeralCaptureEntity>>

    @Query("SELECT * FROM ephemeral_captures WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): EphemeralCaptureEntity?

    @Query("SELECT * FROM ephemeral_captures WHERE file_name = :fileName LIMIT 1")
    suspend fun getByFileName(fileName: String): EphemeralCaptureEntity?

    /**
     * Blocking lookup used strictly by EphemeralFileProvider.openFile(), which executes
     * on Binder IPC threads where suspending is unavailable.
     */
    @Query("SELECT * FROM ephemeral_captures WHERE file_name = :fileName LIMIT 1")
    fun getByFileNameBlocking(fileName: String): EphemeralCaptureEntity?

    @Query("SELECT * FROM ephemeral_captures WHERE expires_at_millis <= :nowMillis")
    suspend fun getExpired(nowMillis: Long): List<EphemeralCaptureEntity>

    @Query("SELECT * FROM ephemeral_captures ORDER BY created_at_millis ASC")
    suspend fun getAllOldestFirst(): List<EphemeralCaptureEntity>

    @Query("SELECT file_name FROM ephemeral_captures")
    suspend fun getAllFileNames(): List<String>

    @Query(
        """
        SELECT MIN(expires_at_millis) FROM ephemeral_captures
        WHERE expires_at_millis > :nowMillis
        """
    )
    suspend fun getNextExpiryMillis(nowMillis: Long): Long?

    @Query("SELECT COALESCE(SUM(size_bytes), 0) FROM ephemeral_captures")
    suspend fun getTotalSizeBytes(): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: EphemeralCaptureEntity)

    @Query("UPDATE ephemeral_captures SET promoted_to_gallery = 1 WHERE id = :id")
    suspend fun markPromotedToGallery(id: String)

    @Query("DELETE FROM ephemeral_captures WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("DELETE FROM ephemeral_captures WHERE id = :id")
    fun deleteByIdBlocking(id: String): Int

    @Query("DELETE FROM ephemeral_captures WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>): Int

    @Query("DELETE FROM ephemeral_captures")
    suspend fun deleteAll(): Int
}
