# 教室無聲廣播 Android 發送端（BroadcastSender）建置完成紀錄

已依核准規劃在 `android/` 目錄完成精簡單一模組 Android 發送端專案（`tw.edu.hhvs.classroombroadcast.sender`），對齊 Windows 發送端 1.6.1 通訊協定與操作流程，並已通過全部單元與回送整合測試及 Debug APK 打包。

---

## 完成項目總覽

### 1. Android 專案與工具鏈配置
- **建置設定**：[settings.gradle.kts](../android/settings.gradle.kts)、[libs.versions.toml](../android/gradle/libs.versions.toml)、[app/build.gradle.kts](../android/app/build.gradle.kts)（AGP `9.2.1`、Gradle `9.4.1`、Kotlin `2.2.10`、Compose BOM `2026.02.01`、`minSdk 26`、`targetSdk 36`、`compileSdk 36.1`）。
- **中文路徑與編碼適配**：[gradle.properties](../android/gradle.properties) 加上 `android.overridePathCheck=true` 與 `-Dfile.encoding=COMPAT`，確保在繁體中文 Windows 環境下編譯與 Gradle Test Worker 皆正常執行。
- **系統整合**：[AndroidManifest.xml](../android/app/src/main/AndroidManifest.xml) 宣告 `INTERNET`、`ACCESS_NETWORK_STATE`、`FileProvider`（拍照暫存）與 `ACTION_SEND`（接收從相簿或其他 App 分享的圖片／文字），並沿用 Windows 版的發送端圖示（`sender-256.png`）。

### 2. 通訊協定與網路傳輸（100% 相容 Windows 1.4.1 / 1.6.1）
- [Packets.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/protocol/Packets.kt)：精準對應 PascalCase JSON 欄位（`MessageId`、`Content`、`DurationSeconds`、`Timestamp`、`ClientId`、`Status`、`ErrorMessage`）、UTF-8 無轉義編碼、1,400 bytes 上限與 `QUEUED` / `QUEUE_FULL` 狀態解析。
- [ImageWire.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/protocol/ImageWire.kt)：實作 `CBI1`（請求）與 `CBA1`（ACK）Big-Endian 二進位框架（≤ 512 KiB、TCP 55000）。
- [UdpBroadcastService.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/network/UdpBroadcastService.kt)：單一 `DatagramSocket(0)` 對稱式單播發送與背景原路收取 ACK，支援跨 VLAN 狀態檢測防火牆、只重試未確認目標、提早結束與取消等待。
- [TcpImageBroadcastService.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/network/TcpImageBroadcastService.kt)：最多 6 併發 TCP 55000 worker，重試任務排在首次嘗試目標之後，完整回報 `Displayed` / `Queued` / `QueueFull` / `ImageRejected` / `ImageDisplayFailed` / `Unconfirmed` / `Cancelled`。

### 3. 資料管理、零依賴匯入與附圖壓縮
- [ClassroomTarget.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/model/ClassroomTarget.kt) 與 [TargetValidator.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/TargetValidator.kt)：10 種傳送狀態、標準 IPv4 單播位址驗證、臨時目標衝突檢查與附圖同 IP 去重檢查。
- [XlsxClassroomParser.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/XlsxClassroomParser.kt)：純 Kotlin `ZipInputStream` + 安全 XML 解析（無第三方龐大套件、防護 DTD/XXE、拒絕公式 `<f>`、驗證 5 個欄名與最多 1,000 筆）。
- [JsonClassroomParser.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/JsonClassroomParser.kt) 與 [ClassroomRepository.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/ClassroomRepository.kt)：相容 Windows `classrooms.json`（含 UTF-8 BOM 與額外欄位保留）、原子寫入、整批匯入自動建立 `.bak` 備份、損壞設定檔不覆蓋保護。
- [ImageAttachmentProcessor.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/ImageAttachmentProcessor.kt)：支援相簿選圖、相機拍照與外部 App 分享圖片，符合規格的 JPEG/PNG 原檔直傳，超限圖片自動依 EXIF 轉正並階梯縮圖壓縮至 ≤ 1600 px、≤ 512 KiB。

