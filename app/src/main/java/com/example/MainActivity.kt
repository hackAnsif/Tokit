package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.ThemeMode
import com.example.navigation.OmniKitApp
import com.example.ui.theme.OmniKitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as OmniKitApplication).container

        setContent {
            val themeMode by appContainer.settingsRepository.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)

            OmniKitTheme(themeMode = themeMode) {
                OmniKitApp(appContainer = appContainer)
            }
        }
    }
}
