# 驗證紀錄

## v1.0.8 安裝後清除快取安裝套件

- 使用者提問：App 內更新安裝後，更新包會不會自動刪除？查證結果：下載暫存 `update-*.part` 於 finally 必刪，但 `verified-update.apk` 交給系統安裝器後無任何刪除邏輯，會滯留快取目錄（約 75 KB）直到下次更新覆寫或系統回收。
- 修正：`reconcileInstalledVersion()` 偵測版本切換（`updateInstalledCode` ≠ 現行 versionCode）時先刪除 `cacheDir/verified-update.apk`。此點涵蓋「App 內更新完成」「adb／手動蓋裝」「舊版升級首跑」三種進入方式，歷版殘留同樣在首跑時清掉；檔名固定，不會有多份散落在各處。
- Android 17 / API 37：**31 項 UpdateCacheTests 通過**——新增 3 項（殘留檔建立確在、版本切換 reconcile 後檔案消失、`updateInstalledCode` 對齊現行版號）。
- 回歸備註：ListenerRebindTests「listener binds after role grant」曾在一次中斷殘留狀態下偶發失敗，單獨重跑 PASS 7；其餘 Capture 11／FreshStart 15／ScreenProtection 21／SoundStatus 9／Smoke 36 全綠，與本次改動（僅 reconcile 刪檔）無因果。
- 建置坑：測試鏈 `python test-build.py | tail -1` 會把 javac 失敗的非零 Exit code 吃進 pipe 讓鏈續跑裝舊 tests.apk，必須 `set -o pipefail`；`AlertDialog` 測試誤用不存在之 `PackageUpdated.current()`，該檔已有 `long code` 變數可直接比對。

---

## v1.0.7 更新視窗附帶更新說明

- 使用者需求：App 內檢查到新版本時，彈出視窗直接附上更新內容，不必到 GitHub 查看。
- `checkNow()` 查詢 GitHub Release 時一併快取 `body`（經 `plain()` 渲染：去除 Markdown 標題與 `**`／`` ` `` 標記、`- ` 轉項目符號、逾 4000 字截斷），以 `updateNotesTag` 與版本號綁定；版本失效、候選被拒、完成升級時一併清除，不會張冠李戴。
- 首頁橫幅「更新」按鈕與手動「檢查更新」改為先彈出更新內容視窗（「下載更新」／「稍後再說」），說明為空時顯示 fallback 文案不擋安裝。
- Android 17 / API 37：**28 項 UpdateCacheTests 通過**——新增渲染純函數（含空白說明）、tag 配對顯示／隱藏、替換清除，以及 4 項真實對話框斷言（快取離線彈窗、訊息文字含更新內容、按鈕「下載更新」、稍後選項存在）。
- 測試修正記錄：渲染斷言改測 `plain()` 純函數（正式路徑入 prefs 前已渲染，`notes()` 僅為配對讀取器）；`AlertDialog.findViewById(android.R.id.message)` 需明確轉 `TextView` 才能取文字。
- 最終回歸：Capture 11／FreshStart 15／UpdateCache 28／ScreenProtection 21／ListenerRebind 7／SoundStatus 9／Smoke 36 全數通過；`verify.py` 全綠。
- 實測侷限：真實新版 Release 說明的完整渲染以 v1.0.6 實際 release body 格式（## 標題＋`- ` 項目）對齊測試輸入；模擬器無法用假新版走完整 OTA 下載路徑，下載安裝鏈沿用既經實測的路徑未改動。

---

## v1.0.6 提示聲與震動狀態及 OTA 快取自癒

- 研究參考專案 LinePreview 1.7.8（反編譯 diff）：其預設通道為 DEFAULT 重要性（會響）、震動開關為裝飾（不寫入通道）、聲音開關寫死 `DEFAULT_ALL` 無條件覆寫使用者通道、設定頁顯示寫死「已開啟」與實際通道狀態無關。四項全數排除，未納入。
- 新增設定頁「聲音與震動」卡片：顯示「訊息預覽」通道實際狀態（`PreviewNotifications.soundOn/vibrationOn`），提供「調整聲音與震動」跳系統通道設定；提示音與震動一律由使用者在系統掌控，App 永不覆寫既有通道。
- 新安裝首建通道改 DEFAULT 重要性並啟用震動（原 LOW 靜默）；`setup()` 改為既有通道直接回傳、不再覆寫（修復升級覆蓋使用者設定的疑慮）。既有使用者升級後保持原狀，由設定頁自行調整。
- OTA 快取自癒：下載快取缺檔或 SHA-256 不符時自動刪除損壞快取、重置下載進度並記一次警告（`UpdateCacheTests` 由 17 擴至 **18 項通過**，新增缺檔自癒檢查）。
- Android 17 / API 37：**10 項 SoundStatusTests 通過**——重複 setup 前後通道重要性與提示音完全不變、低重要性不誤判為已開啟、設定頁顯示與通道實態一致、離開設定頁釋放引用。
- 測試揪出並修復兩個真實缺陷：由「完成設定」按鈕進入設定頁時聲音/震動狀態永不更新（`updatePermissions()` 在卡片建立前執行）；`home()` 未釋放聲音/震動 TextView 引用。
- 真機驗證：乾淨安裝後通道實態 `mImportance=3`、`mSound=content://settings/system/notification_sound`、`mVibrationEnabled=true`；設定頁顯示「聲音與震動 ● 已開啟 ● 已開啟」（uiautomator 讀取；FLAG_SECURE 使截圖全黑屬預期）。
- 最終回歸：**108 項**（Capture 11／FreshStart 15／UpdateCache 18／ScreenProtection 21／ListenerRebind 7／Smoke 36／SoundStatus 10）全數通過；`verify.py` 全綠（身份、權限白名單、非 debuggable、簽章材料、SHA-256）。
- 實測侷限：震動與提示聲的「實際聆聽／手感」無法在模擬器驗證，僅能驗證通道旗標與顯示邏輯。

