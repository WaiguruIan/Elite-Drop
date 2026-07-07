package com.example.filedrop

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import com.example.filedrop.ui.IntroScreen
import com.example.filedrop.ui.MainScreen
import com.example.filedrop.ui.SplashScreen
import com.example.filedrop.ui.theme.EliteDropTheme
import com.example.filedrop.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlin.math.sqrt

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        // Handle permissions if needed
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestPermissions()

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            var splashFinished by remember { mutableStateOf(false) }

            // Smooth background color transition
            val backgroundColor by animateColorAsState(
                targetValue = if (!splashFinished) Color.White else if (uiState.isDarkMode) Color(0xFF000000) else Color(0xFFF5F5F5),
                animationSpec = tween(600),
                label = "ThemeBackgroundTransition"
            )

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = backgroundColor
            ) {
                Crossfade(
                    targetState = if (!splashFinished) "splash" else if (uiState.isFirstTimeUser) "intro" else "main",
                    animationSpec = tween(800),
                    label = "AppNavigationTransition"
                ) { screen ->
                    EliteDropTheme(isDarkMode = uiState.isDarkMode) {
                        when (screen) {
                            "splash" -> SplashScreen(onAnimationComplete = { splashFinished = true })
                            "intro" -> IntroScreen(onGetStarted = { viewModel.completeOnboarding() })
                            "main" -> MainScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }

    private fun requestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.NEARBY_WIFI_DEVICES)
            permissions.add(Manifest.permission.READ_MEDIA_IMAGES)
            permissions.add(Manifest.permission.READ_MEDIA_VIDEO)
            permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        requestPermissionLauncher.launch(permissions.toTypedArray())
    }

    override fun onDestroy() {
        super.onDestroy()
        // Stop the server when activity is destroyed
        viewModel.stopServer()
    }
}
