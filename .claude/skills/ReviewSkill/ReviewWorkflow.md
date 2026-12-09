# mock-location ReviewSkill

> 2026-12-06 建立。本機找不到 `D:\Skills\ReviewSkill\ReviewWorkflow.md` 樣板，經使用者授權由 AI 依本 repo 實況自建。
> 由 `dev-review` Step 3 貼進 `code-reviewer` / `security-reviewer` 的 prompt；本檔只列本 repo 特有的審查重點，通用 review 基線以各 agent 定義為準。

## Repo 概況

| 項目 | 內容 |
|---|---|
| 產出 | Android App（APK），Kotlin + Jetpack Compose，單一 `:app` 模組 |
| 分支 | feature 從 `Dev` 開，合回 `Dev`；`Dev` 再合 `master` |
| 建置 | AGP 9（內建 Kotlin）、Gradle wrapper、版本集中在 `gradle/libs.versions.toml` |
| CI | 無。以下驗證指令需在本機跑 |
| 測試 | JUnit 4，`app/src/test`，命名 `動作_情境_預期` |

## 必跑驗證

| Shell | 指令 |
|---|---|
| Git Bash | `./gradlew assembleDebug testDebugUnitTest lintDebug` |
| PowerShell | `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` |

三項都要 BUILD SUCCESSFUL；lint error 要嘛修掉，要嘛在 code 或 Manifest 用 suppress 並註明理由。需要 JDK 17 以上（Android Studio 內附的 `jbr` 可用，AI 驗證時用的就是它）。
本段是驗證指令的唯一來源；`.claude/project-profile.md` 的驗證欄若與此不同，以本段為準。

## 審查重點

### 1. 只用官方 Mock Location API（硬規則）

- 只允許 `LocationManager` test provider 與 `FusedLocationProviderClient.setMockMode` / `setMockLocation`
- 出現 root、Xposed / hook、反射改 `Location` 私有欄位、清除 `isMock` / `isFromMockProvider`、規避其他 App 模擬偵測的程式碼 → CRITICAL

### 2. 停止時一定還原真實定位

- 每個 `addTestProvider` 都要有對應的 `removeTestProvider`；`setMockMode(true)` 都要有 `setMockMode(false)`
- 檢查所有離開路徑：使用者按停止、通知列停止、sink 啟動或推送失敗、`Service.onDestroy`、啟動到一半就被停止
- 一個 sink 清理失敗不能擋住其他 sink 的清理

### 3. Foreground Service 與權限

- Manifest：`foregroundServiceType="location"`、`FOREGROUND_SERVICE_LOCATION`、`ACCESS_MOCK_LOCATION`（`tools:ignore="ProtectedPermissions,MockLocation"`：前者因為是系統保護權限，後者因為本 App 正式版也需要它，不能只放 debug Manifest）
- Android 14+：啟動 location 類型前景服務前必須已有定位執行期權限，否則 `startForeground` 丟 `SecurityException`
- `startForegroundService` 之後必須在時限內呼叫 `startForeground`，失敗路徑也一樣
- Android 13+ 通知需要 `POST_NOTIFICATIONS`；拒絕時服務仍要能運作

### 4. Location 物件完整性

- 推給系統的 `Location` 必須設 `time` 與 `elapsedRealtimeNanos`，否則被系統當成不完整而拒收

### 5. 生命週期與記憶體

- `MapView` 要轉送 lifecycle（start / resume / pause / stop / destroy），且不能洩漏 Activity
- Compose 內註冊一次的 callback 必須讀最新的 state（`rememberUpdatedState`），不能抓到第一次組合的舊值
- 協程跟著 Service / Activity 的 scope 結束，不留背景工作

### 6. 純邏輯要有單元測試

- 座標解析、範圍檢查等不依賴 Android framework 的邏輯，要有 JUnit 測試，涵蓋邊界與錯誤輸入

### 7. 不在範圍內

- 範圍以當次工單為準。issue #1（第一版）刻意不做：收藏地點、GPX 路線、懸浮搖桿、位置抖動，審 #1 時不要把「沒做這些」列為 finding；之後的工單做這些功能時，本條不適用
