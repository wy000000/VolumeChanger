package com.wy.volumechanger

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.lifecycleScope
import com.wy.volumechanger.ui.theme.VolumeChangerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val VOLUME_ITEM_PADDING_HORIZONTAL = 8.dp
private val VOLUME_ITEM_PADDING_VERTICAL = 4.dp

/**
 * 应用的主入口 Activity。
 * 负责初始化配置、维护全局 UI 状态，并渲染音量控制的主界面。
 */
class MainActivity : ComponentActivity() {

    private val permTag = "VolChanger_Perm"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // 启动时立即打印权限状态
        val canWriteInitial = Settings.System.canWrite(this)
        android.util.Log.d(permTag, "PERMISSION STATUS (ON_CREATE): $canWriteInitial")
        
        // 请求通知权限（Android 13+）以展示前台服务常驻通知
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            androidx.core.app.ActivityCompat.requestPermissions(
                this,
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                100,
            )
        }

        // 异步初始化默认配置，启动前台监听服务并更新小部件
        lifecycleScope.launch {
            try {
                VolumeManager.initializeDefaultConfigs(this@MainActivity)
                VolumeObserverService.startService(this@MainActivity)
                VolumeWidget.updateWidgetState(this@MainActivity)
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

                // 监听探测状态
                val isDiscoveryRunning by VolumeManager.isDiscoveryRunning.collectAsState()

                // 监听全局 DataStore 中的选中模式状态
                val activeModeState by WidgetPrefs.getActiveModeFlow(context).collectAsState(initial = null)
                var selectedId by remember { mutableStateOf<String?>(null) }
                
                // 当 DataStore 状态改变时同步到本地状态（或直接使用 activeModeState）
                LaunchedEffect(activeModeState) {
                    selectedId = activeModeState
                }
                
                // refreshTrigger: 用于强制刷新音量滑块 UI 的计数器。
                var refreshTrigger by remember { mutableIntStateOf(0) }
                
                // 本地维护的开关状态，仅在点击“应用”时持久化
                val localToggles = remember { mutableStateMapOf<Int, Boolean>() }
                
                // 监听模式切换或手动刷新，同步加载 DataStore 中的开关状态到本地
                LaunchedEffect(selectedId, refreshTrigger) {
                    val currentModeId = selectedId
                    if (currentModeId != null) {
                        val prefs = context.dataStore.data.first()
                        VolumeManager.ALL_STREAMS.forEach { type ->
                            val defaultVal = type != VolumeManager.STREAM_ASSISTANT_VALUE
                            localToggles[type] = prefs[DataStoreKeys.getStreamToggleKey(currentModeId, type)] ?: defaultVal
                        }
                    }
                }
                
                // 权限引导状态
                var showPermissionDialog by remember { mutableStateOf(value = false) }
                // 后台保活引导弹窗状态
                var showKeepAliveDialog by remember { mutableStateOf(value = false) }
                val autostartFocusRequester = remember { FocusRequester() }

                // 监听生命周期与系统音量变更：当音量或恢复状态改变时，更新 UI 及桌面小部件
                val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val volumeObserver = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            super.onChange(selfChange)
                            refreshTrigger++
                            scope.launch {
                                VolumeWidget.updateWidgetState(context)
                            }
                        }
                    }
                    try {
                        context.contentResolver.registerContentObserver(
                            Settings.System.CONTENT_URI,
                            true,
                            volumeObserver,
                        )
                    } catch (e: Exception) {
                        android.util.Log.e("MainActivity", "Register content observer failed: ${e.message}")
                    }

                    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                            refreshTrigger++
                            scope.launch {
                                VolumeWidget.updateWidgetState(context)
                            }
                            // 每次恢复时检查自启动权限，未开启则弹窗引导
                            if (KeepAliveHelper.isAutoStartEnabled(context) != true) {
                                showKeepAliveDialog = true
                            }
                            // 仅在首次打开且缺少权限时弹窗引导，不再每次恢复都重复弹出
                            if (!Settings.System.canWrite(context)) {
                                scope.launch {
                                    val prefs = context.dataStore.data.first()
                                    if (prefs[DataStoreKeys.WRITE_SETTINGS_GUIDE_SHOWN] != true) {
                                        showPermissionDialog = true
                                        context.dataStore.edit { it[DataStoreKeys.WRITE_SETTINGS_GUIDE_SHOWN] = true }
                                    }
                                }
                            } else {
                                showPermissionDialog = false
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        try {
                            context.contentResolver.unregisterContentObserver(volumeObserver)
                        } catch (_: Exception) {}
                    }
                }

                // 初始启动检查（所有引导弹窗仅自动展示一次，之后可通过对应入口手动打开）
                LaunchedEffect(Unit) {
                    if (!Settings.System.canWrite(context)) {
                        val prefs = context.dataStore.data.first()
                        if (prefs[DataStoreKeys.WRITE_SETTINGS_GUIDE_SHOWN] != true) {
                            showPermissionDialog = true
                            context.dataStore.edit { it[DataStoreKeys.WRITE_SETTINGS_GUIDE_SHOWN] = true }
                        }
                    }
                    // 每次启动检查 HyperOS / MIUI 自启动权限，未开启则弹窗引导
                    if (KeepAliveHelper.isAutoStartEnabled(context) != true) {
                        showKeepAliveDialog = true
                    }
                }
                
                if (showPermissionDialog) {
                    AlertDialog(
                        onDismissRequest = { showPermissionDialog = false },
                        title = { Text("权限申请") },
                        text = {
                            Text(
                                "为了控制语音助手音量，应用需要「修改系统设置」权限。\n\n" +
                                    "如果在跳转后的列表中找不到该项，请前往：系统设置 -> 应用设置 -> 授权管理 -> 权限管理 -> 音量管家 -> 其他权限 -> 修改系统设置。"
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                                    data = "package:${context.packageName}".toUri()
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }) {
                                Text("去开启")
                            }
                        },
                        dismissButton = {
                            OutlinedButton(onClick = { showPermissionDialog = false }) {
                                Text("稍后再说")
                            }
                        }
                    )
                }
                
                if (showKeepAliveDialog) {
                    LaunchedEffect(Unit) {
                        try {
                            autostartFocusRequester.requestFocus()
                        } catch (_: Exception) {}
                    }
                    AlertDialog(
                        onDismissRequest = { showKeepAliveDialog = false },
                        title = { Text("后台实时同步设置") },
                        text = {
                            Text(
                                buildAnnotatedString {
                                    append("为了在应用不在后台时也能实时响应物理音量键并同步小部件，请开启")
                                    withStyle(SpanStyle(color = Color(0xFFE53935), fontWeight = FontWeight.Bold)) {
                                        append("自启动权限")
                                    }
                                    append("：")
                                    append("\n\n")
                                    append("1. 开启「自启动」\n")
                                    append("2. 省电策略设为「无限制」\n")
                                    append("3. 在最近任务中锁定本应用")
                                }
                            )
                        },
                        confirmButton = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        KeepAliveHelper.openAutostartSettings(context)
                                    },
                                    modifier = Modifier.focusRequester(autostartFocusRequester)
                                ) {
                                    Text("开启自启动")
                                }
                                OutlinedButton(onClick = {
                                    KeepAliveHelper.requestIgnoreBatteryOptimization(context)
                                }) {
                                    Text("电池无限制")
                                }
                            }
                        },
                        dismissButton = {
                            OutlinedButton(onClick = { showKeepAliveDialog = false }) {
                                Text("知道了")
                            }
                        }
                    )
                }
                
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            // 1. 顶部预留间距，避开手机前置摄像头（挖孔/刘海）
                            Spacer(modifier = Modifier.height(20.dp))

                            // 权限状态日志 (仅 Logcat 记录)
                            LaunchedEffect(Unit) {
                                val canWrite = Settings.System.canWrite(context)
                                android.util.Log.d(permTag, "PERMISSION STATUS (COMPOSE): $canWrite")
                            }
                            
                            // 2. 顶部的快捷功能按钮行（模仿桌面小部件）
                            VolumeControlRow(selectedId = selectedId) { id ->
                                scope.launch {
                                    VolumeManager.applyVolumeConfig(context, id)
                                    WidgetPrefs.setActiveModeId(context, id)
                                    VolumeWidget.updateWidgetState(context, id)
                                    selectedId = id
                                    refreshTrigger++
                                }
                            }

                            // 后台同步设置入口
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { showKeepAliveDialog = true }) {
                                    Text("后台同步设置", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(16.dp))
                            
                            // 3. 核心音量列表：显示通道的滑动条
                            VolumeList(
                                refreshTrigger = refreshTrigger, 
                                selectedId = selectedId,
                                localToggles = localToggles
                            )
                            
                            Spacer(modifier = Modifier.height(24.dp))
                            
                            // 4. 底部操作按钮：取消、预设、退出、应用
                            BottomActionButtons(
                                selectedId = selectedId,
                                localToggles = localToggles,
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
                            ) {
                                scope.launch {
                                    val currentModeId = selectedId
                                    if (currentModeId != null) {
                                        VolumeManager.applyVolumeConfig(context, currentModeId)
                                        refreshTrigger++
                                    }
                                }
                            }
                            
                            // 底部留白间距，使 UI 更加疏朗
                            Spacer(modifier = Modifier.height(24.dp))
                        }

                        // 探测遮罩层
                        if (isDiscoveryRunning) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .clickable(enabled = true) {}, // 拦截点击
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = Color.White)
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = "正在查找语音助手音量配置",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                        }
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
    localToggles: Map<Int, Boolean>,
    onExit: () -> Unit,
    onPreset: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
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
        
        // 应用按钮：将用户手动调节后的音量和开关状态持久化保存
        Button(
            onClick = {
                if (selectedId == null) {
                    Toast.makeText(context, "请先选中一种模式", Toast.LENGTH_SHORT).show()
                } else {
                    scope.launch {
                        VolumeManager.saveCurrentVolumeToMode(context, selectedId, localToggles)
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
 * 负责循环渲染各音量通道。
 */
@Composable
fun VolumeList(refreshTrigger: Int, selectedId: String?, localToggles: MutableMap<Int, Boolean>) {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    
    // 定义 UI 上显示的通道名称映射
    val streams = remember(refreshTrigger) {
        val list = mutableListOf(
            StreamInfo("媒体音量", AudioManager.STREAM_MUSIC),
            StreamInfo("通话音量", AudioManager.STREAM_VOICE_CALL),
            StreamInfo("铃声音量", AudioManager.STREAM_RING),
            StreamInfo("通知音量", AudioManager.STREAM_NOTIFICATION),
            StreamInfo("闹钟音量", AudioManager.STREAM_ALARM),
            StreamInfo("系统音量", AudioManager.STREAM_SYSTEM),
        )
        list.add(StreamInfo("语音助手", VolumeManager.STREAM_ASSISTANT_VALUE))
        list
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        streams.forEach { stream ->
            if (isPreview) {
                // IDE 预览模式：使用模拟静态数据
                MockVolumeItem(stream)
            } else {
                // 运行模式：获取系统音频管理器并传入状态触发器
                val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
                VolumeItem(audioManager, stream, refreshTrigger, selectedId, localToggles)
            }
        }
    }
}

/**
 * 描述音量流名称与类型的简单数据类。
 */
data class StreamInfo(val name: String, val type: Int)

@Composable
fun MockVolumeItem(stream: StreamInfo) {
    var currentVolume by remember { mutableIntStateOf(5) }
    var isEnabled by remember { mutableStateOf(value = true) }
    val maxVolume = 15
    
    val modifier = Modifier
        .padding(horizontal = VOLUME_ITEM_PADDING_HORIZONTAL, vertical = VOLUME_ITEM_PADDING_VERTICAL)

    VolumeItemContent(
        name = stream.name,
        currentVolume = currentVolume,
        maxVolume = maxVolume,
        isEnabled = isEnabled,
        modifier = modifier,
        onToggleChange = { isEnabled = it },
        onVolumeChange = { currentVolume = it.toInt() }
    ) {}
}
/**
 * 真实的音量控制单项。
 */
@Composable
fun VolumeItem(
    audioManager: AudioManager, 
    stream: StreamInfo, 
    refreshTrigger: Int = 0, 
    selectedId: String?,
    localToggles: MutableMap<Int, Boolean>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    // 维护当前通道的音量值状态
    var currentVolume by remember {
        mutableIntStateOf(audioManager.getStreamVolume(stream.type))
    }
    val maxVolume = remember { audioManager.getStreamMaxVolume(stream.type) }

    // 使用父组件维护的本地锁定状态
    val isEnabled = localToggles[stream.type] ?: (stream.type != VolumeManager.STREAM_ASSISTANT_VALUE)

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

    val modifier = Modifier
        .padding(horizontal = 8.dp, vertical = 4.dp)

    // 语音助手如果探测失败，禁止调节
    val sliderEnabled = isEnabled && !((stream.type == VolumeManager.STREAM_ASSISTANT_VALUE) && (VolumeManager.AUDIO_TRANSACTION_CODE == -2))

    VolumeItemContent(
        name = stream.name,
        currentVolume = currentVolume,
        maxVolume = maxVolume,
        isEnabled = isEnabled,
        modifier = modifier,
        sliderEnabled = sliderEnabled,
        onToggleChange = { newValue ->
            if ((stream.type == VolumeManager.STREAM_ASSISTANT_VALUE) && newValue) {
                // 开启语音助手时按需触发探测
                scope.launch {
                    val prefs = context.dataStore.data.first()
                    val savedCode = prefs[DataStoreKeys.SERVICE_CODE]
                    
                    if ((savedCode == null) || (savedCode == -2)) {
                        VolumeManager.performAssistantDiscovery(context)
                        // 探测结束后，检查结果是否成功
                        val finalCode = VolumeManager.AUDIO_TRANSACTION_CODE
                        localToggles[stream.type] = (finalCode != -2)
                    } else {
                        localToggles[stream.type] = true
                    }
                }
            } else {
                localToggles[stream.type] = newValue
            }
        },
        onVolumeChange = {
            // 滑动过程中仅更新 UI 状态，不调用系统 API
            currentVolume = it.toInt()
        },
        onValueChangeFinished = {
            // 当手指抬起（滑动结束）时，才执行实际的系统音量设置
            VolumeManager.applyVolumeToSystem(
                audioManager, 
                stream.type, 
                currentVolume, 
                0
            )
            // 同步刷新桌面小部件上的音量显示
            scope.launch {
                val activeMode = selectedId ?: "sun"
                VolumeWidget.updateWidgetState(context, activeMode)
            }
        }
    )
}

/**
 * 纯粹的音量条 UI 展现组件。
 * 负责渲染标题（带 Toggle 开关）、数值、百分比标签以及 Slider 滑动条。
 */
@Composable
fun VolumeItemContent(
    name: String,
    currentVolume: Int,
    maxVolume: Int,
    isEnabled: Boolean,
    modifier: Modifier = Modifier,
    sliderEnabled: Boolean = true,
    onToggleChange: (Boolean) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().height(22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左侧：名称 + Toggle 开关
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name, 
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isEnabled,
                    onCheckedChange = onToggleChange,
                    modifier = Modifier.scale(0.6f) // 缩小开关尺寸以适应列表
                )
                Text(
                    text = if (isEnabled) "开" else "关",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            }
            
            // 右侧：数值百分比
            val percentage = if (maxVolume > 0) ((currentVolume * 100) / maxVolume) else 0
            Text(
                text = "$currentVolume / $maxVolume ($percentage%)", 
                style = MaterialTheme.typography.bodySmall,
                color = if (isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
            )
        }
        Slider(
            value = currentVolume.toFloat(),
            onValueChange = onVolumeChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0f..maxVolume.toFloat(),
            enabled = sliderEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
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
            .padding(horizontal = 16.dp, vertical = 2.dp),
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
    val localToggles = remember { mutableStateMapOf<Int, Boolean>() }
    VolumeChangerTheme {
        Column {
            Spacer(modifier = Modifier.height(16.dp))
            VolumeControlRow(selectedId = "sun") {}
            Spacer(modifier = Modifier.height(16.dp))
            VolumeList(refreshTrigger = 0, selectedId = "sun", localToggles = localToggles)
            Spacer(modifier = Modifier.height(16.dp))
            BottomActionButtons(selectedId = "sun", localToggles = localToggles, onExit = {}, onPreset = {}, onCancel = {})
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
