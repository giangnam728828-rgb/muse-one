# core-domain —— 纯 Kotlin 领域模块

## 职责

- 定义统一的音乐实体模型（`MusicTrack`、`MusicArtist`、`MusicAlbum`、`ProviderId`）；
- 定义音乐平台适配契约（`MusicProvider`、`ProviderDescriptor`、`ProviderCapabilities`、`ProviderAccessStatus`）；
- 定义平台接入授权状态与保守能力声明：默认零能力，未授权状态不得声明真实平台能力；
- 定义搜索请求 / 结果模型（`MusicSearchQuery`、`MusicSearchPage`、`MusicSearchGateway`）；
- 定义 Music Broker 接口与基础用例结构（`MusicBroker`、`SearchMusicUseCase`、`PreparePlaybackUseCase`）；
- 定义播放请求、播放能力与播放控制器契约（含 `PlaybackController.observeSnapshot(): Flow<PlaybackSnapshot>` 响应式状态观察）；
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
├── provider/     # 平台适配契约、接入授权状态与能力声明
├── repository/   # 数据仓库契约
├── result/       # DomainResult / DomainError
└── search/       # 搜索模型与搜索接口
core-domain/src/test/kotlin/  # 纯 JVM 单元测试
```

## 平台接入状态与能力声明（PROVIDER-STATUS-01）

- `ProviderAccessStatus` 表达 **MUSE ONE 应用** 与平台之间的官方接入授权状态：
  `NOT_CONFIGURED`（默认）、`APPLICATION_PENDING`、`AUTHORIZED`、`REJECTED`、`SUSPENDED`、`REVOKED`、`EXPIRED`。
- 该状态与用户个人平台账号登录状态无关；本模块不包含 OAuth、登录、Token、Cookie 或凭证存储。
- `ProviderCapabilities` 的 `supportsSearch` / `supportsStreaming` / `supportsOfflineCache` 默认全部为 `false`；
  `CONTRACT_ONLY` 表示仅有契约、没有实际平台能力。能力声明必须以**实际授权与实际实现**为准，未授权平台不得调用接口。
- `ProviderDescriptor` 的 `accessStatus` 默认 `NOT_CONFIGURED`；未处于 `AUTHORIZED` 状态时禁止声明任何 `true` 能力，
  构造参数校验会拒绝该配置。
- 截至本任务，QQ 音乐、网易云音乐、酷狗音乐、酷我音乐、咪咕音乐均未获得任何授权、均未接入；
  官方客户端跳转不等同于 API 或 SDK 授权，不能据此声明能力或调用接口。

## 播放状态观察契约（PLAYBACK-OBSERVE-01）

- `PlaybackSnapshot` 是统一播放状态快照模型，构造时校验位置/时长非负；
- `PlaybackController.snapshot` 用于读取当前快照，`PlaybackController.observeSnapshot(): Flow<PlaybackSnapshot>` 用于通过 Flow 持续观察快照变化（订阅后获得当前状态并接收后续变化，取消收集即停止订阅）；
- 领域层只定义接口，不绑定 `StateFlow`、`SharedFlow`、Android 生命周期或 Media3，也不承诺后台播放、跨进程同步、精确进度刷新频率或恢复能力；
- 未来由 `core-player` 实现状态发布，`app`/UI 层订阅展示。
