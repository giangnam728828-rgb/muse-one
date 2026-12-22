# MUSE ONE 应用基础架构说明

## 1. 目标与边界

本文件描述 APP-FOUNDATION-01 建立的应用基础架构、LOCAL-LIBRARY-01 建立的本地收藏持久化能力、
PROVIDER-STATUS-01 建立的平台接入状态与能力声明契约、PLAYBACK-OBSERVE-01 建立的播放状态响应式观察契约、
LOCAL-LIBRARY-WIRING-01 建立的本地收藏应用装配、FAVORITES-USECASE-01 建立的本地收藏领域用例层、
FAVORITES-USECASE-WIRING-01 建立的收藏 UseCase 应用层装配、FAVORITES-PRESENTATION-01 建立的本地收藏
Presentation 层（ViewModel + Compose 页面 + 导航入口）、FAVORITES-LOCAL-ENTRY-01 建立的手动录入本地曲目功能，
LOCAL-AUDIO-DATA-01 建立的本地音频资源模型与 Room Schema v2，以及 LOCAL-AUDIO-IMPORT-01 建立的 SAF 本地音频导入与管理：
Compose 主题与设计 Token、Navigation Compose 导航入口、纯 Kotlin 领域模块、Version Catalog、Room 本地数据库及模块依赖原则。
当前**不包含真实音乐平台业务**（不接入音乐平台、不实现搜索、播放、账号登录或云端同步）。

## 2. 模块依赖图

```mermaid
graph TD
    app["app<br/>MainActivity / NavHost / pages / wiring"]
    ui["core-ui<br/>Compose theme / tokens / components"]
    domain["core-domain<br/>pure Kotlin models & contracts"]
    adapters["core-adapters<br/>platform adapter contracts"]
    player["core-player<br/>playback contracts + Media3"]
    data["core-data<br/>repository contracts + Room"]
    auth["core-auth<br/>auth infrastructure"]

    app --> ui
    app --> domain
    app --> adapters
    app --> player
    app --> data
    app --> auth
    adapters --> domain
    player --> domain
    data --> domain
    auth --> domain
```

**依赖规则：**

- `app` 为应用装配层，可依赖全部模块；
- `core-adapters`、`core-player`、`core-data`、`core-auth` 只依赖 `core-domain` 契约；
- `core-domain` 为纯 Kotlin 叶子模块，不依赖任何其他项目模块或 Android SDK；
- `core-ui` 为 UI 基础叶子模块，不依赖任何其他项目模块，不持有导航控制器；
- `core-adapters` **不依赖** `core-player`；跨模块协作通过 `core-domain` 契约与 `app` 装配层完成；
- 依赖图为有向无环图，不存在循环依赖。

## 3. core-domain 契约内容

`core-domain` 为纯 Kotlin JVM 模块（`kotlin-jvm`），不依赖 Android SDK、Compose、Media3、Room
或任何平台 SDK。当前仅包含基础模型与接口，不含平台实现：

| 包 | 内容 |
|---|---|
| `domain.model` | `MusicTrack`、`MusicArtist`、`MusicAlbum`、`ProviderId` |
| `domain.provider` | `MusicProvider`、`ProviderDescriptor`、`ProviderCapabilities`、`ProviderAccessStatus` |
| `domain.search` | `MusicSearchQuery`、`MusicSearchPage`、`MusicSearchGateway` |
| `domain.broker` | `MusicBroker`、`SearchMusicUseCase`、`PreparePlaybackUseCase` |
| `domain.playback` | `PlaybackSource`、`PlaybackRequest`、`PlaybackCapability`、`PlaybackStatus`、`PlaybackSnapshot`、`PlaybackController`、`LocalAudioPlaybackResourceReleaser` |
| `domain.favorite` | `FavoriteSource`（`Provider` / `Local`）、`FavoriteTrackDraft`、`FavoriteTrack`（可选 `localAudioId`）、`AddFavoriteUseCase`、`RemoveFavoriteUseCase`、`ObserveFavoritesUseCase`、`GetFavoriteUseCase` |
| `domain.localaudio` | `LocalAudioFile`（独立本地音频资源模型，`contentUri` 为纯字符串）、`LocalAudioSelection`、`LocalAudioMetadata`、`UriPermissionGateway`、`AudioMetadataReader`、`LocalAudioOperationCoordinator`、`ImportLocalAudioUseCase`、`RemoveLocalAudioUseCase` |
| `domain.repository` | `MusicRepository`、`ProviderCatalogRepository`、`FavoriteRepository`、`LocalAudioRepository`（含 `findAudioFileByContentUri`） |
| `domain.result` | `DomainResult`（Success/Failure）、`DomainError` 及 `map/onSuccess/onFailure` |

`core-domain` 公开接口暴露 `Flow`，因此在 `core-domain/build.gradle.kts` 以 `api(libs.kotlinx.coroutines.core)` 声明生产 API 依赖。

### 平台接入授权状态与能力声明（PROVIDER-STATUS-01）

- **两层概念严格区分：**
  - `ProviderAccessStatus` 表示 **MUSE ONE 应用层面** 的平台接入授权状态，取值：
    `NOT_CONFIGURED`（默认，尚未配置官方接入）、`APPLICATION_PENDING`（申请或审核中）、
    `AUTHORIZED`（已取得相应官方授权）、`REJECTED`（申请被拒绝）、`SUSPENDED`（授权或服务暂时暂停）、
    `REVOKED`（授权已撤销）、`EXPIRED`（授权已过期）。
  - 该状态**不是**用户个人的 QQ 音乐、网易云音乐等平台账号登录状态；本阶段不实现用户 OAuth、登录、Token、Cookie 或凭证存储。
