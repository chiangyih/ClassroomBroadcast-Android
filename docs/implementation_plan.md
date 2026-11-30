# 教室無聲廣播 Android 發送端（BroadcastSender）實作規劃

## Goal Description

在目前工作區建立一個精簡的單一模組 Android 發送端專案（Kotlin + Jetpack Compose + Material 3），完整對齊既有的 Windows 發送端 1.6.1（`chiangyih/ClassroomBroadcast` 之 `BroadcastSender`），並與現有教室 Windows 接收端（`BroadcastReceiver` 1.4.1 與舊版接收端）在網路協定層 **100% 互通**。

核心目標：
- **協定相容**：純文字透過對稱式 UDP 55000 單播（UTF-8 JSON，≤ 1,400 bytes）並原 Socket 接收 ACK；附圖透過明文 TCP 55000（`CBI1` / `CBA1` 二進位封包框架，單張 JPEG/PNG ≤ 512 KiB、≤ 1600×1600 px，最多 6 併發與後置重試佇列）。
- **教室清單彈性管理**：相容匯入 Windows 版的 `.xlsx` 與 `classrooms.json`（保留既有 `.bak` 備份保護與驗證規則），同時支援在 App 內編輯名稱、新增及刪除單筆教室，主畫面與清單維持隱藏 IP。
- **行動裝置最佳化**：手機直向優先並自適應平板寬螢幕（`minSdk 26` / `targetSdk 36`），支援系統相簿選圖、相機拍照、從其他 App 分享圖片進入發送頁，以及自動依 EXIF 旋轉並壓縮至 512 KiB 以內。

---

## User Review Required

> [!IMPORTANT]
> 開始建置前確認之命名與環境配置：
> 1. **專案目錄與套件識別碼**：
>    - Android Gradle 專案建立於 `android/`（單一 `:app` 模組）。
>    - `applicationId` / `namespace` 為 `tw.edu.hhvs.classroombroadcast.sender`（對應 Windows 說明頁署名「國立新化高工 資訊科」）。
> 2. **建置工具鏈**：
>    - 對齊本機 Android Studio 2026.2.2（內建 OpenJDK 25）、Android SDK Platform `36.1`、Build Tools `36.1.0` 與 Gradle `9.4.1` / AGP `9.2.1` / Kotlin `2.2.10` / Compose BOM `2026.02.01`。
>    - 沿用 Windows 版 `assets/icons/sender-256.png` 作為 Android App 圖示。

---

## System Architecture

```mermaid
flowchart TB
    subgraph UI["Jetpack Compose UI (Material 3)"]
        B["廣播發送頁\n(目標選擇 / 訊息與附圖 / 即時結果)"]
        M["教室管理頁\n(匯入 .xlsx & JSON / 編輯名稱 / 增刪)"]
        A["說明與版本頁"]
    end

    VM["SenderViewModel\n(StateFlow + viewModelScope)"]

    subgraph Data["Data & Media Layer"]
        Repo["ClassroomRepository\n(classrooms.json 原子寫入 + .bak)"]
        Xlsx["XlsxClassroomParser\n(ZipInputStream + XML)"]
        Json["JsonClassroomParser\n(相容 Windows classrooms.json)"]
        Img["ImageAttachmentProcessor\n(EXIF 修正 + 縮圖壓縮 ≤ 512 KiB)"]
        Pref["SenderPreferences\n(重試/逾時/停留秒數)"]
    end

    subgraph Net["Network & Protocol Layer (Wire-Compatible)"]
        Proto["Packets & ImageWire\n(PascalCase JSON / CBI1 / CBA1)"]
        UDP["UdpBroadcastService\n(單一 DatagramSocket 對稱收發)"]
        TCP["TcpImageBroadcastService\n(TCP 55000 / 6 Worker FIFO 重試)"]
    end

    B & M & A --> VM
    VM --> Repo & Xlsx & Json & Img & Pref
    VM --> UDP & TCP
    UDP & TCP --> Proto
```

