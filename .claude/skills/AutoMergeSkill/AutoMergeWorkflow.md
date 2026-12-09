---
name: AutoMergeWorkflow（mock-location 客製版）
description: mock-location 的 AutoMerge 流程 —— 段一 feature → Dev（GitHub PR、merge commit），在 Dev 實機測試後，段二 Dev → master（GitHub PR、merge commit、自動 bump 版本號）。由 dev-review Step 7 chain 執行。
template_version: 2026-12-06
customized: 2026-12-07
---

# AutoMerge — mock-location 客製版

> 2026-12-07 由 `D:\Skills\AutoMergeSkill\AutoMergeWorkflow.md`（template_version 2026-12-06）客製。
> 精神段整段沿用樣板；客製值在「二、客製欄位」，各 phase 的 `客製（mock-location）` 行是本 repo 的實際做法。
> 合併方式、Dev → master 方式、版本規則三項由使用者 2026-12-07 拍板。

---

## 一、處理精神（客製時整段保留）

### 1. 目的：兩段式把成果送上線 —— 先進 Dev，測過、確認後再進 master

```
feature ──(段一：MR，檢查通過直接合)──▶ Dev ──(在 Dev 實測；FAIL 回 feature 分支修)──(段二：安全審查 + ⛔確認)──▶ master
```

- **段一（Phase 0–9）**：把 dev-review 審過、預先自測過的 feature branch 合進 dev 等價分支（人工實測還沒做，在 Dev 上做）
- **段二（Phase 10，升版）**：在 Dev 上實測通過後，對 Dev 比 master 多出的全部改動跑安全審查，使用者確認後把 Dev 合進 master（`RELEASE_BRANCH`）

> 🔄 **2026-12-07 使用者拍板（個人開發、沒有 QA 層）**：人工實測只在 Dev 做一次（dev-review 不再於合併前等人工測試）；
> 合進 Dev 只做一般 review（dev-review 的 code ＋ 落點），安全審查只在合 master 前做一次 —— 省資源。

兩段中間隔著「在 Dev 上測試」—— 那是**執行依賴**（要人去跑），不是確認摩擦，
所以段一結束後**停在那裡等測試結果**，不自動往下接段二。段二可以在之後任何 session 由使用者觸發。

AutoMerge 是收尾鏈的最後一棒（dev-start → 實作 → dev-review → SessionLog → **AutoMerge**）。
它不做新功能、不修需求、不順手重構。過程中發現 code 有問題 → **回 dev-review 修**，不在 AutoMerge 裡硬修。

### 2. 唯一硬 PAUSE 類型 = 合進 master 前

全流程只有一種 ⛔ 核可型暫停：**合進 master 之前** —— 段二合進 `RELEASE_BRANCH`（Phase 10.3）；分支規則例外 repo 的段一直接合正式分支時也算（Phase 7.2.5 第 5 點）；含 merge 前的 SHA 漂移再檢查。
MUST 單獨取得使用者核可 —— chain 前的 confirm 不覆蓋它，「全部幫我做完」這類概括核可也不涵蓋它。

> 🔄 **2026-12-07 使用者拍板**（政策代號 `DEV-MERGE-NO-CONFIRM`）：段一合進 Dev **不再停下確認**（Phase 7.2.5 檢查通過就 merge、執行後告知）。
> Dev 是測試用的整合分支，合進去之後還有 Dev 實測，以及合 master 前的安全審查與 ⛔ 確認把關。

其餘動作（commit + push、開 MR、MR 前 SHA 漂移檢查、合進 Dev）**執行後告知**，不停下等核可。

但以下情況仍要停 —— 它們是**判斷缺口**，不是確認摩擦：
- review 出現 NEEDS_HUMAN（AI 無法自行裁定的 finding）
- 衝突解法涉及語意取捨（兩邊邏輯都要留、或要選一邊）
- 本來該查得到的值查不到（目標分支、狀態 id、版本規則……）

### 3. feature 只合進 dev 等價分支；master 只透過段二從 Dev 合入

