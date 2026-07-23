package com.wy.volumechanger

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.wy.volumechanger.ui.theme.VolumeChangerTheme
import kotlinx.coroutines.launch

/**
 * 应用的主入口 Activity。
 * 负责初始化配置、维护全局 UI 状态，并渲染音量控制的主界面。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // 异步初始化默认配置
        lifecycleScope.launch {
            try {
                VolumeManager.initializeDefaultConfigs(this@MainActivity)
            } catch (e: Exception) {
                android.util.Log.e("MainActivity", "Init failed: ${e.message}")
            }
        }
        
        enableEdgeToEdge()
        
        setContent {
            VolumeChangerTheme {
                // --- 全局状态维护 ---
                val context = LocalContext.current
                val scope = rememberCoroutineScope()

                // 监听全局 DataStore 中的选中模式状态
                val activeModeState by WidgetPrefs.getActiveModeFlow(context).collectAsState(initial = null)
                var selectedId by remember { mutableStateOf<String?>(null) }
                
                // 当 DataStore 状态改变时同步到本地状态（或直接使用 activeModeState）
                LaunchedEffect(activeModeState) {
                    selectedId = activeModeState
                }
                
                // refreshTrigger: 用于强制刷新音量滑块 UI 的计数器。
                var refreshTrigger by remember { mutableStateOf(0) }

                // 监听生命周期：当从后台恢复时，确保音量滑块显示系统最新状态
                val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                            refreshTrigger++ 
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
                
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        // 1. 顶部预留间距，避开手机前置摄像头（挖孔/刘海）
                        Spacer(modifier = Modifier.height(36.dp))
                        
                        // 2. 顶部的快捷功能按钮行（模仿桌面小部件）
                        VolumeControlRow(
                            selectedId = selectedId,
                            onSelectedIdChange = { id ->
                                scope.launch {
                                    VolumeManager.applyVolumeConfig(context, id)
                                    WidgetPrefs.setActiveModeId(context, id)
                                    VolumeWidget.updateWidgetState(context, id)
                                    selectedId = id
                                    refreshTrigger++
                                }
                            }
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        // 3. 核心音量列表：显示 5 个通道的滑动条
                        VolumeList(refreshTrigger = refreshTrigger)
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        // 4. 底部操作按钮：取消、预设、退出、应用
                        BottomActionButtons(
                            selectedId = selectedId,
                            onExit = { finish() },
                            onPreset = {
                                scope.launch {
                                    VolumeManager.resetToDefaultConfigs(context)
                                    VolumeManager.applyVolumeConfig(context, "sun")
                                    WidgetPrefs.setActiveModeId(context, "sun")
                                    VolumeWidget.updateWidgetState(context, "sun")
                                    selectedId = "sun"
                                    refreshTrigger++
                                    Toast.makeText(context, "已切换至模式: sun", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onCancel = {
                                scope.launch {
                                    if (selectedId != null) {
                                        VolumeManager.applyVolumeConfig(context, selectedId!!)
                                        refreshTrigger++
                                    }
                                }
                            }
                        )
                        
                        // 底部留白间距，使 UI 更加疏朗
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

/**
 * 底部操作按钮组组件。
 * 提供四个均等大小的按钮，处理保存、重置和退出逻辑。
 */
