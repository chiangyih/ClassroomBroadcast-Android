# Google Play 上架檢核清單（個人開發者帳號）

本文件針對 **個人開發者帳號（`dev.tseng@gmail.com`）** 搭配 **GitHub Pages 隱私權政策**，整理 `ClassroomBroadcast-Android`（`tw.edu.hhvs.classroombroadcast.sender`）上架 Google Play 的完整流程與可直接複製填寫的資料。

---

## 一、隱私權政策部署（GitHub Pages 注意事項）

本專案提供了靜態響應式雙語網頁 [docs/privacy-policy.html](privacy-policy.html)（已填入開發者公開聯絡信箱 `dev.tseng@gmail.com`）。

> [!IMPORTANT]
> 1. [docs/privacy-policy.html](privacy-policy.html) 已預設填入聯絡信箱 `dev.tseng@gmail.com`，可直接複製為 `index.html` 部署。
> 2. 由於 `chiangyih/ClassroomBroadcast-Android` 目前是**私人儲存庫（Private Repo）**，GitHub 免費方案無法對私人儲存庫啟用公開 GitHub Pages。
>    - **建議作法**：另外建立一個極簡的**公開**儲存庫（例如 `chiangyih/classroom-broadcast-privacy` 或 `chiangyih.github.io`），僅放入該 `index.html`（從 `docs/privacy-policy.html` 複製）並開啟 **Settings → Pages → Deploy from a branch**，即可取得永久公開網址（如 `https://chiangyih.github.io/classroom-broadcast-privacy/`），供 Google Play 無需登入直接抓取。

---

## 二、本機建立 Upload Key 與產出已簽章 AAB

### 1. 首次建立 Upload Key（金鑰與密碼僅留在本機）
在專案根目錄開啟 PowerShell 執行互動精靈：
```powershell
.\scripts\setup-play-upload-key.ps1
```
- 預設將 PKCS12 金鑰產生於專案目錄外的 `%USERPROFILE%\.android-keys\classroom-broadcast-upload.jks`。
- 自動寫入受 `.gitignore` 排除的 `android/keystore.properties`。
- **務必將 `.jks` 檔與密碼備份至離線加密位置**（遺失 Upload Key 須向 Play 團隊申請重設才能更新版本）。

### 2. 編譯並自動驗證 Release AAB（16 KB 對齊 + R8 Mapping + 簽章）
```powershell
.\scripts\build-play-release.ps1
```
腳本會自動執行：
- `testDebugUnitTest`（全數單元與回送整合測試）
- `lintVitalRelease`（Release 阻擋級檢查）
- `bundleRelease` 與 `assembleRelease`（R8 混淆＋資源縮減）
- 自動驗證 AAB 內含 `proguard.map`、64-bit `.so` 符合 `16 KB (0x4000)` 分頁對齊，並用 `jarsigner` 與 `apksigner` 驗證簽章。

正式上傳檔案位於：`android/app/build/outputs/bundle/release/app-release.aab`。

---

## 三、Google Play Console 填報內容對照

### 1. 應用程式內容（App Content）
| 項目 | 建議填寫值 | 說明 |
| --- | --- | --- |
| **隱私權政策（Privacy Policy）** | 公開 GitHub Pages 網址 | 請先在無痕視窗測試可直接開啟且非 404。 |
| **廣告（Ads）** | 否，不包含廣告 | App 無廣告 SDK。 |
| **應用程式存取權限（App Access）** | 所有功能無須特殊存取權即可使用 | 審核人員可直接操作，或附上以下操作說明供測試。 |
| **內容分級（Content Rating）** | IARC 問卷皆選無暴力／賭博／使用者公開互動（預期 **3+ / 普遍級**） | 本 App 屬校內廣播工具，無UGC社交功能。 |
| **目標對象與內容（Target Audience）** | **18 歲以上**（僅限教師與管理人員） | 避免誤觸「家庭政策（Families Policy）」額外審查要求。 |
| **新聞／政府／COVID 等特殊宣告** | 皆為「否」 | 非新聞、非選舉或健康類 App。 |