- **能力声明保守化：**
  - `ProviderCapabilities` 三项能力（`supportsSearch` / `supportsStreaming` / `supportsOfflineCache`）默认全部为 `false`；
    `ProviderCapabilities.CONTRACT_ONLY` 明确表示仅有契约、没有任何实际平台能力。
  - 声明 `MusicProvider` 接口或拥有一个平台名称，不代表具备搜索、播放或离线缓存能力；每项能力必须由**已获准且已经实现**的适配器显式声明。
  - `ProviderDescriptor.accessStatus` 默认 `NOT_CONFIGURED`；构造时校验：仅当 `accessStatus == AUTHORIZED` 时才允许 `capabilities` 中出现 `true`，否则抛出 `IllegalArgumentException`，防止未授权状态错误宣称真实平台能力。
- **合规边界：** 未授权平台不得调用任何接口，也不得宣称具备真实平台能力。截至本任务，QQ 音乐、网易云音乐、酷狗音乐、酷我音乐、咪咕音乐五个平台均**未**因本任务获得任何授权，均未接入；即使未来提供官方客户端跳转，也不等同于 API 或 SDK 授权，不能据此声明或调用平台接口。

### 播放状态观察契约（PLAYBACK-OBSERVE-01）

- `PlaybackSnapshot` 是所有播放状态的统一快照模型（状态、当前曲目 ID、位置、时长），并自带非负位置/时长校验。
- `PlaybackController.snapshot`：读取当前播放状态快照（一次性读取），保留原有属性与类型。
- `PlaybackController.observeSnapshot(): Flow<PlaybackSnapshot>`：提供响应式状态观察。观察者订阅后应获得当前快照并在后续状态变化时收到新快照；取消 Flow 收集后实现应停止该观察者订阅。
- 领域层只定义接口与契约，不负责具体播放实现，也不在接口中绑定 `StateFlow`、`SharedFlow`、Android 生命周期或 Media3。
- 未来由 `core-player` 负责实现状态发布，`app` 或 UI 层负责订阅与展示；具体实现不得让状态观察依赖 UI 生命周期才能工作，且发布的快照必须满足 `PlaybackSnapshot` 校验规则。
- 本契约不承诺后台播放、跨进程同步、精确播放进度刷新频率或播放器恢复能力。

### 播放来源契约（PLAYBACK-SOURCE-CONTRACT-01）

- `PlaybackRequest(track, source, startPositionMs, autoPlay)`：用明确的 `source: PlaybackSource` 替代原先强制要求的 `providerId: ProviderId`。
- `PlaybackSource.Provider(providerId, providerTrackId)`：平台曲目来源，携带真实非空 `ProviderId` 与非空平台曲目标识；不表示平台已获授权或已实现播放。
- `PlaybackSource.LocalAudio(localAudioId, uri = null)`：本地音频文件来源，不要求 `ProviderId`；`localAudioId` 稳定非空（不以标题/艺人作为身份），`uri` 为可选本地资源引用字符串（本阶段不解析/不访问）。
- 来源为 sealed 类型，Provider 与 LocalAudio 身份互不混淆；禁止用虚构 ProviderId 表示本地文件或把 `providerId` 改成 nullable；不引入 Android `Uri`、Media3 或 `Context` 到 `core-domain`。
- 既有 `PlaybackSnapshot`（位置/时长非负约束）、`PlaybackStatus`、`PlaybackCapability`、`PlaybackController` 契约与职责保持不变。

### 本地音频播放与移除并发协调（PLAYBACK-LOCAL-COORDINATION-01）

