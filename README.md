# Pulse Flash

Pulse Flash 是一個原生 Android 閃光燈爆閃 app，針對小米 17 Pro Max / HyperOS 與通用 Android 手機設計。它使用 Android Camera2 `setTorchMode` API，不拍照、不錄影、不連網。

## 功能

- 1-20 Hz 可調爆閃頻率
- 20-80% 可調亮燈比例
- 3 Hz、8 Hz、15 Hz 預設模式
- 常亮手電筒模式
- Camera2 閃光燈偵測、相機權限處理、閃光燈佔用/不可用狀態提示
- 離開 app 或切到背景時自動關閉閃光燈
- Google / Material 風格介面與 adaptive launcher icon

## 建置

本工作區已在 `.tools` 內配置 JDK 17、Android SDK Platform 35、Build Tools 35.0.0。PowerShell 內可直接使用：

```powershell
$env:JAVA_HOME = "$PWD\.tools\jdk-17"
$env:ANDROID_HOME = "$PWD\.tools\android-sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
.\gradlew.bat assembleDebug
```

輸出的 APK 會在：

```text
app\build\outputs\apk\debug\app-debug.apk
```

已簽名的 release APK 位於：

```text
dist\PulseFlash-1.0.0-release.apk
```

如手機已開啟 USB 偵錯，可用：

```powershell
.\.tools\android-sdk\platform-tools\adb.exe install -r .\dist\PulseFlash-1.0.0-release.apk
```

## 安全提示

爆閃可能引起不適、偏頭痛或光敏性癲癇反應。請勿對人眼、駕駛者、動物或反光表面近距離使用。不同手機會對高頻閃光做不同程度的硬體或系統限制，因此實際閃爍速度可能與設定值略有差異。
