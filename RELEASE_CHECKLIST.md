# Release Checklist / 發布檢查清單

DfxWheel（原暫定名稱 DfxPlay，1.1.1 改名）正式發布前的檢查清單。逐項打勾後才上傳。
Pre-release checklist for DfxWheel (renamed from the provisional DfxPlay in 1.1.1). Check every item before uploading.

---

## 0. 上傳前先確認（需開發者決定）/ Confirm before uploading (developer decisions)

- [x] GitHub 帳號：Shuh-Taiwan（2026-12-25 確認）。
- [x] Repo 名稱：DfxWheel（2026-12-25 確認）。
- [x] 公開與否：先 private 放原始碼，轉 public 時機另行決定（2026-12-25 確認）。
- [ ] 轉 public 前：實機截圖、1.1.3 cover 修復確認、設定頁/線上更新實機驗證（私人倉庫檢查顯示找不到公開版本、公開後完整下載安裝流程）、release 簽名與 Release 附件齊全後才公開。線上更新的 Release APK 必須與已安裝版同一簽名才能覆蓋更新。

## 1. Repo 內容衛生檢查 / Repository hygiene

- [ ] Repo 不含個人資料（姓名以外的私人資訊、住址、電話、email 等）。
      No personal data in the repo.
- [ ] Repo 不含任何帳號、密碼、API 金鑰、token。
      No accounts, passwords, API keys, or tokens.
- [ ] Repo 不含 debug keystore 或任何 `*.keystore` / 簽名私鑰。
      No debug keystore or any `*.keystore` / signing private keys.
- [ ] `.gitignore` 生效：`build/`、`*.apk`、toolchain、`upstream/` 等未被加入版控。
      `.gitignore` is effective: `build/`, `*.apk`, toolchain, `upstream/`, etc. are not tracked.
- [ ] `LICENSE`（AGPL-3.0）與 `NOTICE`（上游來源、commit、移植修改清單）在 repo 根目錄。
      `LICENSE` (AGPL-3.0) and `NOTICE` (upstream origin, commit, modification list) are in the repo root.
- [ ] README 已補實機截圖（直版圓盤、橫版卡帶、等化器、音效頁，放於 `docs/`）。
      README carries real device screenshots (portrait wheel, landscape cassette, EQ, effects) under `docs/`.
- [x] README 已知限制已更新為實際狀態：主要在 SM-N770F / Android 13 實測，1.1.3 cover 修復待覆蓋安裝確認（2026-12-25）。
      README known limitations match reality as of 2026-12-25.

## 2. 建置與測試 / Build & test

- [ ] `./host_test/run_host_test.sh` 離線測試通過。
      Host offline tests pass.
- [ ] `./build.sh` 以 JDK 17、Android SDK platform 33 / build-tools 34、NDK r27c 乾淨建置成功。
      Clean build succeeds with JDK 17, SDK platform 33 / build-tools 34, NDK r27c.
- [ ] 實機（Samsung SM-N770F / Android 13）安裝測試：播放、seek、EQ、五效果、預設、Bypass、清單、語言切換。
      On-device test (SM-N770F / Android 13): playback, seek, EQ, five effects, presets, Bypass, playlist, language switching.
- [ ] 版本號（versionCode / versionName）已更新且與 CHANGELOG、tag 一致。
      versionCode / versionName updated and consistent with CHANGELOG and the tag.

## 3. 簽名 / Signing

- [ ] 準備 release keystore（妥善備份；遺失將無法以同一簽名更新）。
      Release keystore prepared and backed up (losing it means no same-signature updates).
- [ ] 發布 APK 以 release keystore 簽名，**不是** debug 簽名（debug 簽名僅供測試）。
      Release APK signed with the release keystore, **not** debug-signed (debug signing is for testing only).
- [ ] 簽名後驗證 APK 可安裝、簽名資訊正確。
      Signed APK installs and signature verifies.

## 4. 對應原始碼（AGPL-3.0 義務）/ Corresponding source (AGPL-3.0 obligation)

- [ ] 準備與發布 APK 對應的完整原始碼 zip（對應原始碼 zip）：包含建置所需全部原始碼與腳本，不含 keystore / 個人資料 / toolchain。
      Corresponding-source zip prepared: all source and scripts needed to build the released APK, without keystores / personal data / toolchain.
- [ ] 原始碼 zip 內的 `LICENSE` 與 `NOTICE` 齊全。
      `LICENSE` and `NOTICE` included in the source zip.
- [ ] （建議）以乾淨目錄解壓原始碼 zip 實際建置一次，確認可重現建置。
      (Recommended) Unzip the source zip in a clean directory and build once to confirm reproducibility.

