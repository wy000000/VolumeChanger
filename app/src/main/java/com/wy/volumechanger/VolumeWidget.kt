package com.wy.volumechanger

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview

/**
 * 音量控制小部件类，继承自 GlanceAppWidget。
 * 使用 Jetpack Glance 框架构建桌面小部件 UI，
 * 提供多个音量模式按钮（太阳/星星/树木/静音），用户点击后切换不同的音量配置。
 */
class VolumeWidget : GlanceAppWidget() {

    /**
     * 定义小部件的状态定义方式。使用 PreferencesGlanceStateDefinition 表示
     * 小部件的状态将持久化存储在 Preferences DataStore 中。
     */
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    /**
     * Glance 小部件的核心入口方法，负责构建小部件的 UI 内容。
     * suspend 表示这是一个挂起函数，在协程中被框架调用，支持异步操作（如读取状态）。
     *
     * @param context 应用上下文，用于访问系统资源和服务
     * @param id 当前小部件的唯一标识符（GlanceId），用于区分同一小部件的多个实例
     */
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // provideContent 是 Glance 提供的便捷方法，用于定义小部件的 Composable 内容
        provideContent {
            // currentState<Preferences>() 获取当前小部件实例的 DataStore 偏好设置状态
            val prefs = currentState<Preferences>()
            val selectedId = prefs[WidgetPrefs.GLANCE_ACTIVE_MODE_KEY]

            // 安全读取媒体音量与铃音音量比例
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

            val mediaPercent = try {
                val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                val max = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                if (max > 0) (cur * 100 / max) else (prefs[WidgetPrefs.GLANCE_MEDIA_VOLUME_PERCENT_KEY] ?: 0)
            } catch (_: Exception) {
                prefs[WidgetPrefs.GLANCE_MEDIA_VOLUME_PERCENT_KEY] ?: 0
            }

            val ringPercent = try {
                val cur = audioManager?.getStreamVolume(AudioManager.STREAM_RING) ?: 0
                val max = audioManager?.getStreamMaxVolume(AudioManager.STREAM_RING) ?: 15
                if (max > 0) (cur * 100 / max) else (prefs[WidgetPrefs.GLANCE_RING_VOLUME_PERCENT_KEY] ?: 0)
            } catch (_: Exception) {
                prefs[WidgetPrefs.GLANCE_RING_VOLUME_PERCENT_KEY] ?: 0
            }

            android.util.Log.d("VolumeWidget", "provideGlance currentState: mode=$selectedId, media=$mediaPercent%, ring=$ringPercent%")
            // 根据选中的模式 ID 及当前音量百分比渲染小部件 UI
            WidgetContent(selectedId = selectedId, mediaPercent = mediaPercent, ringPercent = ringPercent)
        }
    }

    /**
     * 小部件的主内容布局，使用横向排列（Row）展示所有按钮。
     *
     * @param selectedId 当前选中的音量模式 ID，用于高亮显示对应按钮；为 null 时无按钮高亮
     * @param mediaPercent 当前媒体音量百分比 (0-100)
     * @param ringPercent 当前铃音音量百分比 (0-100)
     */
    @Composable
    internal fun WidgetContent(selectedId: String? = null, mediaPercent: Int = 0, ringPercent: Int = 0) {
        // Row 布局：将所有按钮水平排列，背景为半透明黑色
        Row(
            modifier = GlanceModifier
                .fillMaxSize()                          // 填满整个小部件区域
                .background(Color.Black.copy(alpha = 0.5f)), // 50% 透明度的黑色背景
            verticalAlignment = Alignment.CenterVertically,   // 垂直居中对齐
            horizontalAlignment = Alignment.CenterHorizontally // 水平居中对齐
        ) {
            // 打开主应用的按钮（双横 Bar 音量指示器）
            OpenAppButton(mediaPercent = mediaPercent, ringPercent = ringPercent)
            // 四个音量模式按钮，每个按钮传入唯一 ID、图标资源、描述和选中状态
            WidgetButton(id = "sun", resId = R.mipmap.sun, contentDescription = "高音", isSelected = selectedId == "sun")
            WidgetButton(id = "star", resId = R.mipmap.star, contentDescription = "中音", isSelected = selectedId == "star")
            WidgetButton(id = "tree", resId = R.mipmap.tree, contentDescription = "低音", isSelected = selectedId == "tree")
            WidgetButton(id = "mute", resId = R.mipmap.mute, contentDescription = "静音", isSelected = selectedId == "mute")
        }
    }

    /**
     * 单个音量模式按钮组件。
     * 按钮选中时显示半透明白色背景，未选中时背景几乎透明。
     * 点击后触发 [UpdateSelectedButtonAction] 回调来更新音量配置和小部件状态。
     *
     * @param id 按钮的唯一标识符（如 "sun"、"star"、"tree"、"mute"）
     * @param resId 按钮图标的 mipmap 资源 ID
     * @param contentDescription 无障碍描述文本，供 TalkBack 等辅助功能使用
     * @param isSelected 当前按钮是否处于选中状态
     */
    @Composable
    internal fun WidgetButton(id: String, resId: Int, contentDescription: String, isSelected: Boolean) {
        val iconSize = 42.dp // 图标尺寸

        // 根据选中状态决定背景颜色：选中为 50% 白色，未选中为几乎透明（1%）
        val backgroundColor = if (isSelected) {
            Color.White.copy(alpha = 0.5f)
        } else {
            Color.White.copy(alpha = 0.01f)
        }

        // 外层 Box：固定大小 52dp，设置背景和点击事件
        Box(
            modifier = GlanceModifier
                .size(52.dp)
                .background(backgroundColor)
                .clickable(
                    // 点击时触发 UpdateSelectedButtonAction 回调，并携带按钮 ID 参数
                    actionRunCallback<UpdateSelectedButtonAction>(
                        actionParametersOf(SelectedButtonIdParam to id)
                    )
                ),
            contentAlignment = Alignment.Center // 内容居中对齐
        ) {
            // 内层 Box
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    ,
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(resId), // 从 mipmap 资源加载图标
                    contentDescription = contentDescription,
                    modifier = GlanceModifier.size(iconSize)
                )
            }
        }
    }

    /**
     * 打开主应用按钮组件。
     * 显示包含媒体音量与铃音音量双横 Bar 比例指示图，点击后启动 MainActivity。
     *
     * @param mediaPercent 媒体音量百分比 (0 - 100)
     * @param ringPercent 铃音音量百分比 (0 - 100)
     */
    @Composable
    internal fun OpenAppButton(mediaPercent: Int = 0, ringPercent: Int = 0) {
        // 获取 Glance 小部件的上下文环境
        val context = androidx.glance.LocalContext.current
        // 创建跳转到 MainActivity 的 Intent
        val intent = Intent(context, MainActivity::class.java)

        // 动态生成媒体与铃音双横 Bar 百分比 Bitmap，附带安全容错
        val imageProvider = try {
            val bitmap = createVolumeBarsBitmap(mediaPercent, ringPercent)
            ImageProvider(bitmap)
        } catch (e: Exception) {
            android.util.Log.e("VolumeWidget", "createVolumeBarsBitmap failed: ${e.message}")
            ImageProvider(R.mipmap.volume)
        }

        Box(
            modifier = GlanceModifier
                .size(52.dp)
                .background(Color.White.copy(alpha = 0.01f)) // 几乎透明的背景
                // 点击后启动主 Activity（actionStartActivity 接受 Intent 参数）
                .clickable(actionStartActivity(intent)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = imageProvider, // 动态双横 Bar 音量指示器（兜底使用 volume 资源）
                    contentDescription = "Open App (媒体 $mediaPercent%, 铃声 $ringPercent%)",
                    modifier = GlanceModifier.size(48.dp)
                )
            }
        }
    }

    /**
     * 动态绘制带媒体与铃声双横 Bar 进度条和居中百分比文字的 Bitmap。
     *
     * @param mediaPercent 媒体音量百分比 (0 - 100)
     * @param ringPercent 铃音音量百分比 (0 - 100)
     * @return 绘制好的 Bitmap 对象
     */
    private fun createVolumeBarsBitmap(mediaPercent: Int, ringPercent: Int): Bitmap {
        val width = 160
        val height = 160
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val safeMedia = mediaPercent.coerceIn(0, 100)
        val safeRing = ringPercent.coerceIn(0, 100)

        val left = 6f
        val right = 154f
        val totalWidth = right - left
        val cornerRadius = 10f

        // 1. 绘制媒体音量横 Bar (上 Bar)
        val mediaTrackRect = RectF(left, 16f, right, 68f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = android.graphics.Color.argb(70, 255, 255, 255)
        }
        canvas.drawRoundRect(mediaTrackRect, cornerRadius, cornerRadius, bgPaint)

        if (safeMedia > 0) {
            val fillRight = left + (totalWidth * safeMedia / 100f)
            val mediaFillRect = RectF(left, 16f, fillRight.coerceAtLeast(left + 8f), 68f)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = android.graphics.Color.argb(200, 255, 255, 255)
            }
            canvas.drawRoundRect(mediaFillRect, cornerRadius, cornerRadius, fillPaint)
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            setShadowLayer(4f, 0f, 1f, android.graphics.Color.BLACK)
        }

        val mediaMetrics = textPaint.fontMetrics
        val mediaCenterY = 42f - (mediaMetrics.ascent + mediaMetrics.descent) / 2f
        canvas.drawText("媒体 $safeMedia%", width / 2f, mediaCenterY, textPaint)

        // 2. 绘制铃音音量横 Bar (下 Bar)
        val ringTrackRect = RectF(left, 92f, right, 144f)
        canvas.drawRoundRect(ringTrackRect, cornerRadius, cornerRadius, bgPaint)

        if (safeRing > 0) {
            val fillRight = left + (totalWidth * safeRing / 100f)
            val ringFillRect = RectF(left, 92f, fillRight.coerceAtLeast(left + 8f), 144f)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = android.graphics.Color.argb(200, 255, 255, 255)
            }
            canvas.drawRoundRect(ringFillRect, cornerRadius, cornerRadius, fillPaint)
        }

        val ringMetrics = textPaint.fontMetrics
        val ringCenterY = 118f - (ringMetrics.ascent + ringMetrics.descent) / 2f
        canvas.drawText("铃声 $safeRing%", width / 2f, ringCenterY, textPaint)

        return bitmap
    }

    companion object {
        /**
         * 供外部调用，同步更新所有小部件的 DataStore 状态（模式与媒体、铃音音量百分比）并刷新 UI。
         */
        suspend fun updateWidgetState(context: Context, selectedId: String? = null) {
            try {
                val manager = GlanceAppWidgetManager(context)
                val glanceIds = manager.getGlanceIds(VolumeWidget::class.java)
                if (glanceIds.isEmpty()) return

                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                
                val currentMediaVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                val maxMediaVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                val mediaPercent = if (maxMediaVol > 0) (currentMediaVol * 100 / maxMediaVol) else 0

                val currentRingVol = audioManager?.getStreamVolume(AudioManager.STREAM_RING) ?: 0
                val maxRingVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_RING) ?: 15
                val ringPercent = if (maxRingVol > 0) (currentRingVol * 100 / maxRingVol) else 0

                glanceIds.forEach { id ->
                    updateAppWidgetState<Preferences>(
                        context = context,
                        definition = PreferencesGlanceStateDefinition,
                        glanceId = id
                    ) { prefs ->
                        prefs.toMutablePreferences().apply {
                            if (selectedId != null) {
                                this[WidgetPrefs.GLANCE_ACTIVE_MODE_KEY] = selectedId
                            }
                            this[WidgetPrefs.GLANCE_MEDIA_VOLUME_PERCENT_KEY] = mediaPercent
                            this[WidgetPrefs.GLANCE_RING_VOLUME_PERCENT_KEY] = ringPercent
                            this[WidgetPrefs.GLANCE_UPDATE_TIME_KEY] = System.currentTimeMillis()
                        }
                    }
                }
                VolumeWidget().updateAll(context)
            } catch (e: Exception) {
                android.util.Log.e("VolumeWidget", "updateWidgetState error: ${e.message}", e)
            }
        }
    }
}

