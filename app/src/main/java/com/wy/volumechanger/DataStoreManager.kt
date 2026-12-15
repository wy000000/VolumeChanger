package com.wy.volumechanger

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val DATASTORE_FILE_NAME = "shared_volume_settings"

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = DATASTORE_FILE_NAME
)

object DataStoreKeys {
    val INITIALIZED = booleanPreferencesKey("initialized")
    val SERVICE_CODE = intPreferencesKey("audio_service_code")
    val WRITE_SETTINGS_GUIDE_SHOWN = booleanPreferencesKey("write_settings_guide_shown")

    fun getVolumeKey(modeId: String, streamType: Int) =
        intPreferencesKey("config_${modeId}_$streamType")

    fun getStreamToggleKey(modeId: String, streamType: Int) =
        booleanPreferencesKey("config_${modeId}_${streamType}_enabled")
}

object WidgetPrefs {
    val GLANCE_ACTIVE_MODE_KEY = stringPreferencesKey("active_mode_id")
    val GLANCE_MEDIA_VOLUME_PERCENT_KEY = intPreferencesKey("media_volume_percent")
    val GLANCE_RING_VOLUME_PERCENT_KEY = intPreferencesKey("ring_volume_percent")
    val GLANCE_UPDATE_TIME_KEY = longPreferencesKey("volume_update_time")
    val KEEP_ALIVE_GUIDE_SHOWN = booleanPreferencesKey("keep_alive_guide_shown")

    /**
     * 从全局 DataStore 获取当前激活的模式 ID
     */
    fun getActiveModeFlow(context: Context): Flow<String?> {
        return context.dataStore.data.map { preferences ->
            preferences[GLANCE_ACTIVE_MODE_KEY]
        }
    }

    /**
     * 将激活的模式 ID 保存到全局 DataStore
     */
    suspend fun setActiveModeId(context: Context, modeId: String) {
        context.dataStore.edit { preferences ->
            preferences[GLANCE_ACTIVE_MODE_KEY] = modeId
        }
    }
}
