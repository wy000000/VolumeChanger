package com.wy.volumechanger

import android.content.Context
import android.media.AudioManager
import android.widget.Toast
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first

/**
 * 音量管理工具类：迁移至 DataStore 异步存储
 */
object VolumeManager {

    val ALL_STREAMS = listOf(
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_RING,
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_ALARM,
        AudioManager.STREAM_SYSTEM
    )

    /**
     * 初始化默认音量配置
     */
    suspend fun initializeDefaultConfigs(context: Context) {
        val prefs = context.dataStore.data.first()
        if (prefs[DataStoreKeys.INITIALIZED] == true) return
        resetToDefaultConfigs(context, isFirstTime = true)
    }

    /**
     * 强制重置所有模式为默认音量配置
     */
    suspend fun resetToDefaultConfigs(context: Context, isFirstTime: Boolean = false) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        
        context.dataStore.edit { preferences ->
            fun saveConfig(modeId: String, ratios: Map<Int, Float>) {
                ALL_STREAMS.forEach { streamType ->
                    val max = audioManager.getStreamMaxVolume(streamType)
                    val ratio = ratios[streamType] ?: ratios[-1] ?: 0f
                    val volume = (max * ratio).toInt()
                    preferences[DataStoreKeys.getVolumeKey(modeId, streamType)] = volume
                }
            }

            saveConfig("sun", mapOf(-1 to 1.0f))
            saveConfig("star", mapOf(-1 to 0.5f))
            saveConfig("tree", mapOf(AudioManager.STREAM_ALARM to 0.34f, -1 to 0.1f))
            saveConfig("mute", mapOf(AudioManager.STREAM_ALARM to 0.34f, -1 to 0.0f))

            preferences[DataStoreKeys.INITIALIZED] = true
        }
        
        if (!isFirstTime) {
            Toast.makeText(context, "已恢复预设配置", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 读取并应用指定模式的音量配置到系统
     */
    suspend fun applyVolumeConfig(context: Context, modeId: String) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val prefs = context.dataStore.data.first()
        
        ALL_STREAMS.forEach { streamType ->
            val volume = prefs[DataStoreKeys.getVolumeKey(modeId, streamType)]
            if (volume != null && volume != -1) {
                try {
                    audioManager.setStreamVolume(streamType, volume, 0)
                } catch (e: Exception) {
                    android.util.Log.e("VolumeManager", "Failed to apply volume for stream $streamType: ${e.message}")
                }
            }
        }
    }

    /**
     * 将系统当前各通道音量快照保存到指定模式中
     */
    suspend fun saveCurrentVolumeToMode(context: Context, modeId: String) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        context.dataStore.edit { preferences ->
            ALL_STREAMS.forEach { streamType ->
                val volume = audioManager.getStreamVolume(streamType)
                preferences[DataStoreKeys.getVolumeKey(modeId, streamType)] = volume
            }
        }
    }
}