`TARGET_BRANCH` 是該 repo 的 dev 等價分支（`Dev` / `develop` / `Release` …）。
找不到時停下問，**不因為「找不到」就把 feature 直接合進 master**。
唯一例外：專案設定檔 `## 分支規則例外` 欄登記的 repo —— 那是正確選擇，不是 fallback（這類 repo 沒有段二）。

master 只接受從 Dev 合入（段二），**不接受 feature branch 直接合入**。
段二合的是**整條 Dev**，裡面可能有別張單、還沒測完的東西 —— 所以段二確認前 MUST 列出
「Dev 有、master 沒有」的全部 commit，標出哪些不屬於本次工單，讓使用者知道自己在放行什麼。

### 4. AutoMerge 必含 Review 階段（段一條件式、段二安全審查必跑）

- **段一（合進 Dev）**：dev-review 已審過同一份改動 ⇒ **預設不重審**。只有在 dev-review PASSED 之後
  feature branch 又多了 commit 或 diff（Phase 2 同步 base 解了衝突、Phase 4 有新 commit、別人 push 進來）時，
  才對 MR 完整 diff 用 `REVIEW_SKILL` 重審一次（2026-12-07 使用者拍板：避免同一份 diff 審兩次）
- **段二（合進 master）**：**一律**對 `RELEASE_BRANCH..TARGET_BRANCH` 的全部改動 spawn `security-reviewer`（Phase 10.2）——
  這是整條流程**唯一**的安全審查，不可省；帶入內容照 `dev-review` Step 3「Spawn `security-reviewer` 時帶入的上下文」段
- 該 repo 沒有 ReviewSkill → 一起客製補齊；覺得不適用要先問使用者，不可靜默拿掉。

### 5. 發布前自掃：離開本機的文字，因果陳述要標來源

MR / PR description 是會被別人引用的「事實」。送出前用與 `code-reviewer` 第 7 步「因果註解稽核」
**完全同一套**的判準掃一遍（語意 single source：全域 CLAUDE.md「因果陳述 MUST 標明『查證』或『推論』」段）：
逐句找因果 / 機制 / 斷言（「因為」「導致」「所以不會」「不影響」「已解決」），檢查有沒有標 ✅ / 🔶 / ⬜ 或附出處。
最常見的錯誤形態是**「附了出處但因果是推的」** → 那要標 🔶 不是 ✅。
受檢物是「有沒有誠實標明來源」，不是「對不對」。

**擺放位置的原則**：自掃 MUST 放在「description 已產生、還沒送出」之間。
檢查一個 gate 有沒有效，要同時問：**那個 gate 執行時，受檢物已經存在了嗎？**

### 6. 狀態要說實話：進了 master 才算完成

- 合進 Dev 成功 → `STATE.merged = true`；工單**還沒完成**（還要在 Dev 測、還要進 master），
  ticket master 維持 `merging`、`next_chain` 改成 `promote`，Jira 不切「完成」
- 合進 master 成功 → `STATE.promoted = true` → Jira transition → 完成（用專案設定檔登記的 `target_status_id`）→ 才可 seal
- 沒合成（`--no-mr` / merge 前選 no / merge 失敗後放棄 / 中斷 / Dev 測試沒過）→ 對應欄位維持 `false`，
  **不切 Jira、不 seal**，停下問使用者要不要改狀態、改成什麼，不自行猜
- 已在目標狀態 → skip，不重複打 API
- 沒有段二的 repo（分支規則例外）→ 合進目標分支即完成，行為同單段式

`STATE.merged` / `STATE.promoted` 是 dev-review Step 7 決定 `sealed` / 維持 `merging` 的依據，必須如實回報。

### 7. 可中斷、可 resume

每完成一個 phase 就把 `STATE` 寫進 ticket master「## 狀態追蹤」的 `### AutoMerge` 子節。
中斷後下次觸發 → 讀 `STATE` 從斷點接續，不重做已完成的步驟（尤其不重複 bump 版本、不重複開 MR）。

### 8. 只 stage 該 stage 的東西

commit 一律指定路徑，**禁用 `git add -A` / `git add .`**。
不 force push 到共用分支；不改 branch protection；不刪別人的分支。

---

