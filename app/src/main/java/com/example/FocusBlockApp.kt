package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.repository.FocusRepository
import com.example.data.repository.InstalledAppsProvider
import com.example.data.repository.UsageStatsProvider
import com.example.service.BlockEnforcementEngine
import com.example.service.FocusNotificationHelper

class FocusBlockApp : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var repository: FocusRepository
        private set
    lateinit var appsProvider: InstalledAppsProvider
        private set
    lateinit var usageStatsProvider: UsageStatsProvider
        private set
    lateinit var notificationHelper: FocusNotificationHelper
        private set
    lateinit var enforcementEngine: BlockEnforcementEngine
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        repository = FocusRepository(database.focusDao())
        appsProvider = InstalledAppsProvider(this)
        usageStatsProvider = UsageStatsProvider(this, appsProvider)
        notificationHelper = FocusNotificationHelper(this)
        notificationHelper.ensureChannel()
        enforcementEngine = BlockEnforcementEngine(this)
    }
}
