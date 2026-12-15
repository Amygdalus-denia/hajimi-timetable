# 哈基米课程表

一个使用 Kotlin 和 Jetpack Compose 编写的 Android 课表应用。

## 当前版本

1.2.0

## 从 GitHub 发布更新

应用会检查本仓库的最新正式 Release。要向应用用户提供更新：

1. 使用与已发布应用相同的 Android 签名密钥构建 Release APK。
2. 在 GitHub 创建正式 Release，标签使用版本号，例如 `v1.2.1`。
3. 将签名后的 `.apk` 文件作为 Release 附件上传。

应用会比较 Release 标签与本机版本。发现较新版本时，用户可以选择下载；Android 系统会要求用户确认安装。签名密钥不一致时，Android 会拒绝覆盖安装。

## 本地构建

在 Android Studio 中打开项目，或在项目根目录运行：

```powershell
.\gradlew.bat assembleRelease
```

签名配置应保存在本机，不要提交到公开仓库。
