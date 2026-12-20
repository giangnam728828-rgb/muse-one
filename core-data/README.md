# core-data —— 数据层（规划）

## 职责

- 仓库模式（Repository）：统一数据访问入口；
- 本地存储（Room 实体/DAO）、缓存策略；
- 网络数据源与本地数据的同步契约（数据来源须合规授权）。

## 当前状态

规划阶段：仅预留目录与构建文件，不含任何实现。

## 目录预留

```
core-data/src/main/kotlin/       # 仓库、实体、DAO（待任务书下发）
core-data/src/test/kotlin/       # 仓库单元测试
```