## 二、客製欄位（mock-location 實際值）

| 欄位 | 值 | 來源 |
|---|---|---|
| `TARGET_BRANCH` | `Dev` | 全域分支規則；專案設定檔 `## 分支規則例外` 登記為無 |
| `RELEASE_BRANCH` | `master` | repo 現況 |
| `PROMOTE_METHOD` | 開 GitHub PR（`Dev` → `master`），用 merge commit 合；要不要打 tag 未拍板，第一次走段二時在 10.3 問使用者（答案記進 ticket master，改本檔另走 skill-change review） | 使用者 2026-12-07 拍板 |
| `DEV_TEST` | 合進 Dev 後在本機從 `Dev` build debug APK，`adb install -r` 到使用者的 Android 手機，照 ticket master `### test-plan` 的 Dev 實測清單由使用者實機測；AI 可用 `adb shell dumpsys location` / `adb logcat` 輔助。沒有部署環境 | 專案設定檔 `## 測試與部署環境` |
| `REMOTE` | `origin`（`github.com/playgames0926/mock-location`，private） | repo 現況 |
| `PLATFORM` | GitHub，用 `gh` CLI | remote URL |
| `MERGE_METHOD` | 段一 feature → Dev：GitHub PR，**merge commit**（`gh pr merge --merge`）；不加 `--delete-branch` —— feature 分支保留到段二合進 master 之後（Phase 10.7）才刪本地與遠端 | 使用者 2026-12-07 拍板 |
| `BUILD_CMD` / `TEST_CMD` | `./gradlew assembleDebug testDebugUnitTest lintDebug`（PowerShell 用 `.\gradlew.bat`），三項都要 BUILD SUCCESSFUL；指令的唯一來源是 `REVIEW_SKILL` 的「必跑驗證」段 | `.claude/skills/ReviewSkill/ReviewWorkflow.md` |
| `CI_GATE` | 無 —— repo 沒有 `.github/workflows`；以 Phase 3 本機驗證代替 | repo 現況（2026-12-07 查） |
| `VERSION_RULE` | 合 master 時自動 bump：`app/build.gradle.kts` 的 `versionCode` +1、`versionName` 第三段 +1；細節見 Phase 10「段二客製步驟」第 1 步（10.0.5） | 使用者 2026-12-07 拍板 |
| `REVIEW_SKILL` | `.claude/skills/ReviewSkill/ReviewWorkflow.md` | repo 現況 |
| `target_status_id` | 無（GitHub Issues 沒有 status id）—— 「完成」＝ `gh issue close <編號> --reason completed`，進度用 label `status: in-progress` / `status: on-dev` | GitHubIssueSkill、本檔 Phase 8.3 / 10.5 |
| `MR_TEMPLATE` | 無 repo template；用 Phase 5.2 的格式 | repo 現況 |
| `REVIEWERS` | 無（個人 repo，只有使用者一人） | repo 現況 |

---

## 三、STATE（跨 phase / 跨 session 的狀態）

```
STATE = {
  ticket:        <單號>,
  source_branch: <feature branch>,
  target_branch: <TARGET_BRANCH>,
  base_sha:      <Phase 2 記錄的目標分支 SHA>,
  version_bump:  none | bumped | already-bumped,
  pushed:        true | false,
  mr_url:        <MR/PR 連結或空>,
  review_rounds: <MR 階段 review 跑了幾輪>,
  merged:        true | false,      # 段一：已合進 TARGET_BRANCH
  dev_tested:    true | false,      # 使用者回報 Dev 測試通過
  release_sha:   <Phase 10.1 記錄的 RELEASE_BRANCH SHA>,
  promote_url:   <Dev→master 的 MR 連結或空>,
  promoted:      true | false,      # 段二：已合進 RELEASE_BRANCH
  # mock-location 客製欄位（記下當下就寫進 ticket master，跨 session resume 時才有值可用）
  approved_feature_sha: <7.2.5 記下的 feature HEAD SHA，Phase 8 --match-head-commit 用>,
  reviewed_dev_sha:     <10.2 安全審查時的 Dev HEAD SHA，10.3 比對與 10.4 --match-head-commit 用>,
}
```