@Composable
fun BottomActionButtons(
    selectedId: String?,
    onExit: () -> Unit,
    onPreset: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 取消按钮：恢复当前选中模式的旧配置
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Text("取消", maxLines = 1)
        }
        
        // 预设按钮：重置所有配置为默认比例
        OutlinedButton(
            onClick = onPreset,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Text("预设", maxLines = 1)
        }
        
        // 退出按钮：直接关闭 Activity
        Button(
            onClick = onExit,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Text("退出", maxLines = 1)
        }
        
        // 应用按钮：将用户手动调节后的音量持久化保存到当前选中的模式中
        Button(
            onClick = {
                if (selectedId == null) {
                    Toast.makeText(context, "请先选中一种模式", Toast.LENGTH_SHORT).show()
                } else {
                    scope.launch {
                        VolumeManager.saveCurrentVolumeToMode(context, selectedId)
                        Toast.makeText(context, "配置已保存", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            Text("应用", maxLines = 1)
        }
    }
}

/**
 * 音量控制列表容器。
 * 负责循环渲染媒体、铃声、通知、闹钟、系统五大音量通道。
 */
@Composable
fun VolumeList(refreshTrigger: Int) {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    
    // 定义 UI 上显示的通道名称映射
    val streams = remember {
        listOf(
            StreamInfo("媒体音量", AudioManager.STREAM_MUSIC),
            StreamInfo("铃声音量", AudioManager.STREAM_RING),
            StreamInfo("通知音量", AudioManager.STREAM_NOTIFICATION),
            StreamInfo("闹钟音量", AudioManager.STREAM_ALARM),
            StreamInfo("系统音量", AudioManager.STREAM_SYSTEM)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        streams.forEach { stream ->
            if (isPreview) {
                // IDE 预览模式：使用模拟静态数据，防止 AudioManager 报错
                MockVolumeItem(stream)
            } else {
                // 运行模式：获取系统音频管理器并传入状态触发器
                val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
                VolumeItem(audioManager, stream, refreshTrigger)
            }
        }
    }
}

/**
 * 描述音量流名称与类型的简单数据类。
 */
data class StreamInfo(val name: String, val type: Int)

/**
 * 用于 Compose Preview 的模拟音量项。
 */
@Composable
fun MockVolumeItem(stream: StreamInfo) {
    var currentVolume by remember { mutableStateOf(5) }
    val maxVolume = 15
    VolumeItemContent(
        name = stream.name,
        currentVolume = currentVolume,
        maxVolume = maxVolume,
        onVolumeChange = { currentVolume = it.toInt() }
    )
}

/**
 * 真实的音量控制单项。
 * 具备双重刷新机制：
 * 1. refreshTrigger 变化（切换模式）时刷新。
 * 2. 应用从后台恢复到前台（ON_RESUME）时自动同步系统最新值。
 */
@Composable
fun VolumeItem(audioManager: AudioManager, stream: StreamInfo, refreshTrigger: Int = 0) {
    // 维护当前通道的音量值状态
    var currentVolume by remember {
        mutableStateOf(audioManager.getStreamVolume(stream.type))
    }
    val maxVolume = remember { audioManager.getStreamMaxVolume(stream.type) }

    // 机制1：响应手动切换模式带来的音量跳变
    LaunchedEffect(refreshTrigger) {
        currentVolume = audioManager.getStreamVolume(stream.type)
    }

    // 机制2：监听系统生命周期
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                currentVolume = audioManager.getStreamVolume(stream.type)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    VolumeItemContent(
        name = stream.name,
        currentVolume = currentVolume,
        maxVolume = maxVolume,
        onVolumeChange = {
            val newVolume = it.toInt()
            currentVolume = newVolume
            // 实时将滑块位置应用到系统音量
            try {
                audioManager.setStreamVolume(stream.type, newVolume, 0)
            } catch (e: Exception) {
                android.util.Log.e("VolumeItem", "Failed to set volume: ${e.message}")
            }
        }
    )
}

/**
 * 纯粹的音量条 UI 展现组件。
 * 负责渲染标题、数值、百分比标签以及 Slider 滑动条。
 */
@Composable
fun VolumeItemContent(
    name: String,
    currentVolume: Int,
    maxVolume: Int,
    onVolumeChange: (Float) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 计算百分比显示（如 67%）
            val percentage = if (maxVolume > 0) (currentVolume * 100 / maxVolume) else 0
            Text(text = name, style = MaterialTheme.typography.bodyMedium)
            Text(text = "$currentVolume / $maxVolume ($percentage%)", style = MaterialTheme.typography.bodySmall)
        }
        Slider(
            value = currentVolume.toFloat(),
            onValueChange = onVolumeChange,
            valueRange = 0f..maxVolume.toFloat(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * 顶部模式按钮选择行。
 * 与桌面小部件的样式和排列保持高度一致。
 */
@Composable
fun VolumeControlRow(selectedId: String?, onSelectedIdChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.5f))
            .padding(vertical = 4.dp)
        ,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        // 依次渲染太阳、星星、树、静音按钮
        AppButton(resId = R.mipmap.sun, contentDescription = "Sun", isSelected = selectedId == "sun") {
            onSelectedIdChange("sun")
        }
        AppButton(resId = R.mipmap.star, contentDescription = "Star", isSelected = selectedId == "star") {
            onSelectedIdChange("star")
        }
        AppButton(resId = R.mipmap.tree, contentDescription = "Tree", isSelected = selectedId == "tree") {
            onSelectedIdChange("tree")
        }
        AppButton(resId = R.mipmap.mute, contentDescription = "Mute", isSelected = selectedId == "mute") {
            onSelectedIdChange("mute")
        }
    }
}

/**
 * 模式快捷按钮的基础组件。
 * 包含选中态的高亮背景处理。
 */
@Composable
fun AppButton(resId: Int, contentDescription: String, isSelected: Boolean, onClick: () -> Unit) {
    val iconSize = 42.dp
    // 选中时显示半透明白色方形背景 (Alpha 0.5f)
    val backgroundColor = if (isSelected) {
        Color.White.copy(alpha = 0.5f)
    } else {
        Color.Transparent
    }

    Box(
        modifier = Modifier
            .size(52.dp)
            .background(backgroundColor) // 恢复为默认方形背景
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null // 移除点击时的水波纹涟漪，保持视觉纯净
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * IDE 专用预览函数，用于实时查看整个音量调节面板的效果。
 */
@Preview(showBackground = true)
@Composable
fun VolumeControlPreview() {
    VolumeChangerTheme {
        Column {
            Spacer(modifier = Modifier.height(16.dp))
            VolumeControlRow(selectedId = "sun", onSelectedIdChange = {})
            Spacer(modifier = Modifier.height(16.dp))
            VolumeList(refreshTrigger = 0)
            Spacer(modifier = Modifier.height(16.dp))
            BottomActionButtons(selectedId = "sun", onExit = {}, onPreset = {}, onCancel = {})
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