---

## Proposed Changes

### 1. Android 專案骨架與 Gradle 設定（`android/`）

- [settings.gradle.kts](../android/settings.gradle.kts)
- [build.gradle.kts](../android/build.gradle.kts)
- [gradle.properties](../android/gradle.properties)
- [gradle/libs.versions.toml](../android/gradle/libs.versions.toml)
- [gradle/wrapper/gradle-wrapper.properties](../android/gradle/wrapper/gradle-wrapper.properties)
- [app/build.gradle.kts](../android/app/build.gradle.kts)
- [app/src/main/AndroidManifest.xml](../android/app/src/main/AndroidManifest.xml)
- [app/src/main/res/xml/file_paths.xml](../android/app/src/main/res/xml/file_paths.xml)

- 採用 AGP `9.2.1` + Gradle `9.4.1` + Kotlin `2.2.10` + Compose BOM `2026.02.01`，`minSdk = 26`、`targetSdk = 36`、`compileSdk = 36.1`。
- 依賴維持精簡，不引入龐大第三方 Excel 套件：
  - `androidx.compose.*`（Material 3、Material Icons Extended）
  - `androidx.activity:activity-compose`、`androidx.lifecycle:lifecycle-viewmodel-compose`、`lifecycle-runtime-compose`
  - `org.jetbrains.kotlinx:kotlinx-coroutines-android`、`kotlinx-serialization-json`
  - `androidx.exifinterface:exifinterface`（處理手機 JPEG EXIF 轉向）
  - 單元測試：`junit`、`kotlinx-coroutines-test`
- `AndroidManifest.xml` 宣告 `INTERNET`、`ACCESS_NETWORK_STATE`，註冊 `FileProvider`（供拍照輸出暫存檔）及 `ACTION_SEND`（`image/*`、`text/plain`）讓使用者可直接從相簿或其他 App 分享圖片／文字進發送端。

---

### 2. 通訊協定與網路傳輸層（`protocol/` & `network/`）

完全比照 Windows 版 `Shared/Packets.cs`、`Shared/ImageWire.cs`、`BroadcastSender/Services/UdpBroadcastService.cs` 與 `BroadcastSender/Services/TcpImageBroadcastService.cs`：

#### [Packets.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/protocol/Packets.kt)
- `@Serializable data class BroadcastPacket` 使用 `@SerialName("MessageId")`, `@SerialName("Content")`, `@SerialName("DurationSeconds")`, `@SerialName("Timestamp")` 精準對應 C# JSON 欄位名稱。
- `@Serializable data class AckPacket` 對應 `MessageId`, `ClientId`, `Status`, `ErrorMessage`, `Timestamp`。
- `AckDetails`（`QUEUED`、`QUEUE_FULL`）與 `PacketCodec`（`MaxBytes = 1400`、`ignoreUnknownKeys = true`、相同驗證規則與 `yyyyMMdd-HHmmss-{8hex}` MessageId 產生器）。

#### [ImageWire.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/protocol/ImageWire.kt)
- 常數：`PORT = 55000`、`MAX_IMAGE_BYTES = 512 * 1024`、`MAX_DIMENSION = 1600`、`MAX_METADATA_BYTES = 4096`、`INVALID_IMAGE`、`DISPLAY_FAILED`。
- 實作 `writeMessage(outputStream, packet, imageBytes)`（寫入 `"CBI1"` + Big-Endian `metadataLength` + Big-Endian `imageLength` + metadata + image）與 `readAck(inputStream)`（讀取 `"CBA1"` + Big-Endian `length` + JSON 並驗證）。

