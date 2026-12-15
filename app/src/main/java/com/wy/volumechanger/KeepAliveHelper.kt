package com.wy.volumechanger

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri

/**
 * 后台保活与系统设置跳转辅助工具。
 * 主要用于 HyperOS / MIUI 等系统中引导用户开启自启动与电池优化白名单，
 * 确保前台音量监听服务在应用不在后台时也能存活。
 */
object KeepAliveHelper {

    /**
     * 检查 HyperOS / MIUI 的自启动权限。
     * 非小米设备直接返回 true；
     * 返回 null 表示无法确定（按未开启处理，弹窗引导用户确认）。
     */
    fun isAutoStartEnabled(context: Context): Boolean? {
        if (!isMiuiDevice()) return true
        checkViaAppOps(context)?.let { return it }
        checkViaMiuiAppOpsUtils(context)?.let { return it }
        return null
    }

    private fun isMiuiDevice(): Boolean {
        if (Build.MANUFACTURER.equals("xiaomi", ignoreCase = true)) return true
        val miuiVersion = getSystemProperty("ro.miui.ui.version.name")
        val hyperOsVersion = getSystemProperty("ro.mi.os.version.name")
        return !miuiVersion.isNullOrEmpty() || !hyperOsVersion.isNullOrEmpty()
    }

    @SuppressLint("PrivateApi")
    private fun getSystemProperty(key: String): String? {
        return try {
            val cls = Class.forName("android.os.SystemProperties")
            val method = cls.getMethod("get", String::class.java)
            method.invoke(null, key) as? String
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * MIUI 隐藏 AppOps：OP_AUTO_START = 10008。
     * MODE_ALLOWED(0) 表示已开启，其余状态按未开启处理。
     */
    private fun checkViaAppOps(context: Context): Boolean? {
        return try {
            val appOps = (context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager) ?: return null
            val method = AppOpsManager::class.java.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java,
            )
            val mode = (method.invoke(appOps, OP_AUTO_START, android.os.Process.myUid(), context.packageName) as? Int)
                ?: return null
            when (mode) {
                MODE_ALLOWED -> true
                MODE_IGNORED, MODE_ERRORED, MODE_DEFAULT, MODE_FOREGROUND, MODE_ASK -> false
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * MIUI 隐藏类 android.miui.AppOpsUtils.getApplicationAutoStart(Context, String)。
     * 0 -> 开启，1 -> 关闭，其余按未知处理。
     */
    @SuppressLint("PrivateApi")
    private fun checkViaMiuiAppOpsUtils(context: Context): Boolean? {
        return try {
            val clazz = Class.forName("android.miui.AppOpsUtils")
            val method = clazz.getDeclaredMethod(
                "getApplicationAutoStart",
                Context::class.java,
                String::class.java,
            )
            method.isAccessible = true
            val result = (method.invoke(null, context, context.packageName) as? Int) ?: return null
            when (result) {
                0 -> true
                1 -> false
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private const val OP_AUTO_START = 10008
    private const val MODE_ALLOWED = 0
    private const val MODE_IGNORED = 1
    private const val MODE_ERRORED = 2
    private const val MODE_DEFAULT = 3
    private const val MODE_FOREGROUND = 4
    private const val MODE_ASK = 5

    /**
     * 请求将应用加入电池优化白名单（系统弹窗）。
     */
    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimization(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = "package:${context.packageName}".toUri()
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
                    "com.miui.permcenter.autostart.AutoStartManagementActivity",
                )
            },
            Intent().apply {
                component = ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity",
                )
                putExtra("extra_pkgname", context.packageName)
            },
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
                data = "package:${context.packageName}".toUri()
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("KeepAliveHelper", "Open app details failed: ${e.message}")
        }
    }
}
