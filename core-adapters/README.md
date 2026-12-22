# core-adapters —— 平台适配模块

## 职责

- 基于 `core-domain` 定义的 `MusicProvider`、`ProviderDescriptor` 等契约实现平台适配（当前未实现任何平台）；
- 实现本地音频导入所需的 Android 平台适配：`AndroidUriPermissionGateway`（SAF 持久 URI 读取授权检查/获取/释放，仅使用 `FLAG_GRANT_READ_URI_PERMISSION`）与 `AndroidAudioMetadataReader`（`ContentResolver` + `MediaMetadataRetriever` 读取显示名、MIME、时长、标题兜底，并在所有路径释放 retriever）；
- 提供平台实现的可插拔接入点。

## 依赖原则

只依赖 `core-domain` 契约，**不直接依赖 `core-player`**。跨模块协作由 `core-domain` 契约与
`app` 装配层组合实现，避免实现模块直接耦合。

## 合规红线（强制）

1. **不接入未经授权的音乐接口**——任何平台实现必须先获得人类负责人授权并完成审查；
2. 本阶段**不含任何平台实现**，不发起任何外部网络请求；
3. 平台密钥/Token 一律不入库，通过 Secrets 或本地密钥文件注入。

## 当前状态

- 构建配置已迁移至 Version Catalog 并仅依赖 `core-domain`（不依赖 `core-data`/`core-player`），无 DI 框架；
- 已实现 `localaudio` 包：`AndroidUriPermissionGateway`、`AndroidAudioMetadataReader` 及内部规则/接缝（`LocalAudioImportRules`、`AudioMetadataSource`、`AudioMetadataSession`）；`hasPersistedReadPermission` 返回 `DomainResult<Boolean>`，将平台检查异常映射为不含 URI/原始异常文本的通用失败而非 `false`；JVM 单元测试覆盖授权状态三态区分、获取/释放/幂等/失败映射、检查失败时释放中止、元数据兜底、非音频拒绝、不可访问错误通用化与会话释放；
- 未实现任何真实音乐平台 API/SDK、网络请求、OAuth、Cookie/Token、音频复制、下载或播放功能；不输出 URI/文件名/标题日志。