#### [UdpBroadcastService.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/network/UdpBroadcastService.kt)
- 建立單一 `DatagramSocket(0)`，啟動獨立 IO coroutine 持續監聽同一個 socket 收取 ACK，確保跨 VLAN 防火牆狀態檢測（Stateful Inspection）能原路放行回條。
- 依照 `(InetAddress, port)` 與 `messageId` 比對，即時回呼更新目標的 `DeliveryStatus`、`remoteClientId`、`lastAckTime`（`HH:mm:ss (X ms)`）。
- 執行 `0..maxRetries` 輪次，每輪僅重送仍為 `Sending` 的目標（每筆間隔 `2 ms`），並透過 `CompletableDeferred` 在全數確認時立即提前結束等待；逾時轉 `Unconfirmed`，取消轉 `Cancelled`。

#### [TcpImageBroadcastService.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/network/TcpImageBroadcastService.kt)
- 使用最多 `6` 個併發 worker coroutine 與共享 FIFO 佇列；失敗重試會排到所有尚未進行首次嘗試的目標**後方**，完整重現 Windows 1.6.1 的重試順序設計。
- 每次嘗試使用 `Socket()`（`tcpNoDelay = true`、connect timeout 與 `soTimeout` 皆受 `timeoutMs` 與協程取消控制），連線至目標 IP 的 TCP `55000`（`ImageWire.PORT`）。
- 完整對應 `Displayed`、`Queued`、`QueueFull`、`ImageDisplayFailed`、`ImageRejected`、`Unconfirmed`、`Cancelled`。

---

### 3. 資料模型、儲存、匯入與圖片處理（`model/` & `data/`）

#### [ClassroomTarget.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/model/ClassroomTarget.kt)
- 定義不可變狀態資料類別 `ClassroomTarget`（含 `roomId`, `roomName`, `ipAddress`, `port`, `defaultSelected`, `extraFields`）與畫面執行期狀態 `TargetRuntimeState`、`DeliveryStatus`（10 種狀態與對齊 Windows SDD 的高對比配色與中文文案）、`BroadcastSettings`（預設 `maxRetries = 3`, `timeoutMs = 1500`, `durationSeconds = 15`）。

#### [TargetValidator.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/TargetValidator.kt)
- 嚴格 IPv4 單播位址驗證（四組 `0..255`、禁止前導零、禁止 `0/8` 及 `224/4` 以上多播／廣播，對齊 Windows `TemporaryTarget.cs`）。
- 教室名稱驗證（非空白、1–100 字元、無控制字元）、`RoomId` 驗證、Port `1..65535`、臨時目標重複檢查與附圖同 IP 去重檢查。

#### [XlsxClassroomParser.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/XlsxClassroomParser.kt)
- 零第三方套件實作，移植 Windows `XlsxImportService.cs` 的精簡 `.xlsx` 解析與安全防護：
  - 限制檔案 ≤ 10 MB、解壓 XML 總大小 ≤ 20 MB、項目 ≤ 1,000、禁止 XML DTD / XXE。
  - 解析 `xl/workbook.xml` → `xl/_rels/workbook.xml.rels` → 第一個 worksheet 與 `xl/sharedStrings.xml`。
  - 拒絕含公式 `<f>` 的儲存格、檢查五個必要欄名（`RoomId`, `RoomName`, `IpAddress`, `Port`, `DefaultSelected`），最多 1,000 筆並檢查 ID 與 `IP:Port` 不可重複。

#### [JsonClassroomParser.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/JsonClassroomParser.kt)
- 解析 Windows 版 `classrooms.json`（自動處理 UTF-8 BOM、保留 `extraFields`、套用與 Excel 相同的完整欄位與唯一性驗證）。

#### [ClassroomRepository.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/ClassroomRepository.kt)
- 以與 Windows 相容的 JSON 格式讀寫 `filesDir/classrooms.json`：
  - 寫入採用暫存檔 + fsync + 原子覆蓋。
  - 整批匯入替換前自動建立 `.bak` 備份檔；若原檔損壞會保留原檔並回報錯誤提示匯入。
  - 提供單筆新增、單筆刪除、批次儲存名稱與整批匯入替換操作。

