# Netflix Dual Official Subtitles (Morphe Patch)

在 Netflix Android 全螢幕播放器上同時顯示第二條**官方原生字幕軌**，採用獨立 overlay 與背景字幕下載／hydration，完全不改寫原廠 `SubtitleView`、不碰主語言選擇邏輯，也不含任何 DRM 或防篡改繞過。

> Pure-Java Morphe extension + Kotlin patch bundle for displaying a second official Netflix subtitle track simultaneously via an independent overlay.

在 Netflix「App 設定」點「雙官方字幕 / Dual Official Subtitles」，可切換開關並設定預設第二語言、位置、字體大小、底色不透明度與時間偏移。首次開啟時預設英文。

播放時開啟「音訊與字幕」，點底部「雙字幕」選擇第二軌。選「設定」可調整位置、字體與時間。選 OFF 可關閉副字幕。

## 支援版本 / Supported Target

- Package: `com.netflix.mediaclient`
- Version: `9.96.1 build 16 74920` (`ARM64_V8A`, `versionCode: 74920`, `XAPK`)
- Patch Name: `Dual Official Subtitles` (`default = true`)

## 與 KazeXor `1.164.0` 混打方式 / Coexistence with KazeXor

本 bundle **不內建**防篡改／簽章繞過。搭配 KazeXor `1.164.0` 使用時，請在 Morphe Manager 切換到 **Expert Mode**，一次同時勾選兩個 bundle 進行**單次混打**（不要二次重打）：

1. 在 Morphe Manager 加入 KazeXor `patches-1.164.0.mpp` 與本專案產出的 `patches-1.0.0.mpp`。
2. 切換至 **Expert Mode**，選擇原廠 Netflix `9.96.1 build 16 74920` XAPK。
3. 同時啟用 KazeXor 預設 patch 與本專案的 `Dual Official Subtitles`，執行一次 patch。

若使用 `morphe-desktop` CLI：

```bash
java -jar morphe-desktop-2.8.0-all.jar patch \
  --patches=patches-1.164.0.mpp \
  --patches=patches/build/libs/patches-1.0.0.mpp \
  --result-file=result.json \
  --out=netflix-kazexor-plus-dualsubs.apk \
  Netflix_9.96.1_74920_arm64-v8a.xapk
```

## 架構與共存保證 / Architecture Guarantees

- **100% 純 Java Extension**：套件 `io.github.nekoouo.extension.netflix.dualsubs`，ProGuard 僅保留自有套件，不含 Kotlin stdlib、Gson、OkHttp 或編譯期 annotation 類別。
- **獨立儲存**：偏好設定使用獨立 `SharedPreferences("neko_netflix_dual_subs")`。
- **零衝突 Hook**：只 hook `PlaylistVideoView`（並限制僅 `PlayerActivity` 宿主生效，忽略瀏覽頁預告片）、原廠語言選單 `oPN.d_()` 與 App 設定頁 `ppO.onCreate(Bundle)`；不觸碰 `SubtitleView` (`o.kGB.setCues`)、`nf_language_manager`、`elapsedRealtime` 超時邏輯或 `libkxguard.so`。
- **多格式與容錯**：支援 `webvtt-lssdh-ios8` → `imsc1.1` → `dfxp-ls-sdh`（排除 `nflx-cmisc` 點陣圖字幕、`nflx://dummy` 與 live `SegmentTemplate`），支援同 profile 多 CDN URL 與次優先 profile 自動 fallback、日文振假名 `tts:ruby="text"` 過濾、巢狀 `<div>` 偏移與 `CDATA` 區段。
- **Patch-time 驗證**：所有混淆符號皆透過字串與結構指紋解析並注入 `DualSubsConfig`，改版失配時在 patch 期立即拋出 `PatchException`。

## 建置與測試 / Build & Test

需要 JDK 17+ 與 Android SDK。將 ANDROID_HOME 指向 SDK 根目錄。本機驗證使用 Android Studio JBR 25。

```bash
./gradlew clean test :patches:buildAndroid :patches:generatePatchesList --no-daemon
```

Gradle 在 D8 打包後檢查補丁索引、Manifest、根目錄 classes.dex 與 extensions/extension.mpe。

產出檔案：
- `patches/build/libs/patches-1.0.0.mpp`
- `patches-list.json`

## 已知限制 / Known Limitations

- 補丁宣告 Patcher-Version 2.9.0。手機端建議使用內建 Patcher 2.9.0 以上的 Morphe Manager。
- UI 與本機字幕下載已通過 Robolectric 模擬。手機匯入、實際串流與線上字幕仍待真機驗證。
- 若未來 Netflix 升級導致內部結構變動，patch 期會 fail-fast 拒絕套用，需同步更新指紋與目標版本。
- 本專案為 GPLv3 授權，僅提供 patch 邏輯，不含任何 Netflix 原始碼或 APK。