---

## 四、Phase 骨架（每段寫「這段要達成什麼」，做法由客製版補上）

### Phase 0 — 接手與 resume 判定
- 讀 ticket master：`status` 應為 `merging`、frontmatter 有 `next_chain: automerge`；`### AutoMerge` 子節有 STATE → 從斷點接續
- 讀到 `--no-mr` 參數 → 本次只做到 push（Phase 4），`STATE.merged = false`
- 客製（mock-location）：無其他觸發參數；`--no-mr` 以外的參數一律不認，遇到就問

### Phase 1 — 確認位置
- 目前在 feature branch 上、working tree 乾淨（SessionLog 已 commit feature code）
- `TARGET_BRANCH` 確實存在於 remote
- 不在保護分支上；在的話停下（這代表前面的流程出錯了）

### Phase 2 — 同步 base
- `git fetch` 目標分支，**記錄 base SHA** 進 STATE
- feature branch 落後目標分支 → 依客製策略 merge / rebase 目標分支進來；有衝突 → 能機械解的解、涉及語意取捨的停下問
- 客製（mock-location）：用 `git merge origin/Dev`（不 rebase —— feature 分支已 push，rebase 要 force push）；有解衝突 → 回 Phase 3 重跑本機驗證，且 Phase 7.1 條件 2 命中、要重審

### Phase 3 — 本地驗證
- 跑 `BUILD_CMD` / `TEST_CMD`；失敗 → 回 dev-review，不在這裡修
- 客製（mock-location）：`./gradlew assembleDebug testDebugUnitTest lintDebug`（見 `BUILD_CMD`）。可接受的既有失敗：無。lint warning 不擋（目前 3 個：targetSdk 非最新、`allowBackup` 已棄用、未設 App 圖示），lint error 擋

### Phase 4 — 版本與提交
- **4.0 版本號**：依 `VERSION_RULE` 判斷；已經 bump 過（resume 或 SessionLog 已做）→ `version_bump = already-bumped`，不重複 bump
- **4.1 commit + push**：有新變更（版本檔、衝突解法）才 commit，message chain `git-commit-message`；push 到 `REMOTE`。**執行後告知**
- 客製（mock-location）：段一**不 bump**，`version_bump = none`；版本號只在段二「段二客製步驟」第 1 步（10.0.5）處理

### Phase 5 — 準備 MR
- **5.1 MR 前 base SHA 漂移檢查**：重新 fetch，比對 STATE.base_sha；有漂移 → 回 Phase 2 再同步一次（執行後告知，不等核可）
- **5.2 產 MR description 草稿**：依 `MR_TEMPLATE`；內容來自 ticket master（工單摘要、實作重點、測試結果），不憑記憶寫。
  引用 issue 一律寫 `Refs #<編號>`；範本裡若有 `Closes` / `Fixes` 改掉（理由見 10.5）
- 客製（mock-location）：標題 `#<編號> <issue 標題>`；description 四段 —— 摘要（做了什麼）、實作重點（條列，對應 ticket master 動作項 / Group 1）、驗證（本機驗證結果 + dev-review 結論 + 「Dev 實測待合進後進行」）、`Refs #<編號>`；結尾附全域規定的 attribution 行

