# Add project specific ProGuard rules here.

# 保留 Glance 库的核心类及其实例化所需的构造函数
-keep class androidx.glance.** { *; }
-keep interface androidx.glance.** { *; }

# 【关键】保留 Glance 的 ActionCallback 实现类及其默认构造函数
# Glance 通过反射实例化这些类，如果构造函数被混淆或移除会导致闪退
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
    *;
}

# 保留 Glance 状态定义相关类
-keep class * implements androidx.glance.state.GlanceStateDefinition { *; }

# 保留当前应用包下的所有类，特别是资源引用和回调
-keep class com.wy.volumechanger.** { *; }

# 特别保留 DataStore 和音量管理相关的单例/类，防止字段被移除导致的状态丢失
-keep class com.wy.volumechanger.DataStoreKeys { *; }
-keep class com.wy.volumechanger.VolumeManager { *; }

# 保留 R 类及其所有内部类（防止资源缩减误伤或反射获取资源失败）
-keep class com.wy.volumechanger.R$* { *; }

# 保留 DataStore 库
-keep class androidx.datastore.** { *; }
-keep class androidx.datastore.preferences.core.Preferences { *; }
-keep class androidx.datastore.preferences.core.MutablePreferences { *; }

# 保留 Compose 运行时，防止混淆导致的布局逻辑异常
-keep class androidx.compose.runtime.** { *; }

# Fix R8 missing classes error (javax.lang.model.element.Modifier)
-dontwarn javax.lang.model.element.Modifier
