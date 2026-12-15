package com.wy.volumechanger

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * 后台保活与系统设置跳转辅助工具。
 * 主要用于 HyperOS / MIUI 等系统中引导用户开启自启动与电池优化白名单，
 * 确保前台音量监听服务在应用不在后台时也能存活。
 */
object KeepAliveHelper {

    /**
     * 判断应用是否已被加入电池优化白名单（即不受后台省电限制）。
     */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        } catch (e: Exception) {
            android.util.Log.e("KeepAliveHelper", "Check battery optimization failed: ${e.message}")
            true
        }
    }

    /**
     * 请求将应用加入电池优化白名单（系统弹窗）。
     */
    fun requestIgnoreBatteryOptimization(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("KeepAliveHelper", "Request ignore battery opt failed: ${e.message}")
            openBatteryOptimizationSettings(context)
        }
    }

    /**
     * 打开系统电池优化设置页。
     */
    fun openBatteryOptimizationSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("KeepAliveHelper", "Open battery opt settings failed: ${e.message}")
            openAppDetailsSettings(context)
        }
    }

    /**
     * 打开小米 / HyperOS 自启动管理页面，失败时回退到应用详情页。
     */
    fun openAutostartSettings(context: Context) {
        val candidates = listOf(
            Intent().apply {
                action = "miui.intent.action.OP_AUTO_START"
                addCategory(Intent.CATEGORY_DEFAULT)
            },
            Intent().apply {
                component = ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            },
            Intent().apply {
                component = ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
                putExtra("extra_pkgname", context.packageName)
            }
        )

        for (intent in candidates) {
            try {
                if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return
                }
            } catch (e: Exception) {
                android.util.Log.e("KeepAliveHelper", "Try auto start intent failed: ${e.message}")
            }
        }
        openAppDetailsSettings(context)
    }

    /**
     * 打开应用详情设置页（兜底）。
     */
    fun openAppDetailsSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("KeepAliveHelper", "Open app details failed: ${e.message}")
        }
    }
}
