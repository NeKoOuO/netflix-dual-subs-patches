module: patches/src/main/kotlin/io/github/nekoouo/patches/netflix/dualsubs/
level: L2
parent: ../../../../../../../../../../CLAUDE.md
members:
  Constants.kt: 補丁目標定義，Morphe 相容性設定
  DexSearchUtils.kt: 兩個符號解析器共用的工具，結構搜尋函式
  DualSubsPatch.kt: 寫入設定並注入播放、選單與設定頁回呼，Dual Official Subtitles 補丁
  ManifestSymbolResolver.kt: 解析 NetflixBridge 所需的內部名稱，軌道與快取符號表
  SymbolResolver.kt: 定位 DualSubsPatch 的注入點，播放、語言視窗與設定頁注入位置
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