- **播放资源释放契约：** `LocalAudioPlaybackResourceReleaser.releaseCurrentLocalAudio(localAudioId): DomainResult<Unit>` 为纯 Kotlin 契约，由后续播放层实现；仅当当前播放器持有/正在准备/播放的资源为匹配的 `PlaybackSource.LocalAudio.localAudioId` 时停止播放、清除 MediaItem 并发布 `PlaybackSnapshot(status = IDLE, currentTrackId = null)`；空闲或当前为其他本地音频/平台曲目时幂等成功且不影响其他曲目。不引入 Media3、ExoPlayer 或播放 UI。
- **共享协调边界：** `LocalAudioOperationCoordinator` 以单一 `Mutex` 提供 `runImportExclusive`、`runRemovalExclusive`、`runPlaybackPreparationExclusive` 与 `runExclusive`；所有入口最终获取同一把锁，且由 `AppContainer` 以应用级单例注入。不得为播放准备、移除或播放资源释放分别建锁；锁只覆盖短关键区，不覆盖整个播放期间。
- **移除顺序：** `RemoveLocalAudioUseCase` 在 `runRemovalExclusive` 内依次：按 `audioId` 查询记录 → 调用播放资源释放契约（失败则停止并保留记录/授权）→ 检查并释放持久读取授权 → 删除数据库记录；数据库删除失败仍保持既有“不伪造成功、可重试”语义。
- **播放准备用例（LOCAL-AUDIO-PLAYBACK-01）：** `PrepareLocalAudioPlaybackUseCase` 已在 `runPlaybackPreparationExclusive` 内按 `localAudioId` 实时查询数据库、检查持久读取授权、使用最新 `contentUri` 构造现有 `PlaybackRequest(source = PlaybackSource.LocalAudio(...))` 并调用 `PlaybackController.prepare`；`Success(false)` 返回 Unavailable，`Failure` 返回安全错误，禁止播放阶段自动重新申请 SAF；失败清理临时身份，不伪造 READY/PLAYING。
- **Media3 本地播放主体（LOCAL-AUDIO-PLAYBACK-01）：** `core-player` 的 `Media3PlaybackController` 是应用级唯一播放器实例，同时实现 `StoppablePlaybackController` 与 `LocalAudioPlaybackResourceReleaser`，使用 ExoPlayer 1.11.1（stable）与标准 `AudioAttributes`，不创建 MediaSession/通知/前台服务。所有播放器命令由内部 `Mutex` 串行化，`stopAndClearCurrentLocalAudioIfMatches` 在同一临界区内完成身份检查、停止、清除 MediaItem、身份清理与 IDLE 发布；进度通过仅有一个活跃 Job 的 250ms 轮询发布，按 Flow 收集者计数启停；释放幂等且释放后所有播放命令被拒绝。
- **当前装配：** `AppContainer` 把同一个 `Media3PlaybackController` 实例同时作为播放控制器与释放实现注入，并装配 `PrepareLocalAudioPlaybackUseCase`；不再使用 NoOp 占位。播放器不放在 Activity/Composable/ViewModel 中。
- **版本/SDK：** Media3 统一升级至 1.11.1（官方 stable，2026-09-10）；该版本依赖元数据要求 compileSdk 36，故所有 Android 模块 compileSdk 36，AGP 8.7.3、Kotlin 2.0.21、targetSdk 35 与无关依赖保持不变，CI 同步安装 `platforms;android-36`。

| Media3 状态 | 领域 `PlaybackStatus` |
|---|---|
| 尚无媒体或清空（`STATE_IDLE` / clear） | `IDLE` |
| 正在准备（`STATE_BUFFERING`） | `PREPARING` |
| `STATE_READY` 且未播放、尚未开始过 | `READY` |
| `STATE_READY` 且未播放、曾开始过 | `PAUSED` |
| `STATE_READY` 且 `isPlaying` | `PLAYING` |
| `STATE_ENDED` | `ENDED` |
| `onPlayerError` / `STATE_ERROR` | `ERROR` |

## 4. Compose 与 Version Catalog 配置

- Kotlin 2.0.21 对应 Compose Compiler Gradle Plugin：`org.jetbrains.kotlin.plugin.compose`（版本 2.0.21），
  在 `app` 与 `core-ui` 中应用并开启 `buildFeatures.compose = true`。
- Compose BOM 固定为 `2024.10.01`，统一管理 Compose UI、Material 3、Tooling 与 UI Test 版本；
  Compose BOM 不负责 Kotlin Compiler 兼容性，编译器版本由 Compose Compiler Plugin 决定。
- 所有插件、AndroidX 基础依赖、Compose BOM、Navigation Compose、Room、Media3、
  security-crypto、测试依赖统一在 `gradle/libs.versions.toml` 中管理；现有依赖版本保持不变。

## 5. Activity 与导航结构

- `MainActivity`（`app`）：仅负责 `setContent { MuseOneApp() }`，不承载业务逻辑。
- `MuseOneApp`：装配 `MuseTheme`、`CrystalFrostBackground` 与 `MuseNavHost`。
- `MuseNavHost`：基于 Navigation Compose，`startDestination = home`；路由定义集中在
  `MuseDestination`（`home`、`reserved`），导航控制器只存在于 `app`，不放入 `core-ui`。
- 页面：`HomeScreen` 为首版基础首页；`ReservedScreen` 为预留扩展验证页，用于验证导航可运行。

## 6. 本地收藏数据流与 Room 结构

### 数据流

```
（未来 UI / ViewModel）
        │
        ▼
Favorite UseCases（core-domain，FAVORITES-USECASE-01）
        │  FavoriteTrackDraft / favoriteId / FavoriteSource
        ▼
FavoriteRepository（core-domain 契约）
        │  DomainResult<FavoriteTrack / Unit / Boolean / List<FavoriteTrack>> + Flow
        ▼
FavoriteRepositoryImpl（core-data）
        │  Room 事务 + 异常 → DomainError 映射（Cancelation 透传，不记录收藏内容日志）
        ▼
FavoriteDao  ──►  MuseDatabase（version = 2，exportSchema = true，AutoMigration 1→2）
                        │
                        ├── SQLite 表 favorite_tracks（含可空 audioId 外键）
                        └── SQLite 表 local_audio_files（独立音频资源）
```

- **来源身份模型**：`FavoriteSource.Provider(providerId, providerTrackId)` 与
  `FavoriteSource.Local(localEntryId)` 明确区分，所有身份字段非空；不直接使用 `MusicTrack`
  作为收藏主实体。`FavoriteSource.Local` 仅表示应用内本地元数据记录，不表示扫描手机文件或导入音频。
- **Entity / 表**：`FavoriteTrackEntity` → `favorite_tracks`，字段包含 `id`（自增主键）、
  `sourceType` / `sourceNamespace` / `sourceItemId`（均 NOT NULL）、`title`、`artist`、
  `album`、`durationMs`、`artworkUri`、`favoritedAtEpochMs`。
- **来源映射**：Provider → `PROVIDER / providerId.value / providerTrackId`；
  Local → `LOCAL / "local" / localEntryId`。
