# core-data —— 数据层模块

## 职责

- 实现 `core-domain` 定义的仓库契约（当前已实现 `FavoriteRepository`）；
- 本地收藏持久化：Room Entity、DAO、Database、Repository 与集中 Mapper；
- 本地存储（Room）、缓存与后续合规数据同步（本阶段不含同步）。

## 当前本地收藏实现

- **Entity**：`FavoriteTrackEntity` 映射表 `favorite_tracks`，包含 `sourceType` / `sourceNamespace` / `sourceItemId` 非空来源身份列、元数据快照与 `favoritedAtEpochMs`。
- **唯一约束**：复合唯一索引 `index_favorite_tracks_source_identity(sourceType, sourceNamespace, sourceItemId)`，保证跨 Provider 同歌曲 ID 隔离、同 Provider 不重复、Local 与 Provider 不互相覆盖。
- **查询索引**：`index_favorite_tracks_sort(favoritedAtEpochMs, id)`；列表排序固定为 `favoritedAtEpochMs DESC, id DESC`。
- **DAO**：`FavoriteDao` 提供按来源身份查询、按 ID 查询、插入（`OnConflictStrategy.IGNORE`）、按 ID 删除、存在判断与 `Flow` 观察收藏列表。
- **Database**：`MuseDatabase`（`version = 1`、`exportSchema = true`），实例入口 `MuseDatabase.getInstance(context)`；**未配置**任何破坏性迁移策略。
- **Repository**：`FavoriteRepositoryImpl` 使用 Room 事务实现幂等添加（重复添加返回既有记录、不覆盖快照与时间）、删除/查询不存在返回 `DomainError.NotFound`、数据库异常转换为 `DomainError.Unavailable`，不向 Domain/UI 泄漏 Room 异常。
- **Mapper**：`FavoriteTrackMapper` 集中完成 Domain ↔ Entity 转换与来源身份列映射（Provider：`PROVIDER + providerId + providerTrackId`；Local：`LOCAL + "local" + localEntryId`）。

## Schema 与迁移管理

- Room Gradle Plugin `androidx.room`（版本 2.6.1）配置 `schemaDirectory("$projectDir/schemas")`；
- v1 Schema JSON 生成并提交于 `core-data/schemas/com.giangnam728828.museone.coredata.local.MuseDatabase/1.json`；
- Schema 目录同时挂载到 `androidTest` assets，供 `MigrationTestHelper` 进行 v1 Schema 创建与后续迁移测试；
- 未来版本升级必须通过可测试的 Migration 完成，禁止使用破坏性迁移策略。

## 测试结构

```
core-data/src/test/kotlin/          # JVM 单元测试（Mapper 与身份隔离）
core-data/src/androidTest/kotlin/   # Room 内存库仪器测试与 Schema 验证（需模拟器/真机运行）
core-data/schemas/                  # Room 导出的数据库 Schema JSON
```

## 当前边界

- 仅使用应用本地 SQLite 数据库，不上传、不进行云端同步，不保存平台 Token/Cookie，不访问任何音乐平台；
- 不扫描手机音乐文件、不保存音频文件；`FavoriteSource.Local` 仅表示应用内本地元数据记录；
- 不记录用户收藏内容到日志，不将收藏数据写入 CI Artifact；
- 当前无平台接入和数据同步实现。
