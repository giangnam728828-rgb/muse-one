package com.giangnam728828.museone

import android.app.Application
import com.giangnam728828.museone.di.AppContainer

/**
 * MUSE ONE 应用入口：仅在应用级持有 [AppContainer]。
 * 不在 onCreate 中执行数据库查询或写入，数据库/Repository 保持延迟初始化。
 */
class MuseOneApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