- **唯一约束**：复合唯一索引 `index_favorite_tracks_source_identity(sourceType, sourceNamespace, sourceItemId)`；
  查询排序索引 `index_favorite_tracks_sort(favoritedAtEpochMs, id)`；列表固定排序
  `favoritedAtEpochMs DESC, id DESC`。
- **幂等添加**：`FavoriteDao.insert` 使用 `OnConflictStrategy.IGNORE`，`FavoriteRepositoryImpl`
  在 Room 事务中插入并在冲突时按来源身份读取既有记录返回，保持原元数据快照与收藏时间不变。
- **删除 / 查询**：按 `favoriteId` 删除/查询，不存在映射为 `DomainError.NotFound`；
  数据库异常统一映射为 `DomainError.Unavailable`，不泄漏 Room 异常。
- **观察**：`observeFavorites()` 基于 Room `Flow` + `catch`，数据库异常转成领域错误，列表移除/新增自动更新。
- **Schema 与迁移**：Room Gradle Plugin `androidx.room` 2.6.1 配置 `schemaDirectory("$projectDir/schemas")`；
  v1/v2 Schema 分别提交在 `core-data/schemas/.../MuseDatabase/1.json` 与 `2.json`，
  并挂载为 `androidTest` assets 供 `MigrationTestHelper` 使用。**未配置**任何破坏性迁移策略。

### 本地音频资源模型与 Schema v2（LOCAL-AUDIO-DATA-01）

- **领域模型**：`LocalAudioFile(audioId, contentUri, displayName, mimeType?, durationMs?, titleFallback, importedAtEpochMs)` 位于 `domain.localaudio`；`audioId`、`contentUri`、`displayName`、`titleFallback` 非空，`durationMs` 非负且可空，`mimeType` 可空；不引入 Android `Uri`，不执行文件 I/O。
- **Repository 契约**：`LocalAudioRepository` 提供 `registerAudioFile`（按 `audioId` 幂等）、`getAudioFile`、`observeAudioFiles`（Flow，按 `importedAtEpochMs DESC, audioId DESC`）、`removeAudioFile`；实现 `LocalAudioRepositoryImpl` 位于 `core-data`，数据库异常映射为 `DomainError.Unavailable`，`CancellationException` 透传；不记录用户音频元数据日志，不执行复制/下载/扫描/SAF 授权。
- **收藏关联**：`FavoriteTrackDraft` / `FavoriteTrack` 增加可选 `localAudioId`（默认 `null`）；普通手动录入收藏保持 `null`；`FavoriteSource.Local` 可关联本地音频，`FavoriteSource.Provider` 禁止关联（构造校验拒绝）；`contentUri` 不写入 `artworkUri`；既有来源身份与幂等规则不变；导入音频不自动创建收藏。
- **表结构**：新增 `local_audio_files`（主键 `audioId`，索引 `index_local_audio_files_sort(importedAtEpochMs, audioId)`）；`favorite_tracks` 新增可空 `audioId`、索引 `index_favorite_tracks_audio_id` 与外键 `FOREIGN KEY(audioId) REFERENCES local_audio_files(audioId) ON DELETE SET NULL`。
- **v1 → v2 迁移**：使用 Room `@Database(autoMigrations = [AutoMigration(from = 1, to = 2)])` 生成加性迁移：先创建 `local_audio_files` 表与索引，再重建 `favorite_tracks` 增加 `audioId` 及相关约束、复制既有收藏（旧记录 `audioId = NULL`）并重建原索引；无破坏性迁移配置。删除音频资源时关联收藏保留、`audioId` 自动置空。
- **应用装配**：`AppContainer` 新增延迟初始化的 `localAudioRepository: LocalAudioRepository`（`LocalAudioRepositoryImpl(database)`），不引入 DI 框架，不在启动时扫描文件或初始化播放器。

### 本地音频导入与管理（LOCAL-AUDIO-IMPORT-01）

```
UI（LocalAudioScreen / LocalAudioRoute）
        │ OpenLocalAudioContract（ACTION_OPEN_DOCUMENT，单选、音频 MIME、保留结果 flags）
        ▼
LocalAudioViewModel（导入/移除状态 + observeAudioFiles Flow）
        │
        ├── ImportLocalAudioUseCase ──┐
        │        ├── LocalAudioRepository.findAudioFileByContentUri / registerAudioFile（core-data）
        │        ├── UriPermissionGateway（core-adapters：AndroidUriPermissionGateway）
        │        └── AudioMetadataReader（core-adapters：AndroidAudioMetadataReader）
        └── RemoveLocalAudioUseCase ──┤  共享同一个 LocalAudioOperationCoordinator（单一 Mutex）
                 ├── LocalAudioPlaybackResourceReleaser（与控制器同一实例：原子释放匹配 localAudioId）
                 ├── PrepareLocalAudioPlaybackUseCase（runPlaybackPreparationExclusive）
                 ├── LocalAudioRepository.getAudioFile / removeAudioFile（core-data）
                 └── UriPermissionGateway（释放读取授权）
```

