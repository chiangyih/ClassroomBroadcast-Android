# 交接紀錄（Handoff）— 教室無聲廣播 Android 發送端

- **最後更新時間**：2026-12-02
- **目前工作區路徑**：`c:\Users\tseng\Documents\Antigravity_project\ClassroomBroadcast-Android`
- **Git 狀態**：分支 `main`（對應遠端 `https://github.com/chiangyih/ClassroomBroadcast-Android`），已完成第一階段強化開發、24/24 自動化測試、Lint 及 Debug/Release APK/AAB 建置驗證

---

## 1. 目前完成狀態

在初版發送端基礎之上，已完成 **第一階段環境配置、核心穩定性與安全性修復、UI/UX 深色模式與 Adaptive Icon 優化、Release R8 封裝設定與維護文件更新**：

### Workstream A — 本機環境與 Android CLI（已全數就緒）
1. **已安裝 Android CLI**：安裝 `android.exe`（版本 `1.1.16919734`）至 `C:\Users\tseng\AppData\AndroidCLI`，並驗證 `--version` 與 `--sdk="C:\Program Files (x86)\Android\android-sdk" info`。
2. **已建立 `android/local.properties`**：內容設為 `sdk.dir=C\:\\Program Files (x86)\\Android\\android-sdk`，經 `git check-ignore` 確認受 `.gitignore` 排除。
3. **SDK 36.1 已補齊**：已完成安裝 `platforms/android-36.1` 與 `build-tools/36.1.0` 至 `C:\Program Files (x86)\Android\android-sdk`，全套 Gradle 測試、Lint 與 Release APK/AAB 建置皆已驗證通過。

### Workstream B — 核心穩定性、安全性與 Release 封裝修復（已完成實作與測試撰寫）
1. **`MainActivity.kt`**：透過 `onSaveInstanceState` / `onCreate` 保存還原 `pendingCameraUri`；以 `lifecycleScope` 在 IO 清理過期 `cacheDir/camera/capture_*.jpg`（並於取消拍照時刪除失敗檔）；在收到有效 `ACTION_SEND` 時呼叫 `viewModel.requestNavigateToBroadcast()`。
2. **`SenderViewModel.kt`**：移除手動 `preview.recycle()`；於 `prepareImportFromUri` 實施 `readImportBytesBounded` 10 MB 串流讀取上限防護；加入 `repositoryMutex`（`Mutex`）序列化讀取、儲存名稱、新增、刪除與匯入取代操作；新增 `SenderUiState.navigateToBroadcastTick` 與 `requestNavigateToBroadcast()`。
3. **`ImageAttachmentProcessor.kt`**：僅於 `ORIENTATION_NORMAL` / `ORIENTATION_UNDEFINED` 且合規時走零重編碼快速路徑；凡帶旋轉或翻轉 EXIF 標籤者一律走解碼轉正再編碼路徑。
4. **`AndroidManifest.xml` 與備份規則**：設定 `android:allowBackup="false"`，新增並掛載 `res/xml/data_extraction_rules.xml` 與 `res/xml/backup_rules.xml`，明確排除 `files` 目錄與 `classrooms.json`（含 `.bak`）。
5. **`TargetValidator.kt` 與 `JsonClassroomParser.kt`**：`isValidRoomId` 禁止保留 ID `"__temporary__"`；`JsonClassroomParser.parseBytes` 對 `RoomId` 與 `RoomName` 執行 `.trim()`；`booleanField` 強制 `!primitive.isString` 拒收字串型布林。
6. **`ClassroomRepository.kt`**：實作 `MAX_BACKUP_FILES = 10`，建立 `.bak` 後自動清理更舊的備份。
7. **`ImageWire.kt`**：為 `ImageMessage` 覆寫 `equals` 與 `hashCode`。
8. **`TcpImageBroadcastService.kt`**：移除每次嘗試新建裸 `Thread`，改用 `coroutineScope` + `async(ioDispatcher)` 結構化併發執行，並於取消時即時關閉 Socket。
9. **`android/app/build.gradle.kts`、`proguard-rules.pro` 與 `.gitignore`**：Release 啟用 `isMinifyEnabled = true` 與 `isShrinkResources = true`；加入可選用 `keystore.properties` 或環境變數簽章載入（無金鑰時維持未簽章建置）；強化 R8 規則；根目錄 `.gitignore` 加入 `keystore.properties`。
10. **單元／整合測試**：擴充 `TargetValidatorTest`、`JsonClassroomParserAndRepositoryTest`、`ImageWireTest`、`TcpImageBroadcastServiceTest`（補逾時與取消閉合測試），並新增 `SenderViewModelImportLimitTest`。

