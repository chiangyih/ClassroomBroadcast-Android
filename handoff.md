# 交接紀錄（Handoff）— 教室無聲廣播 Android 發送端

- **最後更新時間**：2026-12-02
- **目前工作區路徑**：`c:\Users\tseng\Documents\Antigravity_project\ClassroomBroadcast-Android`
- **Git 狀態**：分支 `main`（對應遠端 `https://github.com/chiangyih/ClassroomBroadcast-Android`），已完成第一階段強化開發、Google Play Upload Key 簽章驗證、24/24 自動化測試、模擬器 R8 實機驗證、商店視覺素材製作與發佈準備

---

## 1. 目前完成狀態

在初版發送端基礎之上，已完成 **第一階段環境配置、核心穩定性與安全性修復、UI/UX 深色模式與 Adaptive Icon 優化、Play Upload Key 簽章自動化腳本、R8 Release APK 雙模擬器實測及 Google Play 商店視覺素材產出**：

### Workstream A — 本機環境與 Android CLI（已全數就緒）
1. **已安裝 Android CLI**：安裝 `android.exe`（版本 `1.1.16919734`）至 `C:\Users\tseng\AppData\AndroidCLI`，並驗證 `--version` 與 `--sdk="C:\Program Files (x86)\Android\android-sdk" info`。
2. **已建立 `android/local.properties`**：內容設為 `sdk.dir=C\:\\Program Files (x86)\\Android\\android-sdk`，經 `git check-ignore` 確認受 `.gitignore` 排除。
3. **SDK 36.1 已補齊**：已完成安裝 `platforms/android-36.1` 與 `build-tools/36.1.0` 至 `C:\Program Files (x86)\Android\android-sdk`，全套 Gradle 測試、Lint 與 Release APK/AAB 建置皆已驗證通過。

### Workstream B — 核心穩定性、安全性與 Release 封裝修復（已完成實作與驗證）
1. **`MainActivity.kt`**：透過 `onSaveInstanceState` / `onCreate` 保存還原 `pendingCameraUri`；以 `lifecycleScope` 在 IO 清理過期 `cacheDir/camera/capture_*.jpg`（並於取消拍照時刪除失敗檔）；在收到有效 `ACTION_SEND` 時呼叫 `viewModel.requestNavigateToBroadcast()`；並為選圖、拍照、匯入選檔加上 `ActivityNotFoundException` 等例外防護避免無相機／無選擇器裝置閃退。
2. **`SenderViewModel.kt`**：移除手動 `preview.recycle()`；於 `prepareImportFromUri` 實施 `readImportBytesBounded` 10 MB 串流讀取上限防護；加入 `repositoryMutex`（`Mutex`）序列化讀取、儲存名稱、新增、刪除與匯入取代操作；新增 `SenderUiState.navigateToBroadcastTick`、`requestNavigateToBroadcast()` 與 `notifyActionUnavailable()`。
3. **`ImageAttachmentProcessor.kt`**：僅於 `ORIENTATION_NORMAL` / `ORIENTATION_UNDEFINED` 且合規時走零重編碼快速路徑；凡帶旋轉或翻轉 EXIF 標籤者一律走解碼轉正再編碼路徑。
4. **`AndroidManifest.xml` 與備份規則**：設定 `android:allowBackup="false"`，新增並掛載 `res/xml/data_extraction_rules.xml` 與 `res/xml/backup_rules.xml`，明確排除 `files` 目錄與 `classrooms.json`（含 `.bak`）；並宣告 `<uses-feature android:name="android.hardware.camera" android:required="false" />` 以相容無相機裝置。
5. **`TargetValidator.kt` 與 `JsonClassroomParser.kt`**：`isValidRoomId` 禁止保留 ID `"__temporary__"`；`JsonClassroomParser.parseBytes` 對 `RoomId` 與 `RoomName` 執行 `.trim()`；`booleanField` 強制 `!primitive.isString` 拒收字串型布林。
6. **`ClassroomRepository.kt`**：實作 `MAX_BACKUP_FILES = 10`，建立 `.bak` 後自動清理更舊的備份。
7. **`ImageWire.kt`**：為 `ImageMessage` 覆寫 `equals` 與 `hashCode`。
8. **`TcpImageBroadcastService.kt`**：移除每次嘗試新建裸 `Thread`，改用 `CoroutineScope(cont.context + ioDispatcher).launch` 與 `invokeOnCancellation` 執行阻塞 Socket IO，於取消或逾時即時關閉 Socket。
9. **`android/app/build.gradle.kts`、`proguard-rules.pro` 與 `.gitignore`**：Release 啟用 `isMinifyEnabled = true` 與 `isShrinkResources = true`；加入可選用 `keystore.properties` 或環境變數簽章載入；強化 R8 規則；根目錄 `.gitignore` 加入 `keystore.properties`。
10. **自動化腳本與單元／整合測試**：新增 [scripts/setup-play-upload-key.ps1](scripts/setup-play-upload-key.ps1) 與 [scripts/build-play-release.ps1](scripts/build-play-release.ps1)；擴充 `TargetValidatorTest`、`JsonClassroomParserAndRepositoryTest`、`ImageWireTest`、`TcpImageBroadcastServiceTest` 及新增 `SenderViewModelImportLimitTest`（共 24 項測試）。