- **SAF：** `OpenLocalAudioContract` 使用 `Intent.ACTION_OPEN_DOCUMENT` + `CATEGORY_OPENABLE`、`type="*/*"`、`EXTRA_MIME_TYPES`（audio/mpeg、mp4、aac、flac、x-flac、ogg、wav、x-wav、3gpp、webm）、`EXTRA_ALLOW_MULTIPLE=false`；`parseResult` 仅接受 `RESULT_OK` 且 `content://` 的单个结果并保留结果 Intent 原始 flags（取消/无效返回 null，不调用 ViewModel）。
- **授权：** `AndroidUriPermissionGateway` 只检查/获取/释放 `FLAG_GRANT_READ_URI_PERMISSION`，不申请写入权限；`hasPersistedReadPermission` 返回 `DomainResult<Boolean>`，区分已持有（`Success(true)`）、未持有（`Success(false)`）与无法确认（`Failure`，通用错误不含 URI/原始异常）；释放已不存在的授权按幂等成功，检查失败时停止且不调用底层释放。`ImportLocalAudioUseCase` 校验 `content://`、读取授权 flag 与可持久化 flag 后才获取持久授权。
- **并发一致性：** `AppContainer` 以应用级单例装配 `LocalAudioOperationCoordinator` 并注入 `ImportLocalAudioUseCase`、`RemoveLocalAudioUseCase` 及后续播放准备入口；两个用例的完整关键区（按 contentUri/audioId 查询记录、检查/获取/释放持久授权、播放资源释放、注册/删除记录）都在同一把共享互斥锁内执行，禁止用例各自创建独立互斥锁；选择全局单锁而非按 URI/audioId 细粒度锁，避免同一资源的导入与移除因锁键不同而交错。授权状态检查失败时：移除以通用错误停止并保留数据库记录，导入不假定授权不存在、不返回虚假成功。UI 层在导入进行时禁用移除、移除进行时禁用导入，并在 ViewModel 中以单一在途门闩拒绝同时提交，仅作辅助保护。
- **去重：** 导入用例先按完整 `contentUri` 精确调用 `findAudioFileByContentUri`，已有记录且授权有效时直接复用；确认授权失效时重新取得授权并复用原记录，不新建资源。当前 Schema v2 **没有** `contentUri` 唯一索引，去重为应用层串行查询策略（不做内容哈希/文件复制、不升级 Schema）。
- **回滚：** 取得持久授权后元数据读取/数据库注册失败（或协程取消）时尽力释放本次授权；取消场景在 `NonCancellable` 中清理后重新抛出 `CancellationException`；清理失败不覆盖原始失败/取消，不记录 URI 或异常内容。
- **元数据：** `AndroidAudioMetadataReader` 通过 `ContentResolver.getType`、`OpenableColumns.DISPLAY_NAME` 与 `MediaMetadataRetriever` 读取 `displayName`、`mimeType`、`durationMs`、`titleFallback`；显示名缺失使用「未命名音频」，嵌入标题缺失使用显示名，时长缺失/非法为 null，MIME 无法识别为 null，明确非音频 MIME 拒绝导入；嵌入式标签读取失败容忍为 null；`MediaMetadataRetriever` 在所有路径释放；资源不可访问返回通用失败（不泄露 URI/名称/异常）。不持久化 artist/album/artwork。
- **移除：** `RemoveLocalAudioUseCase` 在共享协调器内按 audioId 读取记录 → 调用 `LocalAudioPlaybackResourceReleaser.releaseCurrentLocalAudio(audioId)`（匹配当前播放资源则停止/清除/发布 IDLE；否则幂等；失败则保留记录与授权）→ 检查授权状态（失败则保留记录并返回通用失败）→ 若持有授权则先释放（失败则保留记录并返回通用失败）→ 确认已不存在按幂等成功 → 调用 `removeAudioFile`；数据库删除失败时保留可重试状态（授权已释放，重试跳过释放直接删除）。仅移除资源登记并释放 MUSE ONE 的授权，不删除设备上的音频文件；关联收藏保留，`favorite_tracks.audioId` 由外键 `ON DELETE SET NULL` 置空。
- **UI 与装配：** 首页「本地音频库」入口 → `local_audio_library` 路由；`LocalAudioViewModel` 注入导入/移除/播放准备用例、`StoppablePlaybackController` 与 `LocalAudioRepository`，`uiState` 直接收集播放器 `observeSnapshot()`。页面包含导入、列表、每条曲目播放入口、当前曲目状态、播放/暂停、进度条、已播放/总时长、停止、加载/错误重试与移除；错误来自领域/播放器失败而非 UI 推断，不新增 Manifest 权限，不提供平台播放/后台播放。

## 7. 本地收藏领域用例层（FAVORITES-USECASE-01）

```
UI / ViewModel（未来）
        │
        ▼
Favorite UseCases（core-domain：Add / Remove / Observe / Get）
        │   只依赖 FavoriteRepository 接口
        ▼
FavoriteRepository（core-domain 领域接口）
        │
        ▼
FavoriteRepositoryImpl（core-data 实现）
        │
        ▼
FavoriteDao
        │
        ▼
MuseDatabase / Room（favorite_tracks）
```

- **调用关系：** 未来 UI / ViewModel 调用 `AddFavoriteUseCase`、`RemoveFavoriteUseCase`、
  `ObserveFavoritesUseCase`、`GetFavoriteUseCase`；用例只依赖 `FavoriteRepository` 领域接口，
  不依赖 `FavoriteRepositoryImpl`、DAO、Entity 或 Room 类型。