### Workstream C — UI/UX 優化與 Adaptive Icon（已完成實作與預覽設計）
1. **`SenderApp.kt`**：移除未使用 `import android.net.Uri`；以 `handledShareNavTick` 串接 `uiState.navigateToBroadcastTick` 自動切換至 `SenderTab.Broadcast`；調整無障礙朗讀與頂部列顏色。
2. **Adaptive Icon**：新增 `res/mipmap-anydpi-v26/ic_launcher.xml`、`ic_launcher_round.xml` 及 `res/drawable/ic_launcher_background.xml`、`ic_launcher_foreground.xml`、`ic_launcher_monochrome.xml`（完整保留 `mipmap-xxxhdpi` PNG 備援）。
3. **深色模式與無障礙**：於 `Theme.kt` 導入 `BroadcastPalette` 與 `LocalBroadcastPalette` `CompositionLocal`，全面校準淺／深色高對比狀態色票、警告條與發送／儲存按鈕；優化 `BroadcastScreen.kt`、`ClassroomsScreen.kt`（改為 `LazyVerticalGrid` 平板自適應雙欄網格）、`AboutScreen.kt` 的觸控面積與 TalkBack 語意；全清單與預覽持續隱藏教室 IP。
4. **`@Preview` 覆蓋**：於 `BroadcastScreen.kt`、`ClassroomsScreen.kt`、`AboutScreen.kt` 補齊手機直向（淺／深色）與平板寬螢幕 `@Preview`（共 9 組，僅使用靜態假資料且無 `Bitmap`）。

---

## 2. 本機工具鏈與驗證現況

- **本機工具鏈**：
  - JDK：OpenJDK `21.0.8`（`C:\Program Files\Android\openjdk\jdk-21.0.8`）
  - Android SDK：`C:\Program Files (x86)\Android\android-sdk`（`local.properties` 已設定）
  - Android CLI：`1.1.16919734`（`C:\Users\tseng\AppData\AndroidCLI\android.exe`）
  - 可用本機 AVD：`pixel_7_-_api_36_0`、`pixel_9_pro_fold_-_api_36_1`
  - Gradle / AGP / Kotlin：Gradle `9.4.1`、AGP `9.2.1`（內建 Kotlin，勿套用 `org.jetbrains.kotlin.android`）、Kotlin `2.2.10`、Compose BOM `2026.02.01`
- **中文路徑／編碼設定**（已於 `android/gradle.properties`）：`android.overridePathCheck=true` 與 `org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=COMPAT`。
- **最新檢查結果（已全數通過）**：
  - XML 語法檢查：新增之 `AndroidManifest.xml`、`data_extraction_rules.xml`、`backup_rules.xml` 與 5 份 Adaptive Icon XML 均已通過 `[xml]` 剖析檢查。
  - `android --sdk="C:\Program Files (x86)\Android\android-sdk" describe --project_dir=android`：成功解析 `:app` 專案與 `debug`／`release` 變體產物路徑。
  - `.\gradlew.bat testDebugUnitTest --no-daemon`：**24 / 24 測試全數通過**（0 失敗、0 錯誤、0 略過）：`JsonClassroomParserAndRepositoryTest`（5）、`TargetValidatorTest`（4）、`XlsxClassroomParserTest`（2）、`TcpImageBroadcastServiceTest`（3，含 `CompletableDeferred` 非阻塞取消即時關 Socket 測試）、`UdpBroadcastServiceTest`（2）、`ImageWireTest`（3）、`PacketCodecTest`（4）、`SenderViewModelImportLimitTest`（1）。
  - `.\gradlew.bat lintDebug` 與 `lintVitalRelease`：0 Error（`lint-results-debug.html` 回報 20 項非阻塞 Warning）。
  - `.\gradlew.bat assembleDebug assembleRelease bundleRelease` 建置產物：
    - Debug APK：`android/app/build/outputs/apk/debug/app-debug.apk`（18.36 MB / 19,253,254 bytes）
    - Release APK（R8 混淆＋資源縮減，尚未設定金鑰）：`android/app/build/outputs/apk/release/app-release-unsigned.apk`（1.57 MB / 1,647,463 bytes）
    - Release AAB（Google Play 上架用封裝）：`android/app/build/outputs/bundle/release/app-release.aab`（3.72 MB / 3,899,771 bytes）

---

## 3. 待辦與後續步驟（接手必讀）

詳細操作教學請參閱 [docs/phase1_release_and_maintenance.md](docs/phase1_release_and_maintenance.md)：

1. **Google Play Store 上架準備（若要公開／內部測試發佈）**：
   - 依 [docs/phase1_release_and_maintenance.md](docs/phase1_release_and_maintenance.md) 建立正式 Upload Key，設定 `android/keystore.properties`（或 CI 環境變數）後執行 `.\gradlew.bat bundleRelease` 產出已簽章 AAB，並於 Google Play Console 啟用 Play App Signing。
   - 確認 Play Console 資料安全性（Data Safety）表單、`INTERNET` / `ACCESS_NETWORK_STATE` 權限與明文區域網路廣播用途說明，並於每次上架前遞增 `versionCode` 與 `versionName`。
2. **模擬器／實機與 Windows `BroadcastReceiver.exe` 實測互通**：
   - 可先於 `pixel_7_-_api_36_0`（手機）與 `pixel_9_pro_fold_-_api_36_1`（平板雙欄）驗證 UI 與 Adaptive Icon。
   - 連上校內 Wi-Fi／區網後與 Windows `BroadcastReceiver.exe` 實測 UDP/TCP 互通、EXIF 轉正、`ACTION_SEND` 分享切頁與 `.xlsx`/`classrooms.json` 匯入。
3. **資料安全提醒**：
   - 切勿將真實教室 `.xlsx`、`classrooms.json`、`*.bak`、`local.properties` 或簽章金鑰（`keystore.properties`、`*.keystore`、`*.jks`）納入版本控制。
