# DfxWheel

DfxWheel 是一款免費、開源的 Android 音檔播放 app，DSP 音效引擎直接移植自 FxSound 的 DfxDsp。10 段等化器，加上 Fidelity、Ambience、Surround、Dynamic Boost、Bass 五個效果與預設，還有 Bypass A/B，讓你隨時切回原聲比較。資料夾可巢狀匯入管理，手動切歌有 1 秒交叉淡化；直版用圓盤旋轉調音量，橫版是動態卡帶展示頁，面板與卡帶殼的顏色都能自己選。

沒有廣告、沒有追蹤，播放完全離線。線上更新預設為手動，不按檢查就不連網。支援八種語言，整體以 AGPL-3.0 授權。

DfxWheel is a free, open-source Android audio player whose DSP engine is a direct port of FxSound's DfxDsp. It offers a 10-band equalizer, five effects — Fidelity, Ambience, Surround, Dynamic Boost, and Bass — plus presets and a Bypass A/B switch for instant comparison with the original sound. Folders import as a nested playlist, manual track switches crossfade over one second, portrait mode adjusts volume by circling a rotary wheel, and landscape mode becomes an animated cassette display. Panel and cassette-shell colours are yours to pick.

No ads, no tracking, and playback is fully offline. Online updates default to manual: nothing connects until you check. Eight languages are supported, and the project is licensed under AGPL-3.0.

DfxWheel は、DSP 音響エンジンに FxSound の DfxDsp を直接移植した、無料・オープンソースの Android 音声プレーヤーです。10 バンドイコライザーに、Fidelity、Ambience、Surround、Dynamic Boost、Bass の 5 つのエフェクトとプリセットを搭載し、Bypass A/B で原音とすぐに聴き比べられます。フォルダは階層のまま取り込め、手動で曲を切り替えると 1 秒のクロスフェードがかかります。縦画面では回転ホイールを回して音量を調整し、横画面ではアニメーションするカセット表示になります。パネルとカセットシェルの色も自由に選べます。

広告なし、トラッキングなし、再生は完全オフライン。オンライン更新は手動が初期設定で、確認ボタンを押すまで接続しません。8 言語に対応し、ライセンスは AGPL-3.0 です。

---