- **UI 不直接依赖 Room：** 页面与 ViewModel 通过领域接口/用例访问收藏数据，Room 仅出现在 `core-data` 与 `app` 装配层。
- **用例职责：**
  - `AddFavoriteUseCase`：委托 `addFavorite(draft)`，保持相同来源重复添加时幂等返回既有记录，不覆盖元数据快照与收藏时间；
  - `RemoveFavoriteUseCase`：按 `favoriteId` 删除，保留 `DomainError.NotFound`；
  - `ObserveFavoritesUseCase`：直接返回仓库的 `Flow<DomainResult<List<FavoriteTrack>>>`，保留列表排序（`favoritedAtEpochMs DESC, id DESC`）与增删响应式更新，不在用例内转换为一次性结果，不拦截取消与异常；
  - `GetFavoriteUseCase`：按 `favoriteId` 查询，保留 `NotFound` 等失败结果。
- **职责边界：** Repository 负责具体数据持久化、事务、并发幂等，以及数据库异常 → `DomainResult` 的既有映射规则；用例不重复校验、不擅自改写错误类型，不直接访问 Room，不使用全局单例或可变业务状态。
- **范围说明：** 四个 UseCase 不代表本任务已经开发收藏 UI 或 ViewModel；`FavoriteRepository.isFavorite()` 暂时保留原接口，本任务不新增 `IsFavoriteUseCase`。

## 8. 本地收藏应用装配（LOCAL-LIBRARY-WIRING-01）

```
MuseOneApplication（Application，应用级容器持有者）
        │  onCreate(): container = AppContainer(this)
        ▼
AppContainer（app/di，应用依赖装配入口，接收 Context 并使用 applicationContext）
        ├── lazy database: MuseDatabase ──► MuseDatabase.getInstance(applicationContext) 单例
        ├── lazy favoriteRepository: FavoriteRepository ──► FavoriteRepositoryImpl(database)
        │                                                           │
        │                                                           ▼
        │                                          core-domain FavoriteRepository 契约
        ├── lazy addFavoriteUseCase: AddFavoriteUseCase ────────────┤
        ├── lazy removeFavoriteUseCase: RemoveFavoriteUseCase ──────┤ 共用同一 Repository 实例
        ├── lazy observeFavoritesUseCase: ObserveFavoritesUseCase ──┤
        └── lazy getFavoriteUseCase: GetFavoriteUseCase ────────────┘
```

- **Application 是应用级容器持有者：** `MuseOneApplication` 在 `AndroidManifest.xml` 的 `<application android:name=".MuseOneApplication">` 注册，在 `onCreate()` 创建 `AppContainer` 并通过公开只读属性 `container` 提供访问；`onCreate()` 不执行任何数据库查询或写入，不承担收藏业务。
- **AppContainer 是应用依赖装配入口：** 接收 `Context` 并统一使用 `applicationContext`；提供延迟初始化的 `database: MuseDatabase`、`favoriteRepository: FavoriteRepository`、`localAudioRepository: LocalAudioRepository` 以及四个收藏 UseCase（见下节）。
- **FavoriteRepository 由 core-data 实现：** 实际实现为 `FavoriteRepositoryImpl`；`FavoriteRepository` 类型来自 `core-domain`，Room 类型只出现在 `app`/`core-data`，不泄漏到 `core-domain`/`core-ui`。
- **MuseDatabase 使用现有单例机制：** 继续复用 `MuseDatabase.getInstance(context)`，不在每个 Activity/Composable 中单独创建数据库。
- **延迟初始化与线程安全：** 数据库和 Repository 均通过 `lazy(LazyThreadSafetyMode.SYNCHRONIZED)` 延迟创建；同一 `AppContainer` 生命周期内重复获取返回同一实例；Application 创建时不访问数据库。
- **后续使用方式：** UI / ViewModel 后续通过 `(application as MuseOneApplication).container` 获取 UseCase 或 `FavoriteRepository` 领域接口使用收藏功能；本阶段未开发收藏 UI，也未在首页调用收藏接口。

### 收藏 UseCase 应用层装配（FAVORITES-USECASE-WIRING-01）

- **AppContainer 是四个 UseCase 的应用级装配入口：** 提供 `addFavoriteUseCase: AddFavoriteUseCase`、`removeFavoriteUseCase: RemoveFavoriteUseCase`、`observeFavoritesUseCase: ObserveFavoritesUseCase`、`getFavoriteUseCase: GetFavoriteUseCase`；UseCase 定义仍位于 `core-domain`，未复制到 `app`。
- **四个 UseCase 共用同一 FavoriteRepository：** 每个 UseCase 构造时注入 `AppContainer` 的同一 `favoriteRepository` 实例，同一 `AppContainer` 生命周期内重复获取返回同一 UseCase 实例。
- **Repository 仍由 core-data 实现：** `FavoriteRepositoryImpl` 是 `FavoriteRepository` 的实际实现；UseCase 只依赖 `FavoriteRepository` 领域接口，不直接依赖 Room、DAO 或 Entity。
- **延迟初始化：** 数据库、Repository 与四个 UseCase 均以 `lazy(LazyThreadSafetyMode.SYNCHRONIZED)` 创建；创建 `AppContainer` 或 `MuseOneApplication` 时不提前初始化任何一项，仅首次访问对应属性时装配；UseCase 首次访问会触发其依赖的 Repository 装配（生产实现中 Repository 构造需要数据库实例），不进行任何数据库查询或写入。
- **范围说明：** 本任务未新增收藏 UI、ViewModel、DI 框架或任何平台能力；未来 ViewModel 通过应用容器获取 UseCase，不必自行创建 Repository。

### 本地收藏 Presentation 层（FAVORITES-PRESENTATION-01）

