package ru.rikko.music

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors

/** Owns a user initiated download batch independently of the activity. */
class MusicDownloadService : Service() {
    private data class Group(val folder: String?, val tracks: List<Track>)
    private data class Plan(
        val groups: List<Group>,
        val playlists: List<MusicRepository.UserPlaylist>,
    ) {
        val isEmpty get() = groups.isEmpty() && playlists.isEmpty()
    }
    private data class Batch(val token: String, val quality: Quality, val plan: Plan, val accountRevision: Int)

    data class State(
        val running: Boolean = false,
        val message: String = "",
        val done: Int = 0,
        val total: Int = 0,
        val trackProgress: Float = 0f,
        val libraryRevision: Int = 0,
        val canRetry: Boolean = false,
    )

    companion object {
        const val OPEN_DOWNLOADS = "ru.rikko.music.OPEN_DOWNLOADS"
        private const val CANCEL = "ru.rikko.music.CANCEL_DOWNLOADS"
        private const val CHANNEL = "music_downloads"
        private const val NOTIFICATION_ID = 47

        // The request is handed over on the main thread. Credentials never enter the Intent.
        private var pending: Batch? = null
        private var retryPlan: Plan? = null
        private var accountRevision = 0
        var state by mutableStateOf(State())
            private set

        fun start(
            context: Context,
            token: String,
            quality: Quality,
            tracks: List<Track> = emptyList(),
            folder: String? = null,
            playlists: List<MusicRepository.UserPlaylist> = emptyList(),
        ): Boolean = start(context, token, quality,
            Plan(if (tracks.isEmpty()) emptyList() else listOf(Group(folder, tracks)), playlists))

        fun retry(context: Context, token: String, quality: Quality): Boolean {
            val plan = retryPlan ?: return false
            return start(context, token, quality, plan)
        }

        fun discardRetry() {
            accountRevision++
            retryPlan = null
            state = state.copy(canRetry = false)
        }

        private fun start(context: Context, token: String, quality: Quality, plan: Plan): Boolean {
            if (state.running || token.isBlank() || plan.isEmpty) return false
            pending = Batch(token, quality, plan, accountRevision)
            state = State(running = true, message = "Подготовка загрузки…", libraryRevision = state.libraryRevision)
            return try {
                context.startForegroundService(Intent(context, MusicDownloadService::class.java))
                true
            } catch (_: RuntimeException) {
                pending = null
                state = state.copy(running = false, canRetry = retryPlan != null, message = "Не удалось запустить загрузку. Откройте приложение и повторите.")
                false
            }
        }

        fun cancel(context: Context) {
            if (state.running) context.startService(Intent(context, MusicDownloadService::class.java).setAction(CANCEL))
        }
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var cancelled = false
    @Volatile private var destroyed = false
    private var active = false

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCEL) {
            cancelled = true
            return START_NOT_STICKY
        }
        val batch = pending
        if (batch == null) {
            if (!active) stopSelf(startId)
            return START_NOT_STICKY
        }
        pending = null
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Загрузки музыки", NotificationManager.IMPORTANCE_LOW))
        try {
            startForeground(NOTIFICATION_ID, notification(state))
        } catch (_: RuntimeException) {
            state = state.copy(running = false, canRetry = retryPlan != null, message = "Android не разрешил фоновую загрузку. Повторите из приложения.")
            stopSelf()
            return START_NOT_STICKY
        }
        cancelled = false
        active = true
        worker.execute { download(batch) }
        return START_NOT_STICKY
    }

    private fun download(batch: Batch) {
        val failedPlaylists = mutableListOf<MusicRepository.UserPlaylist>()
        val failedGroups = mutableListOf<Group>()
        val groups = batch.plan.groups.toMutableList()
        for (playlist in batch.plan.playlists) {
            if (cancelled || destroyed) break
            try {
                groups.add(Group(playlist.title, MusicRepository.playlistTracks(playlist, batch.token)))
            } catch (_: Exception) {
                if (!cancelled && !destroyed) failedPlaylists.add(playlist)
            }
        }
        val total = groups.sumOf { it.tracks.size }
        var done = 0
        var saved = 0
        val downloader = Downloader(applicationContext)
        publish("Скачивание музыки…", done, total)
        downloadLoop@ for ((folder, tracks) in groups) {
            val failedTracks = mutableListOf<Track>()
            for (track in tracks) {
                if (cancelled || destroyed) {
                    if (failedTracks.isNotEmpty()) failedGroups.add(Group(folder, failedTracks))
                    break@downloadLoop
                }
                var lastUpdate = 0L
                try {
                    downloader.downloadTrack(track, batch.token, batch.quality,
                        wantNativeFlac = true, wantLyrics = false, playlistFolder = folder) { bytes, length ->
                        if (cancelled || destroyed) throw java.io.InterruptedIOException()
                        val now = SystemClock.elapsedRealtime()
                        if (length > 0 && now - lastUpdate >= 500) {
                            lastUpdate = now
                            publish("Скачано: $saved из $total", done, total,
                                (bytes.toFloat() / length).coerceIn(0f, 0.99f))
                        }
                    }
                    saved++
                } catch (_: Exception) {
                    if (cancelled || destroyed) {
                        if (failedTracks.isNotEmpty()) failedGroups.add(Group(folder, failedTracks))
                        break@downloadLoop
                    }
                    failedTracks.add(track)
                }
                done++
                publish("Скачано: $saved из $total", done, total)
            }
            if (failedTracks.isNotEmpty()) failedGroups.add(Group(folder, failedTracks))
        }
        main.post {
            if (destroyed) return@post
            val note = when {
                cancelled -> "Загрузка остановлена. Сохранено: $saved"
                total == 0 && failedPlaylists.isEmpty() -> "Нет доступных треков для загрузки"
                else -> "Сохранено: $saved из $total"
            }
            val failures = listOfNotNull(
                (done - saved).takeIf { it > 0 }?.let { "ошибок треков: $it" },
                failedPlaylists.size.takeIf { it > 0 }?.let { "плейлистов не прочитано: $it" },
            )
            retryPlan = Plan(failedGroups, failedPlaylists).takeIf { !it.isEmpty && batch.accountRevision == accountRevision }
            state = state.copy(running = false, canRetry = retryPlan != null,
                message = (listOf(note) + failures).joinToString(" · "),
                done = done, total = total, libraryRevision = state.libraryRevision + if (saved > 0) 1 else 0)
            active = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun publish(message: String, done: Int, total: Int, trackProgress: Float = 0f) = main.post {
        if (!destroyed) {
            state = state.copy(message = message, done = done, total = total, trackProgress = trackProgress)
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(state))
        }
    }

    private fun notification(state: State): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 47, Intent(this, MainActivity::class.java)
            .setAction(OPEN_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), flags)
        val stop = PendingIntent.getService(this, 48, Intent(this, MusicDownloadService::class.java).setAction(CANCEL), flags)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Загрузки Vako Player")
            .setContentText(state.message)
            .setProgress(state.total, state.done, state.total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Остановить", stop).build())
            .build()
    }

    override fun onDestroy() {
        destroyed = true
        worker.shutdownNow()
        if (active && pending == null) state = state.copy(running = false, message = "Загрузка прервана Android")
        super.onDestroy()
    }
}
