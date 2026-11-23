package com.example

import android.app.Application
import com.example.core.data.local.OmniKitDatabase
import com.example.core.data.repository.SettingsRepository
import com.example.core.data.repository.ToolboxRepository

class AppContainer(application: Application) {
    val database: OmniKitDatabase by lazy { OmniKitDatabase.build(application) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(application) }
    val toolboxRepository: ToolboxRepository by lazy {
        ToolboxRepository(
            toolUsageDao = database.toolUsageDao(),
            operationHistoryDao = database.operationHistoryDao(),
            recentFileDao = database.recentFileDao(),
        )
    }
}

class OmniKitApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
