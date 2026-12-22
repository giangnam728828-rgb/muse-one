# core-domain —— 纯 Kotlin 领域模块

## 职责

- 定义统一的音乐实体模型（`MusicTrack`、`MusicArtist`、`MusicAlbum`、`ProviderId`）；
- 定义音乐平台适配契约（`MusicProvider`、`ProviderDescriptor`、`ProviderCapabilities`、`ProviderAccessStatus`）；
- 定义平台接入授权状态与保守能力声明：默认零能力，未授权状态不得声明真实平台能力；
- 定义搜索请求 / 结果模型（`MusicSearchQuery`、`MusicSearchPage`、`MusicSearchGateway`）；
- 定义 Music Broker 接口与基础用例结构（`MusicBroker`、`SearchMusicUseCase`、`PreparePlaybackUseCase`）；
- 定义播放来源、播放请求、播放能力与播放控制器契约（`PlaybackSource`、`PlaybackRequest`，含 `PlaybackController.observeSnapshot(): Flow<PlaybackSnapshot>` 响应式状态观察）；
- 定义数据仓库契约（`MusicRepository`、`ProviderCatalogRepository`、`FavoriteRepository`、`LocalAudioRepository`）；
- 定义本地音频资源模型（`LocalAudioFile`）及本地音频导入/移除契约与用例（`LocalAudioSelection`、`LocalAudioMetadata`、`UriPermissionGateway`、`AudioMetadataReader`、`LocalAudioOperationCoordinator`、`ImportLocalAudioUseCase`、`RemoveLocalAudioUseCase`）；
- 定义本地音频播放资源释放契约（`LocalAudioPlaybackResourceReleaser`，不依赖 Media3/Android，供移除流程在共享资源锁内调用）与本地播放准备用例（`PrepareLocalAudioPlaybackUseCase`）；
- 定义可停止并清空当前媒体项的播放控制器扩展 `StoppablePlaybackController`（不改变既有 `PlaybackRequest` / `PlaybackSource` 字段语义）；
- 定义本地收藏领域模型（`FavoriteSource`、`FavoriteTrackDraft`、`FavoriteTrack`，可选 `localAudioId` 关联本地音频）与业务用例；
- 定义领域结果类型与错误类型（`DomainResult`、`DomainError`）。

## 依赖约束

本模块为纯 Kotlin 模块，不依赖 Android SDK、Compose、Media3、Room 或任何具体平台 SDK。
其他实现模块（`core-adapters`、`core-player`、`core-data`、`core-auth`）只依赖本模块的契约，
由 `app` 装配层负责组合实现。

## 目录结构

