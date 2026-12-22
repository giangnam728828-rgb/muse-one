package com.giangnam728828.museone.domain.localaudio

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 本地音频资源操作的共享串行协调器。
 *
 * 应用级唯一实例由 `AppContainer` 创建并注入所有本地音频资源操作入口：
 * - 本地音频导入（[ImportLocalAudioUseCase]）；
 * - 本地音频移除（[RemoveLocalAudioUseCase]，其关键区内还包含移除前的当前播放资源停止与清理）；
 * - 后续的本地音频播放准备流程（必须通过 [runPlaybackPreparationExclusive] 进入关键区）；
 * - 后续通过 [runExclusive] 接入的其他本地音频资源变更操作。
 *
 * 所有入口最终获取**同一把** [Mutex]，不得为播放准备、移除或播放资源释放分别创建独立锁。
 *
 * 设计取舍：采用单一全局互斥锁串行化本地音频资源关键区，而不是按 contentUri/audioId 维护
 * 细粒度锁表。导入以 `contentUri` 定位、移除以 `audioId` 定位，细粒度锁容易因锁键不一致导致
 * 同一资源的查询、授权、注册/删除与播放资源身份变更交错；本地音频导入/移除/播放准备为低频
 * 人工操作，单一锁的串行成本可接受。
 *
 * 锁边界约束：
 * - 仅保护“查询记录 → 检查/获取/释放授权 → 播放资源释放 → 注册/删除数据库记录”的短关键区；
 * - 不得在整个播放期间持有该锁，播放器状态订阅与播放控制不在锁内持续执行；
 * - 移除前的播放资源释放由 [RemoveLocalAudioUseCase] 在 [runRemovalExclusive] 块内调用，
 *   释放契约自身不得再次申请该锁，避免重入死锁；
 * - 等待锁期间支持协程取消；持锁期间抛出的异常由 `withLock` 保证释放锁。
 *
 * 本类只负责互斥，不承载业务流程；调用方不得在用例内部各自创建独立互斥锁。
 */
class LocalAudioOperationCoordinator {
    private val mutex = Mutex()

    /**
     * 本地音频导入关键区：按 contentUri 查询/复用记录、获取/回滚释放持久读取授权、注册记录。
     */
    suspend fun <T> runImportExclusive(block: suspend () -> T): T = mutex.withLock { block() }

    /**
     * 本地音频移除关键区：按 audioId 查询记录、释放匹配的当前播放资源、释放持久读取授权、
     * 删除数据库记录。
     */
    suspend fun <T> runRemovalExclusive(block: suspend () -> T): T = mutex.withLock { block() }

    /**
     * 本地音频播放准备关键区：后续播放准备用例必须在同一共享锁内完成
     * 按 localAudioId 查询记录、检查授权、取得有效 contentUri 与调用播放器准备接口；
     * 准备完成后立即释放锁，不得将锁持有到播放期间。
     *
     * 准备失败时调用方/播放器必须回滚本次准备并清除指向失败曲目的当前身份，
     * 不得遗留错误的当前曲目，也不得伪造准备成功。
     */
    suspend fun <T> runPlaybackPreparationExclusive(block: suspend () -> T): T = mutex.withLock { block() }

    /**
     * 通用排他入口：与上述专用入口共享同一把互斥锁，供其他本地音频资源变更操作接入。
     */
    suspend fun <T> runExclusive(block: suspend () -> T): T = mutex.withLock { block() }
}
