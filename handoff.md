# 交接紀錄（Handoff）— 教室無聲廣播 Android 發送端

- **最後更新時間**：2026-11-30
- **專案目錄**：`d:\tseng\AntigraviryProject\教室無聲廣播-android`
- **Git 狀態**：分支 `main`，已推送至私有遠端儲存庫 `https://github.com/chiangyih/ClassroomBroadcast-Android`（截至 `e8232f5`，涵蓋發送端完整程式碼、單元／回送測試、`README.md`、`docs/` 規劃與完成報告及本交接檔）
- **對應參考專案**：`ClassroomBroadcast/`（已自 `https://github.com/chiangyih/ClassroomBroadcast` clone 至本機供對照；已透過根目錄 `.gitignore` 的 `/ClassroomBroadcast/` 排除於本 repo 追蹤之外）

---

## 1. 目前完成狀態

已完成 **Android 發送端 App（`BroadcastSender`）第一版實作、自動化測試與 Debug APK 建置**，與既有 Windows 發送端 1.6.1 / 接收端 1.4.1 通訊協定完全相容。

### 已確認的需求與架構決策
1. **專案結構**：精簡單一模組 Android Gradle 專案，位於 `android/`（模組 `:app`），套件名稱 `tw.edu.hhvs.classroombroadcast.sender`。
2. **功能範圍（對齊 Windows 1.6.1）**：
   - 純文字廣播：UDP 55000 對稱式單播、原 Socket 收取 ACK、僅重試未確認目標、提早結束與取消等待。
   - 附圖廣播：TCP 55000（`CBI1`/`CBA1`）、相簿選圖、相機拍照、支援從其他 App 分享圖片／文字（`ACTION_SEND`）、依 EXIF 自動轉正與縮圖壓縮至 ≤ 512 KiB / ≤ 1600×1600 px、雙指縮放預覽。
   - 臨時指定電腦（IPv4 單播、Port 55000，開始發送後自動清除並取消勾選）。
   - 進階設定（重送次數上限 `0–20` 預設 `3`、逾時等待 `100–60000 ms` 預設 `1500`、舊版接收端停留秒數 `3–3600` 預設 `15`，持久化於 `SharedPreferences`）。
3. **教室清單管理（行動端彈性）**：
   - 支援匯入 Windows 版 `.xlsx` 與 `classrooms.json`（保留額外欄位、支援 UTF-8 BOM、匯入取代前自動建立 `.bak` 備份、損壞設定檔不覆蓋）。
   - 支援在 App 內編輯教室名稱（草稿保護＋還原／儲存）、手動新增與刪除教室。
   - **隱私規範**：主畫面、搜尋彈窗與教室管理列表均隱藏 IP 位址（比照 Windows 1.4.1）。
4. **版面與系統版本**：手機直向優先，同時自適應平板寬螢幕（`≥ 600dp` 切換 `NavigationRail`、`≥ 840dp` 廣播頁切換左右雙欄）；`minSdk = 26`（Android 8.0+）、`targetSdk = 36`、`compileSdk = 36.1`。

---

## 2. 關鍵檔案索引

### 根目錄與文件（`docs/`）
- `.gitignore`：排除 `/ClassroomBroadcast/`、教室個資檔（`*.xlsx`、`classrooms.json`、`*.bak`）與建置／金鑰產物。
- `.gitattributes`：確保 `gradlew` 為 LF、`gradlew.bat` 為 CRLF。
- `README.md`：完整專案說明、功能特色、建置／測試／ADB 安裝步驟、`.xlsx` 與 `classrooms.json` 匯入格式及安全提醒。
- `docs/implementation_plan.md`：完整技術實作規劃書與系統架構圖。
- `docs/walkthrough.md`：建置完成報告、16 項自動化測試數據與實機互通測試指引。
- `handoff.md`：本交接文件。

### Android 專案（`android/`）
- **建置設定**：`settings.gradle.kts`、`build.gradle.kts`、`gradle.properties`、`gradle/libs.versions.toml`、`app/build.gradle.kts`、`app/src/main/AndroidManifest.xml`
- **協定層（`protocol/`）**：
  - `Packets.kt`：`BroadcastPacket` / `AckPacket`（精準 PascalCase JSON 序列化）、`AckDetails`（`QUEUED` / `QUEUE_FULL`）、`PacketCodec`（1,400 bytes 上限、500 字上限、`yyyyMMdd-HHmmss-{8hex}` MessageId）。
  - `ImageWire.kt`：TCP 55000 `CBI1`（12-byte Big-Endian 標頭）與 `CBA1`（8-byte Big-Endian 標頭）編解碼。
- **網路傳輸層（`network/`）**：
  - `UdpBroadcastService.kt`：單一 `DatagramSocket(0)` 對稱收發迴圈與重試控制。
  - `TcpImageBroadcastService.kt`：最多 6 併發 TCP worker、失敗重試排至首次嘗試目標後方（對齊 Windows 1.6.1 順序）。