#### [ImageAttachmentProcessor.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/data/ImageAttachmentProcessor.kt)
- 從 `ContentResolver` `Uri`（相簿選圖、拍照、系統分享）讀取圖片：
  - 若原始檔案即為 JPEG/PNG、大小 ≤ 512 KiB 且原始寬高（含 EXIF 方向確認）≤ 1600×1600，直接沿用原檔位元組，並產出已校正 EXIF 方向的預覽 `Bitmap`。
  - 若超過限制（如手機高畫素照片或 WebP/HEIC），先以 `inJustDecodeBounds` + `inSampleSize` 安全降採樣載入、套用 EXIF 旋轉、等比縮放至長邊 ≤ 1600 px，並依 Windows `ClipboardImageEncoder.cs` 的壓縮策略（PNG 優先或 JPEG 階梯 `(1600,86) -> (1600,72) -> (1200,78) -> (960,75) -> (800,75) -> (640,70)`）壓縮至 ≤ 512 KiB。

---

### 4. ViewModel 與 Jetpack Compose UI（`ui/`）

#### [SenderViewModel.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/SenderViewModel.kt)
- 以單一不可變 `SenderUiState` 管理所有狀態：教室清單、勾選集合、臨時目標、搜尋關鍵字、結果篩選（`All` / `Selected` / `LastRound` / `Issues`）、廣播文字、附圖狀態、進行中的發送 `Job`（螢幕旋轉不中斷）、名稱編輯草稿與未儲存變更檢查。
- 檢查目前裝置 Wi-Fi / 區網連線狀態，在未連網時於發送頁頂部顯示提示條。

#### [ui/theme/Theme.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/theme/Theme.kt)
- Material 3 淺色／深色主題，保留與 Windows SDD 一致的高對比狀態色票（軟綠 `#D4EDDA/#155724`、金黃 `#FFF3CD/#856404`、珊瑚紅 `#F8D7DA/#721C24`、中性灰 `#E2E3E5/#5A626A`、主按鈕 `#FFD166/#155724`）。

#### [ui/SenderApp.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/SenderApp.kt)
- 主框架：手機使用底部 `NavigationBar`、平板寬螢幕（≥ 600dp）使用 `NavigationRail`，含三個分頁：`廣播發送`、`教室管理`、`說明與版本`。
- 發送中鎖定目標選擇、教室管理操作與進階設定（比照 Windows 行為）。

#### [ui/screens/BroadcastScreen.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/screens/BroadcastScreen.kt)
- 手機直向單欄滾動，平板寬螢幕（≥ 840dp）自動切為左右雙欄（左：對象與訊息撰寫；右：即時回覆結果）。
- **發送對象卡**：摘要顯示「目前目標：N（含臨時 1）」、「選擇教室」彈出可搜尋的 `ModalBottomSheet`（內含全選／全不選／反選與即時搜尋）、「臨時指定電腦」核取方塊與 IPv4 輸入（開始發送後自動清除並取消勾選）、右上角「進階設定」開啟設定對話框。
- **廣播訊息與附圖卡**：多行輸入框（500 字上限與即時位元組計數）、相簿選圖／拍照／移除按鈕、縮圖點擊放大預覽對話框、大面積高對比「立即發送廣播／發送附圖廣播」與「停止等待」按鈕。
- **回覆結果區**：即時統計摘要列、狀態篩選 `FilterChip`（所有目標／目前勾選／最近一次發送／未確認／失敗）、狀態提示語，以及每間教室的卡片列（勾選框或「本輪」標記、教室名稱、彩色狀態膠囊、嘗試次數、回應時間；**不顯示 IP**）。