### 4. Jetpack Compose Material 3 介面
- [SenderViewModel.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/SenderViewModel.kt) 與 [SenderApp.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/SenderApp.kt)：管理發送狀態（旋轉螢幕不中斷）、Wi-Fi／區網偵測提示、手機底部導覽列與平板側邊 `NavigationRail` 自適應切換。
- [BroadcastScreen.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/screens/BroadcastScreen.kt)：手機直向單欄／平板寬螢幕雙欄，含可搜尋教室勾選 BottomSheet（全選／全不選／反選）、臨時 IPv4、進階設定、附圖雙指縮放預覽與高對比結果列表（隱藏 IP）。
- [ClassroomsScreen.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/screens/ClassroomsScreen.kt)：支援 `.xlsx` 與 `classrooms.json` 匯入確認、行內編輯教室名稱（草稿保護與儲存／還原）、手動新增與刪除教室（主清單隱藏 IP）。
- [AboutScreen.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/screens/AboutScreen.kt)：版本資訊、操作指南、匯入格式與「國立新化高工 資訊科」署名。

---

## 驗證結果

執行指令：
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
```

### 自動化測試（16 / 16 全部通過）

| 測試套件 | 測試數 | 失敗 | 耗時 | 驗證重點 |
| --- | :---: | :---: | :---: | --- |
| [PacketCodecTest.kt](../android/app/src/test/java/tw/edu/hhvs/classroombroadcast/sender/protocol/PacketCodecTest.kt) | 4 | 0 | 0.006s | PascalCase JSON、UTF-8 中文無轉義、未知欄位忽略、邊界驗證 |
| [ImageWireTest.kt](../android/app/src/test/java/tw/edu/hhvs/classroombroadcast/sender/protocol/ImageWireTest.kt) | 2 | 0 | 0.002s | `CBI1` / `CBA1` Big-Endian 框架編解碼、壞標頭與超長圖檔拒絕 |
| [TargetValidatorTest.kt](../android/app/src/test/java/tw/edu/hhvs/classroombroadcast/sender/data/TargetValidatorTest.kt) | 3 | 0 | 0.002s | 嚴格 IPv4 單播檢查、臨時目標重複檢查、附圖同 IP 衝突檢查 |
| [XlsxClassroomParserTest.kt](../android/app/src/test/java/tw/edu/hhvs/classroombroadcast/sender/data/XlsxClassroomParserTest.kt) | 2 | 0 | 0.081s | `sharedStrings`、`inlineStr`、布林/數值、拒絕公式 `<f>` 與重複 IP:Port |
| [JsonClassroomParserAndRepositoryTest.kt](../android/app/src/test/java/tw/edu/hhvs/classroombroadcast/sender/data/JsonClassroomParserAndRepositoryTest.kt) | 2 | 0 | 0.085s | UTF-8 BOM 解析、額外欄位保留、`.bak` 備份、損壞檔不覆蓋 |
| [UdpBroadcastServiceTest.kt](../android/app/src/test/java/tw/edu/hhvs/classroombroadcast/sender/network/UdpBroadcastServiceTest.kt) | 2 | 0 | 0.529s | 本機回送對稱 UDP Socket、`Displayed`/`Queued`/`Unconfirmed`、只重試未確認與中途取消 |
| [TcpImageBroadcastServiceTest.kt](../android/app/src/test/java/tw/edu/hhvs/classroombroadcast/sender/network/TcpImageBroadcastServiceTest.kt) | 1 | 0 | 0.046s | 本機回送 TCP `CBI1`/`CBA1` 傳送、自動重試、`Displayed` 與 `ImageRejected` |

### APK 建置產物
- 已成功產出可安裝的 Debug APK：`android/app/build/outputs/apk/debug/app-debug.apk`（18.3 MB），Kotlin 編譯零錯誤、零警告。

---

## 實機與 Windows 接收端互通測試指引

1. **安裝至 Android 手機**：將 `android/app/build/outputs/apk/debug/app-debug.apk` 傳到手機安裝，或接上 USB 偵錯後執行：
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r android\app\build\outputs\apk\debug\app-debug.apk
   ```
2. **與 Windows 接收端互通**：確認手機與執行 `BroadcastReceiver.exe` 的 Windows 電腦位於可互通的 Wi-Fi／校內網段，於 App 勾選「臨時指定電腦」輸入該電腦 IPv4，分別測試純文字廣播與相簿／拍照附圖廣播。
3. **匯入現有教室清單**：將 Windows 端既有的 `.xlsx` 或 `classrooms.json` 複製到手機，在「教室管理 → 匯入 .xlsx / JSON」匯入驗證。