- **資料與媒體層（`model/` & `data/`）**：
  - `ClassroomTarget.kt`：教室模型、10 種 `DeliveryStatus`、執行期狀態與 `BroadcastSettings`。
  - `TargetValidator.kt`：嚴格 IPv4 單播位址驗證（禁前導零、`0/8`、`224/4+`）、臨時目標衝突與附圖同 IP 檢查。
  - `XlsxClassroomParser.kt`：零外部套件 `.xlsx` 解析（`ZipInputStream` + 安全 XML 解析、防護 DTD/XXE、拒收公式 `<f>`、最多 1,000 筆）。
  - `JsonClassroomParser.kt`：相容 Windows `classrooms.json` 讀寫與未知欄位保留。
  - `ClassroomRepository.kt`：`filesDir/classrooms.json` 原子寫入與 `.bak` 備份。
  - `SenderPreferences.kt`：`SharedPreferences` 儲存進階設定。
  - `ImageAttachmentProcessor.kt`：相簿／拍照／分享圖片讀取、EXIF 轉向修正與階梯壓縮至 ≤ 512 KiB。
- **介面層（`ui/` & `MainActivity.kt`）**：
  - `MainActivity.kt`：註冊 `PickVisualMedia`、`TakePicture`（`FileProvider`）、`OpenDocument` 及處理 `ACTION_SEND` Intent。
  - `SenderViewModel.kt`：管理 `SenderUiState`、`viewModelScope` 發送協程與 Wi-Fi／區網連線偵測。
  - `SenderApp.kt`、`ui/theme/Theme.kt`、`ui/screens/BroadcastScreen.kt`、`ClassroomsScreen.kt`、`AboutScreen.kt`。

---

## 3. 本機建置環境與踩坑紀錄（重要）

- **本機工具鏈**：
  - JDK：Android Studio 2026.2.2 內建 JBR OpenJDK 25（`C:\Program Files\Android\Android Studio\jbr`）
  - Android SDK：`C:\Users\tseng\AppData\Local\Android\Sdk`（已安裝平台為 `android-36.1`，Build Tools `36.1.0`）
  - Gradle / AGP / Kotlin：Gradle `9.4.1`、AGP `9.2.1`（內建 Kotlin，勿額外套用 `org.jetbrains.kotlin.android`）、Kotlin `2.2.10`、Compose BOM `2026.02.01`
- **中文路徑兩個關鍵設定**（已寫入 `android/gradle.properties`）：
  1. `android.overridePathCheck=true`：略過 AGP 對非 ASCII 路徑（`教室無聲廣播-android`）的阻擋檢查。
  2. `org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=COMPAT`：修正 JDK 25 在繁體中文 Windows 上，Gradle daemon 寫出 UTF-8 `@argfile` 而 `java.exe` 測試 worker 以系統編碼（MS950）讀取導致 `ClassNotFoundException` 的問題。
- **Git `.gitignore` 注意事項**：Windows NTFS 大小寫不敏感，排除 Windows 參考目錄必須寫成錨定路徑 `/ClassroomBroadcast/`，不可寫成 `ClassroomBroadcast/`，否則會誤擋 Kotlin package 目錄 `.../classroombroadcast/...`。

### 建置與測試指令
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
```

---

## 4. 已完成驗證與建置產物

- **自動化測試**：`.\gradlew.bat testDebugUnitTest` **16 / 16 全部通過**（0 失敗、0 錯誤）：
  - `PacketCodecTest`（4）、`ImageWireTest`（2）、`TargetValidatorTest`（3）、`XlsxClassroomParserTest`（2）、`JsonClassroomParserAndRepositoryTest`（2）、`UdpBroadcastServiceTest`（2，本機回送對稱 UDP Socket）、`TcpImageBroadcastServiceTest`（1，本機回送 TCP `CBI1`/`CBA1`）。
- **APK 產物**：`android/app/build/outputs/apk/debug/app-debug.apk`（18.3 MB，Kotlin 編譯零錯誤、零警告）。

---

## 5. 待辦與建議後續步驟

1. **實機／模擬器與 Windows `BroadcastReceiver.exe` 實測互通**（尚未執行，本機目前無連接裝置與 AVD）：
   - 安裝 Debug APK 至 Android 實機：
     ```powershell
     & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r android\app\build\outputs\apk\debug\app-debug.apk
     ```
   - 在同區網／校內跨 VLAN 環境實測：
     - 純文字 UDP 55000 廣播與對稱 ACK 狀態（`已確認：成功顯示`、`已排隊，尚未顯示`、`佇列已滿，未接受`、`未確認 (逾時)`）。
     - 附圖 TCP 55000 廣播（測試相簿高畫素直拍照片 EXIF 轉正與自動壓縮至 ≤ 512 KiB、拍照附圖、從相簿或通訊軟體直接「分享」圖片至此 App）。
     - 實際 `.xlsx`（如 Windows 端 36 間教室檔案）與 `classrooms.json` 匯入、編輯名稱、新增／刪除教室後重啟 App 持久化驗證。
2. **Release 封裝與發佈準備（視需要）**：
   - 設定 Release signingConfig，驗證 `isMinifyEnabled = true` 搭配 `proguard-rules.pro` 下的序列化與執行無誤。
3. **資料安全提醒**：
   - 遠端儲存庫為私有（`https://github.com/chiangyih/ClassroomBroadcast-Android`），後續開發仍切勿將真實教室 `.xlsx` / `classrooms.json` 或簽章金鑰（`*.keystore` / `*.jks`）納入版本控制。
4. **後續階段（視需要）**：
   - 若未來要開發 Android 接收端，可直接參考 `android/.../protocol/`（`Packets.kt`、`ImageWire.kt`）與 `ClassroomBroadcast/BroadcastReceiver/`。
