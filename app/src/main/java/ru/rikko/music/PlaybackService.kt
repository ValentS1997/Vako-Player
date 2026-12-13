package ru.rikko.music

import android.app.Notification
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Owns audio and its Android media session while the activity is in the background. */
class PlaybackService : Service() {
    interface Listener {
        fun onArtworkChanged(bitmap: Bitmap?)
        fun onStatsChanged()
        fun onPrepared(duration: Int)
        fun onCompletion()
        fun onError()
        fun onPlayRequest()
        fun onPlaybackStateChanged(playing: Boolean)
        fun onNext()
        fun onPrevious()
        fun onStopped()
    }

    inner class LocalBinder : Binder() { val service: PlaybackService get() = this@PlaybackService }
    private val binder = LocalBinder()
    var listener: Listener? = null
    var player: MediaPlayer? = null
        private set
    private var currentLocalUri: String? = null
    private val artworkExecutor = Executors.newSingleThreadExecutor()
    private val artworkHandler = Handler(Looper.getMainLooper())
    private var artworkJob: Future<*>? = null
    private var artworkGeneration = 0
    private var offlineRequestGeneration = 0
    private val offlineExecutor = Executors.newSingleThreadExecutor()
    private var offlineJob: Future<*>? = null
    private var pendingOfflineQueue: SavedQueueStore.Snapshot? = null
    private val statsExecutor = Executors.newSingleThreadExecutor()
    var albumArt: Bitmap? = null
        private set
    private var canSkipPrevious = false
    private var canSkipNext = false
    private val playbackStats by lazy { PlaybackStatsStore(this) }
    var prepared = false
        private set
    var title = ""
        private set
    var artist = ""
        private set
    private lateinit var session: MediaSession
    private val notificationId = 11
    private val channelId = "rikko_playback"
    private val stopCustomAction = "ru.rikko.music.action.STOP"
    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private var hasAudioFocus = false
    private var resumeOnFocusGain = false
    private var playWhenPrepared = true
    private val audioPrefs by lazy { getSharedPreferences("rikko_audio", MODE_PRIVATE) }
    var audioSpeed = 1f
        private set
    var audioPitch = 1f
        private set
    var audioBalance = 0f
        private set
    private var ducked = false
    private val timerHandler = Handler(Looper.getMainLooper())
    var sleepDeadline: Long = 0L
        private set
    private val sleepAction = Runnable {
        sleepDeadline = 0L
        pause()
    }
    private val focusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(audioAttributes)
            .setOnAudioFocusChangeListener { change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        if (hasAudioFocus) {
                            ducked = false
                            applyChannelVolume()
                            if (resumeOnFocusGain) {
                                resumeOnFocusGain = false
                                resume()
                            }
                        }
                    }
                    AudioManager.AUDIOFOCUS_LOSS -> {
                        cancelOfflineRequest()
                        ducked = false
                        resumeOnFocusGain = false
                        pauseForFocusLoss()
                        abandonAudioFocus()
                    }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        ducked = false
                        resumeOnFocusGain = playWhenPrepared &&
                            (!prepared || player?.isPlaying == true)
                        pauseForFocusLoss()
                    }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                        ducked = true
                        applyChannelVolume()
                    }
                }
            }
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        audioSpeed = audioPrefs.getFloat("speed", 1f).coerceIn(0.5f, 2f)
        audioPitch = audioPrefs.getFloat("pitch", 1f).coerceIn(0.5f, 2f)
        audioBalance = audioPrefs.getFloat("balance", 0f).coerceIn(-1f, 1f)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channelId, "Воспроизведение", NotificationManager.IMPORTANCE_LOW)
        )
        session = MediaSession(this, "RikkoPlayback")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { resume() }
            override fun onPause() { pause() }
            override fun onStop() { stop() }
            override fun onCustomAction(action: String, extras: Bundle?) {
                if (action == stopCustomAction) stop()
            }
            override fun onSkipToNext() { listener?.onNext() ?: advanceOffline(1) }
            override fun onSkipToPrevious() { listener?.onPrevious() ?: advanceOffline(-1) }
            override fun onSeekTo(pos: Long) { seekTo(pos.toInt()) }
        })
        session.isActive = true
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "play_pause" -> if (player == null) resume() else toggle()
            "next" -> listener?.onNext() ?: advanceOffline(1)
            "previous" -> listener?.onPrevious() ?: advanceOffline(-1)
            "stop" -> stop()
        }
        return START_STICKY
    }

    fun play(url: String?, uri: Uri?, newTitle: String, newArtist: String, coverUri: String? = null) {
        releasePlayer()
        session.isActive = true
        currentLocalUri = uri?.toString()
        playWhenPrepared = true
        title = newTitle
        artist = newArtist
        updateSession()
        requestArtwork(uri, coverUri)
        try {
            val next = MediaPlayer()
            player = next
            next.setAudioAttributes(audioAttributes)
            if (uri != null) next.setDataSource(this, uri) else next.setDataSource(url!!)
            next.setOnPreparedListener {
                if (it !== player) return@setOnPreparedListener
                prepared = true
                currentLocalUri?.let { local ->
                    statsExecutor.execute {
                        runCatching { playbackStats.recordPlay(local) }.onSuccess {
                            artworkHandler.post { listener?.onStatsChanged() }
                        }
                    }
                }
                if (playWhenPrepared) resume()
                updateSession()
                listener?.onPrepared(it.duration.coerceAtLeast(0))
            }
            next.setOnCompletionListener {
                updateSession()
                listener?.onCompletion() ?: advanceOffline(1, automatic = true)
            }
            next.setOnErrorListener { failed, _, _ ->
                if (failed === player) handlePlayerError()
                true
            }
            next.prepareAsync()
            startForeground(notificationId, notification())
        } catch (_: Exception) {
            handlePlayerError()
        }
    }

    private fun handlePlayerError() {
        releasePlayer()
        playWhenPrepared = false
        updateSession()
        listener?.onError()
    }

    fun toggle() {
        val p = player ?: return
        if (!prepared) return
        if (p.isPlaying) pause() else resume()
    }

    fun resume() {
        val p = player
        if (p == null) {
            listener?.onPlayRequest() ?: advanceOffline(0)
            return
        }
        playWhenPrepared = true
        if (!prepared || p.isPlaying) return
        if (!requestAudioFocus()) return
        applyChannelVolume()
        p.start()
        applySpeed()
        updateSession()
    }

    fun setAudioSpeed(value: Float): Boolean {
        val adjusted = value.coerceIn(0.5f, 2f)
        val previous = audioSpeed
        audioSpeed = adjusted
        if (!applySpeed()) {
            audioSpeed = previous
            return false
        }
        audioPrefs.edit().putFloat("speed", adjusted).apply()
        updateSession()
        return true
    }

    fun setAudioPitch(value: Float): Boolean {
        val adjusted = value.coerceIn(0.5f, 2f)
        val previous = audioPitch
        audioPitch = adjusted
        if (!applySpeed()) {
            audioPitch = previous
            return false
        }
        audioPrefs.edit().putFloat("pitch", adjusted).apply()
        return true
    }

    fun setAudioBalance(value: Float) {
        audioBalance = value.coerceIn(-1f, 1f)
        audioPrefs.edit().putFloat("balance", audioBalance).apply()
        applyChannelVolume()
    }

    private fun applySpeed(): Boolean {
        val active = player?.takeIf { prepared && it.isPlaying } ?: return true
        return runCatching {
            active.playbackParams = PlaybackParams().setSpeed(audioSpeed).setPitch(audioPitch)
        }.isSuccess
    }

    private fun applyChannelVolume() {
        val (left, right) = AudioControls.channelVolumes(audioBalance, ducked)
        player?.setVolume(left, right)
    }

    fun pause() {
        cancelOfflineRequest()
        playWhenPrepared = false
        resumeOnFocusGain = false
        if (prepared && player?.isPlaying == true) player?.pause()
        abandonAudioFocus()
        updateSession()
    }

    private fun pauseForFocusLoss() {
        playWhenPrepared = false
        if (prepared && player?.isPlaying == true) player?.pause()
        updateSession()
    }

    private fun requestAudioFocus(): Boolean {
        if (hasAudioFocus) return true
        hasAudioFocus = audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        if (hasAudioFocus) audioManager.abandonAudioFocusRequest(focusRequest)
        hasAudioFocus = false
    }

    fun setSleepTimer(minutes: Int) {
        cancelSleepTimer()
        if (minutes <= 0) return
        sleepDeadline = SystemClock.elapsedRealtime() + minutes * 60_000L
        timerHandler.postDelayed(sleepAction, minutes * 60_000L)
    }

    fun cancelSleepTimer() {
        timerHandler.removeCallbacks(sleepAction)
        sleepDeadline = 0L
    }

    fun seekTo(position: Int) {
        if (prepared) player?.seekTo(position.coerceAtLeast(0))
        updateSession()
    }

    fun refresh() = updateSession()

    fun setQueueCapabilities(previous: Boolean, next: Boolean) {
        if (canSkipPrevious == previous && canSkipNext == next) return
        canSkipPrevious = previous
        canSkipNext = next
        updateSession()
    }

    fun recordSkipIfEarly() {
        val uri = currentLocalUri ?: return
        if (prepared && (player?.currentPosition ?: Int.MAX_VALUE) < 30_000) {
            statsExecutor.execute { runCatching { playbackStats.recordSkip(uri) } }
        }
    }

    fun reset() {
        releasePlayer()
        updateSession()
    }

    fun stop() {
        cancelSleepTimer()
        releasePlayer()
        playWhenPrepared = false
        title = ""
        artist = ""
        updateSession()
        session.isActive = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java).cancel(notificationId)
        listener?.onStopped()
        stopSelf()
    }

    private fun cancelOfflineRequest() {
        offlineRequestGeneration++
        offlineJob?.cancel(true)
        offlineJob = null
        pendingOfflineQueue = null
    }

    private fun releasePlayer() {
        cancelOfflineRequest()
        resumeOnFocusGain = false
        ducked = false
        artworkGeneration++
        artworkJob?.cancel(true)
        artworkJob = null
        albumArt = null
        listener?.onArtworkChanged(null)
        abandonAudioFocus()
        player?.release()
        player = null
        currentLocalUri = null
        prepared = false
    }

    private fun requestArtwork(uri: Uri?, coverUri: String?) {
        val generation = ++artworkGeneration
        if (uri == null && coverUri.isNullOrBlank()) return
        artworkJob = artworkExecutor.submit {
            val bytes = runCatching {
                if (uri != null) {
                    val retriever = MediaMetadataRetriever()
                    try { retriever.setDataSource(this, uri); retriever.embeddedPicture }
                    finally { retriever.release() }
                } else coverUri?.let { YandexMusic.coverUrl(it, "300x300") }
                    ?.let { Http.getBytes(it, maxBytes = 2 * 1024 * 1024) }
            }.getOrNull()
            val bitmap = bytes?.let(::decodeArtwork)
            artworkHandler.post {
                if (MediaSessionPolicy.acceptArtwork(generation, artworkGeneration, title.isNotBlank())) {
                    albumArt = bitmap
                    listener?.onArtworkChanged(bitmap)
                    updateSession()
                } else bitmap?.recycle()
            }
        }
    }

    private fun decodeArtwork(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
        return runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }

    // Android exempts media-session notifications from POST_NOTIFICATIONS consent.
    @SuppressLint("NotificationPermission")
    private fun updateSession() {
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, if (prepared) player?.duration?.toLong() ?: 0 else 0)
        albumArt?.let {
            metadata.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it)
            metadata.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, it)
        }
        session.setMetadata(metadata.build())
        val isPlaying = prepared && player?.isPlaying == true
        listener?.onPlaybackStateChanged(isPlaying)
        val state = when (MediaSessionPolicy.mode(title.isNotBlank(), prepared, playWhenPrepared, isPlaying)) {
            MediaSessionPolicy.Mode.STOPPED -> PlaybackState.STATE_STOPPED
            MediaSessionPolicy.Mode.BUFFERING -> PlaybackState.STATE_BUFFERING
            MediaSessionPolicy.Mode.PLAYING -> PlaybackState.STATE_PLAYING
            MediaSessionPolicy.Mode.PAUSED -> PlaybackState.STATE_PAUSED
        }
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP
        if (canSkipNext) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        if (MediaSessionPolicy.showPrevious(canSkipPrevious, prepared)) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (prepared) actions = actions or PlaybackState.ACTION_SEEK_TO
        val stateBuilder = PlaybackState.Builder()
            .setActions(actions)
            .setState(state, if (prepared) player?.currentPosition?.toLong() ?: 0 else 0,
                if (isPlaying) audioSpeed else 0f)
        if (title.isNotBlank()) stateBuilder.addCustomAction(
            PlaybackState.CustomAction.Builder(stopCustomAction, "Закрыть плеер", R.drawable.msr_close).build())
        session.setPlaybackState(stateBuilder.build())
        if (title.isNotBlank()) getSystemService(NotificationManager::class.java).notify(notificationId, notification())
    }

    private fun action(name: String, requestCode: Int): PendingIntent = PendingIntent.getService(
        this, requestCode, Intent(this, PlaybackService::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = Notification.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title.ifBlank { "Vako Player" })
            .setContentText(artist)
            .setLargeIcon(albumArt)
            .setContentIntent(open)
            .setDeleteIntent(action("stop", 4))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
        val compact = mutableListOf<Int>()
        var index = 0
        if (MediaSessionPolicy.showPrevious(canSkipPrevious, prepared)) {
            builder.addAction(Notification.Action.Builder(android.R.drawable.ic_media_previous,
                "Назад", action("previous", 1)).build())
            index++
        }
        builder.addAction(Notification.Action.Builder(
                if (prepared && player?.isPlaying == true) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (prepared && player?.isPlaying == true) "Пауза" else "Играть", action("play_pause", 2)).build())
        compact += index++
        if (canSkipNext) {
            builder.addAction(Notification.Action.Builder(android.R.drawable.ic_media_next,
                "Далее", action("next", 3)).build())
            compact += index++
        }
        builder.addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,
            "Остановить", action("stop", 4)).build())
        compact += index
        return builder.setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken)
            .setShowActionsInCompactView(*compact.toIntArray())).build()
    }

    private fun advanceOffline(direction: Int, automatic: Boolean = false) {
        val saved = SavedQueueStore(this)
        val snapshot = pendingOfflineQueue ?: saved.loadCurrent() ?: return
        if (snapshot.entries.isEmpty()) return
        if (direction < 0 && prepared && (player?.currentPosition ?: 0) > 3000) {
            seekTo(0)
            return
        }
        val updated = when {
            direction > 0 -> QueueNavigator.next(snapshot, automatic)
            direction < 0 -> QueueNavigator.previous(snapshot)
            else -> snapshot
        } ?: run {
            if (direction < 0 && prepared) seekTo(0)
            return
        }
        if (direction > 0 && !automatic) recordSkipIfEarly()
        val entry = updated.entries[updated.index]
        fun acceptSelection() {
            saved.saveCurrent(updated)
            setQueueCapabilities(QueueNavigator.previous(updated) != null,
                QueueNavigator.next(updated, false, { 0 }) != null)
        }
        cancelOfflineRequest()
        entry.localUri?.let {
            val uri = Uri.parse(it)
            acceptSelection()
            play(null, uri, titleForUri(uri), "На устройстве")
            return
        }
        val track = entry.remote ?: return
        val requestGeneration = offlineRequestGeneration
        pendingOfflineQueue = updated
        offlineJob = offlineExecutor.submit {
            val result = runCatching { YandexMusic.getAudioSource(track, Quality.MP3_320, TokenStore(this).read()) }
            artworkHandler.post {
                if (requestGeneration != offlineRequestGeneration) return@post
                offlineJob = null
                pendingOfflineQueue = null
                result.onSuccess { source ->
                    acceptSelection()
                    play(source.url, null, track.title, track.artist, track.coverUri)
                }.onFailure {
                    if (player?.isPlaying != true) handlePlayerError()
                }
            }
        }
    }

    private fun titleForUri(uri: Uri): String = try {
        contentResolver.query(uri, arrayOf(android.provider.MediaStore.Audio.Media.TITLE), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else "Трек"
        } ?: "Трек"
    } catch (_: Exception) { "Трек" }

    override fun onDestroy() {
        cancelSleepTimer()
        releasePlayer()
        artworkExecutor.shutdownNow()
        offlineExecutor.shutdownNow()
        statsExecutor.execute { playbackStats.close() }
        statsExecutor.shutdown()
        session.release()
        super.onDestroy()
    }
}