### Phase 6 — 開 MR
- **6.0 發布前自掃**：對 5.2 的草稿跑精神第 5 條；未標記的直接補標或改寫（自己寫的文字，不用問）；發現斷言其實查不到根據 → 停下告訴使用者
- **6.1 建立 MR / PR**：來源 = feature branch、目標 = `TARGET_BRANCH`；連結寫進 STATE.mr_url。**執行後告知**
- 客製（mock-location）：`gh pr create --base Dev --head <feature branch> --title ... --body-file <草稿檔>`（草稿檔放 `C:\Temp\mock-location-<編號>\pr-description\`）；不指派 reviewer、不加 label / milestone

### Phase 7 — MR 階段 review 與 merge 前把關
- **7.1 Review（條件式，見精神「AutoMerge 必含 Review 階段」條）**：dev-review 審的是 commit 前的 working tree、不記 commit hash，
  所以**不比 HEAD**，改用下列可客觀判斷的條件，**命中任一就重審**（用 `REVIEW_SKILL` 審 MR 完整 diff：目標分支...feature branch）：
  1. feature commit 帶 `[review-stale]` tag（SessionLog 判定 dev-review PASSED 之後又有改動）
  2. Phase 2 同步 base 時有解衝突
  3. feature branch 上有 dev-review PASSED 之後、且不是 Phase 4 版本號 bump 的 commit（含別人 push 進來的）
  4. 判斷不出來（紀錄缺漏）→ 一律重審，不可當成「沒變」
  全部沒命中 → **跳過**，記 `review_rounds: 0（dev-review 已審同一份 diff）`
- **7.2 處理 finding**（7.1 有跑才有）：CRITICAL → 回 dev-review Step 3 重跑（不在 AutoMerge 內硬修）；NEEDS_HUMAN → 停下問；其餘依 ReviewSkill 規則
- **7.2.1 CI gate**：依 `CI_GATE` 等 pipeline 結果；失敗 → 回 dev-review
- **7.2.5 merge 前檢查（2026-12-07 使用者拍板：合進 Dev 不停下等核可，檢查通過就 merge、執行後告知）**：
  1. 再做一次 base SHA 漂移檢查；有漂移 → 回 Phase 2 再同步
  2. 記下 feature branch 的 HEAD SHA，Phase 8 merge 時綁定它（之後 head 若又多了 commit，merge 失敗、回 7.1 重新判定）
  3. 以下任一情況**改為停下問**（判斷缺口，不是確認摩擦）：7.1 / 7.2 有未處理的 NEEDS_HUMAN、CI 逾時（CI 失敗照 7.2.1 回 dev-review）、Phase 2 的衝突解法涉及語意取捨
  4. 使用者事先明示「先別合 / 只開 PR」或帶 `--no-mr` → `STATE.merged = false`，跳 Phase 9
  5. ⛔ **專案設定檔 `## 分支規則例外` 登記的 repo**（`RELEASE_BRANCH` 為「無」，段一目標就是正式分支，不論分支名叫什麼）→ **不適用「不停下」**：先照 10.2 第 1 項跑 `security-reviewer`（`base` = `TARGET_BRANCH`、`head` = feature branch，Critical / High → 不合、回 dev-review 修；NEEDS_HUMAN → 停下問），再照 10.3 的硬 PAUSE 呈現（「Dev 測試結果」欄填「不適用：無 Dev」）並等使用者明確回 `[yes]` / `[no]`，`[no]` → `STATE.merged = false`，跳 Phase 9（2026-12-07 使用者拍板：只有合進 Dev 等整合分支才不問；每次合進正式分支前都要有安全審查）
  6. 合進 Dev 後回報時一併列出：MR 連結、review 結果摘要、CI 狀態、merge commit
- 客製（mock-location）：7.1 重審最多 3 輪（同 dev-review auto-fix 上限），超過停下交使用者；無 CI（`CI_GATE` 無），7.2.1 跳過；7.2.5 記下 feature 分支的 HEAD SHA（`git rev-parse origin/<feature>`），寫進 `STATE.approved_feature_sha`，Phase 8 merge 綁定它

### Phase 8 — Merge 進 Dev
- **8.1 merge**：依 `MERGE_METHOD` 執行
- **8.2 確認真的 merge 了**：查 MR 狀態 / 目標分支是否含該 commit，確認後 `STATE.merged = true`；失敗 → 回報原因、問使用者要重試還是放棄
- **8.3 狀態**：有段二 → ticket master 維持 `merging`、`next_chain: promote`，**Jira 不切完成**；GitHub issue 換 label：
  `gh issue edit <編號> --add-label "status: on-dev" --remove-label "status: in-progress"`（issue 維持 open，仍留在未完成清單上）。
  label 不存在時先 `gh label create "status: on-dev"`（見 GitHubIssueSkill「gh 操作」段）；
  沒有段二（分支規則例外）→ Jira transition → 完成（`target_status_id`），已在完成 → skip