---

## v1.0.5 更新後通知服務重新綁定（HyperOS 停止收訊修正）

- 使用者回報：OTA 更新 1.0.4 並重開機後不再收到 LINE 訊息，把通知存取權關掉重開才恢復。比對 v1.0.3→v1.0.4 差異，通知擷取鏈零改動，判定為 HyperOS 在套件替換與重開機後保留通知存取條目、但系統未重新綁定 CaptureService（stale binding），並非新版本回歸缺陷。
- 修改三道防線：更新替換事件與服務斷線事件主動向系統請求重新綁定；主畫面冷啟動清除舊連線旗標、改信任系統即時回呼（程序異常死亡時殘留的連線狀態會讓首頁誤報正常）；首頁偵測「已開啟存取權但服務未連線」顯示「通知服務未連線，點此重連」，點一下請求重新綁定並進入設定。
- Android 17 / API 37 模擬器以 1.0.4 覆蓋安裝 1.0.5（同簽章、不影響資料）後 **7 項 ListenerRebindTests 通過**：角色授權後服務連線、stale 狀態顯示警告、存取權仍維持開啟、點一下進入設定並請求重新綁定、警告文字與實際連線狀態一致。
- 最終回歸：**15 項 FreshStartTests**、**18 項 UpdateCacheTests**、**21 項 ScreenProtectionTests**、**11 項 CaptureTests** 全數通過。
- 實測侷限：AOSP 對「已綁定」服務執行重新綁定是 no-op，模擬器無法重現 HyperOS 的真 stale 狀態；實際喚回效果需 HyperOS 實機確認。
- 正式 APK 以原正式簽章簽署，憑證 SHA-256 與歷版一致：`37a29c42c943276722b5aabd53715aa75bb2bfaf7231c0b0714680748f6027d0`。
- **正式發布實測通過**：Actions（run 47599317261）建置成功並發布 v1.0.5 為 Latest；下載正式 APK 重新驗證 `apksigner verify` 通過、憑證指紋與歷版一致、SHA-256：`1c0fdcbc7f8bc1a3dac43e7abbc633f8c47d03c49a065f92e6b7a05d31bdd044`（與 GitHub 資產摘要一致；CI 與本機建置位元組不同屬正常，以簽章指紋為準）。舊版 Release 僅剩 SHA256SUMS，歷史說明與原始碼標籤保留。

