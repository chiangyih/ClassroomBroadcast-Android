# 教室即時廣播通知系統（Android）

本專案為教室無聲廣播系統的 Android 版本，與 Windows 版（`ClassroomBroadcast` 發送端 1.6.1 / 接收端 1.4.1）網路協定完全相容。

## 目錄結構

- `android/`：Android 發送端 App（Kotlin + Jetpack Compose + Material 3，`tw.edu.hhvs.classroombroadcast.sender`）

## 通訊協定相容性

- **純文字廣播**：對稱式 UDP `55000` 單播（UTF-8 JSON，上限 1,400 bytes、500 字元），由單一動態來源埠收發以穿透跨 VLAN 防火牆。
- **附圖廣播**：明文 TCP `55000`（`CBI1` / `CBA1` 二進位框架），單張 JPEG 或 PNG（自動依 EXIF 轉正並壓縮至 ≤ 512 KiB、≤ 1600×1600 px），須搭配文字。
- **教室清單**：相容 Windows 版 Excel（`.xlsx`）與 `classrooms.json` 匯入，匯入取代前自動備份 `.bak`；亦支援 App 內編輯名稱、新增與刪除教室（主畫面隱藏 IP）。

## 建置與測試

需要 JDK 17+（本機可使用 Android Studio 內建 JBR）與 Android SDK（API 36.1）：

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
```

建置完成後，Debug APK 位於 `android/app/build/outputs/apk/debug/app-debug.apk`。
