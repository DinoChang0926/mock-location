# 專案設定檔

欄位在流程第一次用到時才填。規則見全域 CLAUDE.md「專案設定檔：對應方式用到才填」段。

## 場景與檢核點

（2026-12-06 使用者確認）

- 產出：Android App（APK），Kotlin + Jetpack Compose
- 領域 skill：無（本機沒有 Android 專用 skill）

檢核點：

- 只用 Android 官方 Mock Location API，不做 root / hook / 規避其他 App 的模擬偵測
- Foreground Service 要宣告 location 類型與對應權限（Android 14+）
- 停止時一定要 `removeTestProvider`，不能讓系統卡在假位置
- 座標解析、範圍檢查等純邏輯要有單元測試

驗證：

- AI：build、單元測試、lint，指令見 `.claude/skills/ReviewSkill/ReviewWorkflow.md` 的「必跑驗證」段
- 人：實機安裝，開發人員選項選本 App，看 Google 地圖位置是否跳到目標點

## 測試與部署環境

（2026-12-06 確認）

- 實機：使用者的 Android 手機，開 USB 偵錯接電腦，AI 用 `adb install -r app/build/outputs/apk/debug/app-debug.apk` 安裝
- adb 路徑：`C:\Users\Dino\AppData\Local\Android\Sdk\platform-tools\adb.exe`
- AI 可輔助觀察：`adb shell dumpsys location`（看 test provider 與最後位置）、`adb logcat`
- 手機前提：開發人員選項已開啟，並在「選取模擬位置資訊應用程式」選本 App；裝有 Google 地圖做驗收
- 不上架、不部署到其他環境

## 架構與死碼記載

無（2026-12-06 確認；全新 repo，沒有已停用或被取代的程式碼）

## 分支規則例外

無（2026-12-06 確認；照一般規則從 `Dev` 開 feature 分支）
