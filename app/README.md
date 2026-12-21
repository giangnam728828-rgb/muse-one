# app —— 应用装配层

## 职责

- Android 应用入口 `MainActivity`（仅调用 `setContent`，不承载业务逻辑）；
- `MuseOneApplication`：`Application` 生命周期入口与应用级容器持有者；
- `AppContainer`（`di/`）：统一应用依赖装配入口，提供 `MuseDatabase` 与 `FavoriteRepository`；
- Compose 根组合 `MuseOneApp`、Navigation Compose 导航 `MuseNavHost`；
- 首页 `HomeScreen` 与预留扩展页 `ReservedScreen`；
- 依赖装配：连接 `core-ui`、`core-domain` 与各实现模块。

## 当前状态

已完成应用启动入口、Compose 主题装配、Navigation Compose 导航框架与基础首页，并将本地收藏 `FavoriteRepositoryImpl` 与 `MuseDatabase` 接入应用级 `AppContainer`。不包含收藏 UI、业务逻辑，不声明任何功能权限（网络/存储/麦克风/位置等）。

## Application 与 AppContainer 职责

- **`MuseOneApplication`**：在 `onCreate()` 中创建 `AppContainer(this)` 并通过只读属性 `container` 暴露；不在启动时查询或写入数据库，不承担收藏业务逻辑。
- **`AppContainer`**：接收 `Context` 并统一使用 `applicationContext`；通过线程安全的 `lazy` 延迟创建：
  - `database: MuseDatabase` —— 复用 `MuseDatabase.getInstance(context)` 单例；
  - `favoriteRepository: FavoriteRepository` —— 使用 `core-data` 的 `FavoriteRepositoryImpl(database)`。
- 同一 `AppContainer` 生命周期内重复获取返回同一实例；Room 类型仅用于 `app`/`core-data`，不泄漏到 `core-domain`/`core-ui`。

## 访问方式

```kotlin
val repository: FavoriteRepository =
    (application as MuseOneApplication).container.favoriteRepository
```

后续 UI / UseCase 应通过领域接口 `FavoriteRepository` 使用收藏能力；当前未在首页调用收藏接口，也未开发收藏页面。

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
    ├── ui/home/HomeScreen.kt
    └── ui/reserved/ReservedScreen.kt
app/src/main/res/               # 应用名称、窗口主题（Light/Dark）
app/src/test/kotlin/            # JVM 单元测试（导航路由、AppContainer 接线）
app/src/androidTest/kotlin/     # Compose UI 与装配仪器测试（需模拟器/真机执行）
```