### Workstream C & Google Play 上架視覺素材（已完成實作、預覽與截圖）
1. **`SenderApp.kt`**：移除未使用 `import android.net.Uri`；以 `handledShareNavTick` 串接 `uiState.navigateToBroadcastTick` 自動切換至 `SenderTab.Broadcast`；調整無障礙朗讀與頂部列顏色。
2. **Adaptive Icon**：新增 `res/mipmap-anydpi-v26/ic_launcher.xml`、`ic_launcher_round.xml` 及 `res/drawable/ic_launcher_background.xml`、`ic_launcher_foreground.xml`、`ic_launcher_monochrome.xml`（保留 `mipmap-xxxhdpi` PNG 備援）。
3. **深色模式與無障礙**：於 `Theme.kt` 導入 `BroadcastPalette` 與 `LocalBroadcastPalette` `CompositionLocal`，全面校準淺／深色高對比狀態色票、警告條與發送／儲存按鈕；優化 `BroadcastScreen.kt`、`ClassroomsScreen.kt`（改為 `LazyVerticalGrid` 平板自適應雙欄網格）、`AboutScreen.kt` 的觸控面積與 TalkBack 語意；全清單與預覽持續隱藏教室 IP。
4. **`@Preview` 覆蓋**：於 `BroadcastScreen.kt`、`ClassroomsScreen.kt`、`AboutScreen.kt` 補齊手機直向（淺／深色）與平板寬螢幕 `@Preview`（共 9 組，僅使用靜態假資料且無 `Bitmap`）。
5. **Google Play 商店素材與截圖**：
   - 高解析圖示：[docs/play-store/icon_512x512.png](docs/play-store/icon_512x512.png)（`512×512`，32-bit RGBA 滿版不透明正方形，`114,086` bytes）
   - 置頂大圖：[docs/play-store/feature_graphic_1024x500.png](docs/play-store/feature_graphic_1024x500.png)（`1024×500`，24-bit RGB 無 Alpha，`280,389` bytes）
   - 手機截圖（`pixel_7_-_api_36_0`，`1080×2400`）：[phone_01_broadcast.png](docs/play-store/screenshots/phone_01_broadcast.png)、[phone_02_classrooms.png](docs/play-store/screenshots/phone_02_classrooms.png)、[phone_03_about.png](docs/play-store/screenshots/phone_03_about.png)、[phone_04_broadcast_dark.png](docs/play-store/screenshots/phone_04_broadcast_dark.png)
   - 平板／摺疊機截圖（`pixel_9_pro_fold_-_api_36_1` 展開模式，`2152×2076`）：[tablet_01_broadcast.png](docs/play-store/screenshots/tablet_01_broadcast.png)、[tablet_02_classrooms.png](docs/play-store/screenshots/tablet_02_classrooms.png)

---

## 2. 本機工具鏈與驗證現況

- **本機工具鏈**：
  - JDK：OpenJDK `21.0.8`（`C:\Program Files\Android\openjdk\jdk-21.0.8`）
  - Android SDK：`C:\Program Files (x86)\Android\android-sdk`（`local.properties` 已設定）
  - Android CLI：`1.1.16919734`（`C:\Users\tseng\AppData\AndroidCLI\android.exe`）
  - 本機 AVD：`pixel_7_-_api_36_0`、`pixel_9_pro_fold_-_api_36_1`
  - Gradle / AGP / Kotlin：Gradle `9.4.1`、AGP `9.2.1`（內建 Kotlin，勿套用 `org.jetbrains.kotlin.android`）、Kotlin `2.2.10`、Compose BOM `2026.02.01`
