package com.example.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.UserRole
import com.example.network.BackendSettingsConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.bmsDataStore: DataStore<Preferences> by preferencesDataStore(name = "aetherbms_settings")

data class PersistedAuthSession(
    val jwtToken: String? = null,
    val roleName: String? = null,
    val email: String? = null
)

interface BmsSettingsStorage {
    val backendConfigFlow: Flow<BackendSettingsConfig>
    val jwtTokenFlow: Flow<String?>
    suspend fun getBackendConfig(): BackendSettingsConfig
    suspend fun saveBackendConfig(baseUrl: String, useLiveCloudServer: Boolean)
    suspend fun getAuthSession(): PersistedAuthSession
    suspend fun saveAuthSession(token: String?, roleName: String?, email: String?)
    suspend fun saveActiveRole(role: UserRole)
    suspend fun getActiveRole(): UserRole
    suspend fun saveLastSyncEpochMs(epochMs: Long)
    suspend fun getLastSyncEpochMs(): Long?
}

class BmsPreferencesStore(private val context: Context) : BmsSettingsStorage {

    private object Keys {
        val BASE_URL = stringPreferencesKey("backend_base_url")
        val USE_LIVE_CLOUD = booleanPreferencesKey("use_live_cloud_server")
        val JWT_TOKEN = stringPreferencesKey("jwt_token")
        val JWT_ROLE = stringPreferencesKey("jwt_role")
        val JWT_EMAIL = stringPreferencesKey("jwt_email")
        val ACTIVE_ROLE = stringPreferencesKey("active_role")
        val LAST_SYNC_EPOCH_MS = longPreferencesKey("last_sync_epoch_ms")
    }

    override val backendConfigFlow: Flow<BackendSettingsConfig> = context.bmsDataStore.data.map { prefs ->
        BackendSettingsConfig(
            baseUrl = prefs[Keys.BASE_URL] ?: BackendSettingsConfig.DEFAULT_EMULATOR_BASE_URL,
            useLiveCloudServer = prefs[Keys.USE_LIVE_CLOUD] ?: false
        )
    }

    override val jwtTokenFlow: Flow<String?> = context.bmsDataStore.data.map { it[Keys.JWT_TOKEN] }

    override suspend fun getBackendConfig(): BackendSettingsConfig = backendConfigFlow.first()

    override suspend fun saveBackendConfig(baseUrl: String, useLiveCloudServer: Boolean) {
        val normalized = BackendSettingsConfig(baseUrl = baseUrl, useLiveCloudServer = useLiveCloudServer)
        context.bmsDataStore.edit { prefs ->
            prefs[Keys.BASE_URL] = normalized.normalizedBaseUrl
            prefs[Keys.USE_LIVE_CLOUD] = useLiveCloudServer
        }
    }

    override suspend fun getAuthSession(): PersistedAuthSession {
        val prefs = context.bmsDataStore.data.first()
        return PersistedAuthSession(
            jwtToken = prefs[Keys.JWT_TOKEN],
            roleName = prefs[Keys.JWT_ROLE],
            email = prefs[Keys.JWT_EMAIL]
        )
    }

    override suspend fun saveAuthSession(token: String?, roleName: String?, email: String?) {
        context.bmsDataStore.edit { prefs ->
            if (token.isNullOrBlank()) prefs.remove(Keys.JWT_TOKEN) else prefs[Keys.JWT_TOKEN] = token
            if (roleName.isNullOrBlank()) prefs.remove(Keys.JWT_ROLE) else prefs[Keys.JWT_ROLE] = roleName
            if (email.isNullOrBlank()) prefs.remove(Keys.JWT_EMAIL) else prefs[Keys.JWT_EMAIL] = email
        }
    }

    override suspend fun saveActiveRole(role: UserRole) {
        context.bmsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_ROLE] = role.name
        }
    }

    override suspend fun getActiveRole(): UserRole {
        val name = context.bmsDataStore.data.first()[Keys.ACTIVE_ROLE]
        return UserRole.entries.firstOrNull { it.name == name } ?: UserRole.PLANT_ENGINEER
    }

    override suspend fun saveLastSyncEpochMs(epochMs: Long) {
        context.bmsDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_EPOCH_MS] = epochMs
        }
    }

    override suspend fun getLastSyncEpochMs(): Long? = context.bmsDataStore.data.first()[Keys.LAST_SYNC_EPOCH_MS]
}
