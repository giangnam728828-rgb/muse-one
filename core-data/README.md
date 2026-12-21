# core-data —— 数据层模块

## 职责

- 后续实现 `core-domain` 定义的 `MusicRepository`、`ProviderCatalogRepository` 等仓库契约；
- 本地存储（Room）、缓存与数据同步（数据来源须合规授权）。

## 依赖原则

依赖 `core-domain` 契约模块与 Room（runtime / ktx / ksp compiler）。

## 当前状态

规划阶段：已迁移至 Version Catalog 并依赖 `core-domain`，不含任何真实数据实现。
