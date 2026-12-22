# core-player —— 播放能力模块

## 职责

- 实现 `core-domain` 定义的 `PlaybackController`、`StoppablePlaybackController` 与 `LocalAudioPlaybackResourceReleaser` 契约；
- 基于 Media3 ExoPlayer 提供应用内前台本地音频播放（prepare/play/pause/seek/stop/release 与状态快照）；
- 通过内部统一播放命令串行化机制保证 prepare、切换、停止/释放与资源身份检查不交错。

## 依赖原则

依赖 `core-domain` 契约模块与 `androidx.media3:media3-exoplayer:1.11.1`，不反向依赖 `core-adapters`。
不引入 `media3-session`、通知、前台服务或后台播放能力。

## 当前状态

- 已实现 `Media3PlaybackController`：由 `AppContainer` 以应用级单例持有，构造使用 Application Context；同一实例同时实现播放控制器与资源释放契约，操作同一 ExoPlayer。
- 所有播放器命令通过内部 `Mutex` 串行化并在应用主线程访问播放器；`stopAndClearCurrentLocalAudioIfMatches` 在同一临界区内完成身份检查、停止、清除 MediaItem、身份清理与 IDLE 发布。
- 状态由 `PlaybackSnapshot` 发布：`STATE_IDLE`→IDLE，`STATE_BUFFERING`→PREPARING，`STATE_READY` 未播放→READY/PAUSED，`isPlaying`→PLAYING，`STATE_ENDED`→ENDED，`onPlayerError`→ERROR。
- 进度策略：仅在有 Flow 收集者且状态为 PLAYING 时启动单个 250ms 轮询 Job；最后一个收集者取消后停止轮询，避免无界/重复任务。
- 音频焦点使用 `AudioAttributes` + `setAudioAttributes(attributes, true)` 的 Media3 标准处理；不另建焦点管理器。
- 运行时错误进入 ERROR 时保留内部 `localAudioId` 供后续原子释放匹配，但对外快照不暴露当前曲目身份；准备失败会立即清理 MediaItem 与身份；切歌/停止/release 均清理旧资源。错误保留策略由纯 Kotlin `PlaybackErrorRetention` 实现并有 JVM 测试。
- `play()` 在 `PlaybackStatus.ENDED` 时先 seek 到默认位置（0ms）再播放，并通过 `publishFromPlayer()` + `PlaybackStatusMapper` 按实际播放器状态发布快照：BUFFERING→PREPARING、isPlaying→PLAYING、READY 未输出→READY；暂停恢复行为不变，不提前伪造 PLAYING。
- `release()` 幂等，释放后所有播放命令抛出 `IllegalStateException`；`stopAndClear()` 只清空当前媒体项并发布 IDLE，不销毁播放器实例。
- 当前不支持平台播放；`prepare` 收到 `PlaybackSource.Provider` 时会清理当前本地身份并返回通用失败。

## 兼容性说明

Media3 1.11.1 为官方 stable（2026-09-10）。其依赖元数据要求 compileSdk 36；本项目采用最小方案：所有 Android 模块 compileSdk 36，AGP 8.7.3、Kotlin 2.0.21、targetSdk 35 与无关依赖不变，CI 同步安装 API 36 平台。实际编译已通过。
