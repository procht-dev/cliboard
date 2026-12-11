package com.cliboard.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cliboard.app.data.model.CaptureFormat
import com.cliboard.app.data.model.PostCaptureMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.cliboardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cliboard_preferences"
)

class UserPreferencesRepository(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.cliboardDataStore)

    val preferencesFlow: Flow<UserPreferences> = dataStore.data.map { prefs ->
        UserPreferences(
            ttlHours = prefs[KEY_TTL_HOURS]
                ?.takeIf { it in UserPreferences.ALLOWED_TTL_HOURS }
                ?: UserPreferences.DEFAULT_TTL_HOURS,
            maxCacheBytes = prefs[KEY_MAX_CACHE_BYTES]
                ?.coerceAtLeast(MIN_CACHE_BYTES)
                ?: UserPreferences.DEFAULT_MAX_CACHE_BYTES,
            captureFormat = CaptureFormat.fromNameOrDefault(prefs[KEY_CAPTURE_FORMAT]),
            postCaptureMode = PostCaptureMode.fromNameOrDefault(prefs[KEY_POST_CAPTURE_MODE]),
            maskClipboardPreview = prefs[KEY_MASK_CLIPBOARD_PREVIEW] ?: false,
            edgeHandleEnabled = prefs[KEY_EDGE_HANDLE_ENABLED] ?: false,
            edgeHandleOpacity = (prefs[KEY_EDGE_HANDLE_OPACITY] ?: 0.55f).coerceIn(0.2f, 0.85f),
            previewChipDurationMs = (prefs[KEY_PREVIEW_CHIP_DURATION_MS] ?: 3_500L)
                .coerceIn(1_500L, 6_000L),
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            lastPurgeTimestampMillis = prefs[KEY_LAST_PURGE_TIMESTAMP_MS] ?: 0L
        )
    }

    suspend fun currentPreferences(): UserPreferences = preferencesFlow.first()

    suspend fun setTtlHours(hours: Int) {
        require(hours in UserPreferences.ALLOWED_TTL_HOURS) {
            "TTL hours must be one of ${UserPreferences.ALLOWED_TTL_HOURS}"
        }
        dataStore.edit { it[KEY_TTL_HOURS] = hours }
    }

    suspend fun setMaxCacheBytes(bytes: Long) {
        require(bytes >= MIN_CACHE_BYTES) { "Max cache bytes must be >= $MIN_CACHE_BYTES" }
        dataStore.edit { it[KEY_MAX_CACHE_BYTES] = bytes }
    }

    suspend fun setCaptureFormat(format: CaptureFormat) {
        dataStore.edit { it[KEY_CAPTURE_FORMAT] = format.name }
    }

    suspend fun setPostCaptureMode(mode: PostCaptureMode) {
        dataStore.edit { it[KEY_POST_CAPTURE_MODE] = mode.name }
    }

    suspend fun setMaskClipboardPreview(enabled: Boolean) {
        dataStore.edit { it[KEY_MASK_CLIPBOARD_PREVIEW] = enabled }
    }

    suspend fun setEdgeHandleEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_EDGE_HANDLE_ENABLED] = enabled }
    }

    suspend fun setEdgeHandleOpacity(opacity: Float) {
        dataStore.edit { it[KEY_EDGE_HANDLE_OPACITY] = opacity.coerceIn(0.2f, 0.85f) }
    }

    suspend fun setPreviewChipDurationMs(durationMs: Long) {
        dataStore.edit { it[KEY_PREVIEW_CHIP_DURATION_MS] = durationMs.coerceIn(1_500L, 6_000L) }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun recordLastPurgeTimestamp(timestampMillis: Long) {
        dataStore.edit { it[KEY_LAST_PURGE_TIMESTAMP_MS] = timestampMillis }
    }

    private companion object {
        const val MIN_CACHE_BYTES: Long = 10L * 1024L * 1024L // 10 MB safety floor

        val KEY_TTL_HOURS = intPreferencesKey("ttl_hours")
        val KEY_MAX_CACHE_BYTES = longPreferencesKey("max_cache_bytes")
        val KEY_CAPTURE_FORMAT = stringPreferencesKey("capture_format")
        val KEY_POST_CAPTURE_MODE = stringPreferencesKey("post_capture_mode")
        val KEY_MASK_CLIPBOARD_PREVIEW = booleanPreferencesKey("mask_clipboard_preview")
        val KEY_EDGE_HANDLE_ENABLED = booleanPreferencesKey("edge_handle_enabled")
        val KEY_EDGE_HANDLE_OPACITY = floatPreferencesKey("edge_handle_opacity")
        val KEY_PREVIEW_CHIP_DURATION_MS = longPreferencesKey("preview_chip_duration_ms")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val KEY_LAST_PURGE_TIMESTAMP_MS = longPreferencesKey("last_purge_timestamp_ms")
    }
}
