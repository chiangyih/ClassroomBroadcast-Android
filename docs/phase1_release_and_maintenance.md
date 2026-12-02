# 第一階段強化交付、Release 封裝與維運手冊

本文件記錄 `ClassroomBroadcast-Android` 第一階段穩定性修復、安全強化、UI/UX 優化與 Release 封裝準備的完成清單，並提供 Release 簽章設定、Android CLI 工作流與第二階段實機驗證／維運路線圖。

---

## 一、第一階段完成項目清單

### 1. 本機開發環境與 Android CLI（Workstream A）
- **Android CLI**：安裝 `android.exe`（`1.1.16919734`）於 `%USERPROFILE%\AppData\AndroidCLI\android.exe`。
- **專案 SDK 定位**：建立受 `.gitignore` 排除的 `android/local.properties`，設定：
  ```properties
  sdk.dir=C\:\\Program Files (x86)\\Android\\android-sdk
  ```
- **已就緒 SDK 與工具鏈**：
  - OpenJDK 21：`C:\Program Files\Android\openjdk\jdk-21.0.8`
  - Android SDK 目錄：`C:\Program Files (x86)\Android\android-sdk`（已安裝 `platforms/android-36`、`platforms/android-36.1`、`build-tools/36.0.0`、`build-tools/36.1.0`、`platform-tools`、`emulator`、`cmdline-tools/latest`）
- **已完成第一階段驗證數據**：
  - `.\gradlew.bat testDebugUnitTest`：**24 / 24 全數通過**（0 失敗、0 錯誤、0 略過）
  - `.\gradlew.bat lintDebug` / `lintVitalRelease`：0 Error（20 項 Warning）
  - `.\gradlew.bat assembleDebug assembleRelease bundleRelease`：
    - `app-debug.apk`：18.36 MB（19,253,254 bytes）
    - `app-release-unsigned.apk`（R8 混淆＋資源縮減）：1.57 MB（1,647,463 bytes）
    - `app-release.aab`（Google Play AAB 封裝）：3.72 MB（3,899,771 bytes）
  - `android --sdk="C:\Program Files (x86)\Android\android-sdk" describe --project_dir=android`：正常解析 `:app` 之 `debug` 與 `release` 變體產物。

