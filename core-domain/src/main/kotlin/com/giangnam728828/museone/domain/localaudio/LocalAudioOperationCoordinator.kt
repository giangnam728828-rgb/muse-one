package com.giangnam728828.museone.domain.localaudio

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 本地音频资源变更操作的共享串行协调器。
 *
 * 导入（查询记录、获取/释放持久读取授权、注册记录）与移除（查询记录、释放授权、删除记录）
 * 必须使用同一个协调器实例，确保同一资源乃至整个本地音频资源的授权与数据库变更不会交错执行。
 *
 * 设计取舍：当前采用**单一全局互斥锁**串行化所有本地音频资源变更，而不是按 contentUri/audioId
 * 维护细粒度锁表。原因：
 * - 导入以 `contentUri` 定位资源，移除以 `audioId` 定位资源，细粒度锁若按不同键分别加锁，
 *   同一条记录可能在两个不同锁下并发修改（锁键不一致）；
 * - 单一锁由 `AppContainer` 以应用级单例创建并同时注入 [ImportLocalAudioUseCase] 与
 *   [RemoveLocalAudioUseCase]，从结构上保证两者使用同一把锁；
 * - 本地音频导入/移除属于低频人工操作，全局串行不会形成性能瓶颈。
 *
 * 本类只负责互斥，不承载业务流程；调用方不得在用例内部各自创建独立互斥锁。
 */
class LocalAudioOperationCoordinator {
    private val mutex = Mutex()

    /**
     * 在共享互斥锁保护下执行一段本地音频资源变更操作。
     * 支持协程取消：等待锁期间可被取消，持锁期间的取消由调用方按既有回滚/清理语义处理。
     */
    suspend fun <T> runExclusive(block: suspend () -> T): T = mutex.withLock { block() }
}