- **8.4 寫工作日誌**：`STATE.merged = true` 後 chain `WorklogSkill`，記一筆到 `D:\Repo\工作日誌\<ISO 年>\<ISO 年>-W<週>.html`（issue / repo / branch / 摘要 / commit / PR / 合進 Dev 時間 / 主檔）。沒合進 Dev → 不寫
- 客製（mock-location）：`gh pr merge <PR> --merge --match-head-commit <STATE.approved_feature_sha>`（記下之後 head 若又多了 commit，merge 會失敗，回 7.1 重新判定要不要重審），**不加** `--delete-branch`；沒有 Dev 環境可部署 —— Dev 實測由使用者在本機從 `Dev` build APK 裝到手機（見 `DEV_TEST`）

### Phase 9 — 段一收尾，等 Dev 測試
- **9.0 沒 merge 的分支**（`STATE.merged = false`）：不切 Jira、不 seal，問使用者 Jira 要不要改狀態、改成什麼
- **9.1 本地清理**：`git fetch --prune`、切回目標分支並更新。⛔ **feature branch（本地與遠端）保留到段二合進 master 之後才刪** ——
  Dev 實測 FAIL 時要切回它繼續改（dev-review Step 6）。`MERGE_METHOD` 的「merge 後刪來源分支」不可在段一套用
- **9.2 回報**：把完整 STATE 寫進 ticket master `### AutoMerge` 子節，交回 dev-review Step 7
- **9.3 Dev 實測**：chain `test-record`，帶入 ticket master `### test-plan` 本輪的 Dev 實測清單（dev-review Step 5.5 交付的那份）＋ `DEV_TEST` 的環境說明。
  **到此停下等使用者在 Dev 實測回報**（執行依賴）。結果交 dev-review Step 6 處理：全過 → 寫 `- 結果：` 行後進 Phase 10；有 FAIL → dev-review Step 6 切回 feature 分支修，修完重走段一
- 客製（mock-location）：`git fetch --prune` → `git checkout Dev` → `git pull --ff-only`；Dev 實測要用的 APK 由 9.3 在 `Dev` 上跑 `./gradlew assembleDebug` 產出，路徑 `app/build/outputs/apk/debug/app-debug.apk`，有接手機時 AI 代跑 `adb install -r`（adb 不在 PATH 上，用專案設定檔 `## 測試與部署環境` 登記的完整路徑）

### Phase 10 — 段二：Dev → master（升版）

**觸發**：dev-review Step 6 判定 Dev 實測全過，或使用者表示要上 master（「測過了 / 可以上 master / 合回 master」），任何 session 都可觸發。
讀 ticket master：`next_chain: promote` 且 `STATE.merged = true` 才進入；否則說明現況、不執行。

- **10.0 測試結果**：讀 `### test-plan` 本輪有無 `- 結果：` 行（dev-review Step 6 寫的）。
  有全部 PASS / PASS 含 SKIP / 測試豁免 → `dev_tested = true` 往下；沒有 → 回 9.3 等 Dev 實測，不合 master；
  沒過 → `dev_tested = false`，回 dev-review Step 6 在 feature 分支修（新的修正走完整段一再回來），不合 master
- **10.1 盤點要放行的內容**：fetch，記錄 `release_sha`；列出 `RELEASE_BRANCH..TARGET_BRANCH` 的全部 commit，
  標出**不屬於本工單**的（別張單、還沒測過的）。有不屬於本單的 → 在 10.3 明確列給使用者看
- **10.2 驗證**：
  1. **安全審查（必跑，整條流程唯一一次）**：spawn `security-reviewer`，`base` = `RELEASE_BRANCH`、`head` = `TARGET_BRANCH`，
     審 Dev 比 master 多出的**全部**改動（不論有沒有碰到敏感區域）；帶入內容照 `dev-review` Step 3「Spawn `security-reviewer` 時帶入的上下文」段。
     Critical / High → **不合 master**：列出 finding 與它來自哪張單的 commit，回該單的 feature 分支走 dev-review Step 6 loop 修
     （修安全 finding 時 dev-review 會重 spawn `security-reviewer`），修完重走段一、再回本步；NEEDS_HUMAN → 停下問。結果寫進 ticket master `### AutoMerge` 子節
  2. 依 `CI_GATE` 確認 Dev 的 pipeline 狀態；`PROMOTE_METHOD` 為 MR → 開 Dev→master 的 MR，連結寫進 `promote_url`（執行後告知）
