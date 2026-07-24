package com.wy.volumechanger

import android.content.Context
import android.media.AudioManager
import android.widget.Toast
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * 音量管理工具类：迁移至 DataStore 异步存储
 */
object VolumeManager {

    private const val DISCOVERY_TAG = "VolChanger_Discovery"

    private val _isDiscoveryRunning = MutableStateFlow(false)
    val isDiscoveryRunning = _isDiscoveryRunning.asStateFlow()

    const val STREAM_ASSISTANT_VALUE = 11

    var AUDIO_TRANSACTION_CODE = -1
        private set

    val ALL_STREAMS = mutableListOf(
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_RING,
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_ALARM,
        AudioManager.STREAM_SYSTEM,
        AudioManager.STREAM_VOICE_CALL,
        STREAM_ASSISTANT_VALUE
    )

    private var isDiscoveryDone = false

    suspend fun initializeDefaultConfigs(context: Context) {
        val prefs = context.dataStore.data.first()
        
        AUDIO_TRANSACTION_CODE = prefs[DataStoreKeys.SERVICE_CODE] ?: -1
        isDiscoveryDone = prefs.contains(DataStoreKeys.SERVICE_CODE)

        val isInitialized = prefs[DataStoreKeys.INITIALIZED] == true
        
        if (!isInitialized) {
            resetToDefaultConfigs(context, isFirstTime = true)
        } else {
            val modes = listOf("sun", "star", "tree", "mute")
            val hasAssistantConfig = modes.all { mode ->
                prefs.contains(DataStoreKeys.getVolumeKey(mode, STREAM_ASSISTANT_VALUE))
            }
            
            if (!hasAssistantConfig) {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                context.dataStore.edit { preferences ->
                    modes.forEach { mode ->
                        val key = DataStoreKeys.getVolumeKey(mode, STREAM_ASSISTANT_VALUE)
                        if (!preferences.contains(key)) {
                            val max = try {
                                audioManager.getStreamMaxVolume(STREAM_ASSISTANT_VALUE)
                            } catch (e: Exception) { 15 }
                            val ratio = if (mode == "sun") 1.0f else 0.55f
                            preferences[key] = (max * ratio).toInt()
                            if (AUDIO_TRANSACTION_CODE == -2) {
                                preferences[DataStoreKeys.getStreamToggleKey(mode, STREAM_ASSISTANT_VALUE)] = false
                            }
                        }
                    }
                }
            }
        }
    }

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

            saveConfig("sun", mapOf(
                AudioManager.STREAM_VOICE_CALL to 1.0f, 
                STREAM_ASSISTANT_VALUE to 1.0f, 
                -1 to 1.0f
            ))
            saveConfig("star", mapOf(AudioManager.STREAM_VOICE_CALL to 1.0f, -1 to 0.55f))
            
            val assistantMap = mapOf(STREAM_ASSISTANT_VALUE to 0.55f)

            saveConfig("tree", mapOf(
                AudioManager.STREAM_VOICE_CALL to 1.0f,
                AudioManager.STREAM_ALARM to 0.55f,
                -1 to 0.1f
            ) + assistantMap)
            
            saveConfig("mute", mapOf(
                AudioManager.STREAM_VOICE_CALL to 1.0f,
                AudioManager.STREAM_ALARM to 0.55f,
                -1 to 0.0f
            ) + assistantMap)

            listOf("sun", "star", "tree", "mute").forEach { modeId ->
                ALL_STREAMS.forEach { streamType ->
                    val defaultToggle = streamType != STREAM_ASSISTANT_VALUE
                    preferences[DataStoreKeys.getStreamToggleKey(modeId, streamType)] = defaultToggle
                }
            }