- **中文路徑／編碼設定**（已於 `android/gradle.properties`）：`android.overridePathCheck=true` 與 `org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=COMPAT`。
- **建置與測試驗證結果**：
  - 單元測試與 Lint：`.\scripts\build-play-release.ps1` 與本機編譯已通過 24 / 24 單元測試及 `lintVitalRelease` / `lintDebug`。
  - 已簽章 Release 產物（本機已透過 `scripts/setup-play-upload-key.ps1` 建立專案外 Upload Key 並產出已簽章版，通過 R8 `proguard.map`、16 KB 對齊檢查、`jarsigner` 與 `apksigner` 驗證）：
    - 已簽章 Release AAB：`android/app/build/outputs/bundle/release/app-release.aab`（`3,907,571` bytes / 約 `3.73 MB`）
    - 已簽章 Release APK：`android/app/build/outputs/apk/release/app-release.apk`（`1,655,699` bytes / 約 `1.58 MB`）
  - **模擬器實測已簽章 R8 Release APK（零閃退）**：
    - `pixel_7_-_api_36_0`：實測保留字 `__temporary__` 拒絕、3 筆示範教室（RFC 5737 `192.0.2.x`）匯入與隱藏 IP、`ACTION_SEND` 自動切頁、UDP 發送逾時結算與深／淺色組態切換；`adb logcat -d` 檢查 `44,643` 行，**零** `FATAL EXCEPTION`、**零** `SerializationException` / `NoSuchMethodError`。
    - `pixel_9_pro_fold_-_api_36_1`（展開狀態）：實測 `NavigationRail` 與雙欄廣播／網格教室管理、3 筆示範教室與 UDP 發送狀態顯示；`adb logcat -d` 檢查 `22,353` 行，**零** `FATAL EXCEPTION` 或 R8 異常。

---

## 3. 待辦與後續步驟（使用者手動於外部／Play Console 執行）

詳細操作教學與表單填答對照請參閱 [docs/google_play_release_checklist.md](docs/google_play_release_checklist.md) 與 [docs/phase1_release_and_maintenance.md](docs/phase1_release_and_maintenance.md)：

1. **部署隱私權政策至公開 GitHub Pages**：
   - [docs/privacy-policy.html](docs/privacy-policy.html) 已填入公開聯絡信箱 `dev.tseng@gmail.com`，可直接複製為 `index.html`。
   - 因本儲存庫目前為私人（Private）儲存庫，請將該 `index.html` 發佈至一個公開 GitHub Pages 儲存庫（或學校公開網頁），並先以無痕視窗確認網址可公開存取。
2. **Play Console（`dev.tseng@gmail.com`）建立應用程式與上傳資料**：
   - 登入 Google Play Console 帳戶 `dev.tseng@gmail.com`，上傳 `android/app/build/outputs/bundle/release/app-release.aab` 至「封閉測試（Closed Testing）」軌道。
   - 填入隱私權政策網址、商店聯絡信箱 `dev.tseng@gmail.com`、商店素材（[icon_512x512.png](docs/play-store/icon_512x512.png)、[feature_graphic_1024x500.png](docs/play-store/feature_graphic_1024x500.png) 及 `docs/play-store/screenshots/*.png`）、App Content 與 Data Safety 表單（參考 `docs/google_play_release_checklist.md` 第三節）。
3. **完成個人開發者帳號強制門檻**：
   - 邀請至少 12 位以上測試人員加入封閉測試並連續維持加入狀態 14 天，期間建議與教室 Windows `BroadcastReceiver.exe` 在校內 Wi-Fi／跨 VLAN 環境完成實機互通測試，滿 14 天後申請正式版（Production）發佈。
4. **資料安全提醒**：
   - 切勿將真實教室 `.xlsx`、`classrooms.json`、`*.bak`、`local.properties` 或簽章金鑰（`keystore.properties`、`*.keystore`、`*.jks`）納入版本控制（`.gitignore` 已預設排除）。
