package com.wy.volumechanger

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * 桌面小部件广播接收器，配合 Jetpack Glance 处理小部件生命周期。
 * 同时按需启停前台音量监听服务（方案 B）。
 */
class VolumeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = VolumeWidget()

    override fun onReceive(context: Context, intent: Intent) {
        try {
            android.util.Log.d("VolumeWidgetReceiver", "Receiver onReceive: ${intent.action}")
            super.onReceive(context, intent)
            VolumeObserverService.startService(context)
        } catch (e: Throwable) {
            android.util.Log.e("VolumeWidgetReceiver", "onReceive error: ${e.message}", e)
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        android.util.Log.d("VolumeWidgetReceiver", "Widget enabled -> starting observer service")
        VolumeObserverService.startService(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        VolumeObserverService.startService(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        android.util.Log.d("VolumeWidgetReceiver", "Widget disabled -> stopping observer service")
        VolumeObserverService.stopService(context)
    }
}