- **目录与组成：** `app/src/main/kotlin/.../ui/favorites/` 下包含 `FavoritesUiState`（`Loading` / `Success(tracks, isPending)` / `Error(error)`）、
  `FavoritesEvent`（`Added` / `Removed` / `Failed`）、`FavoritesViewModel`、`FavoritesViewModelFactory` 与 `FavoritesScreen` / `FavoritesRoute`；
  ViewModel 位于 `app` 模块，不新增业务模块。
- **建图与装配：** `FavoritesViewModel` 通过构造注入 `AddFavoriteUseCase`、`RemoveFavoriteUseCase`、`ObserveFavoritesUseCase`，不直接创建 Repository/DAO/数据库；
  `MuseNavHost` 在 `favorites` 路由中从 `MuseOneApplication.container` 读取三个共享 UseCase，经 `FavoritesViewModelFactory` 创建 ViewModel（仅在该路由被访问时触发容器延迟装配）。
- **观察与重试：** 使用 `retryTrigger.flatMapLatest { flow { emit(Loading); observeFavoritesUseCase() ... } }` + `combine(isPending)` + `stateIn(viewModelScope, WhileSubscribed(5_000), Loading)`。
  `retry()` 递增触发器，真正重新订阅仓库 Flow（仓库 Flow 在 Failure 后会完成，仅改 UI 状态无法恢复）；`CancellationException` 显式重抛，取消正常传播；意外的非取消异常映射为 `DomainError.Unavailable`。
- **事件与操作：** 添加/删除统一经 `AtomicBoolean` 防重入 + `isPending` 状态驱动防重复提交；成功/失败通过独立 `SharedFlow<FavoritesEvent>` 发送 `Added` / `Removed(favoriteId)` / `Failed(error)`，仅用于 Snackbar 反馈，不作为列表数据源；列表始终来自观察 Flow，不做乐观移除。
- **导航与 UI：** `MuseDestination.Favorites`（路由 `favorites`）；首页新增「查看本地收藏」入口。页面沿用 Crystal Frost Glass + Emerald Green 主题、`MuseGlassCard`、间距与字体 Token，包含标题、加载态、空态、列表（标题/艺人/专辑/时长/来源说明，Local 与 Provider 来源明确区分且标注未同步）、删除入口（Pending 时禁用）、错误与重试按钮、返回首页；不提供任何虚构播放行为或平台同步能力。

### 手动录入本地曲目（FAVORITES-LOCAL-ENTRY-01）

- **页面与状态：** `ui/favorites/` 下新增 `LocalTrackEntryViewModel`、`LocalTrackEntryUiState`（`LocalTrackEntryStatus`: `Idle` / `Saving` / `Saved` / `Error(message)`）、`LocalTrackEntryEvent`（`Saved` / `Failed(message)`）、`LocalTrackEntryViewModelFactory`、`LocalTrackEntryScreen` / `LocalTrackEntryRoute`，以及纯函数校验器 `LocalTrackFormValidator`。表单状态独立于 `FavoritesViewModel`。
- **装配与导航：** 复用 `AppContainer.addFavoriteUseCase`，在 `MuseNavHost` 的 `local_track_entry` 路由中通过 `LocalTrackEntryViewModelFactory` 构造 ViewModel；收藏页新增「手动录入」按钮进入该路由，保存成功事件触发 `popBackStack()` 返回收藏页，保存中/保存后禁用保存按钮，未保存返回直接丢弃表单。`AppContainer` 与 `MuseOneApplication` 未改动，未引入 DI 框架或新依赖。
- **身份与重复录入：** 每次表单校验通过并实际保存时调用 `UUID.randomUUID().toString()` 生成 UUID v4 作为 `FavoriteSource.Local(localEntryId = uuid)`，不使用标题/艺人哈希，不去重；同一首歌重复录入会产生不同 UUID 的独立记录。`FavoriteTrackDraft` 构造抛出的 `IllegalArgumentException` 在 ViewModel 边界捕获并转为 `Error` 状态与 `Failed` 事件。
- **表单校验：** 标题/艺人 trim 后不能为空；专辑、封面 URI trim 后为空转 `null`；时长固定 `mm:ss`（分钟非负整数、秒 00–59、空串表示不填），换算使用 `Math.multiplyExact` / `Math.addExact` 防 Long 溢出；非法输入在对应字段内联报错并阻止提交，不抛出未捕获异常。
- **保存流程：** 校验通过 → 生成 UUID → 构造 `FavoriteTrackDraft` → `AddFavoriteUseCase`；成功发 `Saved` 事件并返回收藏页，列表由 `ObserveFavoritesUseCase` 的 Flow 自动更新（不做乐观更新）；失败保留表单内容并显示错误与 `Failed` 事件；`Saving` 期间通过状态与 `AtomicBoolean` 防止重复提交。仅本地数据库保存，无网络、平台 API、授权或音源能力。

## 9. 设计 Token

设计方向为 **Crystal Frost Glass + Emerald Green**，首版 Token 集中在 `core-ui/theme`：

- `MuseColors` / `MuseLightColorScheme` / `MuseDarkColorScheme`：Material 3 `ColorScheme`，
  主色 Emerald Green，背景为冷色系浅色/深色方案，支持 Light/Dark 与系统主题切换；