## 5. Tag 與 Release / Tag & release

- [ ] 建立版本 tag（例如 `v1.0.0`），指向發布 commit。
      Version tag created (e.g. `v1.0.0`) pointing at the release commit.
- [ ] CHANGELOG 該版條目由草稿改為定稿（日期、內容確認，移除「草稿」註記）。
      CHANGELOG entry finalized (date and contents confirmed, draft note removed).
- [ ] GitHub Release 附上附件（見下方規劃）與 sha256 清單。
      GitHub Release created with the attachments below and the sha256 list.

### Release notes 草稿 / Release notes draft

```markdown
## DfxWheel v1.1.4

Android 音檔播放 app，DSP 引擎直接移植 FxSound 的 DfxDsp，AGPL-3.0。
原暫定名稱 DfxPlay，1.1.1 改名 DfxWheel。目標 Samsung SM-N770F / Android 13 / arm64-v8a
（minSdk 26、targetSdk 33），方向自動旋轉（直/橫都支援）。

An Android audio player with a DSP engine ported directly from FxSound's
DfxDsp, licensed under AGPL-3.0. Renamed from the provisional DfxPlay to DfxWheel in 1.1.1.
Target: Samsung SM-N770F / Android 13 / arm64-v8a (minSdk 26, targetSdk 33),
auto-rotation (portrait and landscape).

### 功能 / Features
- 資料夾巢狀匯入與管理、清單選取落點匯入、隨機、四段重複（關/資料夾/全部/單曲）、seek
- 手動切歌 1 秒交叉淡化（自動接歌不淡化）
- 直版 click wheel 旋轉調音量；橫版動態卡帶展示頁，cover 全彩填滿
- 面板色與卡帶殼色各自 HSV 選色，cover 不被殼色染色
- 10 段 EQ（±12 dB）、Fidelity / Ambience / Surround / Dynamic Boost / Bass（0–10）
- 預設 Flat / Music / Movies / 人聲 / Bass + 自訂、Bypass A/B（亮＝效果開、暗＝原聲）
- 8 種語言（繁體中文 / English / 日本語 / Português (Brasil) / 한국어 /
  Español / Français / Deutsch）；簡體中文刻意不支援，自動模式顯示英文
- 設定頁：語言、線上更新（預設手動，不按檢查不連網；可開自動檢查只提示）、使用說明（8 語全文）
- 播放離線；線上更新走 GitHub Release 下載 APK 後跳系統安裝確認

### 已知限制 / Known limitations
- Flat 不是逐 sample 直通（optimizer 永遠在鏈上）；原聲請用 Bypass
- 聲音不宣稱與 Windows 版逐 sample 相同
- 主要在 SM-N770F / Android 13 實測，其他裝置未廣泛驗證
- （1.1.3 cover 修復與 1.1.4 設定頁/線上更新的實機確認狀態依發布時實際情況填寫）

### 附件 / Attachments
- DfxWheel-v1.1.4.apk（release 簽名）
- DfxWheel-v1.1.4-source.zip（對應原始碼，AGPL-3.0）
- SHA256SUMS.txt

### 授權 / License
AGPL-3.0。DSP 引擎移植自 FxSound（fxsound2/fxsound-app）dsp/ 模組，
上游 commit 576eb5d38895af236d7cc6e7fc8fd3f79a3be012，詳見 NOTICE。

### 支持 / Support
https://ko-fi.com/shuhtaiwan
```

### 附件規劃 / Attachment plan

| 附件 / Attachment | 說明 / Notes |
| --- | --- |
| `DfxWheel-vX.Y.Z.apk` | release keystore 簽名的發布 APK（非 debug 簽名） |
| `DfxWheel-vX.Y.Z-source.zip` | 對應原始碼 zip（AGPL-3.0 義務） |
| `SHA256SUMS.txt` | 上述檔案的 sha256 清單 |

- [ ] sha256 清單已產生並核對（`sha256sum` 對 APK 與 source zip 各算一次）。
      sha256 list generated and verified for both the APK and the source zip.
- [ ] 附件檔名版本號與 tag / CHANGELOG 一致。
      Attachment file names match the tag / CHANGELOG version.

## 6. 發布後 / After release

- [ ] 從 GitHub 下載附件驗證：APK 可安裝、sha256 相符、source zip 可解壓。
      Download attachments back from GitHub and verify: APK installs, sha256 matches, source zip extracts.
- [ ] 更新 README 的下載連結（如有）。
      Update download links in README if any.
- [ ] 記錄發布版本、tag、keystore 備份位置（位置記錄不進 repo）。
      Record released version, tag, and keystore backup location (location notes stay out of the repo).
