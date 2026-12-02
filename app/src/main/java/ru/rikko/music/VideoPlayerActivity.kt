package ru.rikko.music

import android.app.PictureInPictureParams
import android.app.PendingIntent
import android.app.RemoteAction
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.provider.OpenableColumns
import android.os.SystemClock
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.KeyEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ImageButton
import android.widget.Toast
import android.widget.SeekBar
import android.widget.EditText
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.lang.ref.WeakReference
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.media3.common.MediaItem
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.common.util.UnstableApi
import kotlin.math.roundToInt

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class VideoPlayerActivity : ComponentActivity() {
    companion object {
        const val EXTRA_TITLE = "video_title"
        const val EXTRA_DURATION = "video_duration"
        const val EXTRA_PLAYLIST = "video_playlist"
        const val EXTRA_START_POSITION = "video_start_position"
        const val EXTRA_QUEUE = "video_queue"
        private const val PIP_PREVIOUS = "ru.rikko.music.video.PREVIOUS"
        private const val PIP_TOGGLE = "ru.rikko.music.video.TOGGLE"
        private const val PIP_NEXT = "ru.rikko.music.video.NEXT"
        private var activePlayer: WeakReference<VideoPlayerActivity>? = null

        fun handlePipAction(action: String?) {
            activePlayer?.get()?.handlePipActionInternal(action)
        }
    }

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var toolbar: LinearLayout
    private lateinit var videoContainer: FrameLayout
    private lateinit var gestures: GestureDetector
    private lateinit var scaleGestures: ScaleGestureDetector
    private lateinit var videoUri: Uri
    private lateinit var titleView: TextView
    private lateinit var gestureLevel: TextView
    private lateinit var gestureProgress: android.widget.ProgressBar
    private lateinit var gestureOverlay: LinearLayout
    private var gestureMode = 0 // 0: none, 1: brightness, 2: volume, 3: seek
    private val scrub = VideoScrubState()
    private var itemGeneration = 0L
    private var ignoreScrubPauseCallback = false
    private var touchOnController = false
    private var lastSeekApplied = -1L
    private var lastSeekAt = 0L
    private val seekHandler = Handler(Looper.getMainLooper())
    private var pendingSeekPreview: Runnable? = null
    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private var lastMultiX = 0f
    private var lastMultiY = 0f
    private var pinchActive = false
    private var showGestureLevels = true
    private var volumeMode = 0 // 0: player, 1: system music stream
    private var systemVolumeAccumulator = 0f
    private var tapSeekSeconds = 10
    private var holdSpeedFactor = 2f
    private var subtitleTextSize = 0.055f
    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private val history by lazy { VideoHistoryStore(this) }
    private var subtitleUri: Uri? = null
    private var holdSpeed = false
    private var enteringPip = false
    private var selectedSpeed = 1f
    private var orientationMode = 0 // landscape, portrait, system rotation
    private var playlistItems: List<String> = emptyList()
    private var playlistIndex = -1
    private lateinit var previousButton: ImageButton
    private lateinit var nextButton: ImageButton
    private lateinit var unlockButton: ImageButton
    private var controlsLocked = false
    private val lockedBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            controlsLocked = false
            isEnabled = false
            showControls()
        }
    }
    private var bookmarkOverlay: BookmarkMarkerOverlay? = null
    private val preferences by lazy { getSharedPreferences("vako_video", MODE_PRIVATE) }
    private val marks by lazy { VideoMarksStore(this) }
    private val controlsHandler = Handler(Looper.getMainLooper())
    private var controlsVisible = true
    private var inPip = false
    private var pipSessionActive = false
    private val hideControls = Runnable {
        if (!inPip && ::playerView.isInitialized) {
            controlsVisible = false
            updateControls()
            playerView.hideController()
        }
    }
    private val subtitlePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val persistent = runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess
            subtitleUri = uri
            if (persistent) preferences.edit().putString(subtitleKey(), uri.toString()).apply()
            val position = player.currentPosition
            val wasPlaying = player.isPlaying
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
            prepare(position, wasPlaying)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, lockedBack)
        videoUri = intent.data ?: run { finish(); return }
        activePlayer = WeakReference(this)
        applyOrientation(preferences.getInt("orientation_mode", 0))
        playlistItems = intent.getStringArrayListExtra(EXTRA_QUEUE).orEmpty()
        if (playlistItems.isEmpty()) intent.getStringExtra(EXTRA_PLAYLIST)?.let { name ->
            playlistItems = VideoPlaylistStore(this).get(name)?.items.orEmpty()
        }
        playlistIndex = playlistItems.indexOf(videoUri.toString())
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        player = ExoPlayer.Builder(this).build()
        player.setAudioAttributes(
            Media3AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        player.setSeekParameters(SeekParameters.EXACT)
        showGestureLevels = preferences.getBoolean("show_gesture_levels", true)
        volumeMode = preferences.getInt("volume_mode", 0).coerceIn(0, 1)
        subtitleUri = preferences.getString(subtitleKey(), null)?.let(Uri::parse)
        selectedSpeed = preferences.getFloat("video_speed", 1f).coerceIn(0.25f, 3f)
        tapSeekSeconds = preferences.getInt("tap_seek_seconds", 10).takeIf { it in listOf(5, 10, 15, 30) } ?: 10
        holdSpeedFactor = preferences.getFloat("hold_speed", 2f).coerceIn(1.25f, 3f)
        subtitleTextSize = preferences.getFloat("subtitle_size", 0.055f).coerceIn(0.035f, 0.09f)
        player.volume = preferences.getFloat("app_volume", 1f).coerceIn(0f, 1f)
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePipParams()
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                val active = scrub.session ?: return
                if (!playWhenReady && ignoreScrubPauseCallback) {
                    ignoreScrubPauseCallback = false
                    traceSeek("internal_pause", active.id, active.previewMs)
                    return
                }
                scrub.setPlaybackIntent(active.id, playWhenReady)
                traceSeek("external_intent_$reason", active.id, active.previewMs)
            }
            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                    scrub.session?.let { active ->
                        scrub.setPlaybackIntent(active.id, false)
                        traceSeek("suppressed_$playbackSuppressionReason", active.id, active.previewMs)
                    }
                }
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                updatePipParams()
            }
            override fun onPlayerError(error: PlaybackException) {
                finishSeekPreview(commit = false, reason = "player_error", restorePlayback = false)
                Toast.makeText(this@VideoPlayerActivity, "Не удалось воспроизвести видео: ${error.errorCodeName}", Toast.LENGTH_LONG).show()
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) bookmarkOverlay?.invalidate()
                if (state == Player.STATE_ENDED && scrub.session == null) {
                    preferences.edit().remove(videoUri.toString()).apply()
                    history.record(videoUri.toString(), titleView.text.toString(), 0L)
                    if (playlistIndex >= 0 && playlistIndex < playlistItems.lastIndex) switchVideo(playlistIndex + 1)
                }
            }
        })
        scaleGestures = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoom = (zoom * detector.scaleFactor).coerceIn(1f, 4f)
                if (zoom == 1f) { panX = 0f; panY = 0f }
                applyZoom()
                return true
            }
        })
        gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean { gestureMode = 0; return true }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (gestureMode == 0 && scrub.session == null) {
                    if (controlsVisible) hideControls.run() else showControls()
                }
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (gestureMode != 0 || scrub.session != null) return true
                if (zoom > 1f) {
                    zoom = 1f; panX = 0f; panY = 0f; applyZoom()
                    return true
                }
                val width = playerView.width.toFloat().coerceAtLeast(1f)
                when {
                    e.x < width / 3 -> player.seekTo((player.currentPosition - tapSeekSeconds * 1_000L).coerceAtLeast(0))
                    e.x > width * 2 / 3 -> player.seekTo(player.currentPosition + tapSeekSeconds * 1_000L)
                    else -> if (player.playWhenReady) player.pause() else player.play()
                }
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (pinchActive || gestureMode != 0) return
                val height = playerView.height.toFloat().coerceAtLeast(1f)
                if (e.y in height * 0.15f..height * 0.85f && !holdSpeed) {
                    holdSpeed = true
                    player.setPlaybackSpeed(holdSpeedFactor)
                }
            }

            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                if (e1 == null || pinchActive || e2.pointerCount > 1) return false
                val height = playerView.height.toFloat().coerceAtLeast(1f)
                if (e1.y < height * 0.15f || e1.y > height * 0.85f) return false
                if (gestureMode == 0) {
                    val horizontal = kotlin.math.abs(e2.x - e1.x) > kotlin.math.abs(e2.y - e1.y) * 1.2f
                    if (horizontal && player.duration <= 0L) return false
                    gestureMode = if (horizontal) 3
                        else if (e1.x < playerView.width / 2f) 1 else 2
                    hideControlsForGesture()
                    if (gestureMode == 2 && volumeMode == 1) {
                        systemVolumeAccumulator = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                    }
                    if (gestureMode == 3) {
                        val session = scrub.begin(itemGeneration, player.currentPosition, player.playWhenReady)
                        traceSeek("begin", session.id, session.startMs)
                        ignoreScrubPauseCallback = player.playWhenReady
                        if (ignoreScrubPauseCallback) player.pause()
                        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                        lastSeekApplied = -1L
                        lastSeekAt = 0L
                    }
                }
                if (gestureMode == 3) {
                    val duration = player.duration.takeIf { it > 0 } ?: return false
                    val session = scrub.session ?: return false
                    val snapped = VideoSeekSteps.candidate(session.startMs, e2.x - e1.x,
                        resources.displayMetrics.density, duration)
                    scrub.preview(session.id, snapped)
                    val now = SystemClock.uptimeMillis()
                    val wait = (150L - (now - lastSeekAt)).coerceAtLeast(0L)
                    scheduleSeekPreview(session.id, snapped, wait)
                    val delta = (snapped - session.startMs) / 1_000
                    val sign = if (delta >= 0) "+" else "−"
                    showLevel("${VideoStore.formatDuration(snapped)} / ${VideoStore.formatDuration(duration)} · $sign${kotlin.math.abs(delta)} с",
                        (snapped * 100 / duration).toInt())
                } else if (gestureMode == 1) {
                    val attributes = window.attributes
                    val current = if (attributes.screenBrightness < 0) 0.5f else attributes.screenBrightness
                    attributes.screenBrightness = (current + distanceY / height * 2).coerceIn(0.02f, 1f)
                    window.attributes = attributes
                    showLevel("Яркость окна · ${(attributes.screenBrightness * 100).toInt()}%", (attributes.screenBrightness * 100).toInt())
                } else {
                    adjustGestureVolume(distanceY, height)
                }
                return true
            }
        })
        playerView = object : PlayerView(this) {
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                if (controlsLocked) {
                    if (event.actionMasked == MotionEvent.ACTION_UP) showControls()
                    return true
                }
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    touchOnController = isControllerTarget(event)
                }
                if (touchOnController) {
                    val handled = super.dispatchTouchEvent(event)
                    if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                        touchOnController = false
                        scheduleControlsHide()
                    }
                    return handled
                }
                if (event.pointerCount > 1 || event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                    pinchActive = true
                    finishSeekPreview(commit = false, reason = "second_pointer")
                    gestureMode = 0
                    gestureOverlay.visibility = View.GONE
                    val x = (0 until event.pointerCount).sumOf { event.getX(it).toDouble() }.toFloat() / event.pointerCount
                    val y = (0 until event.pointerCount).sumOf { event.getY(it).toDouble() }.toFloat() / event.pointerCount
                    if (event.actionMasked == MotionEvent.ACTION_MOVE && zoom > 1f) {
                        panX += x - lastMultiX; panY += y - lastMultiY; applyZoom()
                    }
                    lastMultiX = x; lastMultiY = y
                }
                scaleGestures.onTouchEvent(event)
                if (!pinchActive) gestures.onTouchEvent(event)
                if (holdSpeed && (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL)) {
                    holdSpeed = false
                    this@VideoPlayerActivity.player.setPlaybackSpeed(selectedSpeed)
                }
                if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    val consumed = gestureMode != 0 || pinchActive
                    finishSeekPreview(commit = event.actionMasked == MotionEvent.ACTION_UP,
                        reason = if (event.actionMasked == MotionEvent.ACTION_UP) "up" else "cancel")
                    gestureMode = 0; pinchActive = false; gestureOverlay.visibility = View.GONE
                    if (consumed) return true
                }
                // Content touches belong to the gesture detector. Passing DOWN to PlayerView
                // lets its controller reopen before a swipe has been classified.
                return true
            }
        }.apply {
            this.player = this@VideoPlayerActivity.player
            useController = true
            controllerAutoShow = false
            controllerShowTimeoutMs = 0
            setShowNextButton(false)
            setShowPreviousButton(false)
            setBackgroundColor(Color.BLACK)
            resizeMode = preferences.getInt("resize_mode", AspectRatioFrameLayout.RESIZE_MODE_FIT)
            subtitleView?.setFractionalTextSize(subtitleTextSize)
        }
        val chrome = VideoChrome(this)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8.dp, 0, 8.dp, 0)
            setBackgroundColor(Color.argb(176, 0, 0, 0))
        }
        fun button(icon: VakoIcon, description: String, action: (View) -> Unit) {
            toolbar.addView(ImageButton(this).apply {
                setImageResource(icon.drawable)
                setColorFilter(chrome.accent)
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                background = null
                setPadding(12.dp, 12.dp, 12.dp, 12.dp)
                setOnClickListener { action(it) }
                contentDescription = description
            }, LinearLayout.LayoutParams(48.dp, 48.dp))
        }
        button(VakoIcon.BACK, "Назад") { finish() }
        titleView = TextView(this).apply {
            text = intent.getStringExtra(EXTRA_TITLE) ?: videoTitle(videoUri)
            setTextColor(chrome.text)
            textSize = 14f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        toolbar.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        button(VakoIcon.LOCK, "Заблокировать управление") { lockControls() }
        button(VakoIcon.MORE, "Настройки видео") {
            popup(listOf(
                if (marks.isFavorite(videoUri.toString())) "Убрать из избранного" else "В избранное",
                "Закладка здесь", "Скорость", "Громкость", "Размер видео", "Субтитры")) { choice ->
                when (choice) {
                    0 -> {
                        val added = marks.toggleFavorite(videoUri.toString())
                        Toast.makeText(this, if (added) "Видео в избранном" else "Видео удалено из избранного", Toast.LENGTH_SHORT).show()
                    }
                    1 -> addBookmarkDialog()
                    2 -> android.app.AlertDialog.Builder(this).setTitle("Скорость")
                        .setItems(arrayOf("0.25×", "0.5×", "0.75×", "1×", "1.25×", "1.5×", "2×", "2.5×", "3×")) { _, index ->
                            selectedSpeed = floatArrayOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 2.5f, 3f)[index]
                            preferences.edit().putFloat("video_speed", selectedSpeed).apply()
                            if (!holdSpeed) player.setPlaybackSpeed(selectedSpeed)
                        }.show()
                    3 -> showVolumeMenu()
                    4 -> android.app.AlertDialog.Builder(this).setTitle("Размер видео")
                        .setItems(arrayOf("Вписать", "Растянуть", "Заполнить с обрезкой")) { _, index ->
                            playerView.resizeMode = intArrayOf(
                                AspectRatioFrameLayout.RESIZE_MODE_FIT,
                                AspectRatioFrameLayout.RESIZE_MODE_FILL,
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            )[index]
                            preferences.edit().putInt("resize_mode", playerView.resizeMode).apply()
                            zoom = 1f; panX = 0f; panY = 0f; applyZoom()
                        }.show()
                    5 -> showSubtitleMenu()
                }
            }
        }
        button(VakoIcon.ROTATE, "Режим ориентации видео") { showOrientationMenu() }
        button(VakoIcon.PIP, "Картинка в картинке") {
            enterPip()
        }
        gestureLevel = TextView(this).apply {
            setTextColor(chrome.text); textSize = 16f; gravity = Gravity.CENTER
            background = chrome.panel(12.dp.toFloat())
            setPadding(12.dp, 8.dp, 12.dp, 4.dp)
        }
        gestureProgress = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        gestureOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            addView(gestureLevel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(gestureProgress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 5.dp))
        }
        videoContainer = FrameLayout(this).apply {
            clipChildren = true
            addView(playerView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(gestureOverlay, FrameLayout.LayoutParams(220.dp, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = 64.dp })
        }
        unlockButton = ImageButton(this).apply {
            setImageResource(VakoIcon.UNLOCK.drawable)
            setColorFilter(chrome.accent)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            setPadding(14.dp, 14.dp, 14.dp, 14.dp)
            contentDescription = "Разблокировать управление"
            background = null
            setOnClickListener {
                controlsLocked = false
                lockedBack.isEnabled = false
                showControls()
            }
        }
        videoContainer.addView(unlockButton, FrameLayout.LayoutParams(56.dp, 56.dp,
            Gravity.BOTTOM or Gravity.START).apply { setMargins(12.dp, 0, 0, 24.dp) })
        unlockButton.visibility = View.GONE
        playerView.findViewById<View>(androidx.media3.ui.R.id.exo_progress)?.let { timeBar ->
            bookmarkOverlay = BookmarkMarkerOverlay(this, timeBar, { player.duration },
                { position -> player.seekTo(position); showControls() }, chrome.accent).also { overlay ->
                videoContainer.addView(overlay, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            refreshBookmarkMarkers()
        }
        fun navigationButton(icon: VakoIcon, description: String, offset: Int, action: () -> Unit): ImageButton = ImageButton(this).apply {
            setImageResource(icon.drawable)
            setColorFilter(chrome.accent)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            setPadding(10.dp, 10.dp, 10.dp, 10.dp)
            contentDescription = description
            background = null
            setOnClickListener { action() }
            translationX = offset.dp.toFloat()
            videoContainer.addView(this, FrameLayout.LayoutParams(48.dp, 48.dp, Gravity.CENTER))
        }
        previousButton = navigationButton(VakoIcon.PREVIOUS, "Предыдущее видео", -142) {
            if (playlistIndex > 0) switchVideo(playlistIndex - 1)
        }
        nextButton = navigationButton(VakoIcon.NEXT, "Следующее видео", 142) {
            if (playlistIndex in 0 until playlistItems.lastIndex) switchVideo(playlistIndex + 1)
        }
        updateNavigationButtons()
        root.addView(videoContainer, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(toolbar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 48.dp, Gravity.TOP))
        setContentView(root)
        chrome.tintMedia3(playerView)
        playerView.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
            if (scrub.session != null || gestureMode != 0) {
                if (visibility == View.VISIBLE) playerView.hideController()
                return@ControllerVisibilityListener
            }
            controlsVisible = visibility == View.VISIBLE
            updateControls()
        })
        scheduleControlsHide()
        val saved = intent.getLongExtra(EXTRA_START_POSITION, -1L).takeIf { it >= 0 }
            ?: preferences.getLong(videoUri.toString(), 0L)
        val duration = intent.getLongExtra(EXTRA_DURATION, 0L)
        if (intent.hasExtra(EXTRA_START_POSITION)) prepare(saved)
        else if (saved > 10_000 && (duration <= 0 || saved < duration - 10_000)) {
            android.app.AlertDialog.Builder(this)
                .setTitle("Продолжить просмотр?")
                .setMessage("С ${VideoStore.formatDuration(saved)}")
                .setPositiveButton("Продолжить") { _, _ -> prepare(saved) }
                .setNegativeButton("С начала") { _, _ -> prepare(0) }
                .setOnCancelListener { prepare(saved) }
                .show()
        } else prepare(0)
    }

    private fun prepare(position: Long, autoPlay: Boolean = true) {
        finishSeekPreview(commit = false, reason = "prepare")
        itemGeneration++
        history.record(videoUri.toString(), titleView.text.toString(), position)
        val builder = MediaItem.Builder().setUri(videoUri)
        subtitleUri?.let { uri ->
            val mime = subtitleMime(uri)
            builder.setSubtitleConfigurations(listOf(MediaItem.SubtitleConfiguration.Builder(uri).setMimeType(mime).setLanguage("und").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()))
        }
        player.setMediaItem(builder.build())
        player.setPlaybackSpeed(selectedSpeed)
        player.playWhenReady = autoPlay
        player.prepare()
        player.seekTo(position)
    }

    private fun switchVideo(index: Int) {
        finishSeekPreview(commit = false, reason = "video_switch")
        savePosition()
        playlistIndex = index
        videoUri = Uri.parse(playlistItems[index])
        refreshBookmarkMarkers()
        titleView.text = videoTitle(videoUri)
        subtitleUri = preferences.getString(subtitleKey(), null)?.let(Uri::parse)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        zoom = 1f; panX = 0f; panY = 0f; applyZoom()
        prepare(preferences.getLong(videoUri.toString(), 0L))
        updateNavigationButtons()
    }

    private fun videoTitle(uri: Uri): String = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: "Видео"

    private fun subtitleKey(): String = "subtitle:${videoUri}"

    private fun subtitleMime(uri: Uri): String {
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull()
        val name = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty()
        return VideoGestureOptions.subtitleMime(name, mime)
    }

    private fun updateNavigationButtons() {
        previousButton.visibility = if (controlsVisible && !inPip && !controlsLocked && playlistIndex > 0) View.VISIBLE else View.GONE
        nextButton.visibility = if (controlsVisible && !inPip && !controlsLocked && playlistIndex in 0 until playlistItems.lastIndex) View.VISIBLE else View.GONE
        updatePipParams()
    }

    private fun updateControls() {
        if (!::toolbar.isInitialized || !::previousButton.isInitialized) return
        toolbar.visibility = if (controlsVisible && !inPip && !controlsLocked) View.VISIBLE else View.GONE
        bookmarkOverlay?.visibility = if (controlsVisible && !inPip && !controlsLocked) View.VISIBLE else View.GONE
        unlockButton.visibility = if (controlsVisible && !inPip && controlsLocked) View.VISIBLE else View.GONE
        bookmarkOverlay?.invalidate()
        updateNavigationButtons()
    }

    private fun refreshBookmarkMarkers() {
        bookmarkOverlay?.setPositions(marks.bookmarks().filter { it.uri == videoUri.toString() }
            .map(VideoBookmark::positionMs))
    }

    private fun isControllerTarget(event: MotionEvent): Boolean {
        if (!controlsVisible) return false
        val controller = playerView.findViewById<View>(androidx.media3.ui.R.id.exo_controller) ?: return false
        if (!controller.isShown) return false
        val x = event.rawX.toInt()
        val y = event.rawY.toInt()
        val bounds = Rect()
        fun containsControl(view: View): Boolean {
            if (!view.isShown) return false
            if (view is ViewGroup) {
                for (index in view.childCount - 1 downTo 0) {
                    if (containsControl(view.getChildAt(index))) return true
                }
            }
            val isTimeBar = view.id == androidx.media3.ui.R.id.exo_progress
            val isButton = view !== controller && view.isClickable &&
                view.width <= 96.dp && view.height <= 96.dp
            return (isTimeBar || isButton) && view.getGlobalVisibleRect(bounds) && bounds.contains(x, y)
        }
        return containsControl(controller)
    }

    private fun showControls() {
        if (inPip || gestureMode != 0 || scrub.session != null) return
        controlsVisible = true
        if (controlsLocked) playerView.hideController() else playerView.showController()
        updateControls()
        scheduleControlsHide()
    }

    private fun hideControlsForGesture() {
        controlsHandler.removeCallbacks(hideControls)
        controlsVisible = false
        updateControls()
        playerView.hideController()
    }

    private fun lockControls() {
        finishSeekPreview(commit = false)
        controlsLocked = true
        lockedBack.isEnabled = true
        gestureOverlay.visibility = View.GONE
        playerView.hideController()
        showControls()
    }

    private fun scheduleControlsHide() {
        controlsHandler.removeCallbacks(hideControls)
        if (!inPip) controlsHandler.postDelayed(hideControls, 3000)
    }

    private fun addBookmarkDialog() {
        val position = player.currentPosition.coerceAtLeast(0L)
        val input = EditText(this).apply { hint = "Название фрагмента (необязательно)"; setSingleLine(true) }
        android.app.AlertDialog.Builder(this).setTitle("Закладка · ${VideoStore.formatDuration(position)}")
            .setView(input)
            .setPositiveButton("Сохранить") { _, _ ->
                marks.addBookmark(VideoBookmark(videoUri.toString(), titleView.text.toString(), position,
                    input.text.toString().trim()))
                refreshBookmarkMarkers()
                Toast.makeText(this, "Закладка сохранена", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Отмена", null).show()
    }

    private fun adjustGestureVolume(distanceY: Float, height: Float) {
        if (volumeMode == 0) {
            player.volume = (player.volume + distanceY / height * 2).coerceIn(0f, 1f)
            val level = (player.volume * 100).toInt()
            showLevel("Громкость видео · $level%", level)
            return
        }
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        systemVolumeAccumulator = VideoGestureOptions.accumulatedVolume(systemVolumeAccumulator, distanceY, height, max)
        val next = systemVolumeAccumulator.roundToInt().coerceIn(0, max)
        if (next != current && runCatching {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
            }.isFailure) {
            volumeMode = 0
            preferences.edit().putInt("volume_mode", 0).apply()
            Toast.makeText(this, "Системная громкость недоступна; используется громкость видео", Toast.LENGTH_SHORT).show()
            return
        }
        val level = (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max)
        showLevel("Системная громкость · $level%", level)
    }

    private fun showVolumeMenu() {
        android.app.AlertDialog.Builder(this).setTitle("Управление громкостью")
            .setSingleChoiceItems(arrayOf("Громкость видео", "Системная громкость"), volumeMode) { dialog, index ->
                volumeMode = index
                preferences.edit().putInt("volume_mode", index).apply()
                dialog.dismiss()
            }
            .setNeutralButton("Уровень видео") { _, _ ->
                val slider = SeekBar(this).apply { max = 100; progress = (player.volume * 100).toInt() }
                slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (fromUser) player.volume = progress / 100f
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
                })
                android.app.AlertDialog.Builder(this).setTitle("Громкость видео")
                    .setView(slider).setPositiveButton("Готово", null).show()
            }.show()
    }

    private fun showSubtitleMenu() {
        val tracks = player.currentTracks.groups.flatMap { group ->
            if (group.type != C.TRACK_TYPE_TEXT) emptyList() else (0 until group.length)
                .filter { group.isTrackSupported(it) }.map { index -> group to index }
        }
        val choices = mutableListOf("Автоматический выбор", "Выключить", "Открыть файл субтитров…", "Размер текста…")
        tracks.forEachIndexed { index, (group, track) ->
            val format = group.getTrackFormat(track)
            val name = format.label?.takeIf(String::isNotBlank)
                ?: format.language?.takeUnless { it == "und" || it.isBlank() }
                ?: "Дорожка ${index + 1}"
            choices += (if (group.isTrackSelected(track)) "✓ " else "") + name
        }
        android.app.AlertDialog.Builder(this).setTitle("Субтитры")
            .setItems(choices.toTypedArray()) { _, selection ->
                when (selection) {
                    0 -> player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
                    1 -> player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                    2 -> subtitlePicker.launch(arrayOf("application/x-subrip", "text/vtt", "text/plain", "*/*"))
                    3 -> android.app.AlertDialog.Builder(this).setTitle("Размер субтитров")
                        .setSingleChoiceItems(arrayOf("Маленький", "Обычный", "Крупный", "Очень крупный"),
                            floatArrayOf(0.04f, 0.055f, 0.07f, 0.085f).indexOfFirst {
                                kotlin.math.abs(subtitleTextSize - it) < 0.001f
                            }) { dialog, index ->
                            subtitleTextSize = floatArrayOf(0.04f, 0.055f, 0.07f, 0.085f)[index]
                            playerView.subtitleView?.setFractionalTextSize(subtitleTextSize)
                            preferences.edit().putFloat("subtitle_size", subtitleTextSize).apply()
                            dialog.dismiss()
                        }.show()
                    else -> {
                        val (group, index) = tracks[selection - 4]
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index)).build()
                    }
                }
            }.show()
    }

    private fun pipAction(action: String, label: String, icon: Int, requestCode: Int): RemoteAction {
        val intent = Intent(this, VideoPipReceiver::class.java).setAction(action)
        val pending = PendingIntent.getBroadcast(this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return RemoteAction(Icon.createWithResource(this, icon), label, label, pending)
    }

    private fun pipActions(): List<RemoteAction> = listOf(
            pipAction(PIP_PREVIOUS, "Предыдущее видео", android.R.drawable.ic_media_previous, 1),
            pipAction(PIP_TOGGLE, if (player.isPlaying) "Пауза" else "Продолжить",
                if (player.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play, 2),
            pipAction(PIP_NEXT, "Следующее видео", android.R.drawable.ic_media_next, 3)
        ).filterIndexed { index, _ -> when (index) { 0 -> playlistIndex > 0; 2 -> playlistIndex in 0 until playlistItems.lastIndex; else -> true } }

    private fun updatePipParams() {
        if (!::player.isInitialized) return
        val builder = PictureInPictureParams.Builder().setAspectRatio(pipAspectRatio()).setActions(pipActions())
        if (Build.VERSION.SDK_INT >= 31) builder.setAutoEnterEnabled(player.isPlaying)
        setPictureInPictureParams(builder.build())
    }

    private fun pipAspectRatio(): android.util.Rational {
        val size = player.videoSize
        val aspect = VideoPipAspect.choose(size.width, size.height, size.pixelWidthHeightRatio)
        return android.util.Rational(aspect.width, aspect.height)
    }

    private fun handlePipActionInternal(action: String?) {
        when (action) {
            PIP_PREVIOUS -> if (playlistIndex > 0) switchVideo(playlistIndex - 1)
            PIP_TOGGLE -> if (player.playWhenReady) player.pause() else player.play()
            PIP_NEXT -> if (playlistIndex in 0 until playlistItems.lastIndex) switchVideo(playlistIndex + 1)
        }
        updatePipParams()
    }

    private fun showLevel(label: String, progress: Int) {
        if (!showGestureLevels) return
        gestureLevel.text = label
        gestureProgress.progress = progress.coerceIn(0, 100)
        gestureOverlay.visibility = View.VISIBLE
    }

    private fun scheduleSeekPreview(id: Long, position: Long, delayMs: Long) {
        pendingSeekPreview?.let(seekHandler::removeCallbacks)
        pendingSeekPreview = null
        if (position == lastSeekApplied) return
        val item = itemGeneration
        val task = Runnable {
            pendingSeekPreview = null
            val active = scrub.session
            if (active?.id != id || active.itemGeneration != item || active.previewMs != position || !::player.isInitialized) return@Runnable
            player.seekTo(position)
            lastSeekApplied = position
            lastSeekAt = SystemClock.uptimeMillis()
            traceSeek("preview", id, position)
        }
        pendingSeekPreview = task
        if (delayMs == 0L) task.run() else seekHandler.postDelayed(task, delayMs)
    }

    private fun finishSeekPreview(commit: Boolean, reason: String = "finish", restorePlayback: Boolean = true) {
        val active = scrub.session ?: return
        pendingSeekPreview?.let(seekHandler::removeCallbacks)
        pendingSeekPreview = null
        val hadPreview = lastSeekApplied >= 0L
        val result = scrub.finish(active.id, itemGeneration, commit)
        ignoreScrubPauseCallback = false
        gestureMode = 0
        gestureOverlay.visibility = View.GONE
        if (!::player.isInitialized) return
        player.setSeekParameters(SeekParameters.EXACT)
        if (result != null) {
            if (commit || hadPreview) player.seekTo(result.targetMs)
            if (restorePlayback) player.playWhenReady = result.wantsPlayback
            traceSeek("${if (commit) "commit" else "cancel"}_$reason", result.id,
                result.targetMs, result.wantsPlayback)
        }
        lastSeekApplied = -1L
    }

    private fun traceSeek(event: String, id: Long, position: Long, wantsPlayback: Boolean? = null) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
        Log.d("VakoVideoSeek", "id=$id event=$event positionMs=$position " +
            "intent=${wantsPlayback ?: scrub.session?.wantsPlayback} " +
            "playWhenReady=${if (::player.isInitialized) player.playWhenReady else false} " +
            "isPlaying=${if (::player.isInitialized) player.isPlaying else false} " +
            "state=${if (::player.isInitialized) player.playbackState else -1}")
    }

    private fun isScrubMediaKey(code: Int): Boolean = code in intArrayOf(
        KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_STOP)

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val active = scrub.session
        if (active != null && isScrubMediaKey(keyCode)) {
            if (event.repeatCount == 0) {
                val wantsPlayback = when (keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY -> true
                    KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> false
                    else -> !active.wantsPlayback
                }
                scrub.setPlaybackIntent(active.id, wantsPlayback)
                traceSeek("external_key_$keyCode", active.id, active.previewMs, wantsPlayback)
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (scrub.session != null && isScrubMediaKey(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }

    private fun applyZoom() {
        if (!::playerView.isInitialized) return
        val surface = playerView.videoSurfaceView ?: return
        val maxX = playerView.width * (zoom - 1f) / 2f
        val maxY = playerView.height * (zoom - 1f) / 2f
        panX = panX.coerceIn(-maxX, maxX)
        panY = panY.coerceIn(-maxY, maxY)
        surface.scaleX = zoom; surface.scaleY = zoom
        surface.translationX = panX; surface.translationY = panY
    }

    private fun popup(entries: List<String>, action: (Int) -> Unit) {
        android.app.AlertDialog.Builder(this).setTitle("Действия с видео")
            .setItems(entries.toTypedArray()) { _, index -> action(index) }.show()
    }

    private fun applyOrientation(mode: Int) {
        orientationMode = mode.coerceIn(0, 2)
        requestedOrientation = when (orientationMode) {
            1 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            2 -> ActivityInfo.SCREEN_ORIENTATION_USER
            else -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        preferences.edit().putInt("orientation_mode", orientationMode).apply()
    }

    private fun showOrientationMenu() {
        android.app.AlertDialog.Builder(this).setTitle("Ориентация видео")
            .setSingleChoiceItems(arrayOf("Горизонтальный", "Вертикальный", "Автоматический"),
                orientationMode) { dialog, index ->
                applyOrientation(index)
                dialog.dismiss()
            }.setNegativeButton("Отмена", null).show()
    }

    override fun onResume() {
        super.onResume()
        if (!isInPictureInPictureMode) pipSessionActive = false
        if (::videoUri.isInitialized) refreshBookmarkMarkers()
    }

    override fun onPause() {
        finishSeekPreview(commit = false, reason = "activity_pause")
        savePosition()
        if (::player.isInitialized) {
            preferences.edit().putFloat("app_volume", player.volume).apply()
            if (isFinishing) player.pause()
        }
        super.onPause()
    }

    override fun onStop() {
        // A visible PiP remains started. Closing its system window stops the Activity;
        // do not leave ExoPlayer's audio running while waiting for onDestroy().
        if (::player.isInitialized && (pipSessionActive || isFinishing)) {
            savePosition()
            player.pause()
        }
        super.onStop()
    }

    override fun onUserLeaveHint() {
        if (::player.isInitialized && player.isPlaying && !isFinishing) enterPip()
        super.onUserLeaveHint()
    }

    private fun enterPip() {
        if (!packageManager.hasSystemFeature("android.software.picture_in_picture")) return
        updatePipParams()
        enteringPip = runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder()
            .setAspectRatio(pipAspectRatio())
            .setActions(pipActions())
            .build()) }.getOrDefault(false)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            finishSeekPreview(commit = false, reason = "pip")
            gestureMode = 0
        }
        enteringPip = false
        inPip = isInPictureInPictureMode
        if (isInPictureInPictureMode) pipSessionActive = true
        playerView.useController = !isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            controlsHandler.removeCallbacks(hideControls)
            playerView.hideController()
            controlsVisible = false
        } else showControls()
        updateControls()
    }

    private fun savePosition() {
        if (::player.isInitialized && player.duration > 0) {
            val position = player.currentPosition
            val valid = position > 5_000 && position < player.duration - 10_000
            history.record(videoUri.toString(), titleView.text.toString(), if (valid) position else 0L)
            preferences.edit().apply {
                if (valid) putLong(videoUri.toString(), position)
                else remove(videoUri.toString())
            }.apply()
        }
    }

    override fun onDestroy() {
        pendingSeekPreview?.let(seekHandler::removeCallbacks)
        pendingSeekPreview = null
        scrub.discard()
        savePosition()
        controlsHandler.removeCallbacks(hideControls)
        if (activePlayer?.get() === this) activePlayer = null
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }

    private val Int.dp: Int get() = (this * resources.displayMetrics.density).toInt()
}
