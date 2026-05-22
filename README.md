# Pulse Flash

Pulse Flash 是一個手機閃光燈爆閃 app。Android 版本針對小米 17 Pro Max / HyperOS 與通用 Android 手機設計；iOS 版本位於 `ios/PulseFlash`，使用 SwiftUI + AVFoundation。

## 功能

- 1-20 Hz 可調爆閃頻率
- 20-80% 可調亮燈比例
- 閃光燈、螢幕、閃光燈+螢幕同步三種光源
- 3 Hz、8 Hz、15 Hz 預設模式
- 常亮手電筒模式
- Camera2 閃光燈偵測、相機權限處理、閃光燈佔用/不可用狀態提示
- 離開 app 或切到背景時自動關閉閃光燈
- Google / Material 風格介面與 adaptive launcher icon

## iOS 版本

iOS 專案在：

```text
ios\PulseFlash\PulseFlash.xcodeproj
```

需要 macOS + Xcode 15 或更新版本。用 Xcode 打開後選擇 `PulseFlash` scheme，連接 iPhone 真機即可 build/run。iOS 模擬器沒有實體閃光燈，因此只能檢查 UI，不能測試爆閃。

iOS 版本功能：

- 1-20 Hz 可調爆閃頻率
- 20-80% 可調亮燈比例
- Flash / Screen / Both 三種光源，Screen 模式不需要相機硬體
- 3 Hz、8 Hz、15 Hz 預設模式
- 常亮手電筒模式
- 相機權限、無閃光燈、閃光燈鎖定失敗提示
- 離開畫面自動關閉閃光燈
- iOS app icon 與 Google / Material 風格 SwiftUI 介面

## 建置

### Android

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
dist\PulseFlash-1.1.0-release.apk
```

如手機已開啟 USB 偵錯，可用：

```powershell
.\.tools\android-sdk\platform-tools\adb.exe install -r .\dist\PulseFlash-1.1.0-release.apk
```

### iOS

在 macOS 上：

```bash
open ios/PulseFlash/PulseFlash.xcodeproj
```

Release/TestFlight/App Store 簽名需要在 Xcode 裡選擇你的 Apple Developer Team。

## 安全提示

爆閃可能引起不適、偏頭痛或光敏性癲癇反應。請勿對人眼、駕駛者、動物或反光表面近距離使用。不同手機會對高頻閃光做不同程度的硬體或系統限制，因此實際閃爍速度可能與設定值略有差異。