### 2. 給 Google Play 審核人員的操作與測試說明（App Access / Review Notes，可直接複製）
```text
This app is a local-network (LAN) classroom notification sender used by school teachers and administrators to push text or image alerts to classroom Windows PCs running the companion receiver over UDP/TCP port 55000.

No login or user account is required.
Reviewers can test all UI flows offline without a real school server:
1. Open the "廣播發送" (Broadcast) tab -> check "臨時指定電腦" (Temporary target) -> enter 127.0.0.1.
2. Enter any message text (optionally attach or capture a photo via "選擇附圖" / "拍照"), then tap "立即發送廣播" (Send) to observe the sending state, retry attempts, and "停止等待" (Stop waiting) / timeout behavior.
3. Open the "教室管理" (Classrooms) tab -> tap "新增教室" (Add classroom) to create, edit, search, or delete local classroom entries, or test importing a sample .xlsx / classrooms.json file.
```

### 3. 資料安全性（Data Safety）表單填答對照
| 問題 | 填寫答案 | 依據 |
| --- | --- | --- |
| App 是否會收集或分享任何必要的使用者資料類型？ | **否（No）** | 教室清單、設定與圖片僅在本機處理並直接傳至使用者指定的區網 PC，不傳送至開發者或任何第三方伺服器。 |
| 資料是否經過加密傳輸？ | 依問卷僅在收集資料時出現；若被問及，請誠實註明為區網明文傳輸 | 本 App 不收集使用者資料至雲端；與校內教室 PC 之區網通訊為明文 UDP/TCP 55000。 |
| 權限用途（`INTERNET` / `ACCESS_NETWORK_STATE`） | 僅用於同區網／跨網段教室電腦即時廣播與網路狀態提示 | 無背景追蹤與廣告。 |

---

## 四、個人帳號強制門檻：封閉測試（Closed Testing — 12 人／14 天）

自 2023 年底起，**個人開發者帳號**首次將新應用程式發佈至正式版（Production）前，必須完成 Google Play 的封閉測試規定：

- [ ] **建立封閉測試軌道**：在 Play Console「測試 → 封閉測試」建立軌道，上傳已簽章的 `app-release.aab`。
- [ ] **招募測試人員（建議邀請 15 位以上）**：至少須有 **12 位測試人員**選擇加入（Opt-in），避免有人中途退出導致人數不足 12 人。
- [ ] **連續測試滿 14 天**：確保 12 位以上測試人員持續保持加入狀態至少連續 14 天，並請老師／同仁實際安裝開啟使用。
- [ ] **蒐集與回應回饋／更新版本**：記錄測試回饋（例如測試機型、Pixel / 平板畫面檢視、與 Windows 接收端互通測試），視需要發佈一次版本更新（記得遞增 `android/app/build.gradle.kts` 的 `versionCode` 與 `versionName`）。
- [ ] **申請正式版發佈權限（Apply for Production）**：滿 14 天後於 Play Console 填寫測試說明表單（說明測試人員如何參與、回饋修正項目與 App 目標受眾為校內教師／管理人員），審核通過後即可提交正式版。

---

## 五、商店資訊與視覺素材準備清單

