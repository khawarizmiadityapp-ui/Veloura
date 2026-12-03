package com.glassroom.music

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.glassroom.music.ui.GlassroomApp
import com.glassroom.music.ui.overlay.FloatingPlayerService
import com.glassroom.music.ui.theme.GlassroomTheme

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        // Hide floating mini player while Veloura is in foreground
        FloatingPlayerService.hide(this)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            val app = application as? GlassroomApplication
            val container = app?.container
            // Safely persist active listening duration whenever app enters background
            container?.playerManager?.flushAnalyticsCheckpoint()
            val overlayEnabled = container?.preferencesManager?.isFloatingOverlayEnabledSync() == true
            val hasActiveTrack = container?.playerManager?.currentTrack?.value != null
            val isCurrentlyPlaying = container?.playerManager?.isPlaying?.value == true
            if (overlayEnabled && hasActiveTrack && isCurrentlyPlaying && FloatingPlayerService.canDrawOverlays(this)) {
                FloatingPlayerService.show(this)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as GlassroomApplication

        setContent {
            // Observe Theme and Glass Intensity dynamically from DataStore
            val themeMode by app.container.preferencesManager.themeModeFlow.collectAsState(initial = "light_glass")
            val glassIntensity by app.container.preferencesManager.glassIntensityFlow.collectAsState(initial = 0.75f)

            val isSystemDark = isSystemInDarkTheme()
            val isPaper = themeMode == "paper"
            val isDark = when (themeMode) {
                "dark_glass" -> true
                "light_glass", "paper" -> false
                else -> isSystemDark
            }

            // Request Notification Permission for Android 13+ (Required for Dynamic Island / Media Notification)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                    onResult = { /* Permission handled */ }
                )
                LaunchedEffect(Unit) {
                    if (ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            GlassroomTheme(
                darkTheme = isDark,
                paperTheme = isPaper,
                glassIntensity = glassIntensity
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Transparent
                ) {
                    GlassroomApp(app = app)
                }
            }
        }
    }
}