**下載 / Download / ダウンロード:** [GitHub Releases](https://github.com/Shuh-Taiwan/DfxWheel/releases/latest)

Support / 支持 / サポート: [Ko-fi](https://ko-fi.com/shuhtaiwan)

**宣傳片 / Promo video**

[![DfxWheel 宣傳片](https://img.youtube.com/vi/fY5EvH6OlHo/hqdefault.jpg)](https://www.youtube.com/watch?v=fY5EvH6OlHo)

**截圖 / Screenshots**

<img src="docs/screenshots/IMG_3183.jpeg" width="220" alt="DfxWheel screenshot">
<img src="docs/screenshots/IMG_3178.jpeg" width="220" alt="DfxWheel screenshot">
<img src="docs/screenshots/IMG_3175.jpeg" width="220" alt="DfxWheel screenshot">
<img src="docs/screenshots/IMG_3177.jpeg" width="220" alt="DfxWheel screenshot">
<img src="docs/screenshots/effects.svg" width="220" alt="DfxWheel effects">
<img src="docs/screenshots/IMG_3174.jpeg" width="220" alt="DfxWheel screenshot">
<img src="docs/screenshots/IMG_3172.jpeg" width="220" alt="DfxWheel screenshot">

---

## 功能 / Features

- **播放清單**：多選音檔或整個資料夾一次匯入（含子資料夾，依路徑排序），資料夾可收合展開、長按移除整夾，單曲長按拖曳換順序，清單會記住。
- **播放控制**：手動切歌有 1 秒交叉淡化；隨機播放；重複模式四段（關／資料夾／全部／單曲）。
- **音效**：10 段等化器（每段 ±12 dB）、五個效果（各 0–10）、預設與一組自訂預設、Bypass A/B 原聲對比。
- **音量與平衡**：app 內增益與左右平衡；直版圓盤畫圓旋轉調音量。
- **介面**：直版圓盤版面、橫版動態卡帶展示頁；面板與卡帶殼顏色可自訂；全螢幕滿板，邊緣滑切換播放與清單頁。
- **設定**：語言（自動＋8 種）、線上更新（預設手動檢查，只提示、不自行下載安裝）、使用說明。
- **支援格式**：mp3 / m4a / aac / wav / flac / ogg，依裝置解碼器而定。
- **支援語言**：繁體中文、English、日本語、Português (Brasil)、한국어、Español、Français、Deutsch。自動模式下，系統語言不在清單內時顯示英文。

- **Playlist**: import individual files or whole folders (subfolders included, sorted by path); folders collapse and expand, long-press removes a whole folder, tracks reorder by long-press drag, and the playlist is remembered.
- **Playback**: one-second crossfade on manual track switches; shuffle; four repeat modes (off / folder / all / one).
- **Sound**: 10-band EQ (±12 dB per band), five effects (0–10 each), presets plus one custom slot, and a Bypass A/B switch.
- **Volume & balance**: in-app gain and left/right balance; circle the portrait wheel to adjust volume.
- **Interface**: rotary-wheel layout in portrait, animated cassette display in landscape; panel and cassette-shell colours are customizable; full-panel pages with edge-swipe switching between Play and Playlist.
- **Settings**: language (auto + 8 languages), online updates (manual check by default, prompt-only), and a user guide.
- **Formats**: mp3 / m4a / aac / wav / flac / ogg, depending on the device's codecs.
- **Languages**: Traditional Chinese, English, Japanese, Brazilian Portuguese, Korean, Spanish, French, and German. In automatic mode, a system language outside this list falls back to English.

## 用法 / Usage

1. 從螢幕邊緣往內滑（或直版點圓盤 MENU）到「清單」頁，匯入音檔或資料夾。
2. 快點曲目兩下開始播放（單擊只選取）。直版圓盤旋轉調音量；橫版點一下播放／暫停、點兩下左右半上一首／下一首、橫拖 seek、長按叫出選單。
3. 等化器、音效與設定從清單頁下方按鈕進入（橫版長按選單亦同）。

1. Swipe in from a screen edge (or tap MENU on the portrait wheel) to reach the Playlist page and import files or folders.
2. Double-tap a track to play it (single tap only selects). Circle the portrait wheel for volume; in landscape, tap to play/pause, double-tap left/right for previous/next, drag to seek, long-press for the menu.
3. Equalizer, Effects, and Settings open from the buttons below the Playlist (or the landscape long-press menu).

## 建置 / Building

需要 JDK 17、Android SDK platform 33 與 build-tools 34、Android NDK r27c。

```sh
./build.sh
./host_test/run_host_test.sh   # host 離線測試，不需裝置
```

Requires JDK 17, Android SDK platform 33 with build-tools 34, and Android NDK r27c. The commands above build the app and run the host-side offline tests.

## 已知限制 / Known Limitations

- 主要在 Android 13 / arm64-v8a 上實測，其他裝置與版本未廣泛驗證（minSdk 26、targetSdk 33）。
- 聲音不宣稱與 Windows 版逐 sample 相同；Flat 也不是 bit-perfect 直通，要聽原聲請用 Bypass。
- Release APK 以固定簽名發布；自行建置的 debug 版簽名不同，無法直接覆蓋安裝（需先解除安裝）。
- 資料夾瀏覽器看不到未被媒體庫索引的檔案（例如 `.nomedia` 資料夾），這類檔案可用「加入音檔」加入。

- Tested mainly on Android 13 / arm64-v8a; other devices and versions are not broadly verified (minSdk 26, targetSdk 33).
- Sound is not claimed to be sample-identical to the Windows version, and Flat is not bit-perfect passthrough; use Bypass for the original sound.
- Release APKs carry a fixed signature; a self-built debug APK cannot install over them (uninstall first).
- The folder browser cannot see files missing from the media store (e.g. `.nomedia` folders); add those via "Add audio files".

## 授權與上游致謝 / License & Upstream Credits

本專案整體以 **GNU AGPL-3.0** 授權（見 [`LICENSE`](LICENSE)）。DSP 引擎直接移植自 FxSound（fxsound2/fxsound-app）的 `dsp/` 模組（DfxDsp，上游 commit `576eb5d38895af236d7cc6e7fc8fd3f79a3be012`），移植細節見 [`NOTICE`](NOTICE)。感謝 FxSound 團隊以 AGPL-3.0 開源 DfxDsp；「FxSound」為其權利人之商標，本專案與 FxSound 官方無隸屬關係，名稱僅註明引擎來源。

This project is licensed under the **GNU AGPL-3.0** (see [`LICENSE`](LICENSE)). The DSP engine is a direct port of the `dsp/` module (DfxDsp) from FxSound (fxsound2/fxsound-app, upstream commit `576eb5d38895af236d7cc6e7fc8fd3f79a3be012`); see [`NOTICE`](NOTICE) for porting details. Thanks to the FxSound team for open-sourcing DfxDsp under AGPL-3.0. "FxSound" is a trademark of its owner; this project is not affiliated with FxSound, and the name is mentioned only to credit the engine's origin.

## 支持 / Support

如果它幫你省了一點時間或讓音樂更好聽，歡迎請我喝杯咖啡：[Ko-fi](https://ko-fi.com/shuhtaiwan)

If it saves you a little time or makes your music sound better, a coffee helps me keep building it: [Ko-fi](https://ko-fi.com/shuhtaiwan)
