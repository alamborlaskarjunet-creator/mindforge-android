package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ai.configureAppCheck
import com.example.ui.navigation.MindForgeApp
import com.example.ui.theme.MindForgeTheme
import com.example.ui.viewmodel.SettingsViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure Firebase App Check with launch intent before Compose UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val container = MindForgeContainer(applicationContext)

        setContent {
            val settingsFactory = remember {
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return SettingsViewModel(
                            container.preferencesStore,
                            container.repository,
                        ) as T
                    }
                }
            }
            val settingsViewModel: SettingsViewModel = viewModel(factory = settingsFactory)
            val prefs by settingsViewModel.preferences.collectAsStateWithLifecycle()

            MindForgeTheme(themeMode = prefs.themeMode) {
                MindForgeApp(
                    container = container,
                    settingsViewModel = settingsViewModel,
                )
            }
        }
    }
}
