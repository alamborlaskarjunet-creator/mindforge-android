package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ai.configureAppCheck
import com.example.ui.components.MindForgeLogoBadge
import com.example.ui.navigation.MindForgeApp
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.MindForgeTheme
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var container: MindForgeContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before Compose UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        container = MindForgeContainer(applicationContext)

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
            var showSplash by remember { mutableStateOf(true) }

            LaunchedEffect(Unit) {
                delay(850)
                showSplash = false
            }

            MindForgeTheme(
                themeMode = prefs.themeMode,
                textScale = prefs.textScale,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    MindForgeApp(
                        container = container,
                        settingsViewModel = settingsViewModel,
                        hapticsEnabled = prefs.hapticsEnabled,
                    )
                    AnimatedVisibility(
                        visible = showSplash,
                        exit = fadeOut(animationSpec = tween(durationMillis = 360)),
                    ) {
                        AevyraSplashOverlay()
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (::container.isInitialized) {
            container.connectivityObserver.unregister()
        }
        super.onDestroy()
    }
}

@Composable
private fun AevyraSplashOverlay() {
    val scale = remember { Animatable(0.88f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        alpha.animateTo(1f, animationSpec = tween(300))
        scale.animateTo(1f, animationSpec = tween(420))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF061326), Color(0xFF0A1D3B), Color(0xFF061326)),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .scale(scale.value)
                .alpha(alpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            MindForgeLogoBadge(size = 84.dp)
            Spacer(Modifier.height(18.dp))
            Text(
                text = "Aevyra",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Understand More. Achieve Further.",
                style = MaterialTheme.typography.bodyMedium,
                color = CyanSpark.copy(alpha = 0.88f),
            )
        }
    }
}
