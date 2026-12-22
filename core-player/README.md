# core-player —— 播放能力模块

## 职责

- 后续实现 `core-domain` 定义的 `PlaybackController` 等播放相关契约；
- 播放内核封装（Media3）、播放状态与队列能力。

## 依赖原则

依赖 `core-domain` 契约模块与 Media3（`media3-exoplayer`），不反向依赖 `core-adapters`。

## 当前状态

规划阶段：已迁移至 Version Catalog 并依赖 `core-domain`，不含任何真实播放实现。`core-domain` 已定义 `LocalAudioPlaybackResourceReleaser` 契约；后续 Media3 实现必须按契约仅释放匹配 `localAudioId` 的当前播放资源、发布 IDLE 快照且不影响其他曲目，并与导入/移除/播放准备共享同一 `LocalAudioOperationCoordinator` 边界。
