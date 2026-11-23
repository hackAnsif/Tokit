package com.example.core.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

private val Context.omniKitDataStore: DataStore<Preferences> by preferencesDataStore(name = "omnikit_settings")

enum class OutputFolderOption(val key: String, val label: String, val relativePath: String) {
    DOCUMENTS("documents", "Documents / OMNIKIT", "Documents/OMNIKIT"),
    DOWNLOADS("downloads", "Downloads / OMNIKIT", "Downloads/OMNIKIT");

    companion object {
        fun fromKey(key: String?): OutputFolderOption =
            entries.firstOrNull { it.key == key } ?: DOCUMENTS
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val OUTPUT_FOLDER = stringPreferencesKey("output_folder")
    }

    val themeMode: Flow<ThemeMode> = context.omniKitDataStore.data.map { prefs ->
        ThemeMode.fromKey(prefs[Keys.THEME_MODE])
    }

    val outputFolder: Flow<OutputFolderOption> = context.omniKitDataStore.data.map { prefs ->
        OutputFolderOption.fromKey(prefs[Keys.OUTPUT_FOLDER])
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.omniKitDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.storageKey
        }
    }

    suspend fun setOutputFolder(option: OutputFolderOption) {
        context.omniKitDataStore.edit { prefs ->
            prefs[Keys.OUTPUT_FOLDER] = option.key
        }
    }

    suspend fun calculateTempCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "omnikit_tmp")
        val rootCache = context.cacheDir
        val total = dirSize(rootCache)
        if (tempDir.exists()) total else total
    }

    suspend fun clearTempFiles(): Long = withContext(Dispatchers.IO) {
        val before = dirSize(context.cacheDir)
        context.cacheDir.listFiles()?.forEach { child ->
            if (child.name != "datastore") {
                child.deleteRecursively()
            }
        }
        val after = dirSize(context.cacheDir)
        (before - after).coerceAtLeast(0L)
    }

    private fun dirSize(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        var sum = 0L
        file.listFiles()?.forEach { child ->
            sum += dirSize(child)
        }
        return sum
    }
}
