# app —— 应用装配层

## 职责

- Android 应用入口 `MainActivity`（仅调用 `setContent`，不承载业务逻辑）；
- Compose 根组合 `MuseOneApp`、Navigation Compose 导航 `MuseNavHost`；
- 首页 `HomeScreen` 与预留扩展页 `ReservedScreen`；
- 依赖装配：连接 `core-ui`、`core-domain` 与各实现模块。

## 当前状态

已完成应用启动入口、Compose 主题装配、Navigation Compose 导航框架与基础首页。
不包含任何业务逻辑，不声明任何功能权限（网络/存储/麦克风/位置等）。

## 目录结构

```
app/src/main/kotlin/
└── com/giangnam728828/museone/
    ├── MainActivity.kt
    ├── ui/MuseOneApp.kt
    ├── ui/navigation/MuseDestinations.kt
    ├── ui/navigation/MuseNavHost.kt
    ├── ui/home/HomeScreen.kt
    └── ui/reserved/ReservedScreen.kt
app/src/main/res/               # 应用名称、窗口主题（Light/Dark）
app/src/test/kotlin/            # JVM 单元测试（导航路由）
app/src/androidTest/kotlin/     # Compose UI 仪器测试（需模拟器/真机执行）
```