- **10.3 ⛔ merge 前硬 PAUSE**：
  1. 再做一次 `release_sha` 漂移檢查
  2. 呈現：要合入 master 的 commit 清單（本單 / 非本單分開）、Dev 測試結果、安全審查結果、CI 狀態、合入方式
  3. 等使用者明確回 `[yes]` / `[no]`。段一自動合進 Dev、chain 前的核可、概括核可**都不算**核可
  4. `[no]` → `STATE.promoted = false`，跳 10.6
- **10.4 merge 進 master**：依 `PROMOTE_METHOD` 執行；確認 master 確實含 Dev 的 HEAD 後 `STATE.promoted = true`
- **10.5 Jira transition → 完成**：用 `target_status_id`；已在完成 → skip。移除 `next_chain`，交回 dev-review 寫 `sealed`。
  GitHub issue 的做法：`gh issue close <編號> --reason completed`（關 issue ＝ 從 `task-manager` / `cc` 的未完成清單拿掉），
  再 `gh issue edit <編號> --remove-label "status: on-dev"`；移 label 失敗不影響關單。
  ⛔ 一律明確執行關單，不依賴 PR 的 `Closes #<編號>` —— 那只在合進 repo 的**預設分支**時生效，而本機 repo 的預設分支是 Dev，
  寫在 feature→Dev 的 PR 會在段一就提早關單、寫在 Dev→master 的 PR 則不會關。PR 描述引用 issue 一律寫 `Refs #<編號>`，不寫 `Closes` / `Fixes`。
  沒有段二的分支規則例外 repo，在 8.3 做同樣的關單動作
- **10.6 沒合成**：不切 Jira、不 seal、保留 `next_chain: promote`，問使用者 Jira 要不要改狀態
- **10.7 清理 feature branch**（`STATE.promoted = true` 後）：依 `MERGE_METHOD` 的刪分支設定刪本地 / 遠端 feature branch（段一時保留的那條）
- 客製（mock-location）：要不要打 tag 見 `PROMOTE_METHOD`；沒有正式部署（不上架）；用 merge commit 合，master 會多一個 Dev 沒有的 merge commit，**不回同步**（下次段二的 PR 會自然帶過去，內容無差異）

#### 段二客製步驟（mock-location，依執行順序；與上面骨架對應的步驟號寫在括號內）

1. **10.0.5 版本號（排在 10.1 盤點之前，讓 bump commit 也進盤點清單與安全審查）**：
   1. 前置：`git checkout Dev` → `git pull --ff-only` → `git status --short` 必須為空（不空就停下問）
   2. resume 檢查：`STATE.version_bump` 已是 `bumped` / `already-bumped` → 跳過本步；`git log origin/Dev..Dev` 有未 push 的 bump commit → 只補 `git push origin Dev`，記 `bumped`
   3. 比對 `origin/master` 與 `origin/Dev` 的 `app/build.gradle.kts` 的 `versionCode`：
      - master 沒有該檔（首次上 master）或 Dev 的 `versionCode` 大於 master → `version_bump = already-bumped`，不動
      - 兩邊相同，且 `versionName` 是 `x.y.z` 三段數字 → 在 `Dev` 上把 `versionCode` +1、`versionName` 第三段 +1（例 `0.1.0` → `0.1.1`），只 `git add app/build.gradle.kts`，commit `chore(release): bump version to <versionName>`（含 `Refs #<編號>`）後 `git push origin Dev`，`version_bump = bumped`。**執行後告知**
      - 其他情況（Dev 小於 master、`versionName` 不是三段數字、讀不到值）→ **停下問使用者**，不自行判斷
   4. ⚠️ 這個 commit 是唯一允許直接寫在 `Dev` 上的改動（使用者 2026-12-07 拍板「合 master 時自動 bump、commit 進 Dev」），只能動 `versionCode` / `versionName` 兩行
