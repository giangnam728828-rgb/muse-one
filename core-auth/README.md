# core-auth —— 账号授权（规划）

## 职责

- 登录流程与授权管理；
- 令牌安全存储（EncryptedSharedPreferences 等，**密钥不入库**）；
- 会话生命周期与过期处理。

## 合规红线（强制）

- 真实账号凭证、Token、签名密钥**一律不得入库**；
- 登录 UI 与流程按主管 AI 下发的规范实现。

## 当前状态

规划阶段：仅预留目录与构建文件。

## 目录预留

```
core-auth/src/main/kotlin/       # 授权管理（待任务书下发）
core-auth/src/test/kotlin/       # 令牌单元测试
```
