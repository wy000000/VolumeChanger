# VolumeChanger

一个简洁高效的 Android 音量管理工具，支持桌面小部件（Widget）快速切换音量模式，并实现 App 与小部件之间的状态实时同步。

支持自定义四种音量模式，桌面小部件一键切换音量模式。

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
   - 点击小部件上的图标可瞬间切换全局音量模式。
   - 小部件的激活状态（高亮）会根据当前激活的模式自动同步。

## 📄 开源协议

本项目采用 [MIT License](LICENSE) 协议。