---

## v1.0.4 OTA 狀態與圖示相容性

- 在 Android 17 / API 37 模擬器，使用正式 v1.0.2 的 App 內 OTA 下載並由 Android 確認升級到正式 v1.0.3。升級後讀到 `installed=1.0.3 cachedTag=v1.0.3 bannerChildren=1`，加密測試訊息仍在，確認同版本提示是快取未失效的程式缺陷。
- 同一個升級流程中，原生 Android 17 載入的應用程式圖示為正確 Q 版，未重現 POCO 的舊圖示；POCO / HyperOS 快取原因仍未實機確認。
- 加入版本替換事件與啟動時的快取校正，顯示、背景提醒與安裝按鈕再次核對實際版本。**18 項 UpdateCacheTests 通過**，包含離線、自動更新關閉、稍候、近期快取、同版／舊版／格式錯誤、真正新版仍保留，以及升級後資料與設定不變。
- 為應用程式資訊頁提供 48／72／96／144／192 px PNG，桌面入口明確指定另一個自適應圖示資源；兩者都由相同 Q 版向量在 Android 直接渲染。**21 項 ScreenProtectionTests 通過**，驗證應用程式資訊圖示為相容 PNG、桌面為自適應及單色圖示、畫面保護正常。
- 建置固定 `resource-ids.txt`，清除舊編譯資源 ZIP；`verify.py` 額外檢查全部密度 PNG、桌面圖示入口、資源編號一致與不存在舊圖示 XML。
- 最終回歸：18 項更新快取與 15 項首次啟動檢查通過；21 項截圖／圖示檢查通過。
- **正式 OTA 升級實測通過**：安裝已發布 v1.0.3，在 App 內查詢、下載及驗證 v1.0.4，經 Android 確認更新。關閉模擬器 Wi-Fi 與行動數據後開啟，取得 `installed=1.0.4 cachedTag= bannerChildren=0 preserved=true`，並確認應用程式資訊圖示為 PNG、桌面為自適應 Q 版圖示。測試後已恢復模擬器連線。
- 正式 APK 下載後重新驗證資源、雜湊及原有簽章通過。SHA-256：`b556a0eab5b972145464e1fcad24c6a3a4ab5e1b0848fd94b171f9e868257e1b`。GitHub 已僅保留 v1.0.4 APK。

---

## v1.0.3 截圖開關與 Q 版圖示

- Android 17 / API 37：**20 項 ScreenProtectionTests 通過**。透過設定頁的實際開關關閉保護後，系統截圖能看見合成訊息；重新開啟後系統截圖遮蔽 App 內容，未在測試中手動清除保護旗標。
- 驗證首頁、全文預覽、已存在的對話框同步切換；設定可跨畫面重新建立及 App 再次開啟保持。預設仍開啟保護，切換不影響資料庫加密。
- 已檢視安裝後啟動器圖示的實際彩色與單色渲染。圖示為自行繪製的 Q 版微笑氣泡小夥伴，綠藍配色、腮紅與愛心；使用 Android adaptive-icon，並提供通知單色圖示。
- Android 17 回歸測試：**15 項 FreshStartTests**、**36 項 SmokeTests** 通過；編譯後 APK 權限白名單、簽章與對齊檢查通過，未增加權限。
- 公開圖示預覽：`docs/app-icon.png`、`docs/app-icon-monochrome.png`；截圖設定預覽：`docs/screenshots/preview-screen-privacy.png`。截圖只含本次模擬器與合成資料。
- 本輪實測為 Android 17 模擬器截圖；POCO 實機與螢幕錄影未另外操作驗證。
- Actions 正式發布及舊 APK 清理成功，GitHub 僅保留 v1.0.3 APK。正式檔案下載後的權限、SHA-256 與原有簽章再次驗證通過；APK SHA-256：`85db828f28561589465f682400a72dd7784baf5c2d385878adf41880d46995c9`。