```
core-domain/src/main/kotlin/com/giangnam728828/museone/domain/
├── broker/       # Music Broker 接口与基础用例
├── favorite/     # 收藏领域模型、Favorite 用例（FavoriteUseCases）与契约
├── localaudio/   # 本地音频资源领域模型（LocalAudioFile）
├── model/        # 音乐实体模型
├── playback/     # 播放来源、播放请求与能力契约
├── provider/     # 平台适配契约、接入授权状态与能力声明
├── repository/   # 数据仓库契约（含 FavoriteRepository）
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

## 播放来源契约（PLAYBACK-SOURCE-CONTRACT-01）

- `PlaybackRequest` 保留曲目元数据（`track: MusicTrack`），播放身份改由 `source: PlaybackSource` 明确表达，不再要求所有请求都携带 `ProviderId`。
- `PlaybackSource.Provider(providerId: ProviderId, providerTrackId: String)`：平台曲目来源，`providerId` 非空、`providerTrackId` 非空；仅表达来源身份，不代表平台已获授权或具备真实播放能力。
- `PlaybackSource.LocalAudio(localAudioId: String, uri: String? = null)`：本地音频文件来源，不需要 `ProviderId`；`localAudioId` 为稳定非空身份标识（不依赖标题/艺人），`uri` 为可选本地资源引用字符串，本阶段仅保存字符串，不解析、不访问、不下载。
- 两种来源为互斥的 sealed 变体，不会混淆；不得使用虚构 `ProviderId` 代表本地文件，也不得把 `providerId` 改为 nullable。
- 仅使用纯 Kotlin 类型，不引入 Android `Uri`、`Media3` 或 Android `Context`；`PlaybackSnapshot`、`PlaybackStatus`、`PlaybackController` 职责不变。

## 本地音频资源契约（LOCAL-AUDIO-DATA-01）

- `LocalAudioFile`（`domain.localaudio`）：独立于收藏记录的本地音频资源模型，字段 `audioId`（非空身份）、`contentUri`（非空字符串引用，不使用 Android `Uri`）、`displayName`（非空）、`mimeType`（可空）、`durationMs`（可空且非负）、`titleFallback`（非空）、`importedAtEpochMs`（非负）。领域层不执行文件 I/O。
- `LocalAudioRepository`（`domain.repository`）：`registerAudioFile`（相同 `audioId` 幂等返回已有记录）、`getAudioFile`（不存在返回 `NotFound`）、`observeAudioFiles`（`Flow`，按导入时间倒序、audioId 倒序）、`removeAudioFile`（不存在返回 `NotFound`）。
- 删除音频资源保留关联收藏：仅将收藏的 `localAudioId` 置空，不删除用户收藏元数据（数据库外键 `ON DELETE SET NULL`）。
- `FavoriteTrackDraft` / `FavoriteTrack` 增加可选 `localAudioId`：普通手动录入收藏为 `null`；`FavoriteSource.Local` 可关联有效音频；`FavoriteSource.Provider` **不得**关联本地音频（构造校验拒绝）；`FavoriteSource.Local` 仍表示本地元数据来源，不得替换为音频 URI；不得把 `contentUri` 写入 `artworkUri`。
- 导入音频资源不自动创建收藏；既有收藏来源身份与幂等规则保持不变。

## 本地音频导入与移除用例（LOCAL-AUDIO-IMPORT-01）

- `LocalAudioRepository` 新增 `findAudioFileByContentUri(contentUri)`：按完整 `contentUri` 精确匹配返回 `Success(file)` 或 `Success(null)`；空白返回 `InvalidInput`。当前 Schema v2 无 `contentUri` 唯一索引，去重为应用层串行查询策略。
- `UriPermissionGateway`：`hasPersistedReadPermission(contentUri): DomainResult<Boolean>`（`Success(true)` 已持有、`Success(false)` 明确未持有、`Failure` 无法确认且为不含 URI/原始异常的通用错误）、`takePersistedReadPermission`、`releasePersistedReadPermission`（仅读取授权；释放已不存在的授权按幂等成功）；`AudioMetadataReader`：`readMetadata(contentUri)` 返回 `LocalAudioMetadata(displayName, mimeType?, durationMs?, titleFallback)`。
- `LocalAudioOperationCoordinator`：`ImportLocalAudioUseCase`、`RemoveLocalAudioUseCase` 与后续播放准备流程共享的操作协调器，内部持有**单一互斥锁**并串行化所有本地音频资源关键区（查询记录、检查/获取/释放授权、播放资源释放、注册/删除记录），提供 `runImportExclusive`、`runRemovalExclusive`、`runPlaybackPreparationExclusive` 与通用 `runExclusive`，全部使用同一把锁；由 `AppContainer` 单例装配注入。采用全局单锁而非按 `contentUri`/`audioId` 的细粒度锁，是为了避免同一记录的导入、移除与播放准备使用不同锁键而导致交错。锁只覆盖短关键区，不得在整个播放期间持有，等待锁支持取消，异常时释放锁。
- `LocalAudioPlaybackResourceReleaser`：纯 Kotlin 播放资源释放契约，`releaseCurrentLocalAudio(localAudioId)` 通过 `stopAndClearCurrentLocalAudioIfMatches` 原子入口仅当当前播放/准备资源匹配该 `localAudioId` 时停止播放、清除 MediaItem 并发布 `PlaybackSnapshot(IDLE, currentTrackId = null)`；空闲或当前为其他资源时幂等成功且不影响其他曲目；重复调用不抛异常；实现方不得再次申请协调器锁。
- `StoppablePlaybackController`：在 `PlaybackController` 基础上增加 `stopAndClear()`（清空当前媒体项、发布 IDLE，但不销毁应用级播放器实例）；`release()` 仍表示幂等释放播放器且释放后禁止继续使用。
- `PrepareLocalAudioPlaybackUseCase`：在 `runPlaybackPreparationExclusive` 内按稳定 `localAudioId` 实时查询数据库、检查持久读取授权（`Success(false)`→Unavailable，`Failure`→安全错误，禁止自动重新申请 SAF）、使用数据库最新 `contentUri` 构造现有 `PlaybackRequest + PlaybackSource.LocalAudio` 并调用 `PlaybackController.prepare`；准备失败清理临时身份，不伪造成功。若准备被取消，在 `NonCancellable` 中按 `localAudioId` 原子清理本次临时资源，不误停其他曲目，清理失败不覆盖原始取消异常。
- `ImportLocalAudioUseCase`：校验 `content://` 与授权 flags → `findAudioFileByContentUri`（已有记录时先检查授权状态：已持有直接复用；**确认**未持有才用本次选择重取授权并复用；检查失败直接返回通用失败，不假定不存在也不返回虚假成功）→ 取得持久读取授权 → 读取元数据 → 生成稳定 `audioId`（默认 UUID）→ `registerAudioFile`。整个流程在共享协调器内执行。取得授权后任意失败（元数据/注册/异常）均尽力释放授权；协程取消在 `NonCancellable` 中清理后重新抛出 `CancellationException`；清理失败不覆盖原始失败语义且不记录 URI/异常内容。
- `RemoveLocalAudioUseCase`：在共享协调器内按 audioId 读取记录 → 调用 `LocalAudioPlaybackResourceReleaser` 释放匹配的当前播放资源（失败则保留记录与授权）→ 检查授权状态（检查失败则停止并保留记录、返回通用错误）→ 已持有则先释放（释放失败则停止并保留记录；确认不存在按幂等成功）→ 再调用 `removeAudioFile`；数据库删除失败时授权已释放，重试时授权不存在仍可完成删除。仅移除资源登记并释放授权，不删除设备音频文件，关联收藏保留。
- 并发语义：同一资源的导入与移除同时触发时由共享协调器完全串行化，不会出现授权与数据库记录变更交错，也不会出现数据库记录删除后又被重新取得授权且无对应记录的孤儿状态；最终结果等价于某一串行执行顺序。

