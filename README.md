# MUSE ONE

Android 平台音乐应用项目。

> **当前状态：应用基础架构阶段（APP-FOUNDATION-01）与本地音乐库基础能力（LOCAL-LIBRARY-01）。已具备本地收藏持久化（Room）与领域契约，尚未进入真实音乐平台业务开发。仓库已由人类负责人决定设为公开（2026-12-21）。**

## 项目定位

MUSE ONE 是一款 Android 音乐应用。产品方向与 UI 规范由主管 AI 统一下发，
开发阶段**不得自行设计与已确定产品方向冲突的界面**。

## 目录结构

```
muse-one/
├── .github/workflows/ci.yml      # CI：结构校验 + 密钥扫描 + 单元测试 + 构建与 Artifact
├── docs/                          # 项目治理与架构文档
│   ├── AI_ROLES.md                # 项目管理与 AI 角色分工规范
│   ├── ARCHITECTURE.md            # 应用基础架构与模块依赖说明
│   ├── AUDIT_TEMPLATE.md          # 独立审计报告模板
│   ├── TASK_TEMPLATE.md           # 开发任务书模板
│   └── ACCEPTANCE_CHECKLIST.md    # 阶段验收清单
├── scripts/
│   └── validate_structure.sh      # CI 使用的结构校验脚本
├── gradle/
│   ├── libs.versions.toml         # Gradle Version Catalog（插件与依赖版本）
│   └── wrapper/                   # Gradle Wrapper 8.11.1
├── app/                           # 应用装配层：MainActivity、NavHost、首页、依赖装配
├── core-domain/                   # 纯 Kotlin 领域模型与契约（无 Android 依赖）
├── core-ui/                       # Compose 主题、设计 Token 与通用 UI 组件
├── core-adapters/                 # 音乐平台适配契约实现模块（依赖 core-domain）
├── core-player/                   # 播放能力契约实现模块（依赖 core-domain + Media3）
├── core-data/                     # 数据仓库契约实现模块（依赖 core-domain + Room）
├── core-auth/                     # 账号授权基础设施（依赖 core-domain + security-crypto）
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
└── gradlew                        # Gradle Wrapper
```

## 技术基线

| 项 | 版本 / 配置 |
|---|---|
| Android Gradle Plugin | 8.7.3 |
| Kotlin | 2.0.21 |
| Compose Compiler Gradle Plugin | `org.jetbrains.kotlin.plugin.compose` 2.0.21 |
| Compose BOM | 2024.10.01（Material 3、UI、Tooling、UI Test） |
| Gradle Wrapper | 8.11.1 |
| KSP | 2.0.21-1.0.28 |
| JDK | 21（字节码目标 17） |
| Android SDK | compileSdk 36，targetSdk / minSdk 35 / 26（Media3 1.11.1 要求 compileSdk 36；AGP 8.7.3 保持不变） |

## 模块结构

| 模块 | 路径 | 职责 | 当前状态 |
|---|---|---|---|
| 应用装配层 | `app/` | `MainActivity`、Compose 导航、首页、模块装配 | 已建立启动入口与基础首页 |
| 领域模块 | `core-domain/` | 音乐模型、Provider/搜索/Broker/播放/仓库契约与领域结果类型 | 纯 Kotlin 契约已建立 |
| UI 模块 | `core-ui/` | Crystal Frost Glass + Emerald Green 设计 Token、主题、通用组件 | Compose 主题与 Token 已建立 |
| 平台适配器 | `core-adapters/` | 实现领域层平台适配契约 | 仅依赖 `core-domain`，已实现本地音频 URI 授权与元数据读取适配，无真实平台实现 |
| 播放器 | `core-player/` | 基于 Media3 ExoPlayer 的真实本地音频前台播放；不含平台播放/后台服务 |
| 数据层 | `core-data/` | 实现领域层仓库契约、Room 本地收藏与本地音频资源持久化 | 已实现 `FavoriteRepository`、`LocalAudioRepository`（Room v2 + Schema 导出、v1→v2 迁移与 `contentUri` 查询） |
| 账号授权 | `core-auth/` | 授权基础设施 | 依赖 `core-domain`，无登录实现 |

> 本阶段没有实现真实音乐平台搜索/播放或账号登录，也没有接入任何音乐平台接口；仅支持应用内前台本地音频播放。
> 当前开发分支基于 PR #1 的最新提交创建；PR #1 尚未合并进入 `main`，基础提交不视为已进入 `main`。

## 合规红线（强制）

1. **不接入未经授权的音乐接口**——任何平台适配实现必须先获得授权并经审查。
2. **不提交真实账号凭证、Token、签名密钥**——凭据一律走 GitHub Secrets 或本地不入库的密钥文件。
3. **不绕过分支保护与审批门禁**——所有变更走分支 + PR，编码 AI 无权批准 PR 合并。
4. 仓库公开状态变更须人类负责人决定（本次公开由人类负责人于 2026-12-21 批准）。

## 开发与验收流程

独立审计 AI 完成项目/模块前置审计或专项独立审查 → 主管 AI 复核报告并制定任务书 →
编码 AI 按任务书实现并推送分支 → 编码 AI 直接向主管 AI 提交交付报告 →
主管 AI 直接核实交付并决定验收（不再重复送独立审计 AI）→ 按分支保护与审批门禁决定是否合并。

角色分工见 `docs/AI_ROLES.md`，架构说明见 `docs/ARCHITECTURE.md`，阶段验收见 `docs/ACCEPTANCE_CHECKLIST.md`。

## CI

`.github/workflows/ci.yml` 在 PR、main push 与手动触发时运行：

- `结构校验与密钥扫描`：仓库结构校验 + Gitleaks 密钥扫描；
- `Gradle 配置校验`：JDK 21 + Android SDK 环境下执行 `./gradlew help`、JVM 单元测试
  （`core-domain` / `core-data` / `app`）、编译 Android 仪器测试、`./gradlew :app:assembleDebug`，
  校验 APK 并上传 Artifact `muse-one-debug-apk`。

> 当前 CI 环境不包含 Android 模拟器，Android 仪器测试只编译不运行；实际执行需在带模拟器或真机的本地/CI 环境运行。

## 构建与测试

```bash
./gradlew help
./gradlew :core-domain:test :core-data:testDebugUnitTest :app:testDebugUnitTest
./gradlew :core-data:assembleDebugAndroidTest :app:assembleDebugAndroidTest   # 仅编译仪器测试 APK
./gradlew :app:assembleDebug
# 带设备/模拟器时运行仪器测试：
./gradlew :core-data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```
