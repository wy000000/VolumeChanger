package com.wy.volumechanger

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job

/**
 * 前台常驻音量监听服务（方案 B）。
 * 通过前台服务和常驻静音通知，在应用关闭/后台时仍能实时捕获物理音量键变化，
 * 并触发桌面小部件双横 Bar 刷新。
 */
class VolumeObserverService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var volumeContentObserver: ContentObserver? = null
    private var volumeBroadcastReceiver: BroadcastReceiver? = null
    private var pendingUpdateJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        android.util.Log.d("VolumeObserverService", "Service onCreate")
        createNotificationChannel()
        startNotificationForeground()
        registerObservers()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        android.util.Log.d("VolumeObserverService", "Service onStartCommand")
        startNotificationForeground()
        triggerWidgetUpdate()
        return START_STICKY
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "音量实时同步",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "用于在后台实时同步桌面小部件的音量显示"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        manager?.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.volume)
            .setContentTitle("音量管家")
            .setContentText("正在实时同步桌面小部件音量")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun startNotificationForeground() {
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            android.util.Log.e("VolumeObserverService", "startForeground failed: ${e.message}", e)
        }
    }

    private fun registerObservers() {
        // 1. ContentObserver 监听 Settings.System 音量变化
        if (volumeContentObserver == null) {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    super.onChange(selfChange)
                    android.util.Log.d("VolumeObserverService", "ContentObserver detected volume change")
                    triggerWidgetUpdate()
                }
            }
            volumeContentObserver = observer
            try {
                contentResolver.registerContentObserver(
                    Settings.System.CONTENT_URI,
                    true,
                    observer
                )
            } catch (e: Exception) {
                android.util.Log.e("VolumeObserverService", "Register ContentObserver failed: ${e.message}")
            }
        }

        // 2. 动态广播监听 VOLUME_CHANGED_ACTION
        if (volumeBroadcastReceiver == null) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    android.util.Log.d("VolumeObserverService", "BroadcastReceiver: ${intent?.action}")
                    triggerWidgetUpdate()
                }
            }
            volumeBroadcastReceiver = receiver
            try {
                val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
                ContextCompat.registerReceiver(
                    this,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
            } catch (e: Exception) {
                android.util.Log.e("VolumeObserverService", "Register receiver failed: ${e.message}")
            }
        }
    }

    /**
     * 80ms 轻量防抖，避免物理按键连续 event 时重复刷新小部件。
     */
    private fun triggerWidgetUpdate() {
        pendingUpdateJob?.cancel()
        pendingUpdateJob = serviceScope.launch {
            delay(80)
            try {
                VolumeWidget.updateWidgetState(applicationContext)
            } catch (e: Exception) {
                android.util.Log.e("VolumeObserverService", "Update widget failed: ${e.message}")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * 当用户从最近任务列表划掉应用时，尝试自恢复前台服务并刷新小部件。
     * 在 HyperOS 上若已开启自启动/锁定任务，可保证服务继续存活。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        android.util.Log.d("VolumeObserverService", "onTaskRemoved -> try restart foreground service")
        try {
            startNotificationForeground()
        } catch (e: Exception) {
            android.util.Log.e("VolumeObserverService", "onTaskRemoved startForeground failed: ${e.message}")
        }
        triggerWidgetUpdate()
        try {
            val restartIntent = Intent(applicationContext, VolumeObserverService::class.java)
            ContextCompat.startForegroundService(applicationContext, restartIntent)
        } catch (e: Exception) {
            android.util.Log.e("VolumeObserverService", "onTaskRemoved restart service failed: ${e.message}")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        android.util.Log.d("VolumeObserverService", "Service onDestroy")
        try {
            volumeContentObserver?.let { contentResolver.unregisterContentObserver(it) }
        } catch (_: Exception) {}
        try {
            volumeBroadcastReceiver?.let { unregisterReceiver(it) }
        } catch (_: Exception) {}
        serviceScope.cancel()
    }

    companion object {
        private const val CHANNEL_ID = "volume_sync_channel"
        private const val NOTIFICATION_ID = 1001

        fun startService(context: Context) {
            try {
                val intent = Intent(context, VolumeObserverService::class.java)
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                android.util.Log.e("VolumeObserverService", "Failed to start service: ${e.message}", e)
            }
        }

        fun stopService(context: Context) {
            try {
                val intent = Intent(context, VolumeObserverService::class.java)
                context.stopService(intent)
            } catch (e: Exception) {
                android.util.Log.e("VolumeObserverService", "Failed to stop service: ${e.message}", e)
            }
        }
    }
}
