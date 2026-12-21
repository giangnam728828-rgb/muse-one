# core-auth —— 账号授权模块

## 职责

- 登录流程与授权管理（后续任务）；
- 令牌安全存储（`security-crypto`，**密钥不入库**）；
- 会话生命周期与过期处理。

## 依赖原则

依赖 `core-domain` 的结果/错误类型及 `androidx.security:security-crypto`。

## 合规红线（强制）

- 真实账号凭证、Token、签名密钥**一律不得入库**；
- 登录 UI 与流程按主管 AI 下发的规范实现。

## 当前状态

规划阶段：已迁移至 Version Catalog 并依赖 `core-domain`，不含登录实现。