### 2. 核心穩定性、安全性與 Release 封裝（Workstream B）
| 檔案 | 修改／新增重點 |
| --- | --- |
| [MainActivity.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/MainActivity.kt) | 透過 `onSaveInstanceState` / `onCreate` 保存與還原 `pendingCameraUri`；透過 `lifecycleScope` 在 IO 清理 `cacheDir/camera/capture_*.jpg` 過期暫存檔與失敗拍照檔；處理有效 `ACTION_SEND` 分享時呼叫 `viewModel.requestNavigateToBroadcast()`。 |
| [SenderViewModel.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/SenderViewModel.kt) | 新增 `SenderUiState.navigateToBroadcastTick` 與 `requestNavigateToBroadcast()`；移除 `preview.recycle()`；於 `prepareImportFromUri` 導入 `readImportBytesBounded` 10 MB 串流上限防護；新增 `repositoryMutex`（`Mutex`）序列化所有教室清單讀寫與匯入取代操作。 |
| [ImageAttachmentProcessor.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/ImageAttachmentProcessor.kt) | 收緊零重編碼快速路徑條件：僅 `ORIENTATION_NORMAL` 或 `ORIENTATION_UNDEFINED` 且尺寸／大小合規時直傳原檔；其餘含旋轉／翻轉 EXIF 標籤圖片皆走解碼轉正再編碼路徑，維持 `≤ 512 KiB`、`≤ 1600×1600 px`。 |
| [AndroidManifest.xml](../android/app/src/main/AndroidManifest.xml) | 設定 `android:allowBackup="false"`、掛載 `android:dataExtractionRules` 與 `android:fullBackupContent`（搭配 `tools:targetApi="31"`）。 |
| [data_extraction_rules.xml](../android/app/src/main/res/xml/data_extraction_rules.xml) / [backup_rules.xml](../android/app/src/main/res/xml/backup_rules.xml) | 於雲端備份與裝置轉移規則明確排除 `files` 目錄與 `classrooms.json`（含所有 `.bak` 備份檔），防止教室 IP 清單外洩。 |
| [TargetValidator.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/TargetValidator.kt) | 於 `isValidRoomId` 與 `validateNewClassroom` 禁止保留 ID `"__temporary__"`（含去空白與不分大小寫檢查）。 |
| [JsonClassroomParser.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/JsonClassroomParser.kt) | 對 `RoomId` 與 `RoomName` 執行 `.trim()`；`booleanField` 強制檢查 `!primitive.isString`，拒絕字串型 `"true"` / `"false"`。 |
| [ClassroomRepository.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/ClassroomRepository.kt) | 實作 `MAX_BACKUP_FILES = 10` 與 `pruneOldBackups`，自動清理超出最新 10 份的 `.bak` 備份檔。 |
| [ImageWire.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/protocol/ImageWire.kt) | 為 `ImageMessage` 覆寫 `equals` 與 `hashCode`（對 `ByteArray` 使用 `contentEquals` / `contentHashCode`）。 |
| [TcpImageBroadcastService.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/network/TcpImageBroadcastService.kt) | 移除每次嘗試新建裸 `Thread`，改用 `coroutineScope` + `async(ioDispatcher)` 結構化併發執行阻塞 Socket IO，並於取消時即時關閉 Socket。 |
| [app/build.gradle.kts](../android/app/build.gradle.kts) / [proguard-rules.pro](../android/app/proguard-rules.pro) | Release 啟用 `isMinifyEnabled = true` 與 `isShrinkResources = true`；支援可選用 `keystore.properties` 或環境變數簽章；補齊 R8 保留規則。 |
| [.gitignore](../.gitignore) | 新增排除 `keystore.properties`。 |
| 單元／整合測試（`android/app/src/test/...`） | 補齊保留字 `__temporary__`、`RoomId`/`RoomName` trim 與嚴格布林檢查、`.bak` 僅留 10 份、10 MB 匯入上限（Parser 與 ViewModel helper）、`ImageMessage` 相等性及 TCP 逾時／取消關閉 Socket 測試。 |

### 3. UI/UX 優化與 Adaptive Icon（Workstream C）
| 檔案 | 修改／新增重點 |
| --- | --- |
| [SenderApp.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/SenderApp.kt) | 移除未使用 `import android.net.Uri`；以 `handledShareNavTick` 串接 `uiState.navigateToBroadcastTick`，收到有效分享時自動切換回 `SenderTab.Broadcast`；調整導覽圖示無障礙朗讀與 `TopAppBar` 標題色。 |
| [Theme.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/theme/Theme.kt) | 新增 `BroadcastPalette` 與 `LocalBroadcastPalette`（`CompositionLocalProvider`），使淺色與深色模式下的狀態膠囊、警告條、發送／儲存按鈕（含停用狀態）皆符合高對比無障礙標準。 |
| [BroadcastScreen.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/screens/BroadcastScreen.kt) | 套用深／淺色動態調色盤、`FlowRow` 附圖按鈕、整列 `toggleable` 勾選與 `heading()` / `liveRegion` 無障礙語意；新增手機淺／深色與平板雙欄 `@Preview`。 |
| [ClassroomsScreen.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/screens/ClassroomsScreen.kt) | 改採 `LazyVerticalGrid` 自適應平板雙欄網格、套用 `BroadcastColors.saveButtonColors()` 與無障礙 `liveRegion`；新增手機與平板雙模式 `@Preview`（清單與預覽全面隱藏 IP）。 |
| [AboutScreen.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/screens/AboutScreen.kt) | 寬螢幕最大欄寬置中設計、版本徽章與格式區塊排版優化，新增淺／深色 `@Preview`。 |
| Adaptive Icon 資源 | 新增 `mipmap-anydpi-v26/ic_launcher.xml`、`ic_launcher_round.xml` 與 `drawable/ic_launcher_background.xml`、`ic_launcher_foreground.xml`、`ic_launcher_monochrome.xml`（保留 `mipmap-xxxhdpi` PNG 作備援）。 |

