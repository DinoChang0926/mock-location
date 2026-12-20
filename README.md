# mock-location

在 Android 手機上指定一個位置，讓其他 App 讀到那個位置。使用 Android 官方的模擬位置功能，不需要 root。

這個專案也用來實際驗證一套 AI 開發流程：由 AI Agent 寫計劃、實作和審查，人負責同意計劃、實機測試和決定發布。2026 年 12 月第一週開始開發，一週內完成 8 張工單、發布 3 個版本。

## 功能

- 在地圖上點選位置，或直接輸入座標
- 座標支援十進位（`25.033972,121.564472`）和度分秒（`25°02'02.3"N 121°33'52.1"E`）
- 切到其他 App 時仍持續模擬，可以從通知停止
- 模擬過的位置自動記成圖釘，可以命名、分組，以及在地圖上顯示或隱藏
- 圖釘可以匯出、分享和匯入；20 公尺內已有圖釘時自動略過

目前版本是 0.1.2，支援 Android 8.0 以上，尚未上架 Play 商店。

## 開發流程

```mermaid
flowchart TB
    A[提出需求] --> B[Agent 開工單<br/>寫實作計劃]
    B --> C{{我同意計劃}}
    C --> D[Agent 實作]
    D --> E[獨立的 Agent 審查]
    E -->|要修| D
    E --> F[合進 Dev<br/>實機測試]
    F -->|失敗| D
    F --> G[安全審查]
    G -->|有問題，另開工單| B
    G --> H{{我同意發布}}
    H --> I[合進 master]
```

可以從這幾筆紀錄看到實際過程：

| 紀錄 | 發生什麼事 |
|---|---|
| [PR #19](https://github.com/DinoChang0926/mock-location/pull/19) | 發布 0.1.2 前，安全審查兩次找到匯入功能的問題，各開一張工單處理，第三次審查通過才發布 |
| [Issue #20](https://github.com/DinoChang0926/mock-location/issues/20)、[#23](https://github.com/DinoChang0926/mock-location/issues/23) | 上面兩個問題的處理：圖釘太多時先提醒、名稱過長時截短 |
| [PR #6](https://github.com/DinoChang0926/mock-location/pull/6) | 實機測試發現手機鍵盤會成對插入彎引號，造成座標解析失敗，修正後重新審查 |

單元測試涵蓋座標解析、距離計算，以及圖釘的儲存、匯入和匯出。

## 使用

1. 在手機開啟「開發人員選項」
2. 到「開發人員選項 → 選取模擬位置資訊應用程式」，選「模擬定位」
3. 開啟 App，在地圖上點一個位置，按「開始」

## 建置

需要 Android SDK 和 JDK 17 以上。

```
./gradlew assembleDebug testDebugUnitTest
```

## 技術

Kotlin、Jetpack Compose、MapLibre。地圖由 OpenFreeMap 提供，資料來自 OpenStreetMap。