2. **10.2 第 1 步 安全審查**：spawn 前記下 `origin/Dev` 的 HEAD SHA 為 `STATE.reviewed_dev_sha`，審查範圍是 `origin/master..<reviewed_dev_sha>`
3. **10.2 第 2 步 開 Dev → master PR**：
   - description 草稿寫到 `C:\Temp\mock-location-<編號>\promote-description\`，四段：本次放行的 commit（本單 / 非本單分開）、Dev 實測結果（引 `### test-plan` 的 `- 結果：` 行）、安全審查結論、`Refs #<編號>`；結尾附 attribution 行
   - 送出前跑精神第 5 條「發布前自掃」（同 Phase 6.0 判準）
   - `gh pr create --base master --head Dev --title "#<編號> <issue 標題>（Dev → master）" --body-file <草稿檔>`，連結寫進 `promote_url`。**執行後告知**
   - `promote_url` 已有值（10.3 回頭重跑、或 resume）→ 不重開，改 `gh pr edit <promote PR> --body-file <新草稿>` 更新描述（同樣先跑發布前自掃）
4. **10.3 呈現時另外 MUST 包含**：
   - 呈現前 `git fetch`、重新列一次 `git log origin/master..origin/Dev`（不沿用 10.1 的清單）；`origin/Dev` 的 HEAD 不等於 `STATE.reviewed_dev_sha` → 有沒審過的 commit，回 10.1 重新盤點並重跑安全審查，不在這次呈現
   - 明列「合入後會刪 feature 分支 `<名稱>`（本機與遠端）」—— 使用者的 yes 同時涵蓋這個刪除；使用者要保留就在回覆裡說，10.7 跳過
5. **10.4 merge**：`gh pr merge <promote PR> --merge --match-head-commit <STATE.reviewed_dev_sha>`。⛔ **不加 `--delete-branch`**（head 是 `Dev`，加了會嘗試刪 Dev）
6. **10.7 刪 feature 分支**：
   1. `git fetch origin`
   2. 遠端與本機都要已進 master：`git merge-base --is-ancestor origin/<feature> origin/master` 與 `git merge-base --is-ancestor <feature> origin/master` 兩個都 exit 0 才往下；任一不成立 → **停下問**（feature 上有沒進 master 的 commit，刪了會遺失）
   3. `git push origin --delete <feature>` → `git branch -d <feature>`
   4. ⚠️ 不能只靠 `git branch -d` 的拒絕當防線：分支有 upstream 時 `-d` 比的是 upstream，不是 master（2026-12-07 skill-change-reviewer 實測：有未合入 commit 仍 `Deleted branch`、exit 0）

---

## 五、客製版自我檢查（客製完成前逐項確認）

- [ ] 精神段八條都在，沒有被刪或弱化
- [ ] 二、客製欄位每格都填了實際值，或寫明「無」與原因
- [ ] `TARGET_BRANCH` 不是 master（除非專案設定檔登記為例外）
- [ ] master 只從 Dev 合入（Phase 10），feature 沒有任何路徑直接進 master
- [ ] 段一 7.1 review 為條件式（dev-review 後 diff 有變才重審），審的是 MR 完整 diff
- [ ] 段二 10.2 一律跑 `security-reviewer`，範圍是 `RELEASE_BRANCH..TARGET_BRANCH` 全部改動
- [ ] 合 master 前的硬 PAUSE（10.3）在，且沒有被任何「自動 yes」條件繞過；段一 7.2.5 的停下條件（NEEDS_HUMAN / CI 逾時 / 語意衝突 / 使用者事先明示先別合 / 專案設定檔登記的分支規則例外 repo）都在
- [ ] 段一結束停在 9.3 等 Dev 實測，不自動接段二；feature branch 段一不刪
- [ ] Jira「完成」只在進 master 後切（沒有段二的 repo 除外）
- [ ] 發布前自掃排在 description 產生之後、送出之前
- [ ] `STATE.merged` 只在確認 merge 後才設 true
- [ ] 所有 `git add` 都指定路徑