---

## 二、Release 簽章設定與建置教學

> [!CAUTION]
> 請勿將正式發行用 `.jks` / `.keystore` 金鑰檔或 `keystore.properties` 提交至 Git（已在 `.gitignore` 中排除）。

### 1. 產生簽章金鑰（僅首次）
使用 JDK 內建 `keytool` 建立發行用 PKCS12 金鑰（建議獨立妥善保管於專案目錄外或非追蹤路徑）：
```powershell
& "C:\Program Files\Android\openjdk\jdk-21.0.8\bin\keytool.exe" -genkeypair -v `
  -keystore "C:\secure\classroom-broadcast-release.jks" `
  -storetype PKCS12 `
  -keyalg RSA -keysize 2048 -validity 10000 `
  -alias classroom-broadcast
```

### 2. 設定簽章來源（二選一）
- **方式 A：本機 `android/keystore.properties`**（已受 `.gitignore` 排除）
  ```properties
  storeFile=C\:\\secure\\classroom-broadcast-release.jks
  storePassword=<your-store-password>
  keyAlias=classroom-broadcast
  keyPassword=<your-key-password>
  ```
- **方式 B：CI / PowerShell 環境變數**（優先順序低於 `keystore.properties`）
  ```powershell
  $env:SIGNING_STORE_FILE = "C:\secure\classroom-broadcast-release.jks"
  $env:SIGNING_STORE_PASSWORD = "<your-store-password>"
  $env:SIGNING_KEY_ALIAS = "classroom-broadcast"
  $env:SIGNING_KEY_PASSWORD = "<your-key-password>"
  ```

### 3. 編譯 Release APK / AAB（含 R8 程式碼壓縮與資源縮減）
- **無金鑰（本地測試用）**：執行 `.\gradlew.bat assembleRelease bundleRelease`，輸出位於 `android/app/build/outputs/apk/release/app-release-unsigned.apk` 與未簽章 `android/app/build/outputs/bundle/release/app-release.aab`。
- **有金鑰（正式簽章／Google Play 上架用）**：執行 `.\gradlew.bat assembleRelease bundleRelease`，輸出為已簽章 `android/app/build/outputs/apk/release/app-release.apk` 與 `android/app/build/outputs/bundle/release/app-release.aab`。
- **Google Play Store 上架檢核要點**：
  - 上架須上傳已使用 Upload Key 簽章的 **AAB（`bundleRelease`）**，並於 Play Console 啟用 Play App Signing。
  - 每次發佈須遞增 `android/app/build.gradle.kts` 的 `versionCode` 與 `versionName`（目前 `targetSdk = 36`，符合目標 API 要求）。
  - 於 Play Console 完成資料安全性（Data Safety）表單，說明 App 僅在區域網路傳送教師自訂通知且未收集／上傳個人資料至第三方伺服器，同時說明 `INTERNET` 與 `ACCESS_NETWORK_STATE` 權限用途。
- **驗證 APK 簽章**：
  ```powershell
  & "C:\Program Files (x86)\Android\android-sdk\build-tools\36.1.0\apksigner.bat" verify --verbose android\app\build\outputs\apk\release\app-release.apk
  ```

---

## 三、Android CLI 開發與驗證工作流

以下為本機使用 Android CLI（`%USERPROFILE%\AppData\AndroidCLI\android.exe`）之標準指令：

