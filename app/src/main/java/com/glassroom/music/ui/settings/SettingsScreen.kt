package com.glassroom.music.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glassroom.music.data.local.LocalBackupManager
import com.glassroom.music.data.local.OfflineAudioManager
import com.glassroom.music.data.local.PreferencesManager
import com.glassroom.music.data.remote.AppUpdateChecker
import com.glassroom.music.data.remote.AppUpdateInfo
import com.glassroom.music.data.remote.NetworkClient
import com.glassroom.music.playback.AudioEqualizerController
import com.glassroom.music.ui.components.*
import com.glassroom.music.ui.home.SectionHeader
import com.glassroom.music.ui.overlay.FloatingPlayerService
import com.glassroom.music.ui.player.EqualizerDialog
import com.glassroom.music.ui.theme.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun SettingsScreen(
    preferencesManager: PreferencesManager,
    offlineAudioManager: OfflineAudioManager? = null,
    equalizerController: AudioEqualizerController? = null,
    localBackupManager: LocalBackupManager? = null,
    onOpenOfflineLibrary: () -> Unit = {},
    onShowMessage: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val themeMode by preferencesManager.themeModeFlow.collectAsState(initial = "light_glass")
    val backendUrl by preferencesManager.backendUrlFlow.collectAsState(initial = NetworkClient.DEFAULT_BASE_URL)
    val isGapless by preferencesManager.gaplessFlow.collectAsState(initial = true)
    val isAutoplay by preferencesManager.autoplayFlow.collectAsState(initial = true)
    val isFloatingOverlay by preferencesManager.floatingOverlayEnabledFlow.collectAsState(initial = false)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingEnableOverlay by remember { mutableStateOf(false) }
    var hasOverlayPermission by remember { mutableStateOf(FloatingPlayerService.canDrawOverlays(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = FloatingPlayerService.canDrawOverlays(context)
                hasOverlayPermission = granted
                if (pendingEnableOverlay && granted) {
                    pendingEnableOverlay = false
                    coroutineScope.launch {
                        preferencesManager.setFloatingOverlayEnabled(true)
                        onShowMessage?.invoke("Floating Mini Player aktif! Keluar dari Veloura saat musik diputar.")
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val glassIntensity by preferencesManager.glassIntensityFlow.collectAsState(initial = 0.75f)
    val downloadedIds by (offlineAudioManager?.downloadedTrackIds ?: flowOf(emptySet<String>()))
        .collectAsState(initial = emptySet())
    val offlineStorageBytes by (offlineAudioManager?.offlineStorageBytes ?: flowOf(0L))
        .collectAsState(initial = 0L)

    var editingUrl by remember(backendUrl) { mutableStateOf(backendUrl) }
    var connectionStatus by remember { mutableStateOf<String?>(null) }
    var isCheckingConnection by remember { mutableStateOf(false) }
    var showAdvancedServer by remember { mutableStateOf(false) }
    var showClearOfflineDialog by remember { mutableStateOf(false) }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var updateCheckError by remember { mutableStateOf<String?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && localBackupManager != null) {
            coroutineScope.launch {
                val res = localBackupManager.exportToUri(context, uri)
                if (res.isSuccess) {
                    val s = res.getOrNull()
                    onShowMessage?.invoke("Cadangan tersimpan (${s?.playlistCount ?: 0} playlist, ${s?.favoriteCount ?: 0} favorit, ${s?.playEventCount ?: 0} riwayat)")
                } else {
                    onShowMessage?.invoke("Gagal mencadangkan data: ${res.exceptionOrNull()?.localizedMessage ?: "Error"}")
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && localBackupManager != null) {
            coroutineScope.launch {
                val res = localBackupManager.importFromUri(context, uri)
                if (res.isSuccess) {
                    val s = res.getOrNull()
                    onShowMessage?.invoke("Data dipulihkan (${s?.playlistCount ?: 0} playlist, ${s?.favoriteCount ?: 0} favorit)")
                } else {
                    onShowMessage?.invoke("Gagal memulihkan data: ${res.exceptionOrNull()?.localizedMessage ?: "File tidak valid"}")
                }
            }
        }
    }

    val glassConfig = LocalGlassConfig.current

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        GlassTopBar(
            title = "Setelan",
            subtitle = "Preferensi & Sistem"
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 150.dp)
        ) {
            // Appearance Section
            item {
                SectionHeader(title = "Tampilan", modifier = Modifier.padding(horizontal = 0.dp))
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Palet Tema",
                            style = GlassTypography.titleMedium,
                            color = glassConfig.textPrimary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassChip(
                                    text = "Light Glass",
                                    isSelected = themeMode == "light_glass",
                                    onClick = {
                                        coroutineScope.launch {
                                            preferencesManager.setThemeMode("light_glass")
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                GlassChip(
                                    text = "Dark Glass",
                                    isSelected = themeMode == "dark_glass",
                                    onClick = {
                                        coroutineScope.launch {
                                            preferencesManager.setThemeMode("dark_glass")
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassChip(
                                    text = "Paper (Kertas)",
                                    isSelected = themeMode == "paper",
                                    onClick = {
                                        coroutineScope.launch {
                                            preferencesManager.setThemeMode("paper")
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                GlassChip(
                                    text = "Otomatis",
                                    isSelected = themeMode == "auto",
                                    onClick = {
                                        coroutineScope.launch {
                                            preferencesManager.setThemeMode("auto")
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Adaptive Surface Tuning: Glass Translucency or Paper Texture & Warmth
                        var sliderIntensity by remember { mutableFloatStateOf(glassIntensity) }
                        var isDraggingSlider by remember { mutableStateOf(false) }

                        LaunchedEffect(glassIntensity) {
                            if (!isDraggingSlider) {
                                sliderIntensity = glassIntensity
                            }
                        }

                        LaunchedEffect(sliderIntensity, isDraggingSlider) {
                            if (isDraggingSlider) {
                                kotlinx.coroutines.delay(32L)
                                preferencesManager.setGlassIntensity(sliderIntensity)
                            }
                        }

                        val displayIntensity = if (isDraggingSlider) sliderIntensity else glassIntensity
                        val intensityPercent = (displayIntensity * 100).toInt()
                        val intensityLabel = if (glassConfig.isPaper) {
                            when {
                                displayIntensity < 0.45f -> "Putih Gading"
                                displayIntensity < 0.82f -> "Serat Katun"
                                else -> "Perkamen Hangat"
                            }
                        } else {
                            when {
                                displayIntensity < 0.45f -> "Bening Kristal"
                                displayIntensity < 0.82f -> "Kaca Buram"
                                else -> "Kaca Pekat"
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (glassConfig.isPaper) "Kehangatan & Serat Kertas" else "Transparansi Kaca Veloura",
                                style = GlassTypography.titleMedium,
                                color = glassConfig.textPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$intensityPercent% • $intensityLabel",
                                style = GlassTypography.labelSmall,
                                color = glassConfig.accentPrimary,
                                fontSize = 11.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        androidx.compose.material3.Slider(
                            value = displayIntensity,
                            onValueChange = { newVal ->
                                isDraggingSlider = true
                                sliderIntensity = newVal
                            },
                            onValueChangeFinished = {
                                isDraggingSlider = false
                                coroutineScope.launch {
                                    preferencesManager.setGlassIntensity(sliderIntensity)
                                }
                            },
                            valueRange = 0.25f..0.95f,
                            colors = androidx.compose.material3.SliderDefaults.colors(
                                thumbColor = if (glassConfig.isDark) Color.White else glassConfig.accentPrimary,
                                activeTrackColor = glassConfig.accentPrimary,
                                inactiveTrackColor = glassConfig.inactiveTrackColor
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Quick Presets (evenly balanced single-line chips)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassChip(
                                text = if (glassConfig.isPaper) "Gading 35%" else "Bening 35%",
                                isSelected = kotlin.math.abs(displayIntensity - 0.35f) < 0.05f,
                                onClick = {
                                    isDraggingSlider = false
                                    sliderIntensity = 0.35f
                                    coroutineScope.launch {
                                        preferencesManager.setGlassIntensity(0.35f)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            GlassChip(
                                text = if (glassConfig.isPaper) "Katun 75%" else "Buram 75%",
                                isSelected = kotlin.math.abs(displayIntensity - 0.75f) < 0.05f,
                                onClick = {
                                    isDraggingSlider = false
                                    sliderIntensity = 0.75f
                                    coroutineScope.launch {
                                        preferencesManager.setGlassIntensity(0.75f)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            GlassChip(
                                text = if (glassConfig.isPaper) "Klasik 95%" else "Pekat 95%",
                                isSelected = kotlin.math.abs(displayIntensity - 0.95f) < 0.05f,
                                onClick = {
                                    isDraggingSlider = false
                                    sliderIntensity = 0.95f
                                    coroutineScope.launch {
                                        preferencesManager.setGlassIntensity(0.95f)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Live Mini Preview inside card with colorful refraction backing so glass effect is unmistakable
                        Text(
                            text = if (glassConfig.isPaper) "Pratinjau Kertas:" else "Pratinjau Kaca Veloura:",
                            style = GlassTypography.labelSmall,
                            color = glassConfig.textTertiary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (glassConfig.isPaper) {
                                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                                            listOf(Color(0xFFE7D8BF), Color(0xFFDDC8A8))
                                        )
                                    } else {
                                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                                            listOf(
                                                Color(0xFF06B6D4).copy(alpha = if (glassConfig.isDark) 0.55f else 0.45f),
                                                Color(0xFF8B5CF6).copy(alpha = if (glassConfig.isDark) 0.55f else 0.40f),
                                                Color(0xFF10B981).copy(alpha = if (glassConfig.isDark) 0.50f else 0.40f)
                                            )
                                        )
                                    }
                                )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(brush = glassConfig.cardBrush)
                                    .border(1.dp, glassConfig.borderBrush, RoundedCornerShape(16.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = if (glassConfig.isPaper) {
                                        "Kertas Veloura: Hangat, matte, bertekstur serat & tinta tajam"
                                    } else {
                                        "Kaca Veloura: Transparan, halus, & berkedalaman optik"
                                    },
                                    style = GlassTypography.bodyMedium,
                                    color = glassConfig.textPrimary
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Playback Settings Section
            item {
                SectionHeader(title = "Pemutaran", modifier = Modifier.padding(horizontal = 0.dp))
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SettingToggleRow(
                            icon = Icons.Filled.GraphicEq,
                            title = "Pemutaran Tanpa Jeda",
                            subtitle = "Transisi mulus antar lagu tanpa jeda",
                            checked = isGapless,
                            onCheckedChange = {
                                coroutineScope.launch { preferencesManager.setGapless(it) }
                            }
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        SettingToggleRow(
                            icon = Icons.Filled.PlayCircle,
                            title = "Putar Otomatis Lagu Serupa",
                            subtitle = "Lanjutkan lagu serupa saat antrean berakhir",
                            checked = isAutoplay,
                            onCheckedChange = {
                                coroutineScope.launch { preferencesManager.setAutoplay(it) }
                            }
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        SettingToggleRow(
                            icon = Icons.Filled.PictureInPictureAlt,
                            title = "Floating Mini Player (Liquid Glass)",
                            subtitle = if (hasOverlayPermission) {
                                "Tampilkan mini player kaca mengambang (2 mode) saat di luar aplikasi"
                            } else {
                                "Butuh izin 'Tampilkan di atas aplikasi lain' untuk muncul di luar Veloura"
                            },
                            checked = isFloatingOverlay && hasOverlayPermission,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    if (FloatingPlayerService.canDrawOverlays(context)) {
                                        hasOverlayPermission = true
                                        coroutineScope.launch {
                                            preferencesManager.setFloatingOverlayEnabled(true)
                                        }
                                        onShowMessage?.invoke("Floating Mini Player aktif! Keluar dari Veloura saat musik diputar.")
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                        pendingEnableOverlay = true
                                        onShowMessage?.invoke("Aktifkan izin 'Tampilkan di atas aplikasi lain' untuk Veloura")
                                        try {
                                            val intent = Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            ).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        } catch (_: Exception) {
                                            onShowMessage?.invoke("Buka Setelan HP > Aplikasi > Veloura > Tampilkan di atas aplikasi lain")
                                        }
                                    }
                                } else {
                                    pendingEnableOverlay = false
                                    FloatingPlayerService.hide(context)
                                    coroutineScope.launch {
                                        preferencesManager.setFloatingOverlayEnabled(false)
                                    }
                                }
                            }
                        )
                        if (equalizerController != null) {
                            val eqState by equalizerController.state.collectAsState()
                            Spacer(modifier = Modifier.height(14.dp))
                            GlassButton(
                                text = if (eqState.isEnabled) {
                                    "Equalizer & Bass (${eqState.activePreset.displayName})"
                                } else {
                                    "Atur Equalizer & Bass Boost"
                                },
                                icon = Icons.Filled.Equalizer,
                                isPrimary = eqState.isEnabled,
                                onClick = { showEqualizerDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Offline Storage Management Section
            if (offlineAudioManager != null) {
                item {
                    SectionHeader(title = "Penyimpanan Offline", modifier = Modifier.padding(horizontal = 0.dp))
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Storage,
                                        contentDescription = null,
                                        tint = glassConfig.accentPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "${downloadedIds.size} lagu tersimpan offline",
                                            style = GlassTypography.titleMedium,
                                            color = glassConfig.textPrimary
                                        )
                                        Text(
                                            text = "Ruang terpakai: ${formatStorageSize(offlineStorageBytes)} (penyimpanan internal HP)",
                                            style = GlassTypography.labelSmall,
                                            color = glassConfig.textSecondary
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassButton(
                                    text = "Lihat Lagu Offline",
                                    onClick = onOpenOfflineLibrary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (downloadedIds.isNotEmpty()) {
                                    GlassButton(
                                        text = "Hapus Semua",
                                        onClick = { showClearOfflineDialog = true },
                                        modifier = Modifier.weight(0.85f)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            // Backend Server Configuration (Clean summary + collapsible developer options)
            item {
                SectionHeader(title = "Layanan Server", modifier = Modifier.padding(horizontal = 0.dp))
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "API Audio Veloura",
                                style = GlassTypography.titleMedium,
                                color = glassConfig.textPrimary
                            )
                            val badgeText = when (backendUrl) {
                                NetworkClient.SENTINEL_SERVER_URL -> "Veloura Utama"
                                NetworkClient.VERCEL_SERVER_URL -> "Cloud (Vercel)"
                                else -> "Server Kustom"
                            }
                            val badgeColor = if (backendUrl == NetworkClient.SENTINEL_SERVER_URL) {
                                glassConfig.accentSecondary
                            } else {
                                glassConfig.accentPrimary
                            }
                            Text(
                                text = badgeText,
                                style = GlassTypography.labelSmall,
                                color = badgeColor,
                                fontSize = 11.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Terhubung ke: $backendUrl",
                            style = GlassTypography.labelSmall,
                            color = glassConfig.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassButton(
                                text = if (isCheckingConnection) "Memeriksa..." else "Test Koneksi",
                                isPrimary = !showAdvancedServer,
                                onClick = {
                                    if (isCheckingConnection) return@GlassButton
                                    isCheckingConnection = true
                                    connectionStatus = null
                                    coroutineScope.launch {
                                        try {
                                            val testService = NetworkClient.createServiceForUrl(editingUrl)
                                            val healthResp = testService.healthCheck()
                                            if (healthResp.isSuccessful && healthResp.body() != null) {
                                                val body = healthResp.body()!!
                                                val serviceName = body["service"] ?: "Veloura Audio Backend"
                                                val ver = body["version"] ?: "1.0.0"
                                                val ytdlp = body["yt_dlp_version"] ?: ""
                                                val ytdlpInfo = if (ytdlp.isNotBlank()) " (yt-dlp $ytdlp)" else ""
                                                connectionStatus = "✓ Online: $serviceName v$ver$ytdlpInfo"
                                            } else {
                                                connectionStatus = "✕ Server merespons HTTP ${healthResp.code()}"
                                            }
                                        } catch (e: Exception) {
                                            connectionStatus = "✕ Gagal terhubung: ${e.localizedMessage ?: "Timeout"}"
                                        }
                                        isCheckingConnection = false
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )

                            if (showAdvancedServer) {
                                GlassButton(
                                    text = "Terapkan",
                                    isPrimary = true,
                                    onClick = {
                                        coroutineScope.launch {
                                            val normalized = NetworkClient.normalizeBaseUrl(editingUrl)
                                            val isCustom = normalized != NetworkClient.CLOUD_SERVER_URL
                                            preferencesManager.setBackendUrl(normalized, isCustom = isCustom)
                                            editingUrl = normalized
                                            connectionStatus = "✓ Server aktif diatur ke $normalized"
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (connectionStatus != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = connectionStatus!!,
                                style = GlassTypography.labelSmall,
                                color = if (connectionStatus!!.startsWith("✓")) GlassAccentMint else Color(0xFFEF4444),
                                fontSize = 12.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(glassConfig.borderSubtle)
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showAdvancedServer = !showAdvancedServer }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pengaturan Server Lanjutan (Developer)",
                                style = GlassTypography.labelLarge,
                                color = glassConfig.accentPrimary
                            )
                            Icon(
                                imageVector = if (showAdvancedServer) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Toggle Pengaturan Lanjutan",
                                tint = glassConfig.accentPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AnimatedVisibility(visible = showAdvancedServer) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Pilih Preset Server:",
                                    style = GlassTypography.labelSmall,
                                    color = glassConfig.textSecondary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlassChip(
                                        text = "Server Utama (Sentinel)",
                                        isSelected = editingUrl == NetworkClient.SENTINEL_SERVER_URL,
                                        onClick = {
                                            editingUrl = NetworkClient.SENTINEL_SERVER_URL
                                            connectionStatus = null
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlassChip(
                                        text = "Cloud (Vercel)",
                                        isSelected = editingUrl == NetworkClient.VERCEL_SERVER_URL,
                                        onClick = {
                                            editingUrl = NetworkClient.VERCEL_SERVER_URL
                                            connectionStatus = null
                                        }
                                    )
                                    GlassChip(
                                        text = "Laptop Wi-Fi",
                                        isSelected = editingUrl == NetworkClient.WIFI_SERVER_URL,
                                        onClick = {
                                            editingUrl = NetworkClient.WIFI_SERVER_URL
                                            connectionStatus = null
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlassChip(
                                        text = "ADB (127.0.0.1)",
                                        isSelected = editingUrl == NetworkClient.ADB_REVERSE_URL,
                                        onClick = {
                                            editingUrl = NetworkClient.ADB_REVERSE_URL
                                            connectionStatus = null
                                        }
                                    )
                                    GlassChip(
                                        text = "Emulator (10.0.2.2)",
                                        isSelected = editingUrl == NetworkClient.EMULATOR_URL,
                                        onClick = {
                                            editingUrl = NetworkClient.EMULATOR_URL
                                            connectionStatus = null
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                val inputBg = glassConfig.inputSurfaceColor
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(inputBg)
                                        .border(1.dp, glassConfig.borderBrush, RoundedCornerShape(16.dp))
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    BasicTextField(
                                        value = editingUrl,
                                        onValueChange = {
                                            editingUrl = it
                                            connectionStatus = null
                                        },
                                        singleLine = true,
                                        textStyle = GlassTypography.bodyLarge.copy(color = glassConfig.textPrimary),
                                        cursorBrush = SolidColor(glassConfig.textPrimary),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Text(
                                        text = "Reset ke Server Utama (veloura.sentinelofc.web.id)",
                                        style = GlassTypography.labelSmall,
                                        color = glassConfig.accentPrimary,
                                        modifier = Modifier
                                            .clickable {
                                                coroutineScope.launch {
                                                    preferencesManager.resetToDefaultBackendUrl()
                                                    editingUrl = NetworkClient.DEFAULT_BASE_URL
                                                    connectionStatus = "✓ Direset ke server utama"
                                                }
                                            }
                                            .padding(vertical = 4.dp, horizontal = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Local Backup & Restore Section (100% Offline JSON)
            if (localBackupManager != null) {
                item {
                    SectionHeader(title = "Cadangan Lokal", modifier = Modifier.padding(horizontal = 0.dp))
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Simpan atau pulihkan seluruh Playlist, Lagu Favorit, dan Listening Insights ke 1 file .json di HP kamu (tanpa cloud).",
                                style = GlassTypography.bodyMedium,
                                color = glassConfig.textSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GlassButton(
                                    text = "Cadangkan",
                                    icon = Icons.Filled.FileUpload,
                                    isPrimary = true,
                                    onClick = {
                                        exportBackupLauncher.launch("veloura_backup.json")
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                GlassButton(
                                    text = "Pulihkan",
                                    icon = Icons.Filled.FileDownload,
                                    isPrimary = false,
                                    onClick = {
                                        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            // About Veloura Section
            item {
                SectionHeader(title = "Tentang", modifier = Modifier.padding(horizontal = 0.dp))
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Glass Encapsulated Logo Showcase
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(brush = glassConfig.cardBrush)
                                .border(
                                    width = 1.dp,
                                    brush = glassConfig.borderBrush,
                                    shape = RoundedCornerShape(24.dp)
                                )
                                .padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(id = com.glassroom.music.R.drawable.logo_veloura),
                                contentDescription = "Veloura Logo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "VELOURA",
                            style = GlassTypography.headlineMedium.copy(
                                letterSpacing = 3.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                            ),
                            color = glassConfig.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "FEEL EVERY FREQUENCY",
                            style = GlassTypography.labelSmall.copy(
                                letterSpacing = 1.5.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                            ),
                            color = glassConfig.accentPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (glassConfig.isPaper) "Versi 1.2.0 • Edisi Kertas" else "Versi 1.2.0 • Edisi Kaca",
                            style = GlassTypography.labelSmall,
                            color = glassConfig.textTertiary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Dibangun dengan Kotlin, Jetpack Compose, Material 3, Android Media3 ExoPlayer, dan ekstraksi audio YouTube.",
                            style = GlassTypography.bodyMedium,
                            color = glassConfig.textSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(1.dp)
                                .background(glassConfig.borderSubtle)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "PEMBUAT APLIKASI",
                            style = GlassTypography.labelSmall.copy(
                                letterSpacing = 1.2.sp,
                                fontSize = 10.sp
                            ),
                            color = glassConfig.textTertiary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Khawarizmi Aditya Pratama Putra",
                            style = GlassTypography.titleMedium.copy(
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                            ),
                            color = glassConfig.textPrimary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // In-App GitHub Releases Update Checker
                        val currentUpdate = updateInfo
                        if (currentUpdate != null && currentUpdate.hasUpdate) {
                            GlassButton(
                                text = "Unduh Veloura v${currentUpdate.latestVersion}",
                                icon = Icons.Filled.SystemUpdate,
                                isPrimary = true,
                                onClick = {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(currentUpdate.downloadUrl)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        onShowMessage?.invoke("Gagal membuka tautan unduhan")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Versi baru tersedia (terpasang v${currentUpdate.currentVersion} → v${currentUpdate.latestVersion})",
                                style = GlassTypography.labelSmall,
                                color = glassConfig.accentPrimary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        } else {
                            GlassButton(
                                text = if (isCheckingUpdate) "Memeriksa Pembaruan..." else "Cek Pembaruan Aplikasi",
                                icon = Icons.Filled.SystemUpdate,
                                isPrimary = false,
                                onClick = {
                                    if (!isCheckingUpdate) {
                                        isCheckingUpdate = true
                                        updateCheckError = null
                                        coroutineScope.launch {
                                            val res = AppUpdateChecker.checkLatestRelease(context)
                                            isCheckingUpdate = false
                                            if (res.isSuccess) {
                                                val info = res.getOrNull()
                                                updateInfo = info
                                                if (info != null && info.hasUpdate) {
                                                    onShowMessage?.invoke("Update Veloura v${info.latestVersion} tersedia!")
                                                } else if (info != null) {
                                                    onShowMessage?.invoke("Veloura sudah versi terbaru (v${info.currentVersion})")
                                                }
                                            } else {
                                                updateCheckError = "Gagal memeriksa pembaruan. Periksa koneksi internet."
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (currentUpdate != null && !currentUpdate.hasUpdate) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Veloura sudah menggunakan versi terbaru (v${currentUpdate.currentVersion})",
                                    style = GlassTypography.labelSmall,
                                    color = glassConfig.accentSecondary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            } else if (updateCheckError != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = updateCheckError!!,
                                    style = GlassTypography.labelSmall,
                                    color = Color(0xFFEF4444),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEqualizerDialog && equalizerController != null) {
        EqualizerDialog(
            controller = equalizerController,
            onDismiss = { showEqualizerDialog = false }
        )
    }

    if (showClearOfflineDialog && offlineAudioManager != null) {
        GlassDialog(onDismissRequest = { showClearOfflineDialog = false }) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Hapus Semua Unduhan Offline?",
                    style = GlassTypography.headlineMedium,
                    color = glassConfig.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Sebanyak ${downloadedIds.size} file audio (${formatStorageSize(offlineStorageBytes)}) akan dihapus dari penyimpanan HP.",
                    style = GlassTypography.bodyMedium,
                    color = glassConfig.textSecondary
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassButton(
                        text = "Batal",
                        onClick = { showClearOfflineDialog = false },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = "Hapus Semua",
                        isPrimary = true,
                        onClick = {
                            showClearOfflineDialog = false
                            coroutineScope.launch {
                                val deleted = offlineAudioManager.deleteAllOfflineTracks()
                                onShowMessage?.invoke("$deleted file offline dihapus")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val glassConfig = LocalGlassConfig.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = glassConfig.textPrimary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = GlassTypography.titleMedium,
                color = glassConfig.textPrimary
            )
            Text(
                text = subtitle,
                style = GlassTypography.labelSmall,
                color = glassConfig.textSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = if (glassConfig.isDark || glassConfig.isPaper) glassConfig.accentPrimary else Color(0xFF1E293B),
                uncheckedThumbColor = if (glassConfig.isDark) Color(0xFF64748B) else glassConfig.textTertiary,
                uncheckedTrackColor = glassConfig.inactiveTrackColor
            )
        )
    }
}
