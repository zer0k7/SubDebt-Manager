package com.subdebt.nativeapp.updates

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class UpdatePreferences(
    val preferredSource: UpdateSource = UpdateSource.GITHUB_RELEASES,
    val autoCheckEnabled: Boolean = false,
    val githubEtag: String? = null,
    val cachedReleaseJson: String? = null,
    val lastAttemptEpochMs: Long? = null,
    val lastSuccessEpochMs: Long? = null,
    val skippedReleaseKey: String? = null,
    val lastSeenVersionCode: Long = 0L,
)

private val Context.updatePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "subdebt_update_prefs",
)

class UpdatePreferencesStore(
    private val context: Context,
) {
    private object Keys {
        val SOURCE = stringPreferencesKey("preferred_source")
        val AUTO_CHECK = booleanPreferencesKey("auto_check_enabled")
        val ETAG = stringPreferencesKey("github_etag")
        val CACHED_JSON = stringPreferencesKey("cached_release_json")
        val LAST_ATTEMPT = longPreferencesKey("last_attempt_ms")
        val LAST_SUCCESS = longPreferencesKey("last_success_ms")
        val SKIPPED_KEY = stringPreferencesKey("skipped_release_key")
        val LAST_SEEN_VER = longPreferencesKey("last_seen_version_code")
    }

    val flow: Flow<UpdatePreferences> =
        context.updatePrefsDataStore.data.map { p ->
            UpdatePreferences(
                preferredSource = UpdateSource.fromKey(p[Keys.SOURCE]),
                autoCheckEnabled = p[Keys.AUTO_CHECK] ?: false,
                githubEtag = p[Keys.ETAG],
                cachedReleaseJson = p[Keys.CACHED_JSON],
                lastAttemptEpochMs = p[Keys.LAST_ATTEMPT],
                lastSuccessEpochMs = p[Keys.LAST_SUCCESS],
                skippedReleaseKey = p[Keys.SKIPPED_KEY],
                lastSeenVersionCode = p[Keys.LAST_SEEN_VER] ?: 0L,
            )
        }

    suspend fun snapshot(): UpdatePreferences = flow.first()

    suspend fun setPreferredSource(source: UpdateSource) {
        context.updatePrefsDataStore.edit { it[Keys.SOURCE] = source.key }
    }

    suspend fun setAutoCheckEnabled(enabled: Boolean) {
        context.updatePrefsDataStore.edit { it[Keys.AUTO_CHECK] = enabled }
    }

    suspend fun recordAttempt(epochMs: Long) {
        context.updatePrefsDataStore.edit { it[Keys.LAST_ATTEMPT] = epochMs }
    }

    suspend fun recordSuccess(
        epochMs: Long,
        etag: String?,
        cachedJson: String?,
    ) {
        context.updatePrefsDataStore.edit {
            it[Keys.LAST_ATTEMPT] = epochMs
            it[Keys.LAST_SUCCESS] = epochMs
            if (etag != null) it[Keys.ETAG] = etag
            if (cachedJson != null) it[Keys.CACHED_JSON] = cachedJson
        }
    }

    suspend fun setSkippedReleaseKey(key: String?) {
        context.updatePrefsDataStore.edit {
            if (key == null) it.remove(Keys.SKIPPED_KEY) else it[Keys.SKIPPED_KEY] = key
        }
    }

    suspend fun setLastSeenVersionCode(versionCode: Long) {
        context.updatePrefsDataStore.edit { it[Keys.LAST_SEEN_VER] = versionCode }
    }
}
