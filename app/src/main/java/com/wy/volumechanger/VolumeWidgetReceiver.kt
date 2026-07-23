package com.wy.volumechanger

import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class VolumeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = VolumeWidget()

    override fun onReceive(context: Context, intent: Intent) {
        android.util.Log.d("VolumeWidget", "Receiver onReceive: ${intent.action}")
        super.onReceive(context, intent)
    }
}
