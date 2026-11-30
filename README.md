# 教室即時廣播通知系統 — Android 發送端

讓教師或管理人員從 Android 手機或平板發送文字或附圖通知，並由教室 Windows 電腦（`BroadcastReceiver`）以置頂視窗顯示。本 App 與既有的 Windows 版（[chiangyih/ClassroomBroadcast](https://github.com/chiangyih/ClassroomBroadcast) 發送端 1.6.1 / 接收端 1.4.1）網路協定完全相容。

## 主要功能

- **純文字即時廣播（UDP 55000）**
  - 採用對稱式 UDP 單播（UTF-8 JSON），整輪發送與重試維持單一動態來源埠接收 ACK，可穿透跨 VLAN 狀態檢測防火牆。
  - 僅針對尚未確認的目標自動重送（預設最多嘗試 4 次），全數確認後立即結束等待，並支援隨時「停止等待」。
- **附圖廣播（TCP 55000，`CBI1` / `CBA1`）**
  - 支援從系統相簿選圖、直接以相機拍照，或從其他 App 透過 Android「分享」功能直接帶入圖片／文字。
  - 符合規格（JPEG/PNG、≤ 512 KiB、≤ 1,600×1,600 px）的原檔直接傳送；超限圖片自動依 EXIF 轉正並階梯縮圖壓縮至規格內，發送前可點擊縮圖雙指縮放預覽。
  - 最多 6 條併發連線，失敗重試自動排至尚未首次嘗試目標的後方。
- **彈性教室清單管理**
  - 相容匯入 Windows 版的 Excel（`.xlsx`，零第三方大型套件解析）與 `classrooms.json`（支援 UTF-8 BOM、保留未知欄位）。
  - 整批匯入驗證通過並確認後才取代原清單，並自動建立 `.bak` 備份；若原有設定檔損壞則保留原檔不覆蓋。
  - 支援在 App 內編輯教室名稱（具未儲存草稿保護與還原）、手動新增及刪除單筆教室。
  - 主畫面、搜尋選單與教室管理列表均**隱藏 IP 位址**。
- **臨時指定電腦與進階設定**
  - 支援單輪臨時指定 IPv4 單播位址（Port 55000），開始發送後自動清除輸入並取消勾選，不寫入清單。
  - 可調整重送次數上限（`0–20`）、逾時等待（`100–60000 ms`）及舊版接收端停留秒數（`3–3600` 秒）。
- **手機與平板自適應介面**
  - Material 3 設計（支援淺色／深色模式與高對比狀態標籤），手機直向優先，平板寬螢幕自動切換側邊導覽列（`NavigationRail`）與左右雙欄配置。

## 系統與環境需求

- **執行裝置**：Android 8.0（API 26）以上之手機或平板，且須連線至可與教室電腦互通的校內 Wi-Fi／區網（跨網段須依環境設定路由與防火牆）。
- **開發建置環境**：
  - JDK 17 以上（本機可使用 Android Studio 內建 JBR）
  - Android SDK Platform `36.1` 與 Build Tools `36.1.0`
  - 專案使用 Gradle `9.4.1`、AGP `9.2.1`、Kotlin `2.2.10`、Jetpack Compose BOM `2026.02.01`

## 專案結構

```text
.
├── android/                                # Android 發送端專案（單一 :app 模組）
│   ├── app/src/main/java/tw/edu/hhvs/classroombroadcast/sender/
│   │   ├── MainActivity.kt                 # 入口、相簿／拍照／檔案選擇與 ACTION_SEND 處理
│   │   ├── model/                          # 教室目標、傳送狀態與設定模型
│   │   ├── protocol/                       # Packets.kt (JSON) 與 ImageWire.kt (CBI1/CBA1)
│   │   ├── network/                        # UdpBroadcastService 與 TcpImageBroadcastService
│   │   ├── data/                           # .xlsx / JSON 解析、原子儲存、驗證與圖片壓縮
│   │   └── ui/                             # SenderViewModel、Material 3 主題與三個主要頁面
│   └── app/src/test/                       # 單元測試與本機回送 UDP/TCP 整合測試
├── docs/
│   ├── implementation_plan.md              # 實作規劃書
│   └── walkthrough.md                      # 建置完成報告與測試驗證紀錄
├── handoff.md                              # 開發交接與踩坑紀錄
└── README.md
```

## 建置與自動化測試

在 Windows PowerShell 執行：

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
```

- **自動化測試**：涵蓋 JSON 封包編解碼、`CBI1`/`CBA1` 附圖協定、IPv4 驗證、`.xlsx`／`classrooms.json` 解析與備份保護，以及本機 Loopback UDP/TCP 收發與重試測試。
- **建置產物**：Debug APK 位於 `android/app/build/outputs/apk/debug/app-debug.apk`。
- **安裝至已連接之 Android 裝置**：
  ```powershell
  & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r android\app\build\outputs\apk\debug\app-debug.apk
  ```

> 若專案放置於含中文字元的 Windows 路徑，[android/gradle.properties](android/gradle.properties) 已內建 `android.overridePathCheck=true` 與 `-Dfile.encoding=COMPAT` 以確保編譯與測試執行正常。

## 教室清單匯入格式

首次使用可至「教室管理」匯入 `.xlsx` 或 Windows 端既有的 `classrooms.json`，亦可直接於 App 內新增教室。本專案不內建任何教室 IP。

### Excel（`.xlsx`）欄位範例

第一個工作表的第一列必須包含下列五個欄名（不可含公式，請先轉為值再存檔）：

| RoomId | RoomName | IpAddress | Port | DefaultSelected |
| --- | --- | --- | --- | --- |
| demo-01 | 測試教室 | 127.0.0.1 | 55000 | true |

- 每列代表一間教室，最多 **1,000 筆**。
- `RoomId` 與 `RoomName` 長度為 1–100 字元、不可全為空白或含控制字元。
- `IpAddress` 須為標準 IPv4 單播位址（禁止 `0.x.x.x`、多播 `224.0.0.0/4` 與廣播位址）；`Port` 範圍為 `1–65535`。
- `DefaultSelected` 填 `true` / `false`（亦可填 `1` / `0`）。
- `RoomId` 與 `IpAddress:Port` 組合均不可重複。

### Windows `classrooms.json`

可直接將 Windows 發送端使用的 `classrooms.json` 複製至手機並於「教室管理 → 匯入 .xlsx / JSON」匯入（支援 UTF-8 BOM 並保留額外自訂欄位）。

## 訊息行為與限制

- **狀態說明**：「已確認：成功顯示」僅代表接收端顯示流程成功，**不代表現場人員已閱讀**；「已排隊，尚未顯示」為接收當下的回覆，不會在後續自動更新；「佇列已滿，未接受」表示接收端等待佇列（最多 200 則）已滿。
- **字數與大小限制**：廣播文字最多 **500 個字元**，純文字 UDP 封包上限 **1,400 bytes**；附圖限單張 JPEG 或 PNG、上限 **512 KiB**、寬高各上限 **1,600 像素**，且**必須搭配文字**。
- **附圖目標限制**：附圖固定傳送至目標 IP 的 TCP `55000`，同一輪附圖發送不可同時勾選兩個相同 IP 的目標。
- **停止等待**：僅停止尚未確認目標的重送與等待，無法撤回接收端已顯示的通知。
- **網路與資料安全**：現行 UDP、TCP 通訊採明文傳輸且未驗證發送者身分，部署與使用前應確認校內網路信任邊界與防火牆規則，並僅傳送校內公開通知。請勿將含真實教室 IP 的 `.xlsx` 或 `classrooms.json` 提交至 Git 儲存庫（`.gitignore` 已預設排除）。

---

國立新化高工 資訊科