            preferences[DataStoreKeys.INITIALIZED] = true
        }
        
        if (!isFirstTime) {
            Toast.makeText(context, "已恢复预设配置", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun applyVolumeConfig(context: Context, modeId: String) {
        if (!isDiscoveryDone) {
            val prefs = context.dataStore.data.first()
            AUDIO_TRANSACTION_CODE = prefs[DataStoreKeys.SERVICE_CODE] ?: -1
            isDiscoveryDone = true
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val prefs = context.dataStore.data.first()
        
        ALL_STREAMS.forEach { streamType ->
            val isEnabled = prefs[DataStoreKeys.getStreamToggleKey(modeId, streamType)] ?: true
            
            if (isEnabled) {
                val key = DataStoreKeys.getVolumeKey(modeId, streamType)
                val volume = prefs[key]
                
                if (volume != null && volume != -1) {
                    applyVolumeToSystem(audioManager, streamType, volume, 0)
                }
            }
        }
    }

    fun applyVolumeToSystem(audioManager: AudioManager, streamType: Int, volume: Int, flags: Int) {
        try {
            if (streamType == STREAM_ASSISTANT_VALUE) {
                if (AUDIO_TRANSACTION_CODE == -2) return
                
                if (AUDIO_TRANSACTION_CODE > 0) {
                    // 先尝试普通 sh，再尝试 su
                    applyVolumeViaServiceCallSync(AUDIO_TRANSACTION_CODE, streamType, volume, useSu = false)
                    applyVolumeViaServiceCallSync(AUDIO_TRANSACTION_CODE, streamType, volume, useSu = true)
                } else if (AUDIO_TRANSACTION_CODE == -1) {
                    applyVolumeViaReflection(streamType, volume, flags)
                }
            }

            audioManager.setStreamVolume(streamType, volume, flags)
            android.util.Log.d(DISCOVERY_TAG, "Applied volume $volume for stream $streamType")
        } catch (e: Exception) {
            android.util.Log.e(DISCOVERY_TAG, "Failed to apply volume: ${e.message}")
        }
    }

    private fun applyVolumeViaServiceCallSync(code: Int, streamType: Int, volume: Int, useSu: Boolean): Boolean {
        val command = "service call audio $code i32 $streamType i32 $volume i32 0 s16 \"com.android.shell\""
        val shell = if (useSu) "su" else "sh"
        return try {
            val process = Runtime.getRuntime().exec(arrayOf(shell, "-c", command))
            process.waitFor()
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun applyVolumeViaReflection(streamType: Int, volume: Int, flags: Int) {
        try {
            val serviceManager = Class.forName("android.os.ServiceManager")
            val getService = serviceManager.getMethod("getService", String::class.java)
            val binder = getService.invoke(null, "audio") as android.os.IBinder
            
            val iAudioServiceStub = Class.forName("android.media.IAudioService\$Stub")
            val asInterface = iAudioServiceStub.getMethod("asInterface", android.os.IBinder::class.java)
            val iAudioService = asInterface.invoke(null, binder)
            
            val methods = iAudioService.javaClass.methods
            val setVolumeMethod = methods.find { 
                it.name == "setStreamVolume" && it.parameterTypes.size >= 4 
            }
            
            if (setVolumeMethod != null) {
                val params = arrayOfNulls<Any>(setVolumeMethod.parameterTypes.size)
                params[0] = streamType
                params[1] = volume
                params[2] = flags
                params[3] = "com.android.shell"
                setVolumeMethod.invoke(iAudioService, *params)
                android.util.Log.d(DISCOVERY_TAG, "Reflection success")
            }
        } catch (e: Exception) {
            android.util.Log.e(DISCOVERY_TAG, "Reflection failed: ${e.message}")
        }
    }

    suspend fun performAssistantDiscovery(context: Context) {
        _isDiscoveryRunning.value = true
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val assistantStream = STREAM_ASSISTANT_VALUE
            
            val x1 = try { audioManager.getStreamVolume(assistantStream) } catch (e: Exception) { 0 }
            val max = try { audioManager.getStreamMaxVolume(assistantStream) } catch (e: Exception) { 15 }
            val x2 = if (x1 >= max) x1 - 1 else x1 + 1

            android.util.Log.i(DISCOVERY_TAG, "Discovery START: x1=$x1, target x2=$x2")

            // 1. 标准 API & 反射
            audioManager.setStreamVolume(assistantStream, x2, 0)
            applyVolumeViaReflection(assistantStream, x2, 0)
            kotlinx.coroutines.delay(1000)
            if (audioManager.getStreamVolume(assistantStream) == x2) {
                saveDiscoveryResult(context, -1)
                android.util.Log.i(DISCOVERY_TAG, "Method 1 SUCCESS")
                return
            }

            // 2. 尝试 Code 13 (sh)
            applyVolumeViaServiceCallSync(13, assistantStream, x2, useSu = false)
            kotlinx.coroutines.delay(1000)
            if (audioManager.getStreamVolume(assistantStream) == x2) {
                saveDiscoveryResult(context, 13)
                android.util.Log.i(DISCOVERY_TAG, "Code 13 (sh) SUCCESS")
                return
            }

            // 3. 尝试 Code 13 (su)
            applyVolumeViaServiceCallSync(13, assistantStream, x2, useSu = true)
            kotlinx.coroutines.delay(1000)
            if (audioManager.getStreamVolume(assistantStream) == x2) {
                saveDiscoveryResult(context, 13)
                android.util.Log.i(DISCOVERY_TAG, "Code 13 (su) SUCCESS")
                return
            }

            android.util.Log.e(DISCOVERY_TAG, "All methods FAILED")
            saveDiscoveryResult(context, -2)
            disableAssistantEverywhere(context)
            try { audioManager.setStreamVolume(assistantStream, x1, 0) } catch (e: Exception) {}
            
            with(kotlinx.coroutines.Dispatchers.Main) {
                Toast.makeText(context, "不兼容，“语音助手”音量设置无效", Toast.LENGTH_LONG).show()
            }
        } finally {
            _isDiscoveryRunning.value = false
        }
    }

    private suspend fun saveDiscoveryResult(context: Context, code: Int) {
        AUDIO_TRANSACTION_CODE = code
        isDiscoveryDone = true
        context.dataStore.edit { preferences ->
            preferences[DataStoreKeys.SERVICE_CODE] = code
        }
    }

    private suspend fun disableAssistantEverywhere(context: Context) {
        context.dataStore.edit { preferences ->
            val modes = listOf("sun", "star", "tree", "mute")
            modes.forEach { mode ->
                preferences[DataStoreKeys.getStreamToggleKey(mode, STREAM_ASSISTANT_VALUE)] = false
            }
        }
    }

    suspend fun saveCurrentVolumeToMode(context: Context, modeId: String, toggles: Map<Int, Boolean>) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        context.dataStore.edit { preferences ->
            ALL_STREAMS.forEach { streamType ->
                val volume = audioManager.getStreamVolume(streamType)
                preferences[DataStoreKeys.getVolumeKey(modeId, streamType)] = volume
                preferences[DataStoreKeys.getStreamToggleKey(modeId, streamType)] = toggles[streamType] ?: true
            }
        }
    }
}