1. **檢查工具鏈與裝置環境**：
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Android\openjdk\jdk-21.0.8"
   $env:ANDROID_HOME = "C:\Program Files (x86)\Android\android-sdk"
   android --version
   android --sdk="$env:ANDROID_HOME" info
   ```
2. **以系統管理員身分補齊 SDK 36.1（若尚未安裝）**：
   ```powershell
   android --sdk="C:\Program Files (x86)\Android\android-sdk" sdk install platforms/android-36.1 build-tools/36.1.0
   ```
3. **描述專案與檢查組態**：
   ```powershell
   android --sdk="$env:ANDROID_HOME" describe --project_dir=android
   ```
4. **執行測試、Lint 與雙組態建置**：
   ```powershell
   cd android
   .\gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease
   ```
5. **啟動模擬器、安裝並檢視畫面**：
   ```powershell
   android --sdk="$env:ANDROID_HOME" emulator list
   android --sdk="$env:ANDROID_HOME" emulator start pixel_7_-_api_36_0
   android --sdk="$env:ANDROID_HOME" install --apks=android\app\build\outputs\apk\debug\app-debug.apk
   android --sdk="$env:ANDROID_HOME" screen capture --output=screen.png
   ```

---

## 四、第二階段維運與實機測試路線圖

### 1. 第一階段結案驗證（已完成）
- [x] 安裝 `platforms/android-36.1` 與 `build-tools/36.1.0`。
- [x] 在 `android/` 執行 `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease`，確認 24 / 24 單元測試全數通過、`lintDebug` / `lintVitalRelease` 0 Error、Debug APK / Release R8 APK / AAB 成功產出。
- [x] 執行 `android --sdk="$env:ANDROID_HOME" describe --project_dir=android` 確認專案模型與變體產物解析正常。
- [ ] 於模擬器／Compose Preview 檢視手機直向、深色模式與平板寬螢幕（`pixel_9_pro_fold_-_api_36_1`）版面及 Adaptive Icon 顯示效果。

### 2. 實機與 Windows `BroadcastReceiver` 互通驗證
- [ ] 驗證 Release APK（R8 混淆壓縮後）於實機執行正常：`BroadcastPacket` / `AckPacket` JSON 序列化、`.xlsx` 解析與 `SenderViewModel` 生命週期均無 R8 反射異常。
- [ ] 純文字廣播（UDP 55000）：在同區網與跨 VLAN 環境確認 `Displayed`、`Queued`、`QueueFull`、`Unconfirmed` 與「停止等待」轉 `Cancelled`。
- [ ] 附圖廣播（TCP 55000 `CBI1`/`CBA1`）：
  - 直拍高畫素 JPEG（含 `ROTATE_90` / `ROTATE_270` EXIF 標籤）實測轉正重編碼後，於 Windows `BroadcastReceiver` 顯示方向完全正確且檔案 `≤ 512 KiB`。
  - 測試從相簿／通訊軟體 `ACTION_SEND` 分享圖片或文字進入 App（含處於「教室管理」或「說明與版本」分頁時自動切換至「廣播發送」）。
  - 測試拍照進行中旋轉螢幕，確認 `pendingCameraUri` 保存與還原正常且過期暫存檔可被清理。
- [ ] 教室清單與備份安全測試：
  - 匯入真實格式 `.xlsx` 與 `classrooms.json`（含前後空白 trim、拒收字串 `"true"`、拒收保留字 `"__temporary__"`），連續匯入超過 10 次確認僅保留最新 10 份 `.bak`。
  - 驗證裝置／雲端備份不會外洩 `classrooms.json`（`allowBackup="false"` 與排除規則）。

### 3. 後續版本維運建議
- 每次發佈新版本時同步遞增 `android/app/build.gradle.kts` 的 `versionCode` 與 `versionName`。
- 若校內未來導入發送者身分驗證或傳輸加密，請同步升級協定層（`Packets.kt` / `ImageWire.kt`）並與 Windows 接收端協調版本號協商。
