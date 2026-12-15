# VolumeChanger

一个简洁高效的 Android 音量管理工具，支持桌面小部件（Widget）快速切换音量模式，并实现 App 与小部件之间的状态实时同步。

支持自定义四种音量模式，桌面小部件一键切换音量模式。

ver 0.3.0

- 桌面小部件首个按钮升级为「媒体音量 + 铃音音量」双横向 Bar，实时显示填充比例与百分比数值。
- 新增前台音量监听服务，按物理音量键调节音量时小部件实时同步（需允许通知权限）。
- 每次启动时检查 HyperOS / MIUI 自启动权限，未开启则弹窗引导（重点彩色强调「自启动权限」），并支持一键跳转自启动设置与电池优化白名单。
- 优化 HyperOS 3.0 (Android 15) 兼容性，修复闪退问题。

ver 0.2.0

增加通话音量和语音助手音量设置。语音助手兼容性不好。

增加开关。关闭开关，不改变对应音量。

ver 0.1.0

初始版。

## 🌟 项目亮点

- **多通道控制**：同时管理媒体、铃声、通知、闹钟、系统、通话、语音助手等音量通道。
- **预设模式**：提供“高音 (Sun)”、“中音 (Star)”、“低音 (Tree)”和“静音 (Mute)”四种快捷模式。
- **Jetpack Glance 小部件**：使用现代化的 Jetpack Glance 框架构建桌面小部件，响应迅速。
- **全同步架构**：基于 Jetpack DataStore，无论是在 App 内部调节还是通过桌面小部件切换，所有界面状态保持 100% 一致。
- **现代化 UI**：使用 Jetpack Compose 构建，支持 Material 3 设计规范。

## 📸 功能截图

| 主界面 (Compose) | 桌面小部件 (Glance) |
| :---: | :---: |
| ![Main UI](https://github.com/wy000000/VolumeChanger/blob/main/volumechanger.jpg) | ![Widget UI](https://github.com/wy000000/VolumeChanger/blob/main/widget.jpg) |

*(提示：此处可替换为您的实际截图)*

## 🛠️ 技术栈

- **语言**：Kotlin
- **UI 框架**：Jetpack Compose
- **小部件框架**：Jetpack Glance
- **数据持久化**：Jetpack DataStore (Preferences)
- **依赖注入/管理**：Kotlin Coroutines & Flow
- **系统接口**：Android AudioManager

## 🚀 快速开始

### 环境要求
- Android Studio Ladybug 或更高版本
- Android SDK 35+ (支持到 Android 15)
- 最低支持版本：Android 15 (API 35)

### 编译运行
1. 克隆项目：
   ```bash
   git clone https://github.com/your-username/VolumeChanger.git
   ```
2. 在 Android Studio 中打开项目。
3. 等待 Gradle 同步完成。
4. 点击 **Run** 运行到您的设备或模拟器。

## 📖 使用说明

1. **应用内调节**：滑动滑块可实时改变系统音量，点击顶部的模式图标可快速应用预设比例。
2. **保存配置**：点击“应用”按钮可将当前手动调节的音量比例保存到当前选中的模式中。
3. **桌面小部件**：
   - 在桌面长按并添加 `VolumeWidget`。
   - 第一个按钮以**双横向 Bar** 同时显示「媒体音量」与「铃音音量」的填充比例及百分比数值，点击可打开主界面。
   - 点击其余图标可瞬间切换全局音量模式，小部件激活状态（高亮）会自动同步。
   - 按物理音量键调节音量时，小部件双横 Bar 实时同步更新。
4. **后台实时同步设置**：
   - 每次启动/恢复主界面时都会检查 HyperOS / MIUI 自启动权限；若未开启则自动弹出引导（重点提示「自启动权限」），也可在主界面点击「后台同步设置」按钮手动打开。
   - 可一键跳转 HyperOS / MIUI 自启动设置与电池优化白名单；建议将省电策略设为「无限制」并在最近任务中锁定，以确保锁屏或清理后台后仍能实时同步。

## 📄 开源协议

本项目采用 [MIT License](LICENSE) 协议。