---

## v1.0.2 首次啟動閃退修正

- 使用者回報 POCO F8 Ultra / Android 17 安裝後無法開啟。
- 在 Android 15 全新設定下重現 v1.0.1 啟動閃退：`SecurityException: android.permission.ACCESS_NETWORK_STATE required for jobs with a connectivity constraint`，堆疊位於 `Updater.schedule` → `MainActivity.onCreate`。
- 先前測試為隔離網路而停用自動更新，漏掉「初次安裝且預設啟用背景更新」路徑。v1.0.2 加入 `ACCESS_NETWORK_STATE`，並將排程失敗隔離，不讓選用的背景更新中止首頁。
- `FreshStartTests` 不停用自動更新，檢查全新導覽、首頁、設定、網路條件的 12 小時更新排程，以及系統拒絕排程時的防護與恢復。
- Android 17 / API 37 官方 AOSP x86_64 模擬器上，先實際啟動已發布 v1.0.1，重現相同的 `ACCESS_NETWORK_STATE` 例外；同簽章覆蓋安裝 v1.0.2 後冷啟動成功，完整 **15 項 FreshStartTests 通過**。Android 15 / API 35 亦確認修正後冷啟動與預設排程正常。
- Android 17 額外重跑 **36 項 SmokeTests** 與 **11 項 CaptureTests** 全數通過，包含加密、去重、左滑及系統通知服務實際接收。
- 權限要求亦見 [Android 官方 JobScheduler 相容性說明](https://developer.android.com/about/versions/14/behavior-changes-14#jobscheduler)。
- APK 權限白名單已更新為四項：通知、網路、網路狀態、請求安裝更新。
- Release 清理規則的六項測試通過，涵蓋只刪除舊 APK、保留非 APK 資產、新版缺檔／未上傳完成時停止、dry-run 不刪除，以及清理途中最新版改變時停止。
- 尚未在使用者的 POCO F8 Ultra 實機測試；Android 17 相容性證據來自上述官方模擬器，不等同特定廠牌全部行為均已驗證。
- Actions 正式發布成功，下載後重新驗證 APK 身分、四項權限、SHA-256 與相同簽章。正式 v1.0.2 SHA-256：`7dcdb3f236e183666812fe435280910d9e1792b4739ccc8af475da0edd34b9ab`。
- 清理步驟已實際成功：GitHub Releases 僅 v1.0.2 有 APK，v1.0.0／v1.0.1 APK 均已移除；舊 `signed-apk` Actions artifact 數量為零。歷史 Release 說明、校驗碼及原始碼標籤仍保留。

---

## v1.0.1 介面更新補驗

- 在本次專用模擬器安裝原作者官方 v1.7.7 APK，先核對官方公布 SHA-256，再查看首頁、通知設定與三步導覽的實際結構。原 APK 僅作參考，未提交至本專案。
- 以同一把正式簽章覆蓋安裝 v1.0.1 成功。
- 日期分組與新版左滑動畫下，重新執行 `SmokeTests` **36 項通過**，`CaptureTests` **11 項通過**。
- `VisualTests` **20 項通過**：來源直線顏色逐筆核對、日期分組、標題不可點擊、正常狀態提示隱藏、三步導覽、已授權狀態、返回設定與選取計數。
- 首頁、導覽第 1／2／3 步與設定頁皆已檢視渲染截圖；公開截圖只有本 App 的合成資料，位於 `docs/screenshots/`。
- APK 簽章、對齊與編譯後權限檢查通過。真實手機與真實 LINE / LINE WORKS 帳號相容性仍待使用者實測。
- Actions 正式發布的 APK 已下載回本機重新驗證，SHA-256 為 `244f537c2e4543896932e1e9ed316cc4b6f4287e63278be0785bb1d8cbac56a8`，簽章憑證與 v1.0.0 相同。
- **完整 OTA 已實測通過**：於拋棄式模擬器安裝 GitHub 已發布 v1.0.0，在 App 內查詢 v1.0.1、下載與驗證成功，Android 顯示更新確認；確認更新後系統版本為 1.0.1 / versionCode 2，原有 Keystore 金鑰與加密測試訊息可正常讀取。`OtaTests` 下載階段 **5 項通過**，更新後保存階段 **3 項通過**。
- 本輪合計 **75 項檢查通過**（36 + 11 + 20 + 5 + 3）；其中 OTA 測試使用正式 Release APK。

---

## v1.0.0 初版紀錄

日期：2026-12-05。環境：本次專用 Android 15 / API 35 x86_64 AOSP 模擬器，WHPX 加速。只使用合成通知與資料；未登入真實 LINE / LINE WORKS 帳號，也未操作既有模擬器或實體手機。

## 實際執行結果

- `SmokeTests`：**36 項通過**。涵蓋 AES-GCM 讀寫、資料欄位不含測試訊息明文、Keystore 金鑰不可匯出、去重、刪除後防重播、300 則保留與淘汰通知 ID、一般與 MessagingStyle 通知解析、LINE WORKS 來源、摘要／通話排除、更新版本比較、HTTPS 主機白名單、不同簽章拒絕、首頁載入、截圖保護、短滑保留與過半左滑刪除。
- `CaptureTests`：**11 項通過**。使用拋棄式測試來源套件產生兩則合成通知，由 Android 真正綁定的 NotificationListenerService 接收；確認來源、聊天室、頭像、群組欄位、逐則預覽通知、原通知開啟動作、批次重送去重與首頁顯示。
- 對建置後 APK 執行 `verify.py`：套件名稱、最低與目標 SDK、三項權限白名單、非偵錯模式、備份停用、明文連線停用、未包含私鑰及程式原始檔、OTA 專案位置與 SHA-256 檢查通過。
- `apksigner verify`：APK v3 簽章驗證通過；`zipalign` 驗證通過。
- 人工檢視合成訊息的首頁渲染截圖，文字與操作區可讀。截圖只在測試 instrumentation 中暫時解除 FLAG_SECURE，正式程式保留保護。

簽章憑證 SHA-256：

```text
37a29c42c943276722b5aabd53715aa75bb2bfaf7231c0b0714680748f6027d0
```

## 驗證邊界

- 尚未在使用者手機或真實 LINE / LINE WORKS 通知上實測。廠商省電、權限介面、來源通知格式、已讀與角標行為仍需實機確認。
- 首版當時涵蓋更新版本、主機與簽章判斷；完整 OTA 升級安裝測試已在 v1.0.1 補驗，結果見上方。
- 這是自動化與程式檢查結果，並非第三方資安稽核或無漏洞保證。
- 測試 APK 與合成來源 fixture 僅留在本機 `build/`，不發布至 Releases；不要安裝 fixture 到真實手機。

## 重跑

Windows 本機先建置正式 APK，再執行 `python test-build.py` 與 `python fixture-build.py`。只在獨立模擬器安裝測試 APK，允許預覽與 fixture 通知，授予預覽 App 的通知存取權。

```text
adb -s <本次專用模擬器> shell am instrument -w tw.localpreview.tests/tw.localpreview.SmokeTests
adb -s <本次專用模擬器> shell am instrument -w tw.localpreview.tests/tw.localpreview.CaptureTests
```

第一組測試會清除該測試 App 資料表；第二組也會清除去重紀錄。因此不應在保存真實通知的裝置重跑。
