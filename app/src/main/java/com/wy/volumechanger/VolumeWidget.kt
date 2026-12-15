package com.wy.volumechanger

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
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
import androidx.glance.layout.size
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import kotlin.time.Duration.Companion.milliseconds
import android.graphics.Color as AndroidColor

/** 所有按钮统一的点击区域尺寸 */
private val WidgetButtonSize = 52.dp

/** 图标与双横条按钮的视觉尺寸（两者保持一致） */
private val WidgetIconSize = 42.dp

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
                if (max > 0) ((cur * 100) / max) else (prefs[WidgetPrefs.GLANCE_MEDIA_VOLUME_PERCENT_KEY] ?: 0)
            } catch (_: Exception) {
                prefs[WidgetPrefs.GLANCE_MEDIA_VOLUME_PERCENT_KEY] ?: 0
            }

            val ringPercent = try {
                val cur = audioManager?.getStreamVolume(AudioManager.STREAM_RING) ?: 0
                val max = audioManager?.getStreamMaxVolume(AudioManager.STREAM_RING) ?: 15
                if (max > 0) ((cur * 100) / max) else (prefs[WidgetPrefs.GLANCE_RING_VOLUME_PERCENT_KEY] ?: 0)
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
            horizontalAlignment = Alignment.CenterHorizontally, // 水平居中对齐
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
        val iconSize = WidgetIconSize // 图标尺寸

        // 根据选中状态决定背景颜色：选中为 50% 白色，未选中为几乎透明（1%）
        val backgroundColor = if (isSelected) {
            Color.White.copy(alpha = 0.5f)
        } else {
            Color.White.copy(alpha = 0.01f)
        }

        // 外层 Box：固定大小 52dp，设置背景和点击事件
        Box(
            modifier = GlanceModifier
                .size(WidgetButtonSize)
                .background(backgroundColor)
                .clickable(
                    // 点击时触发 UpdateSelectedButtonAction 回调，并携带按钮 ID 参数
                    actionRunCallback<UpdateSelectedButtonAction>(
                        actionParametersOf(SelectedButtonIdParam to id),
                    )
                ),
            contentAlignment = Alignment.Center, // 内容居中对齐
        ) {
            // 内层 Box
            Box(
                modifier = GlanceModifier
                    .fillMaxSize(),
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
                .size(WidgetButtonSize)
                .background(Color.White.copy(alpha = 0.01f)) // 几乎透明的背景
                // 点击后启动主 Activity（actionStartActivity 接受 Intent 参数）
                .clickable(actionStartActivity(intent)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = imageProvider, // 动态双横 Bar 音量指示器（兜底使用 volume 资源）
                    contentDescription = "Open App (媒体 $mediaPercent%, 铃声 $ringPercent%)",
                    // 与模式图标保持完全相同的视觉尺寸
                    modifier = GlanceModifier.size(WidgetIconSize)
                )
            }
        }
    }

    /**
     * 动态绘制一个“实体按键”风格的双横 Bar 音量指示器 Bitmap。
     *
     * 外观要点：
     * - 与模式图标同尺寸的直角方形按键：半透明白色渐变正面、亮色描边、底部厚度模拟实体按键；
     * - 两条横 Bar 各自带圆角描边，轨道与填充均为半透明白色（沿用最初配色）；
     * - 文字保持白色，并加深色描边与阴影，在亮色填充和半透明轨道上都清晰可读；
     * - 字号较旧版本明显加大，并按可用宽度自动收缩以适配 42dp 的方形按键。
     *
     * @param mediaPercent 媒体音量百分比 (0 - 100)
     * @param ringPercent 铃音音量百分比 (0 - 100)
     * @return 绘制好的 Bitmap 对象
     */
    private fun createVolumeBarsBitmap(mediaPercent: Int, ringPercent: Int): Bitmap {
        // 以 160x160 为设计坐标系，内部按 2 倍超采样绘制，缩放到 42dp 后文字更清晰
        val designSize = 160f
        val scale = 2f
        val bitmap = createBitmap(
            (designSize * scale).toInt(),
            (designSize * scale).toInt(),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)

        val safeMedia = mediaPercent.coerceIn(0, 100)
        val safeRing = ringPercent.coerceIn(0, 100)

        // ---------- 1. 实体方形按键底板（外框直角，与模式图标风格一致） ----------
        val buttonRect = RectF(2f, 1.5f, 158f, 155.5f)

        // 底部厚度（暗边），让按键有“实体”立体感
        canvas.drawRect(
            RectF(2f, 5.5f, 158f, 159f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = AndroidColor.argb(110, 0, 0, 0)
            }
        )

        // 正面垂直渐变（半透明白色底，沿用最初配色）
        canvas.drawRect(
            buttonRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(
                    0f, buttonRect.top, 0f, buttonRect.bottom,
                    AndroidColor.argb(70, 255, 255, 255),
                    AndroidColor.argb(38, 255, 255, 255),
                    Shader.TileMode.CLAMP
                )
            }
        )

        // 外描边
        canvas.drawRect(
            buttonRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.4f
                color = AndroidColor.argb(235, 255, 255, 255)
            }
        )

        // 内高光，模拟按键上沿反光
        canvas.drawRect(
            RectF(5.5f, 4.5f, 154.5f, 152.5f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.3f
                color = AndroidColor.argb(85, 255, 255, 255)
            }
        )

        // ---------- 2. 两条横 Bar ----------
        val left = 10f
        val right = 150f
        val barTop1 = 17f
        val barTop2 = 85f
        val barHeight = 58f
        val cornerRadius = 13f
        val barWidth = right - left

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = AndroidColor.argb(70, 255, 255, 255)
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = AndroidColor.argb(200, 255, 255, 255)
        }
        val barBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
            color = AndroidColor.argb(235, 255, 255, 255)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        fun drawBar(top: Float, percent: Int, label: String) {
            val trackRect = RectF(left, top, right, top + barHeight)
            val fillRight = if (percent > 0) {
                (left + barWidth * percent / 100f).coerceAtMost(right)
            } else {
                left
            }

            // 轨道
            canvas.drawRoundRect(trackRect, cornerRadius, cornerRadius, trackPaint)
            // 填充
            if (percent > 0) {
                // 裁剪到横条的圆角形状内，保证低百分比时填充不会溢出圆角
                val trackPath = Path().apply {
                    addRoundRect(trackRect, cornerRadius, cornerRadius, Path.Direction.CW)
                }
                canvas.save()
                canvas.clipPath(trackPath)
                val fillWidth = fillRight - left
                val fillRadius = minOf(cornerRadius, fillWidth / 2f)
                canvas.drawRoundRect(
                    RectF(left, top, fillRight, top + barHeight),
                    fillRadius,
                    fillRadius,
                    fillPaint
                )
                canvas.restore()
            }
            // 横条描边（画在填充之上，保证边框完整）
            canvas.drawRoundRect(trackRect, cornerRadius, cornerRadius, barBorderPaint)

            // 文字：白色字体 + 深色描边，既保持原版白字观感，又在亮色填充上清晰可读
            // 标签使用单字缩写（媒 / 铃），在 42dp 按钮内为数字腾出更大字号
            val text = "$label $percent%"
            val maxTextWidth = barWidth - 10f
            textPaint.textSize = 40f
            val measuredWidth = textPaint.measureText(text)
            if (measuredWidth > maxTextWidth) {
                textPaint.textSize *= maxTextWidth / measuredWidth
            }
            val baseline = trackRect.centerY() -
                (textPaint.fontMetrics.ascent + textPaint.fontMetrics.descent) / 2f

            // 先画深色描边
            textPaint.setShadowLayer(0f, 0f, 0f, 0)
            textPaint.style = Paint.Style.STROKE
            textPaint.strokeWidth = 3.2f
            textPaint.strokeJoin = Paint.Join.ROUND
            textPaint.color = AndroidColor.argb(200, 0, 0, 0)
            canvas.drawText(text, trackRect.centerX(), baseline, textPaint)

            // 再画白色字体本身
            textPaint.style = Paint.Style.FILL
            textPaint.color = AndroidColor.WHITE
            textPaint.setShadowLayer(2.5f, 0f, 1f, AndroidColor.argb(110, 0, 0, 0))
            canvas.drawText(text, trackRect.centerX(), baseline, textPaint)
            textPaint.setShadowLayer(0f, 0f, 0f, 0)
        }

        drawBar(barTop1, safeMedia, "媒")
        drawBar(barTop2, safeRing, "铃")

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
                val mediaPercent = if (maxMediaVol > 0) ((currentMediaVol * 100) / maxMediaVol) else 0

                val currentRingVol = audioManager?.getStreamVolume(AudioManager.STREAM_RING) ?: 0
                val maxRingVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_RING) ?: 15
                val ringPercent = if (maxRingVol > 0) ((currentRingVol * 100) / maxRingVol) else 0

                glanceIds.forEach { id ->
                    updateAppWidgetState(
                        context = context,
                        definition = PreferencesGlanceStateDefinition,
                        glanceId = id
                    ) { prefs ->
                        prefs.toMutablePreferences().apply {
                            selectedId?.let { this[WidgetPrefs.GLANCE_ACTIVE_MODE_KEY] = it }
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
        parameters: ActionParameters,
    ) {
        // 从参数中获取被选中的按钮 ID，如果为空则直接返回
        val selectedId = parameters[SelectedButtonIdParam] ?: return

        android.util.Log.d("VolumeWidget", "onAction: writing state $selectedId")

        // 1. 通过 VolumeManager 应用对应的音量配置（如调整系统音量）
        VolumeManager.applyVolumeConfig(context, selectedId)

        // 2. 将选中的模式 ID 持久化保存到 WidgetPrefs（DataStore）
        WidgetPrefs.setActiveModeId(context, selectedId)

        // 稍作延迟，确保系统音量调整动作在 AudioManager 中已处理生效
        kotlinx.coroutines.delay(100.milliseconds)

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
@Suppress("unused")
@Composable
fun VolumeWidgetPreview() {
    VolumeWidget().WidgetContent(selectedId = "sun")
}
