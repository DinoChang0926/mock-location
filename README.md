# mock-location

Android 模擬定位工具。使用 Android 官方的 Mock Location API：在「開發人員選項 → 選取模擬位置資訊應用程式」指定本 App 後，由本 App 提供系統定位。

## 規劃功能

- 地圖點選目標位置（MapLibre + OpenStreetMap）
- Foreground Service 持續推送模擬位置（GPS / Network / Fused）
- 收藏常用地點
- GPX 路線模擬（後續）
- 懸浮搖桿（後續）

## 使用前提

1. 手機開啟「開發人員選項」
2. 開發人員選項 →「選取模擬位置資訊應用程式」→ 選 mock-location

## 建置環境

- Android Studio（含 Android SDK）
- JDK 17