#### [ui/screens/ClassroomsScreen.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/screens/ClassroomsScreen.kt)
- 頂部工具列：「匯入 .xlsx / JSON」按鈕（透過系統檔案選擇器選取 `.xlsx` 或 `.json`，先驗證並彈出確認對話框後取代）與「+ 新增教室」按鈕（開啟含 `RoomId`、`RoomName`、`IpAddress`、`Port`、`DefaultSelected` 驗證的表單對話框）。
- 可搜尋的教室名稱編輯列表（顯示 `RoomId`、可編輯 `RoomName` 與刪除按鈕；清單主畫面不顯示 IP）。
- 底部操作列：未儲存變更提示、「還原變更」與「儲存名稱」按鈕。

#### [ui/screens/AboutScreen.kt](../android/app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/ui/screens/AboutScreen.kt)
- 顯示 Android 發送端版本、對應 Windows 協定版本（UDP 55000 純文字 / TCP 55000 附圖）、操作指南、`.xlsx` / `classrooms.json` 格式說明，以及最下方署名「國立新化高工 資訊科」。

---

## Verification Plan

### Automated Tests

在 `android/` 目錄下設定 `JAVA_HOME` 與 `ANDROID_HOME` 後執行：

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

涵蓋單元與整合測試（位於 `android/app/src/test/...`）：
1. **`PacketCodecTest`**：驗證 JSON 欄位名稱為精準 PascalCase（`MessageId`、`Content`、`DurationSeconds`、`Timestamp`）、中文字元不轉義、1,400 bytes 上限與各項邊界檢查。
2. **`ImageWireTest`**：驗證 `CBI1` / `CBA1` 標頭、Big-Endian 長度編解碼與異常標頭／超長圖片拒絕。
3. **`TargetValidatorTest`**：驗證標準 IPv4 單播規則（拒絕前導零、`0.x.x.x`、`224.x.x.x`、`255.255.255.255`）、重複臨時目標檢查、教室名稱驗證。
4. **`XlsxClassroomParserTest`**：程式動態產生 `.xlsx` 測試檔，驗證 `sharedStrings`、`inlineStr`、`1/0/true/false`、拒絕公式 `<f>`、拒絕重複 `RoomId` 與 `IP:Port`。
5. **`JsonClassroomParserAndRepositoryTest`**：驗證含 UTF-8 BOM 的 Windows `classrooms.json` 解析、額外欄位保留、`.bak` 備份與損壞檔保護。
6. **`UdpBroadcastServiceTest`**：以本機 Loopback 模擬 `BroadcastReceiver` UDP，驗證單一 Socket 對稱收發、`Displayed` / `Queued` / `Unconfirmed`、僅重送未確認目標與中途取消轉 `Cancelled`。
7. **`TcpImageBroadcastServiceTest`**：以本機 Loopback 模擬 `BroadcastReceiver` TCP 附圖伺服器，驗證 `CBI1`/`CBA1` 完整往返、失敗重試、`Displayed` 與 `ImageRejected`。

### Manual Verification

建置完成產生 `android/app/build/outputs/apk/debug/app-debug.apk` 後，於實機或模擬器進行跨平台互通驗證：
1. **與 Windows 接收端實測互通**：在同區網（或校內跨 VLAN）Windows 電腦執行 `BroadcastReceiver.exe`，於 Android App 勾選「臨時指定電腦」輸入該 Windows IPv4，分別發送純文字訊息與附圖訊息（從相簿選高解析度照片測試自動壓縮），確認 Windows 置頂視窗正確顯示且 Android 即時顯示「已確認：成功顯示」與回應毫秒數。
2. **排隊與去重驗證**：在 Windows 接收端未按「我已閱讀」前連續發送第二則訊息，確認 Android 回報「已排隊，尚未顯示」。
3. **清單匯入與維護**：將既有的 `.xlsx` 或 Windows `classrooms.json` 傳到手機，透過「教室管理 → 匯入」確認筆數驗證、備份與重啟後資料保留；測試在 App 內新增／編輯名稱／刪除教室，確認主畫面與清單皆未暴露 IP。
