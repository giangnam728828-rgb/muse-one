# MUSE ONE

Android 平台音乐应用项目。

> **当前状态：仓库初始化阶段。功能开发尚未开始。仓库已由人类负责人决定设为公开（2026-12-21）。**

## 项目定位

MUSE ONE 是一款 Android 音乐应用。产品方向与 UI 规范由主管 AI 统一下发，
开发阶段**不得自行设计与已确定产品方向冲突的界面**。

## 目录结构

```
muse-one/
├── .github/workflows/ci.yml   # 基础 CI：结构校验 + 密钥扫描 + Gradle 配置校验
├── docs/                       # 项目治理与模板文档
│   ├── AI_ROLES.md             # 项目管理与 AI 角色分工规范
│   ├── AUDIT_TEMPLATE.md       # 审计报告模板
│   ├── TASK_TEMPLATE.md        # 开发任务书模板
│   └── ACCEPTANCE_CHECKLIST.md # 阶段验收清单
├── scripts/
│   └── validate_structure.sh   # CI 使用的结构校验脚本
├── app/                        # 应用壳模块（入口、导航壳、依赖装配）
├── core-ui/                    # UI 模块（规划）
├── core-adapters/              # 音乐平台适配器（规划，仅接口契约）
├── core-player/                # 播放器（规划）
├── core-data/                  # 数据层（规划）
├── core-auth/                  # 账号授权（规划）
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
└── gradle/wrapper/             # Gradle Wrapper
```

## 模块规划

| 模块 | 路径 | 职责 | 当前状态 |
|---|---|---|---|
| 应用壳 | `app/` | Android 入口、导航壳、模块装配 | 骨架（仅构建文件与空清单） |
| UI | `core-ui/` | 界面组件、主题、屏幕组合 | 规划（仅目录与契约） |
| 音乐平台适配器 | `core-adapters/` | 各音乐平台接口适配契约 | 规划（仅接口，无任何实现） |
| 播放器 | `core-player/` | 播放内核、队列、播放状态 | 规划（仅目录与契约） |
| 数据层 | `core-data/` | 仓库模式、缓存、本地存储 | 规划（仅目录与契约） |
| 账号授权 | `core-auth/` | 登录、令牌管理、会话 | 规划（仅目录与契约） |
| 测试 | 各模块 `src/test`、`src/androidTest` | 单元测试与仪器测试 | 规划（源集目录已预留） |

## 合规红线（强制）

1. **不接入未经授权的音乐接口**——任何平台适配实现必须先获得授权并经审计。
2. **不提交真实账号凭证、Token、签名密钥**——凭据一律走 GitHub Secrets 或本地不入库的密钥文件。
3. **不把未经审计的代码直接推送到 `main`**——所有变更走分支 + PR + 审计门禁。
4. 仓库公开状态变更须人类负责人决定（本次公开由人类负责人于 2026-12-21 批准）。

## 开发流程

任务下发 → 填写开发任务书（`docs/TASK_TEMPLATE.md`）→ 开发分支实现 →
自测 → 审计（`docs/AUDIT_TEMPLATE.md`）→ 主管 AI 批准 → 合并 `main` → CI 全绿。

角色分工见 `docs/AI_ROLES.md`，阶段验收见 `docs/ACCEPTANCE_CHECKLIST.md`。

## CI

`.github/workflows/ci.yml` 在 PR 与手动触发时运行：

- `validate`：仓库结构校验 + 密钥形态扫描；
- `gradle-check`：JDK 21 + Android SDK 环境下执行 `./gradlew help`，校验 Gradle 配置可用。

## 构建

```bash
./gradlew help          # 校验构建配置
./gradlew :app:assembleDebug   # 功能开发阶段可用
```
