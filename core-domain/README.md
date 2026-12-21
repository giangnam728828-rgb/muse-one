# core-domain —— 纯 Kotlin 领域模块

## 职责

- 定义统一的音乐实体模型（`MusicTrack`、`MusicArtist`、`MusicAlbum`、`ProviderId`）；
- 定义音乐平台适配契约（`MusicProvider`、`ProviderDescriptor`、`ProviderCapabilities`）；
- 定义搜索请求 / 结果模型（`MusicSearchQuery`、`MusicSearchPage`、`MusicSearchGateway`）；
- 定义 Music Broker 接口与基础用例结构（`MusicBroker`、`SearchMusicUseCase`、`PreparePlaybackUseCase`）；
- 定义播放请求、播放能力与播放控制器契约；
- 定义数据仓库契约（`MusicRepository`、`ProviderCatalogRepository`）；
- 定义领域结果类型与错误类型（`DomainResult`、`DomainError`）。

## 依赖约束

本模块为纯 Kotlin 模块，不依赖 Android SDK、Compose、Media3、Room 或任何具体平台 SDK。
其他实现模块（`core-adapters`、`core-player`、`core-data`、`core-auth`）只依赖本模块的契约，
由 `app` 装配层负责组合实现。

## 目录结构

```
core-domain/src/main/kotlin/com/giangnam728828/museone/domain/
├── broker/       # Music Broker 接口与基础用例
├── model/        # 音乐实体模型
├── playback/     # 播放请求与能力契约
├── provider/     # 平台适配契约
├── repository/   # 数据仓库契约
├── result/       # DomainResult / DomainError
└── search/       # 搜索模型与搜索接口
core-domain/src/test/kotlin/  # 纯 JVM 单元测试
```
