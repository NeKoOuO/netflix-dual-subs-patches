project: Netflix Dual Official Subtitles - 官方第二字幕軌
stack: Gradle 9.9.4 + Morphe Gradle 2.3.1 + Morphe Patcher 2.9.0 + Kotlin + Java
directory:
  extensions/: Java 選軌、字幕解析、主副字幕縮放與黑邊定位。入口見 extensions/extension/src/main/java/io/github/nekoouo/extension/netflix/dualsubs/CLAUDE.md
  patches/: Kotlin DEX 指紋解析與注入。入口見 patches/src/main/kotlin/io/github/nekoouo/patches/netflix/dualsubs/CLAUDE.md
  gradle/: 版本目錄與 Wrapper
config:
  patches/build.gradle.kts: D8 打包與 Android MPP 結構驗證
  settings.gradle.kts: 載入 Morphe 外掛與 R8 規則
  gradle/libs.versions.toml: 定義 Patcher 與 API 驗證依賴
