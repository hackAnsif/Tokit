package com.example

import android.app.Application
import com.example.core.data.local.OmniKitDatabase
import com.example.core.data.repository.SettingsRepository
import com.example.core.data.repository.ToolboxRepository
import com.example.core.storage.StorageHelper
import com.example.feature.organizer.AttachmentHelper
import com.example.feature.organizer.OrganizerRepository
import com.example.feature.organizer.reminders.ReminderNotificationHelper
import com.example.feature.organizer.reminders.ReminderScheduler
import com.example.feature.signature.SignatureProcessor
import com.example.feature.signature.SignatureRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class AppContainer(val application: Application) {
    val database: OmniKitDatabase by lazy { OmniKitDatabase.build(application) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(application) }
    val storageHelper: StorageHelper by lazy { StorageHelper(application) }
    val toolboxRepository: ToolboxRepository by lazy {
        ToolboxRepository(
            toolUsageDao = database.toolUsageDao(),
            operationHistoryDao = database.operationHistoryDao(),
            recentFileDao = database.recentFileDao(),
        )
    }
    val signatureRepository: SignatureRepository by lazy {
        SignatureRepository(
            dao = database.savedSignatureDao(),
            processor = SignatureProcessor(application),
        )
    }
    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(
            context = application,
            reminderDao = database.reminderDao(),
        )
    }
    val organizerRepository: OrganizerRepository by lazy {
        OrganizerRepository(
            noteDao = database.noteDao(),
            noteAttachmentDao = database.noteAttachmentDao(),
            todoDao = database.todoDao(),
            shoppingDao = database.shoppingDao(),
            reminderDao = database.reminderDao(),
            attachmentHelper = AttachmentHelper(application),
            reminderScheduler = reminderScheduler,
        )
    }
}

class OmniKitApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        runCatching {
            PDFBoxResourceLoader.init(applicationContext)
        }
        ReminderNotificationHelper.ensureChannel(this)
        container = AppContainer(this)
    }
}
