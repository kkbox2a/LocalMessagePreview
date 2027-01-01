# 本機訊息預覽 · LocalMessagePreview

<img src="docs/app-icon.png" width="96" alt="Q 版微笑訊息小夥伴" />

Android 9+ 的 LINE / LINE WORKS 通知預覽工具。依 LinePreview v1.7.7 的公開功能說明獨立撰寫，未複製其程式碼、圖示或介面素材；與原作者及 LINE、LINE WORKS 均無隸屬關係。

**[下載正式 APK](https://github.com/kkbox2a/LocalMessagePreview/releases/latest)**

## 介面預覽

純黑首頁、日期分組、綠色 LINE／藍色 LINE WORKS 來源直線；三步驟導覽與全頁卡片設定。以下皆為本 App 在模擬器的合成資料畫面。

<img src="docs/screenshots/preview-home.png" width="240" alt="首頁：綠色 LINE 與藍色 LINE WORKS" /> <img src="docs/screenshots/preview-guide-1.png" width="240" alt="使用導覽" /> <img src="docs/screenshots/preview-guide-2.png" width="240" alt="通知權限導覽" />

## 功能

- 逐則擷取來源 App 已發出的通知，支援 MessagingStyle 批次及一般文字通知。
- 新安裝的預設會以「訊息預覽」通道發出聲音並震動；既有使用者的通道不被升級覆寫。「設定 → 聲音與震動」即時顯示 ●／○ 實態，並可直達系統通道設定。
- 綠色 LINE、藍色 LINE WORKS；顯示來源提供的頭像、時間、發言者與文字。
- 首頁點一下開啟原聊天室；長按閱讀與選取全文。預覽通知點擊只開本機全文，另提供「開啟聊天室」按鈕，避免誤進聊天室。
- 左滑超過卡片一半清除、多筆選取清除、全部清除；同步移除對應的預覽通知。
- 最多保留 300 則；另外保留 4096 筆去重雜湊，降低已刪除訊息在來源批次通知中重現的機率。
- 暫停接收、個別來源開關、個別隱藏原通知開關（預設關閉，避免影響角標）。
- LINE 群組依通知欄位判斷；好友／官方帳號、社群依頭像欄位推測並明確標示「推測」，不是官方聊天室類型資料。
- GitHub OTA：前景查詢、背景約每 12 小時檢查、手動檢查、延後 48 小時；可關閉自動檢查。
- 不含贊助、廣告、分析 SDK、帳號或聊天內容上傳功能。
- 「設定 → 畫面隱私 → 禁止截圖與螢幕錄影」可開關畫面保護，預設開啟；關閉後可截圖，重新開啟立即恢復保護。首頁、全文與對話框使用相同設定，並記住選擇。

## 安裝

> **下載前提醒**：本 App 需要通知存取權。被改過的安裝檔可能在取得權限後讀取、外傳你的私人對話或工作訊息。請只從[本專案的 Releases 頁面](https://github.com/kkbox2a/LocalMessagePreview/releases/latest)下載；即使檔名或圖示相同，也請避開下載站、網路硬碟與群組轉傳的 APK。

1. 從此專案 Releases 下載最新 `LocalMessagePreview-X.Y.Z.apk`，在手機確認允許該下載來源安裝。
2. 開啟「本機訊息預覽」→「設定」→授予通知存取權。
3. Android 13 以上若側載 App 的通知存取權被阻擋，到系統「App 資訊」選單允許「受限制的設定」，再返回授權。各品牌路徑不同：多數 Android 手機在「App 資訊」右上角選單內；POCO / HyperOS（如 F8 Ultra，HyperOS 4.0）則在「App 資訊」頁面**最底下**的「進階設定」區，直接把「允許受限制的設定」開關轉為開啟即可。

   <img src="docs/screenshots/hyperos-restricted-settings.png" alt="HyperOS 受限制的設定位置在頁面最底下的進階設定區" width="240">
4. 允許本 App 顯示通知，並在 LINE / LINE WORKS 開啟通知與訊息內容預覽。
5. 回到主畫面，請朋友傳送新訊息測試。背景接收若中斷，檢查系統電池限制。

通知存取權的系統授權範圍很廣；本 App 在接收事件後立即篩選兩個來源套件。撤回權限後停止接收。沒有聯絡人、簡訊、儲存空間、無障礙、Root 或裝置管理員權限。

v1.0.2 已修正背景更新排程缺少網路狀態權限的啟動閃退。`ACCESS_NETWORK_STATE` 僅供 Android 排程器判斷連線條件，屬一般權限，不會出現額外授權視窗；不會因此讀取聊天內容。

## 安全與隱私

訊息、名稱、時間、分類與頭像以 Android Keystore 管理的 AES-256-GCM 金鑰加密後寫入 App 私有 SQLite 資料庫。去重識別採 SHA-256；資料列數量與新增順序等中繼資料未加密。金鑰不隨 APK 發布，不能從 Keystore 匯出；硬體保護等級依裝置而異。

停用備份與明文 HTTP。畫面截圖、螢幕錄影及最近使用畫面的保護預設開啟，可在「畫面隱私」關閉；關閉後預覽內容可能被擷取。通知設定預設隱藏鎖定畫面內容，仍受 Android 與使用者設定影響；通知內容會交給系統通知服務，其他已獲通知存取權的 App 可能讀取。

唯一的網路程式集中於 `Updater.java`，只向此專案的 GitHub Releases 查版本與下載，重新導向限 GitHub 官方列出的檔案主機。請求不夾帶聊天內容或裝置識別碼；GitHub 可取得連線 IP 與請求技術資訊。詳見 [PRIVACY.md](PRIVACY.md)。

更新需同時通過 SHA-256、套件名稱、版本名稱、遞增 versionCode、與目前安裝版相同簽章，最後仍由 Android 提示使用者確認安裝。不能靜默更新，也不要求將 GitHub Token 放入 App。

## 限制

- 只能保存授權後實際收到的通知。無法還原聊天歷史、補齊來源未提供的文字，或下載照片、貼圖、語音。
- 圖片縮圖取決於來源通知本身是否附圖。現行 Android 版 LINE 的照片與貼圖通知不附圖片（已於 HyperOS 與 One UI 兩套系統實測確認），因此目前不會顯示縮圖；來源日後恢復附圖即自動生效。
- 不執行聊天室開啟動作即可讀取預覽；實際 LINE 已讀行為仍需各版本實機確認。
- 系統可能遮蔽敏感通知或限制背景執行；工作設定檔也可能禁止跨設定檔通知存取。
- 舊聊天室的 PendingIntent 可能失效，屆時只提供開啟來源 App。連結本身不持久寫入資料庫。
- 清除本機紀錄不會刪除 LINE 聊天紀錄。解除安裝或清除 App 資料將失去加密金鑰與全部預覽。
- 去重雜湊有 4096 筆上限；更舊通知或改變識別資訊的來源通知仍可能再次出現。
- OTA 排程由 Android 決定實際執行時間；重啟後會於 App 或通知服務啟動時重新排程。延後更新時首頁提醒會暫時隱藏，返回 App 或下次排程時重新檢查。

## 建置與驗證

不依賴 Gradle 或第三方執行期套件。需要 Python 3.10+、JDK 17+、Android SDK platform 35、build-tools 35.0.0。

Windows：設定 `JAVA_HOME`，執行 `python bootstrap-sdk.py` 下載並核對 Google 官方工具，接著：

```powershell
python build.py
python verify.py
```

已有 SDK 可使用 `python build.py --sdk <SDK路徑>`。Linux 同樣支援；CI 下載並核對 Google 官方 SDK 工具。

`signing/release.p12` 與 `signing/password.txt` 首次本機建置時產生，**請安全備份並勿提交**。後續更新必須沿用原簽章；GitHub Secrets 分別保存 `SIGNING_KEY_BASE64` 及 `SIGNING_PASSWORD`。私鑰不可放入公開 Release、原始碼 ZIP 或工作流程 artifact。

`verify.py` 檢查實際 APK 的套件、SDK、權限白名單、非偵錯模式、備份停用、HTTP 停用、敏感簽章檔排除與雜湊。

`tests/SmokeTests.java` 是只允許在拋棄式模擬器執行的整合測試；測試加密讀寫、去重、刪除後防重播、300 則淘汰、通知解析、OTA 主機與簽章比較、Keystore 不可匯出金鑰及首頁啟動。`python test-build.py` 可在 Windows 建立測試 APK，**勿安裝到已有真實訊息的裝置**。

`CaptureTests` 驗證真正由系統通知服務接收的合成通知；`VisualTests` 驗證日期標題、來源線顏色、導覽與設定頁。詳見 [VALIDATION.md](VALIDATION.md)。

v1.0.3 使用自行繪製的 Q 版微笑訊息小夥伴，搭配綠藍氣泡、腮紅與小愛心，提供 Android 自適應、圓形與單色主題圖示。向量設計稿為 [docs/app-icon.svg](docs/app-icon.svg)，啟動器實際套用 Android vector / adaptive-icon 資源。

v1.0.4 另外為系統應用程式資訊頁提供各密度 PNG 圖示，桌面入口明確指定自適應圖示；兩者為相同的 Q 版設計。`resource-ids.txt` 固定資源編號，建置前清除舊的編譯資源 ZIP，避免跨版本資源變動或殘留。

v1.0.5 在更新替換事件與服務斷線事件主動請求系統重新綁定通知服務，改善部分系統在更新或重開機後通知存取仍顯示開啟、卻停止接收訊息的情況；首頁也會偵測「已開啟存取權但未連線」並顯示「通知服務未連線，點此重連」，點一下會向系統請求重新綁定再進入設定。訊息與金鑰保留不受影響。

OTA 完成後會立即使舊的版本查詢快取、提醒通知與稍候狀態失效；即使離線，也不會把已安裝的相同或較舊版本顯示為新版。「關於與更新」直接顯示目前版本。

## 發布 OTA

1. 修改 Manifest 的 `versionName` 及遞增 `versionCode`，更新變更紀錄。
2. 本機驗證後提交程式碼，建立相符的 `vX.Y.Z` tag 並推送。
3. Actions 從原始碼編譯，使用 GitHub Secrets 裡的簽章，驗證後發布 APK 與 `SHA256SUMS`。新版發布成功後自動清除其他 Releases 的舊 APK；只保留最新版 APK，歷史版本說明、校驗碼、標籤與原始碼仍保留。不再另外上傳含 APK 的 Actions artifact。
4. 手機檢查更新，下載驗證後交給 Android 確認安裝。

首次版本 `v1.0.0` 也由同一個 Actions 流程建置與發布。

可用 `python prune-release-apks.py` 預覽清理清單；加上 `--apply` 才會執行。腳本先確認最新版 APK 與校驗碼存在，清理時再次確認最新版未改變，避免新版尚未發布成功就移除舊 APK。