/**
 * ActionParameters 的键定义，用于在点击回调中传递被选中按钮的 ID。
 * 键名为 "selected_button_id"，值类型为 String。
 */
val SelectedButtonIdParam = ActionParameters.Key<String>("selected_button_id")

/**
 * 按钮点击动作的回调处理类。
 * 当用户点击某个音量模式按钮时，执行以下操作：
 * 1. 应用对应的音量配置（通过 VolumeManager）
 * 2. 持久化保存选中的模式 ID（通过 WidgetPrefs）
 * 3. 更新小部件的 DataStore 状态，触发 UI 刷新
 */
class UpdateSelectedButtonAction : ActionCallback {
    /**
     * 按钮点击时的回调方法，在协程中执行。
     *
     * @param context 应用上下文
     * @param glanceId 触发点击的小部件实例 ID
     * @param parameters 点击时携带的参数，包含被选中的按钮 ID
     */
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        // 从参数中获取被选中的按钮 ID，如果为空则直接返回
        val selectedId = parameters[SelectedButtonIdParam] ?: return

        android.util.Log.d("VolumeWidget", "onAction: writing state $selectedId")

        // 1. 通过 VolumeManager 应用对应的音量配置（如调整系统音量）
        VolumeManager.applyVolumeConfig(context, selectedId)

        // 2. 将选中的模式 ID 持久化保存到 WidgetPrefs（DataStore）
        WidgetPrefs.setActiveModeId(context, selectedId)

        // 稍作延迟，确保系统音量调整动作在 AudioManager 中已处理生效
        kotlinx.coroutines.delay(100)

        // 3. 更新所有小部件实例的 DataStore 状态，并刷新 UI
        VolumeWidget.updateWidgetState(context, selectedId)

        android.util.Log.d("VolumeWidget", "onAction: updateAll done")
    }
}

/**
 * 小部件的预览函数，用于在 Android Studio 中预览小部件 UI。
 * @OptIn 注解用于启用实验性的 Glance Preview API。
 * 预览尺寸设置为 300dp x 60dp，默认选中 "sun" 模式。
 */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 300, heightDp = 60)
@Composable
fun VolumeWidgetPreview() {
    VolumeWidget().WidgetContent(selectedId = "sun")
}
