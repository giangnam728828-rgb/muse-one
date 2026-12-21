# core-adapters —— 音乐平台适配模块

## 职责

- 基于 `core-domain` 定义的 `MusicProvider`、`ProviderDescriptor` 等契约实现平台适配；
- 提供平台实现的可插拔接入点。

## 依赖原则

只依赖 `core-domain` 契约，**不直接依赖 `core-player`**。跨模块协作由 `core-domain` 契约与
`app` 装配层组合实现，避免实现模块直接耦合。

## 合规红线（强制）

1. **不接入未经授权的音乐接口**——任何平台实现必须先获得人类负责人授权并完成审查；
2. 本阶段**不含任何平台实现**，不发起任何外部网络请求；
3. 平台密钥/Token 一律不入库，通过 Secrets 或本地密钥文件注入。

## 当前状态

规划阶段：构建配置已迁移至 Version Catalog 并改为依赖 `core-domain`，暂无平台实现。