- `MuseSpacing`：统一间距（2/4/8/16/24/32/48 dp）；
- `MuseRadius` / `MuseShapes`：统一圆角（12/20/28 dp 等）；
- `MuseTypography`：统一字体层级（headline/title/body/label）；
- `MuseGlassTokens` + `MuseGlassCard`：半透明表面、细描边与轻阴影实现适度磨砂玻璃卡片；
- `CrystalFrostBackground`：基于主题色生成冷色渐变背景。

页面通过 `MaterialTheme` 与设计 Token 取色/取尺寸，不散落硬编码颜色；未引入额外大型 UI 第三方库。

## 10. 测试结构

- **JVM 单元测试**：
  - `core-domain/src/test/kotlin`：领域模型校验、`DomainResult` 变换、基础用例逻辑、收藏模型/来源身份校验与隔离、收藏用例层（四个 UseCase 委托/错误透传/Flow 响应式）、平台接入状态与能力声明、播放状态观察契约、播放来源契约、本地音频导入/移除用例（授权 flags、回滚、幂等复用、并发、取消清理、删除顺序与失败重试）、本地音频播放准备/资源释放与移除共享协调边界（可控挂起点交错、幂等释放、非当前曲目隔离、等待锁取消、异常后释放锁）、本地播放准备用例（实时 URI/授权三态/失败清理/原子释放/身份切换/释放后禁用）、`core-player` 状态映射；
  - `core-data/src/test/kotlin`：Domain ↔ Entity Mapper（含 `localAudioId` ↔ `audioId` 映射）、来源身份列映射与跨 Provider/Local 隔离、`LocalAudioRepositoryImpl` 注册/查询/删除/Flow/异常映射/取消传播/`findAudioFileByContentUri`；
  - `core-adapters/src/test/kotlin`：本地音频导入规则（content URI、MIME、显示名/标题兜底、时长解析）、`AndroidUriPermissionGateway`（仅读取授权、幂等释放、失败映射）、`AndroidAudioMetadataReader`（元数据、不可访问错误通用化、非音频拒绝）与 `AndroidAudioMetadataSource` 会话释放；
  - `app/src/test/kotlin`：导航路由定义校验、`AppContainer` 延迟初始化、Repository/UseCase 实例复用与四个 UseCase 委托同一 Fake 仓库（轻量接线测试）、
    `FavoritesViewModelTest`（12 项：初始 Loading、列表/空态/错误映射、重试重新订阅恢复、添加/删除事件与失败透传、防重复提交、取消传播、订阅共享与停止超时后重订阅）、
    `LocalTrackEntryViewModelTest`（19 项：初始表单、必填/时长校验与边界、trim/可选字段透传、UUID v4 与重复录入差异、Saved/Failed 事件、失败保留表单、Saving 防重、Draft 异常捕获、保存后观察 Flow 更新）。
- **Android Instrumented 测试**：
  - `core-data/src/androidTest/kotlin`：内存 Room 数据库的收藏添加/查询/删除/重复添加幂等/跨 Provider 隔离/Local 唯一性/列表排序/空库/唯一约束/Flow 观察；本地音频注册/查询/删除/幂等、外键约束、删除音频后收藏保留且 `audioId = NULL`；`MigrationTestHelper` 验证 v1/v2 Schema、v1 → v2 迁移旧数据保留与 v2 外键；
  - `app/src/androidTest/kotlin`：首页渲染、导航跳转与返回（含收藏页）、Light/Dark 主题渲染；本地收藏应用装配（Application 持有 Container、Container 提供并复用 Repository、复用应用级数据库单例、延迟初始化与收藏读写往返）；
    `FavoritesScreenTest`（Loading/空态/列表与来源展示/删除交互/Pending 禁用/错误重试/手动录入入口/返回）、
    `LocalTrackEntryScreenTest`（录入页展示、必填与时长错误反馈、保存中禁用、保存成功反馈、提交错误、输入/保存/返回交互）、
    `LocalAudioScreenTest`（本地音频页 Loading/空态/列表/错误重试、导入状态、移除确认/取消/禁用、返回交互）与
    `OpenLocalAudioContractInstrumentedTest`（Picker Intent、MIME、单选、flags 保留、取消）；均仅编译，需模拟器/真机执行；
  - 当前 CI 环境无 Android 模拟器：CI 执行 `:core-domain:test`、`:core-data:testDebugUnitTest`、
    `:core-adapters:testDebugUnitTest`、`:app:testDebugUnitTest` 并编译 `:core-data:assembleDebugAndroidTest` 与 `:app:assembleDebugAndroidTest`，
    不运行 `connectedDebugAndroidTest`；实际运行需模拟器或真机。

## 11. 已知限制

- `core-adapters` 已实现本地音频 SAF URI 读取授权与元数据读取适配，`core-player` 已实现真实 Media3 ExoPlayer 本地前台播放，`core-auth` 仍为基础结构，均未实现任何真实平台/账号业务；
- `core-data` 已实现本地收藏与本地音频资源（Schema v2）Room 持久化；`app` 已实现 SAF 本地音频导入、列表、移除与前台播放（播放不复制/扫描音频文件、不后台、不通知）；无音乐平台接入、无云端同步；
- 应用仅声明必要的 launcher Activity，Manifest 不主动声明任何功能权限（网络/存储/麦克风/位置等）；
- 构建环境当前由 AGP 8.7.3 默认选择 Build-Tools 34.0.0（CI 预装 35.0.0）；如需强制固定
  Build-Tools 35.0.0，需主管 AI 另行授权调整模块 Gradle 配置。
