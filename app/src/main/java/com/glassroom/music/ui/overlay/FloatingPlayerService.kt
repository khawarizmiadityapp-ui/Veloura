package com.glassroom.music.ui.overlay

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.glassroom.music.GlassroomApplication
import com.glassroom.music.MainActivity
import com.glassroom.music.domain.model.Track
import com.glassroom.music.playback.PlayerManager
import com.glassroom.music.ui.theme.GlassTypography
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Liquid Glass Floating Mini Player Overlay Service.
 * Displays outside Veloura with 2 toggleable modes:
 * - Compact mode (translucent frosted glass card with title, artist, live seek bar & Prev/Play/Next)
 * - Expanded mode (square artwork, title, artist, favorite star, live seek bar, Prev/Play/Next & system volume slider)
 */
class FloatingPlayerService :
    Service(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    companion object {
        const val ACTION_SHOW = "com.glassroom.music.overlay.SHOW"
        const val ACTION_HIDE = "com.glassroom.music.overlay.HIDE"

        @Volatile
        var isShowing: Boolean = false
            private set

        fun canDrawOverlays(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        }

        fun show(context: Context) {
            if (!canDrawOverlays(context)) return
            try {
                val intent = Intent(context, FloatingPlayerService::class.java).apply {
                    action = ACTION_SHOW
                }
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun hide(context: Context) {
            if (!isShowing) return
            try {
                val intent = Intent(context, FloatingPlayerService::class.java).apply {
                    action = ACTION_HIDE
                }
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE -> {
                removeOverlay()
                stopSelf()
            }
            ACTION_SHOW, null -> {
                if (!canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val app = application as? GlassroomApplication
                val playerManager = app?.container?.playerManager
                if (playerManager == null || playerManager.currentTrack.value == null) {
                    removeOverlay()
                    stopSelf()
                    return START_NOT_STICKY
                }
                attachOverlay(app)
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        removeOverlay()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    private fun attachOverlay(app: GlassroomApplication) {
        if (overlayView != null) {
            isShowing = true
            return
        }

        val wm = windowManager ?: return
        val dm = resources.displayMetrics
        val density = dm.density
        val initialWidthPx = (316f * density).roundToInt()
        val initialX = ((dm.widthPixels - initialWidthPx) / 2).coerceAtLeast(0)
        val initialY = (dm.heightPixels * 0.62f).roundToInt()

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        var windowFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            windowFlags = windowFlags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            windowFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    blurBehindRadius = 48
                } catch (_: Throwable) {
                }
            }
        }
        layoutParams = params

        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingPlayerService)
            setViewTreeViewModelStoreOwner(this@FloatingPlayerService)
            setViewTreeSavedStateRegistryOwner(this@FloatingPlayerService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                FloatingLiquidGlassPlayer(
                    playerManager = app.container.playerManager,
                    onToggleFavorite = { track ->
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            app.container.playlistRepository.toggleFavorite(track)
                        }
                    },
                    onDragDelta = { dx, dy ->
                        updateOverlayPosition(dx, dy)
                    },
                    onOpenApp = {
                        val openIntent = Intent(this@FloatingPlayerService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startActivity(openIntent)
                        removeOverlay()
                        stopSelf()
                    },
                    onDismiss = {
                        removeOverlay()
                        stopSelf()
                    }
                )
            }
        }

        try {
            wm.addView(composeView, params)
            overlayView = composeView
            isShowing = true
        } catch (_: Exception) {
            overlayView = null
            isShowing = false
            stopSelf()
        }
    }

    private fun updateOverlayPosition(dx: Float, dy: Float) {
        val wm = windowManager ?: return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val dm = resources.displayMetrics
        val viewW = view.width.coerceAtLeast(1)
        val viewH = view.height.coerceAtLeast(1)

        params.x = (params.x + dx.roundToInt()).coerceIn(0, (dm.widthPixels - viewW).coerceAtLeast(0))
        params.y = (params.y + dy.roundToInt()).coerceIn(0, (dm.heightPixels - viewH).coerceAtLeast(0))
        try {
            wm.updateViewLayout(view, params)
        } catch (_: Exception) {
        }
    }

    private fun removeOverlay() {
        val view = overlayView ?: return
        overlayView = null
        isShowing = false
        try {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        } catch (_: Exception) {
        }
        try {
            windowManager?.removeView(view)
        } catch (_: Exception) {
        }
    }
}

@Composable
private fun FloatingLiquidGlassPlayer(
    playerManager: PlayerManager,
    onToggleFavorite: (Track) -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val currentTrack by playerManager.currentTrack.collectAsState()
    val isPlaying by playerManager.isPlaying.collectAsState()
    val currentPosition by playerManager.currentPosition.collectAsState()
    val duration by playerManager.duration.collectAsState()

    val track = currentTrack ?: return
    var isExpanded by remember { mutableStateOf(false) }
    var localFavorite by remember(track.id, track.isFavorite) { mutableStateOf(track.isFavorite) }

    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    AnimatedContent(
        targetState = isExpanded,
        transitionSpec = {
            (fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
                fadeOut(tween(160, easing = FastOutSlowInEasing)))
                .using(SizeTransform(clip = false))
        },
        label = "floating_player_mode"
    ) { expanded ->
        if (expanded) {
            ExpandedLiquidGlassCard(
                track = track,
                isPlaying = isPlaying,
                isFavorite = localFavorite,
                currentPosition = currentPosition,
                duration = duration,
                audioManager = audioManager,
                onPlayPause = { playerManager.togglePlayPause() },
                onPrevious = { playerManager.skipPrevious() },
                onNext = { playerManager.skipNext() },
                onSeekTo = { playerManager.seekTo(it) },
                onFavoriteClick = {
                    localFavorite = !localFavorite
                    onToggleFavorite(track)
                },
                onCollapse = { isExpanded = false },
                onOpenApp = onOpenApp,
                onDismiss = onDismiss,
                onDragDelta = onDragDelta
            )
        } else {
            CompactLiquidGlassCard(
                track = track,
                isPlaying = isPlaying,
                currentPosition = currentPosition,
                duration = duration,
                onPlayPause = { playerManager.togglePlayPause() },
                onPrevious = { playerManager.skipPrevious() },
                onNext = { playerManager.skipNext() },
                onSeekTo = { playerManager.seekTo(it) },
                onExpand = { isExpanded = true },
                onOpenApp = onOpenApp,
                onDismiss = onDismiss,
                onDragDelta = onDragDelta
            )
        }
    }
}

/**
 * Compact Mode (inspired by Reference Image 2):
 * Ultra-clean translucent liquid glass slab with crisp white rim, title, artist,
 * live seekable progress bar with left/right timestamps, and Prev / circular Play-Pause / Next.
 */
@Composable
private fun CompactLiquidGlassCard(
    track: Track,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onExpand: () -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit,
    onDragDelta: (Float, Float) -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    val glassFill = remember {
        Brush.verticalGradient(
            listOf(
                Color(0x66161B26),
                Color(0x52121620),
                Color(0x5E141824)
            )
        )
    }
    val specularRim = remember {
        Brush.verticalGradient(
            listOf(
                Color(0x73FFFFFF),
                Color(0x28FFFFFF),
                Color(0x47FFFFFF)
            )
        )
    }

    Column(
        modifier = Modifier
            .width(316.dp)
            .clip(shape)
            .background(glassFill)
            .border(1.dp, specularRim, shape)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.x, dragAmount.y)
                }
            }
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Header: Title + Artist + subtle Expand / Close icons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOpenApp
                    )
            ) {
                Text(
                    text = track.title,
                    style = GlassTypography.titleMedium.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.artist,
                    style = GlassTypography.bodyMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverlayMiniActionButton(
                    onClick = onExpand,
                    contentDescription = "Perluas Mini Player"
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInFull,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.80f),
                        modifier = Modifier.size(13.dp)
                    )
                }
                OverlayMiniActionButton(
                    onClick = onDismiss,
                    contentDescription = "Tutup Mini Player"
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.80f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Live Seekable Progress Row: 01:24  ───────●───────  03:44
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = formatOverlayTime(currentPosition),
                style = GlassTypography.labelSmall.copy(fontSize = 10.5.sp),
                color = Color.White.copy(alpha = 0.76f)
            )
            LiquidSeekTrack(
                progress = if (duration > 0L) (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f,
                onSeekFraction = { fraction ->
                    if (duration > 0L) onSeekTo((fraction * duration).toLong())
                },
                showThumb = true,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = formatOverlayTime(duration),
                style = GlassTypography.labelSmall.copy(fontSize = 10.5.sp),
                color = Color.White.copy(alpha = 0.76f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Transport Controls: Rewind | White Circle Play/Pause | Forward
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TactileOverlayButton(onClick = onPrevious, size = 40.dp) {
                Icon(
                    imageVector = Icons.Filled.FastRewind,
                    contentDescription = "Sebelumnya",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.width(24.dp))
            TactileOverlayButton(
                onClick = onPlayPause,
                size = 44.dp,
                backgroundColor = Color.White
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Jeda" else "Putar",
                    tint = Color(0xFF151821),
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(24.dp))
            TactileOverlayButton(onClick = onNext, size = 40.dp) {
                Icon(
                    imageVector = Icons.Filled.FastForward,
                    contentDescription = "Berikutnya",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

/**
 * Expanded Mode (inspired by Reference Image 1):
 * Apple-style atmospheric Liquid Glass card with square album artwork, title & artist,
 * circular favorite star, seek bar with elapsed / remaining time, Veloura Hi-Fi badge,
 * Prev / Play-Pause / Next, and live system Volume slider.
 */
@Composable
private fun ExpandedLiquidGlassCard(
    track: Track,
    isPlaying: Boolean,
    isFavorite: Boolean,
    currentPosition: Long,
    duration: Long,
    audioManager: AudioManager?,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onFavoriteClick: () -> Unit,
    onCollapse: () -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit,
    onDragDelta: (Float, Float) -> Unit
) {
    val shape = RoundedCornerShape(30.dp)
    val glassFill = remember {
        Brush.verticalGradient(
            listOf(
                Color(0x9C141821),
                Color(0x8810141C),
                Color(0x96141822)
            )
        )
    }
    val specularRim = remember {
        Brush.verticalGradient(
            listOf(
                Color(0x66FFFFFF),
                Color(0x22FFFFFF),
                Color(0x40FFFFFF)
            )
        )
    }

    val maxVolume = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
    }
    var volumeFraction by remember(audioManager) {
        val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVolume / 2)
        mutableFloatStateOf((current.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f))
    }

    Column(
        modifier = Modifier
            .width(282.dp)
            .clip(shape)
            .background(glassFill)
            .border(1.dp, specularRim, shape)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.x, dragAmount.y)
                }
            }
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        // Top minimal handle bar + Collapse / Close controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            OverlayMiniActionButton(
                onClick = onCollapse,
                contentDescription = "Mode Ringkas"
            ) {
                Icon(
                    imageVector = Icons.Filled.UnfoldLess,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.80f),
                    modifier = Modifier.size(14.dp)
                )
            }

            // Subtle drag pill
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.30f))
            )

            OverlayMiniActionButton(
                onClick = onDismiss,
                contentDescription = "Tutup Mini Player"
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.80f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Large Square Album Artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0x33FFFFFF))
                .border(0.8.dp, Color(0x33FFFFFF), RoundedCornerShape(18.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenApp
                ),
            contentAlignment = Alignment.Center
        ) {
            if (track.thumbnail.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(track.thumbnail)
                        .size(512, 512)
                        .crossfade(true)
                        .memoryCacheKey("${track.id}_overlay")
                        .build(),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Title + Artist + Circular Favorite Star Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOpenApp
                    )
            ) {
                Text(
                    text = track.title,
                    style = GlassTypography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.artist,
                    style = GlassTypography.bodyMedium.copy(fontSize = 13.sp),
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            TactileOverlayButton(
                onClick = onFavoriteClick,
                size = 30.dp,
                backgroundColor = Color.White.copy(alpha = 0.16f)
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorit",
                    tint = if (isFavorite) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Progress Bar + Elapsed / Remaining Timestamps
        LiquidSeekTrack(
            progress = if (duration > 0L) (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f,
            onSeekFraction = { fraction ->
                if (duration > 0L) onSeekTo((fraction * duration).toLong())
            },
            showThumb = false,
            trackHeight = 4.dp,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatOverlayTime(currentPosition),
                style = GlassTypography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White.copy(alpha = 0.62f)
            )
            val remaining = (duration - currentPosition).coerceAtLeast(0L)
            Text(
                text = "-${formatOverlayTime(remaining)}",
                style = GlassTypography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White.copy(alpha = 0.62f)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Subtle Audio Badge (like reference Image 1)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Veloura Spatial",
                style = GlassTypography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = Color.White.copy(alpha = 0.68f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Transport Controls: Rewind | Pause/Play | Forward
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TactileOverlayButton(onClick = onPrevious, size = 44.dp) {
                Icon(
                    imageVector = Icons.Filled.FastRewind,
                    contentDescription = "Sebelumnya",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(modifier = Modifier.width(26.dp))
            TactileOverlayButton(onClick = onPlayPause, size = 48.dp) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Jeda" else "Putar",
                    tint = Color.White,
                    modifier = Modifier.size(38.dp)
                )
            }
            Spacer(modifier = Modifier.width(26.dp))
            TactileOverlayButton(onClick = onNext, size = 44.dp) {
                Icon(
                    imageVector = Icons.Filled.FastForward,
                    contentDescription = "Berikutnya",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Live System Volume Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeDown,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.62f),
                modifier = Modifier.size(16.dp)
            )
            LiquidSeekTrack(
                progress = volumeFraction,
                onSeekFraction = { newFraction ->
                    volumeFraction = newFraction
                    audioManager?.let { am ->
                        val target = (newFraction * maxVolume).roundToInt().coerceIn(0, maxVolume)
                        try {
                            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                        } catch (_: SecurityException) {
                        }
                    }
                },
                showThumb = true,
                trackHeight = 3.5.dp,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.62f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun LiquidSeekTrack(
    progress: Float,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    showThumb: Boolean = true,
    trackHeight: Dp = 3.5.dp
) {
    var trackWidthPx by remember { mutableIntStateOf(1) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val displayFraction = (dragFraction ?: progress).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .height(20.dp)
            .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                    onSeekFraction(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragFraction = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragFraction?.let { onSeekFraction(it) }
                        dragFraction = null
                    },
                    onDragCancel = {
                        dragFraction = null
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Inactive track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.28f))
        )
        // Active fill
        Box(
            modifier = Modifier
                .fillMaxWidth(displayFraction)
                .height(trackHeight)
                .clip(CircleShape)
                .background(Color.White)
        )
        // Optional crisp white thumb
        if (showThumb) {
            val thumbSizePx = with(androidx.compose.ui.platform.LocalDensity.current) { 9.dp.toPx() }
            val offsetX = (displayFraction * trackWidthPx - thumbSizePx / 2f)
                .coerceIn(0f, (trackWidthPx - thumbSizePx).coerceAtLeast(0f))
            Box(
                modifier = Modifier
                    .graphicsLayer { translationX = offsetX }
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

@Composable
private fun OverlayMiniActionButton(
    onClick: () -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "overlay_mini_btn"
    )
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .size(24.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun TactileOverlayButton(
    onClick: () -> Unit,
    size: Dp,
    backgroundColor: Color = Color.Transparent,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.86f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "overlay_tactile_btn"
    )
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .size(size)
            .clip(CircleShape)
            .background(backgroundColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

private fun formatOverlayTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%02d:%02d", min, sec)
}