| 素材項目 | 規格要求 | 目前狀態與產出檔案 |
| --- | --- | --- |
| **應用程式名稱** | 最多 30 字元 | 建議：`教室即時廣播發送端`（10 字） |
| **商店聯絡電子郵件** | 公開顯示於 Play 商店頁面 | `dev.tseng@gmail.com` |
| **簡短說明** | 最多 80 字元 | 建議：`從手機或平板即時發送文字與附圖通知至教室電腦，支援離線設定與彈性教室清單管理。`（41 字） |
| **完整說明** | 最多 4,000 字元 | 可參考 [README.md](../README.md) 說明純文字／附圖廣播、`.xlsx`/`classrooms.json` 匯入、隱藏教室 IP 與校內區網安全提醒。 |
| **高解析應用程式圖示** | `512 × 512` PNG（32-bit，滿版不透明正方形，≤ 1 MB） | **已完成**：[icon_512x512.png](play-store/icon_512x512.png)（`512×512`，32-bit RGBA 滿版不透明，`114,086` bytes） |
| **置頂大圖（Feature Graphic）** | `1024 × 500` JPEG 或 24-bit PNG（無 Alpha，≤ 1 MB） | **已完成**：[feature_graphic_1024x500.png](play-store/feature_graphic_1024x500.png)（`1024×500`，嚴格 24-bit RGB 無 Alpha，`280,389` bytes） |
| **手機螢幕截圖** | 至少 2 張（建議 4–6 張，9:16） | **已完成（`pixel_7_-_api_36_0` 實機渲染擷取，`1080×2400`，無真實 IP）**：<br>• [phone_01_broadcast.png](play-store/screenshots/phone_01_broadcast.png)（淺色廣播發送頁與本輪結果）<br>• [phone_02_classrooms.png](play-store/screenshots/phone_02_classrooms.png)（教室管理頁）<br>• [phone_03_about.png](play-store/screenshots/phone_03_about.png)（說明與版本頁）<br>• [phone_04_broadcast_dark.png](play-store/screenshots/phone_04_broadcast_dark.png)（深色模式廣播發送頁） |
| **平板／摺疊機螢幕截圖（推薦）** | 大螢幕／展開雙欄配置截圖 | **已完成（`pixel_9_pro_fold_-_api_36_1` 展開模式擷取，`2152×2076`，無真實 IP）**：<br>• [tablet_01_broadcast.png](play-store/screenshots/tablet_01_broadcast.png)（左右雙欄廣播發送頁）<br>• [tablet_02_classrooms.png](play-store/screenshots/tablet_02_classrooms.png)（雙欄網格教室管理頁） |

---

## 六、已簽章 R8 Release APK 模擬器實測紀錄

已使用正式簽章之 `android/app/build/outputs/apk/release/app-release.apk`（`1,655,699` bytes，含 R8 混淆＋資源縮減）於兩台 Android 36/36.1 模擬器實測通過：

- **`pixel_7_-_api_36_0`（手機 `1080×2400`）**：
  - 驗證「新增教室」輸入系統保留字 `__temporary__` 被正確拒絕提示。
  - 透過「匯入 .xlsx / JSON」匯入 3 筆 RFC 5737 示範教室（`R101` 資訊一甲、`R102` 電子二甲、`R201` 電機三甲），確認全清單隱藏 IP 位址。
  - 驗證 `ACTION_SEND` 自動切換至「廣播發送」分頁並帶入文字、執行 UDP 發送重試與逾時結算，以及深／淺色模式組態切換後狀態完整保留。
  - `adb logcat -d`（`44,643` 行）：**零** `FATAL EXCEPTION`、**零** `SerializationException` / `NoSuchMethodError` / `VerifyError`。
- **`pixel_9_pro_fold_-_api_36_1`（展開狀態雙欄模式 `2152×2076`）**：
  - 驗證寬螢幕下 `NavigationRail`、左右雙欄廣播發送頁（含即時回覆狀態列表）與雙欄網格教室管理頁皆顯示正常、無裁切或閃退。
  - `adb logcat -d`（`22,353` 行）：**零** `FATAL EXCEPTION`、**零** R8 序列化／反射例外。

---

## 七、每次更新版本的標準 SOP
1. 遞增 [android/app/build.gradle.kts](../android/app/build.gradle.kts) 中的 `versionCode`（每次必須嚴格大於前次上傳 Play Console 的值）與 `versionName`。
2. 執行 `.\scripts\build-play-release.ps1` 確認 100% 測試通過、16 KB 對齊與簽章驗證無誤。
3. 上傳新產出的 `app-release.aab` 至對應測試／正式軌道，並簡要更新發行說明（Release Notes）。