## 本地收藏领域用例层（FAVORITES-USECASE-01）

`com.giangnam728828.museone.domain.favorite` 包提供四个面向应用的收藏业务用例，
均只依赖 `FavoriteRepository` 领域接口，不依赖 `FavoriteRepositoryImpl`、`FavoriteDao`、Room Entity 或数据库：

| 用例 | 职责 | 返回 |
|---|---|---|
| `AddFavoriteUseCase` | 委托 `FavoriteRepository.addFavorite(draft)`，保持相同来源幂等返回既有记录的语义，不修改元数据快照与收藏时间 | `DomainResult<FavoriteTrack>` |
| `RemoveFavoriteUseCase` | 按 `favoriteId` 删除，保留 `DomainError.NotFound` | `DomainResult<Unit>` |
| `ObserveFavoritesUseCase` | 直接返回 `FavoriteRepository.observeFavorites()` 的响应式 `Flow`，保留列表排序与增删变化，不在用例内 `first()`/`toList()` | `Flow<DomainResult<List<FavoriteTrack>>>` |
| `GetFavoriteUseCase` | 按 `favoriteId` 查询单条收藏，保留 `NotFound` 等失败语义 | `DomainResult<FavoriteTrack>` |

- UseCase 只做业务编排与委托，**不直接访问 Room**，不重复字段校验，不吞掉协程取消信号，不改变错误类型；
- 持久化、事务、并发幂等与存储异常 → `DomainResult` 的映射由 `core-data` 的 `FavoriteRepositoryImpl` 负责；
- 用例无全局单例或可变状态，可独立实例化与测试（`FavoriteUseCasesTest` 使用 Fake 仓库验证）；
- 本任务未提供 `IsFavoriteUseCase`，`FavoriteRepository.isFavorite()` 接口保留；
- 四个用例不代表已经开发收藏 UI 或 ViewModel。
