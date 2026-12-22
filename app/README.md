# app —— 应用装配层

## 职责

- Android 应用入口 `MainActivity`（仅调用 `setContent`，不承载业务逻辑）；
- `MuseOneApplication`：`Application` 生命周期入口与应用级容器持有者；
- `AppContainer`（`di/`）：统一应用依赖装配入口，提供 `MuseDatabase`、`FavoriteRepository` 与四个收藏 UseCase（`AddFavoriteUseCase`、`RemoveFavoriteUseCase`、`ObserveFavoritesUseCase`、`GetFavoriteUseCase`）；
- `ui/favorites/`：本地收藏 Presentation 层（`FavoritesViewModel`、`FavoritesUiState`、`FavoritesEvent`、`FavoritesViewModelFactory`、`FavoritesScreen`）与手动录入（`LocalTrackEntryViewModel`、`LocalTrackEntryUiState`、`LocalTrackEntryEvent`、`LocalTrackEntryViewModelFactory`、`LocalTrackEntryScreen`、`LocalTrackFormValidator`）；
- `ui/localaudio/`：本地音频库 Presentation 层（`LocalAudioViewModel`、`LocalAudioUiState`、`LocalAudioViewModelFactory`、`LocalAudioScreen`/`LocalAudioRoute`）与 SAF 文件选择契约 `OpenLocalAudioContract`；
- Compose 根组合 `MuseOneApp`、Navigation Compose 导航 `MuseNavHost`；
- 首页 `HomeScreen` 与预留扩展页 `ReservedScreen`；
- 依赖装配：连接 `core-ui`、`core-domain` 与各实现模块。

## 当前状态

已完成应用启动入口、Compose 主题装配、Navigation Compose 导航框架与基础首页，并将本地收藏 `FavoriteRepositoryImpl`、`MuseDatabase` 以及四个收藏领域 UseCase 接入应用级 `AppContainer`。已实现本地收藏页面、手动录入本地曲目页面与本地音频库页面（首页「本地音频库」入口 → SAF 单选导入、查看列表、确认后移除资源登记、应用内前台播放/暂停/进度/停止）。播放由应用级单例 `Media3PlaybackController` 提供，URI 实时从数据库取得并检查持久读取授权，不自动重新申请 SAF。仅访问本机 Room 数据库与用户主动选择的 SAF URI，不包含平台同步、平台搜索、后台播放、文件复制/扫描或网络功能，不声明任何功能权限。

## Application 与 AppContainer 职责

- **`MuseOneApplication`**：在 `onCreate()` 中创建 `AppContainer(this)` 并通过只读属性 `container` 暴露；不在启动时查询或写入数据库，不承担收藏业务逻辑。
- **`AppContainer`**：接收 `Context` 并统一使用 `applicationContext`；通过线程安全的 `lazy` 延迟创建：
  - `database: MuseDatabase` —— 复用 `MuseDatabase.getInstance(context)` 单例；
  - `favoriteRepository: FavoriteRepository` —— 使用 `core-data` 的 `FavoriteRepositoryImpl(database)`；
  - `localAudioRepository: LocalAudioRepository` —— `core-data` 的 `LocalAudioRepositoryImpl(database)`；
  - `addFavoriteUseCase`、`removeFavoriteUseCase`、`observeFavoritesUseCase`、`getFavoriteUseCase` —— 构造时注入同一个 `favoriteRepository` 实例；
  - `importLocalAudioUseCase: ImportLocalAudioUseCase`、`removeLocalAudioUseCase: RemoveLocalAudioUseCase`、`prepareLocalAudioPlaybackUseCase: PrepareLocalAudioPlaybackUseCase` —— 应用级单例，构造时共享注入同一个 `LocalAudioOperationCoordinator` 实例，使导入、移除（含移除前的播放资源释放）与播放准备的授权检查/获取/释放、播放资源身份与数据库变更在共享互斥锁内串行执行；同时注入 `localAudioRepository`、`AndroidUriPermissionGateway(applicationContext)`、`AndroidAudioMetadataReader(applicationContext)`（core-adapters）；
  - `playbackController: StoppablePlaybackController` —— 应用级唯一 `Media3PlaybackController` 实例，同时作为 `LocalAudioPlaybackResourceReleaser` 注入移除用例和准备用例；`PlaybackController` 与释放实现操作同一播放器，不放在 Activity/Composable/ViewModel 中。
- 同一 `AppContainer` 生命周期内重复获取返回同一实例；Room/适配器类型仅用于 `app`/`core-data`/`core-adapters`，不泄漏到 `core-domain`/`core-ui`。

## 访问方式

```kotlin
val container = (application as MuseOneApplication).container

// 推荐：通过应用级 UseCase 使用收藏能力
val addFavorite = container.addFavoriteUseCase
val removeFavorite = container.removeFavoriteUseCase
val observeFavorites = container.observeFavoritesUseCase
val getFavorite = container.getFavoriteUseCase

// 仍可直接获取领域接口
val repository: FavoriteRepository = container.favoriteRepository
```

页面级 ViewModel 应通过应用容器获取这四个 UseCase，不需要自行创建 Repository；UseCase 只依赖 `FavoriteRepository` 领域接口，不直接访问 Room。`FavoritesViewModel` 即通过 `FavoritesViewModelFactory` 构造注入 `AddFavoriteUseCase`、`RemoveFavoriteUseCase`、`ObserveFavoritesUseCase`，未在 Composable 内创建 UseCase/Repository，也未引入 DI 框架。

## 目录结构

```
app/src/main/kotlin/
└── com/giangnam728828/museone/
    ├── MainActivity.kt
    ├── MuseOneApplication.kt
    ├── di/AppContainer.kt
    ├── ui/MuseOneApp.kt
    ├── ui/navigation/MuseDestinations.kt
    ├── ui/navigation/MuseNavHost.kt
    ├── ui/favorites/FavoritesViewModel.kt
    ├── ui/favorites/FavoritesUiState.kt
    ├── ui/favorites/FavoritesEvent.kt
    ├── ui/favorites/FavoritesViewModelFactory.kt
    ├── ui/favorites/FavoritesScreen.kt
    ├── ui/favorites/LocalTrackEntryViewModel.kt
    ├── ui/favorites/LocalTrackEntryUiState.kt
    ├── ui/favorites/LocalTrackEntryEvent.kt
    ├── ui/favorites/LocalTrackEntryViewModelFactory.kt
    ├── ui/favorites/LocalTrackEntryScreen.kt
    ├── ui/favorites/LocalTrackFormValidator.kt
    ├── ui/localaudio/LocalAudioViewModel.kt
    ├── ui/localaudio/LocalAudioUiState.kt
    ├── ui/localaudio/LocalAudioViewModelFactory.kt
    ├── ui/localaudio/LocalAudioScreen.kt
    ├── ui/localaudio/OpenLocalAudioContract.kt
    ├── ui/home/HomeScreen.kt
    └── ui/reserved/ReservedScreen.kt
app/src/main/res/               # 应用名称、窗口主题（Light/Dark）
app/src/test/kotlin/            # JVM 单元测试（导航路由、AppContainer 接线）
app/src/androidTest/kotlin/     # Compose UI 与装配仪器测试（需模拟器/真机执行）
```
