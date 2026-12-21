# MUSE ONE 应用基础架构说明

## 1. 目标与边界

本文件描述 APP-FOUNDATION-01 建立的应用基础架构：Compose 主题与设计 Token、Navigation Compose
导航入口、纯 Kotlin 领域模块、Version Catalog 及模块依赖原则。本阶段**不包含真实音乐业务**
（不接入音乐平台、不实现搜索业务、播放或账号登录）。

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
| `domain.provider` | `MusicProvider`、`ProviderDescriptor`、`ProviderCapabilities` |
| `domain.search` | `MusicSearchQuery`、`MusicSearchPage`、`MusicSearchGateway` |
| `domain.broker` | `MusicBroker`、`SearchMusicUseCase`、`PreparePlaybackUseCase` |
| `domain.playback` | `PlaybackRequest`、`PlaybackCapability`、`PlaybackStatus`、`PlaybackSnapshot`、`PlaybackController` |
| `domain.repository` | `MusicRepository`、`ProviderCatalogRepository` |
| `domain.result` | `DomainResult`（Success/Failure）、`DomainError` 及 `map/onSuccess/onFailure` |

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

## 6. 设计 Token

设计方向为 **Crystal Frost Glass + Emerald Green**，首版 Token 集中在 `core-ui/theme`：

- `MuseColors` / `MuseLightColorScheme` / `MuseDarkColorScheme`：Material 3 `ColorScheme`，
  主色 Emerald Green，背景为冷色系浅色/深色方案，支持 Light/Dark 与系统主题切换；
- `MuseSpacing`：统一间距（2/4/8/16/24/32/48 dp）；
- `MuseRadius` / `MuseShapes`：统一圆角（12/20/28 dp 等）；
- `MuseTypography`：统一字体层级（headline/title/body/label）；
- `MuseGlassTokens` + `MuseGlassCard`：半透明表面、细描边与轻阴影实现适度磨砂玻璃卡片；
- `CrystalFrostBackground`：基于主题色生成冷色渐变背景。

页面通过 `MaterialTheme` 与设计 Token 取色/取尺寸，不散落硬编码颜色；未引入额外大型 UI 第三方库。

## 7. 测试结构

- **JVM 单元测试**：
  - `core-domain/src/test/kotlin`：领域模型校验、`DomainResult` 变换、基础用例逻辑；
  - `app/src/test/kotlin`：导航路由定义校验。
- **Android Instrumented / Compose UI 测试**：
  - `app/src/androidTest/kotlin`：首页渲染、导航跳转与返回、Light/Dark 主题渲染。
- 当前 CI 环境无 Android 模拟器：CI 仅执行 JVM 单元测试并编译 UI 测试 APK
  （`assembleDebugAndroidTest`），不运行 `connectedDebugAndroidTest`；实际运行需模拟器或真机。

## 8. 已知限制

- `core-adapters`、`core-player`、`core-data`、`core-auth` 目前仅调整依赖与基础结构，未实现真实业务。
- 应用仅声明必要的 launcher Activity，不声明任何功能权限（网络/存储/麦克风/位置等）。
- 构建环境当前由 AGP 8.7.3 默认选择 Build-Tools 34.0.0（CI 预装 35.0.0）；如需强制固定
  Build-Tools 35.0.0，需主管 AI 另行授权调整模块 Gradle 配置。
