# 模擬定位流程循序圖

依據：`MainScreen`、`MockLocationService`、`MockLocationSink` 三個實作（`LocationManagerSink` 對 GPS / NETWORK、`FusedLocationSink` 對 Google Play 服務）。

## 開始、推送、停止

```mermaid
sequenceDiagram
    actor User as 使用者
    participant Screen as MainScreen
    participant Service as MockLocationService
    participant Sinks as 三個 MockLocationSink
    participant System as 系統定位

    User->>Screen: 地圖點選 / 輸入座標並套用
    Screen->>Screen: CoordinateParser 解析（失敗則顯示錯誤、不套用）
    User->>Screen: 按「開始」
    Screen->>Screen: 請求定位、通知權限
    Screen->>Screen: MockLocationService.start 檢查定位權限、是否被選為模擬位置 App
    alt 條件不足
        Screen->>Screen: 狀態 Failed（訊息），不啟動服務
    else 條件滿足
        Screen->>Service: startForegroundService
        Service->>Service: startForeground（location 類型、通知顯示座標；失敗則 Failed 並結束）
        Service->>Service: 再檢查一次條件（期間可能被撤銷）
        Service->>Sinks: start()（addTestProvider / setMockMode(true)）
        loop 每 1 秒
            Service-->>Screen: 狀態 Running(coordinate)
            Service->>Sinks: push(coordinate)
            Sinks->>System: setTestProviderLocation / setMockLocation
        end
    end

    opt 模擬中改選目標
        User->>Screen: 點選新位置
        Screen->>Service: start(新座標)
        Service->>Service: 更新目標與通知，迴圈下一輪改推新座標
    end

    User->>Screen: 按「停止」（或通知列的停止）
    Screen->>Service: stop()
    Service->>Sinks: stop()（removeTestProvider / setMockMode(false)）
    Sinks->>System: 恢復真實定位
    Service-->>Screen: 狀態 Idle
    Service->>Service: stopForeground、stopSelf
```

## 失敗路徑

- 任一 sink 在 `start()` 或 `push()` 丟出例外：停止迴圈、清理所有已啟動的 sink，狀態改為 `Failed`，訊息帶出是哪一個 sink 失敗。
- 清理時某個 sink 失敗：其餘 sink 仍會繼續清理，狀態改為 `Failed`（還原真實定位時出錯）。
