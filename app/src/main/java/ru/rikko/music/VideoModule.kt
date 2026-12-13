package ru.rikko.music

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class VideoDestination(val mode: String, val videos: List<LocalVideo>, val folderVolume: String? = null, val folderPath: String? = null)
private data class VideoFolderRef(val volume: String, val path: String)

object VideoModule {
    @Composable
    fun Screen(openSettings: () -> Unit, onOpenVideo: () -> Unit) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val playlists = remember { VideoPlaylistStore(context) }
        val historyStore = remember { VideoHistoryStore(context) }
        val marks = remember { VideoMarksStore(context) }
        val navPrefs = remember { context.getSharedPreferences("vako_video_nav", 0) }
        val lifecycleOwner = LocalLifecycleOwner.current
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
        var allowed by remember { mutableStateOf(context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) }
        var videos by remember { mutableStateOf<List<LocalVideo>>(emptyList()) }
        var playlistList by remember { mutableStateOf(playlists.all()) }
        var history by remember { mutableStateOf(historyStore.all()) }
        var error by remember { mutableStateOf("") }
        var selectedVolume by remember { mutableStateOf(navPrefs.getString("volume", null)) }
        var folder by remember { mutableStateOf(navPrefs.getString("folder", "").orEmpty()) }
        var tab by remember { mutableStateOf(0) } // folders, all, playlists, recent, favorites, bookmarks
        var favoriteUris by remember { mutableStateOf(marks.favorites()) }
        var bookmarks by remember { mutableStateOf(marks.bookmarks()) }
        var selectedPlaylist by remember { mutableStateOf<String?>(null) }
        var selectedUris by remember { mutableStateOf<Set<String>>(emptySet()) }
        var selectedFolders by remember { mutableStateOf<Set<VideoFolderRef>>(emptySet()) }
        var selectedPlaylists by remember { mutableStateOf<Set<String>>(emptySet()) }
        var sort by remember { mutableStateOf(1) }
        var sortMenu by remember { mutableStateOf(false) }
        var actionsMenu by remember { mutableStateOf(false) }
        var viewMode by remember { mutableStateOf(navPrefs.getInt("view_mode", 1).coerceIn(0, 2)) }
        var viewMenu by remember { mutableStateOf(false) }
        var refresh by remember { mutableStateOf(0) }
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    history = historyStore.all()
                    favoriteUris = marks.favorites()
                    bookmarks = marks.bookmarks()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        var inputKind by remember { mutableStateOf("") }
        var inputText by remember { mutableStateOf("") }
        var inputVideo by remember { mutableStateOf<LocalVideo?>(null) }
        var inputFolder by remember { mutableStateOf<String?>(null) }
        var target by remember { mutableStateOf<VideoDestination?>(null) }
        var playlistPicker by remember { mutableStateOf<List<LocalVideo>?>(null) }
        var pendingWrite by remember { mutableStateOf<Pair<List<VideoEdit>, String>?>(null) }
        var failedWrite by remember { mutableStateOf<Pair<List<VideoEdit>, String>?>(null) }
        var failedCopy by remember { mutableStateOf<Triple<List<LocalVideo>, String, String>?>(null) }
        var detail by remember { mutableStateOf<LocalVideo?>(null) }
        var newPlaylistItems by remember { mutableStateOf<List<String>>(emptyList()) }
        var pendingPlaylistDelete by remember { mutableStateOf<String?>(null) }
        val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            allowed = it
            if (it) refresh++
        }
        LaunchedEffect(selectedVolume, folder) {
            navPrefs.edit().putString("volume", selectedVolume).putString("folder", folder).apply()
        }
        val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                onOpenVideo()
                context.startActivity(Intent(context, VideoPlayerActivity::class.java).apply {
                    data = uri
                    putExtra(VideoPlayerActivity.EXTRA_TITLE, uri.lastPathSegment ?: "Видео")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                })
            }
        }
        val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            val operation = pendingWrite
            pendingWrite = null
            if (result.resultCode == Activity.RESULT_OK && operation != null) {
                scope.launch {
                    val report = withContext(Dispatchers.IO) { VideoMediaManager.applyEdits(context, operation.first) }
                    failedWrite = if (report.failed.isEmpty()) null else report.failed to operation.second
                    error = "${operation.second}: ${report.changed} из ${operation.first.size}" +
                        if (report.failed.isEmpty()) "" else ". Не изменено: " +
                            report.failed.take(3).joinToString { it.name ?: it.uri.lastPathSegment ?: "видео" }
                    selectedUris = emptySet()
                    refresh++
                }
            } else error = "Изменение отменено"
        }
        val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                selectedUris = emptySet()
                refresh++
                error = "Видео удалено"
            } else error = "Удаление отменено"
        }
        fun write(edits: List<VideoEdit>, label: String) {
            if (edits.isEmpty()) { error = "В папке нет видео"; return }
            if (edits.map { it.uri }.distinct().size != edits.size) {
                error = "Одно видео попало в операцию несколько раз"; return
            }
            failedWrite = null
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    pendingWrite = edits to label
                    val request = MediaStore.createWriteRequest(context.contentResolver, edits.map { it.uri }.distinct())
                    writeLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                } else scope.launch {
                    val report = withContext(Dispatchers.IO) { VideoMediaManager.applyEdits(context, edits) }
                    failedWrite = if (report.failed.isEmpty()) null else report.failed to label
                    error = "$label: ${report.changed} из ${edits.size}" +
                        if (report.failed.isEmpty()) "" else ". Не изменено: " +
                            report.failed.take(3).joinToString { it.name ?: it.uri.lastPathSegment ?: "видео" }
                    selectedUris = emptySet(); refresh++
                }
            } catch (exception: Exception) { error = exception.localizedMessage ?: "Не удалось изменить видео" }
        }
        fun delete(items: List<LocalVideo>) {
            if (items.isEmpty()) return
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    val request = MediaStore.createDeleteRequest(context.contentResolver, items.map { it.uri }.distinct())
                    deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                } else error = "Удаление требует Android 11 или новее"
            } catch (exception: Exception) { error = exception.localizedMessage ?: "Не удалось удалить видео" }
        }
        fun share(items: List<LocalVideo>) {
            if (items.isEmpty()) return
            val uris = ArrayList(items.map { it.uri })
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "video/*"; putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, "Поделиться видео"))
        }
        var openingVideo by remember { mutableStateOf(false) }
        fun open(video: LocalVideo, queue: List<LocalVideo>, positionMs: Long? = null) {
            if (openingVideo) return
            openingVideo = true
            scope.launch {
                try {
                    val queueId = if (queue.size > 1) withContext(Dispatchers.IO) {
                        VideoPlaybackQueue.save(context.cacheDir, queue.map { it.uri.toString() })
                    } else null
                    onOpenVideo()
                    context.startActivity(Intent(context, VideoPlayerActivity::class.java).apply {
                        data = video.uri
                        putExtra(VideoPlayerActivity.EXTRA_TITLE, video.name)
                        putExtra(VideoPlayerActivity.EXTRA_DURATION, video.durationMs)
                        positionMs?.let { putExtra(VideoPlayerActivity.EXTRA_START_POSITION, it) }
                        queueId?.let { putExtra(VideoPlayerActivity.EXTRA_QUEUE_ID, it) }
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    })
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.localizedMessage ?: "Не удалось открыть видео"
                } finally {
                    openingVideo = false
                }
            }
        }
        fun openRecent(entry: VideoHistoryEntry, queue: List<LocalVideo>) {
            val video = videos.firstOrNull { it.uri.toString() == entry.uri }
            if (video == null) error = "Видео недоступно или удалено. Выберите другое видео."
            else open(video, queue, entry.positionMs)
        }
        fun openBookmark(bookmark: VideoBookmark) {
            val video = videos.firstOrNull { it.uri.toString() == bookmark.uri }
            if (video == null) error = "Видео закладки недоступно"
            else open(video, listOf(video), bookmark.positionMs)
        }

        fun sorted(list: List<LocalVideo>): List<LocalVideo> = when (sort) {
            0 -> list.sortedBy { it.name.lowercase() }
            2 -> list.sortedByDescending { it.durationMs }
            3 -> list.sortedByDescending { it.sizeBytes }
            else -> list.sortedByDescending { it.addedSeconds }
        }
        fun copyVideos(items: List<LocalVideo>, volume: String, path: String) {
            failedCopy = null
            scope.launch {
                try {
                    val report = withContext(Dispatchers.IO) {
                        VideoMediaManager.copy(context, items, volume, path)
                    }
                    failedCopy = if (report.failed.isEmpty()) null else Triple(report.failed, volume, path)
                    error = "Скопировано: ${report.copied} из ${items.size}" +
                        if (report.failed.isEmpty()) "" else ". Не скопированы: " +
                            report.failed.take(3).joinToString { it.name }
                    selectedUris = emptySet()
                    refresh++
                } catch (exception: Exception) {
                    error = exception.localizedMessage ?: "Ошибка копирования"
                }
            }
        }
        fun applyTarget(action: VideoDestination, volume: String, path: String) {
            try {
                val clean = path.trim('/')
                require(clean.isNotEmpty() && clean.split('/').all { it.isNotBlank() && it !in listOf(".", "..") }) { "Укажите папку назначения" }
                when (action.mode) {
                    "copy" -> copyVideos(action.videos, volume, clean)
                    "move" -> write(VideoMediaManager.move(action.videos, volume, clean), "Перемещено")
                    "move_folder" -> {
                        require(action.folderVolume == volume) { "Папку можно переместить только на том же накопителе" }
                        write(VideoMediaManager.moveFolder(videos, volume, action.folderPath!!, clean), "Папка перемещена")
                    }
                }
                target = null
            } catch (exception: Exception) { error = exception.localizedMessage ?: "Неверная папка" }
        }
        fun folderVideos(volume: String, path: String): List<LocalVideo> =
            videos.filter { it.volume == volume && (path.isEmpty() || it.path == path || it.path.startsWith("$path/")) }

        BackHandler(enabled = (tab == 0 && selectedVolume != null) || (tab == 2 && selectedPlaylist != null) ||
            selectedUris.isNotEmpty() || selectedFolders.isNotEmpty() || selectedPlaylists.isNotEmpty()) {
            when {
                selectedUris.isNotEmpty() -> selectedUris = emptySet()
                selectedFolders.isNotEmpty() -> selectedFolders = emptySet()
                selectedPlaylists.isNotEmpty() -> selectedPlaylists = emptySet()
                tab == 2 -> selectedPlaylist = null
                folder.isNotEmpty() -> folder = folder.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                else -> selectedVolume = null
            }
        }
        LaunchedEffect(allowed, refresh) {
            if (allowed) try {
                videos = withContext(Dispatchers.IO) { VideoStore.scan(context) }
                if (selectedVolume != null && videos.none { it.volume == selectedVolume }) {
                    selectedVolume = null; folder = ""
                } else if (selectedVolume != null) {
                    var candidate = folder.trimEnd('/')
                    while (candidate.isNotEmpty() && videos.none { it.volume == selectedVolume &&
                            (it.path == candidate || it.path.startsWith("$candidate/")) }) {
                        candidate = candidate.substringBeforeLast('/', "")
                    }
                    folder = if (candidate.isEmpty()) "" else "$candidate/"
                }
                playlistList = playlists.all()
                history = historyStore.all()
            } catch (exception: Exception) { error = exception.localizedMessage ?: "Не удалось прочитать видео" }
        }
        val videoByUri = remember(videos) { videos.associateBy { it.uri.toString() } }
        val historyByUri = remember(history) { history.associateBy { it.uri } }
        val positions = remember { context.getSharedPreferences("vako_video", 0) }
        val byFolder = remember(videos) { videos.groupBy { VideoFolderRef(it.volume, it.path) } }
        val byVolume = remember(videos) { videos.groupBy { it.volume } }
        val selectedVideos = remember(videos, selectedUris) {
            if (selectedUris.isEmpty()) emptyList() else videos.filter { it.uri.toString() in selectedUris }
        }
        val visibleVideos = remember(videos, sort, tab, selectedPlaylist, playlistList, history, favoriteUris,
            selectedVolume, folder) {
            when (tab) {
                1 -> sorted(videos)
                2 -> playlistList.firstOrNull { it.name == selectedPlaylist }?.items?.mapNotNull(videoByUri::get).orEmpty()
                3 -> history.mapNotNull { videoByUri[it.uri] }
                4 -> sorted(videos.filter { it.uri.toString() in favoriteUris })
                else -> sorted(byFolder[VideoFolderRef(selectedVolume.orEmpty(), folder.trimEnd('/'))].orEmpty())
            }
        }
        val folderCounts = remember(byVolume, tab, selectedVolume, folder) {
            if (tab != 0) emptyMap()
            else if (selectedVolume == null) byVolume.mapValues { it.value.size }
            else byVolume[selectedVolume].orEmpty().asSequence().filter { it.path.startsWith(folder) }
                .mapNotNull { it.path.removePrefix(folder).substringBefore('/').takeIf(String::isNotEmpty) }
                .groupingBy { it }.eachCount()
        }
        val folders = remember(folderCounts) { folderCounts.keys.sorted() }
        val scopedHistory = when {
            tab == 0 && selectedVolume != null -> history.filter { entry ->
                videoByUri[entry.uri]?.let { it.volume == selectedVolume && it.path == folder.trimEnd('/') } == true
            }
            tab == 2 && selectedPlaylist != null -> history.filter { entry ->
                playlistList.firstOrNull { it.name == selectedPlaylist }?.items?.contains(entry.uri) == true
            }
            else -> history
        }
        val continueEntry = scopedHistory.firstOrNull { videoByUri.containsKey(it.uri) }
        val continueQueue = continueEntry?.let { entry ->
            val video = videoByUri.getValue(entry.uri)
            if (tab != 3 && tab != 5 && visibleVideos.any { it.uri.toString() == entry.uri }) visibleVideos
            else sorted(byFolder[VideoFolderRef(video.volume, video.path)].orEmpty())
        }.orEmpty()
        val videoListState = remember(tab, selectedVolume, folder, selectedPlaylist) { LazyListState() }
        var continueButtonVisible by remember(tab, selectedVolume, folder, selectedPlaylist) { mutableStateOf(true) }
        LaunchedEffect(videoListState) {
            var previousIndex = videoListState.firstVisibleItemIndex
            var previousOffset = videoListState.firstVisibleItemScrollOffset
            snapshotFlow { Triple(videoListState.firstVisibleItemIndex,
                videoListState.firstVisibleItemScrollOffset, videoListState.isScrollInProgress) }
                .collect { (index, offset, scrolling) ->
                    if (scrolling) {
                        if (index > previousIndex || (index == previousIndex && offset > previousOffset + 2)) {
                            continueButtonVisible = false
                        } else if (index < previousIndex || (index == previousIndex && offset < previousOffset - 2)) {
                            continueButtonVisible = true
                        }
                    }
                    previousIndex = index
                    previousOffset = offset
                }
        }
        val selectedFolderVideos = folders.flatMap { name ->
            val ref = VideoFolderRef(selectedVolume ?: name, if (selectedVolume == null) "" else (folder + name).trim('/'))
            if (ref in selectedFolders) sorted(folderVideos(ref.volume, ref.path)) else emptyList()
        }.distinctBy { it.uri }
        val selectedPlaylistVideos = playlistList.filter { it.name in selectedPlaylists }
            .flatMap { it.items.mapNotNull(videoByUri::get) }.distinctBy { it.uri }

        Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            VakoSectionHeader(if (allowed) "${videos.size} файлов" else "Видеотека") {
                VideoAction(VakoIcon.ADD, "Открыть видеофайл", { fileLauncher.launch(arrayOf("video/*")) })
                if (allowed) VideoAction(VakoIcon.REFRESH, "Обновить видео", { refresh++ })
                if (allowed) Box {
                    VideoAction(VakoIcon.MORE, "Действия с видео", { actionsMenu = true })
                    DropdownMenu(expanded = actionsMenu, onDismissRequest = { actionsMenu = false }) {
                        val selectionQueue = if (tab == 0) selectedFolderVideos else selectedPlaylistVideos
                        if (selectedFolders.isNotEmpty() || selectedPlaylists.isNotEmpty()) {
                            DropdownMenuItem(text = { Text("Воспроизвести выбранное") },
                                enabled = selectionQueue.isNotEmpty(), onClick = {
                                    actionsMenu = false
                                    selectionQueue.firstOrNull()?.let { open(it, queue = selectionQueue) }
                                    selectedFolders = emptySet(); selectedPlaylists = emptySet()
                                })
                            DropdownMenuItem(text = { Text("Снять выбор") }, onClick = {
                                actionsMenu = false; selectedFolders = emptySet(); selectedPlaylists = emptySet()
                            })
                        }
                        if (tab != 5) DropdownMenuItem(text = { Text("Вид видео") },
                            leadingIcon = { VakoVector(VakoIcon.LIST, null, Modifier.width(24.dp).height(24.dp)) }, onClick = {
                            actionsMenu = false; viewMenu = true
                        })
                        if (tab == 2) DropdownMenuItem(text = { Text("Создать видеоплейлист") }, onClick = {
                            actionsMenu = false; newPlaylistItems = emptyList(); inputKind = "create_playlist"; inputText = ""
                        })
                        else if (tab == 3) DropdownMenuItem(text = { Text("Очистить историю") }, onClick = {
                            actionsMenu = false; inputKind = "clear_history"
                        })
                        else DropdownMenuItem(text = { Text("Сортировка видео") },
                            leadingIcon = { VakoVector(VakoIcon.SORT, null, Modifier.width(24.dp).height(24.dp)) }, onClick = {
                            actionsMenu = false; sortMenu = true
                        })
                    }
                    DropdownMenu(expanded = viewMenu, onDismissRequest = { viewMenu = false }) {
                        listOf("Список", "Крупная сетка", "Компактная сетка").forEachIndexed { index, label ->
                            DropdownMenuItem(text = { Text(label) },
                                leadingIcon = { VakoVector(if (index == 0) VakoIcon.LIST else VakoIcon.GRID,
                                    null, Modifier.width(24.dp).height(24.dp)) },
                                trailingIcon = { if (viewMode == index) VakoVector(VakoIcon.CHECK,
                                    "Выбрано", Modifier.width(24.dp).height(24.dp)) }, onClick = {
                                viewMode = index; navPrefs.edit().putInt("view_mode", index).apply(); viewMenu = false
                            })
                        }
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        listOf("Имя", "Сначала новые", "Длительность", "Размер").forEachIndexed { index, label ->
                            DropdownMenuItem(text = { Text(label) },
                                trailingIcon = { if (sort == index) VakoVector(VakoIcon.CHECK,
                                    "Выбрано", Modifier.width(24.dp).height(24.dp)) }, onClick = {
                                sort = index; sortMenu = false
                            })
                        }
                    }
                }
            }
            if (!allowed) {
                Spacer(Modifier.height(8.dp))
                Text("Разрешите доступ к видео телефона и карты памяти.")
                Button(onClick = { permissionLauncher.launch(permission) }) { Text("Разрешить доступ к видео") }
            }
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            failedWrite?.let { (edits, label) ->
                TextButton(onClick = { write(edits, label) }) {
                    Text("Повторить только неуспешные (${edits.size})")
                }
            }
            failedCopy?.let { (items, volume, path) ->
                TextButton(onClick = { copyVideos(items, volume, path) }) {
                    Text("Повторить копирование (${items.size})")
                }
            }
            if (!allowed) {
                TextButton(onClick = openSettings) { Text("Настроить разделы") }
                return@Column
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Папки", "Все", "Плейлисты", "Недавние", "Избранное", "Закладки").forEachIndexed { index, label ->
                    VakoChip(label, tab == index) { tab = index; selectedUris = emptySet(); selectedFolders = emptySet(); selectedPlaylists = emptySet() }
                }
            }
            if (selectedUris.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    TextButton(onClick = { selectedUris = emptySet() }) { Text("${selectedUris.size} ×") }
                    TextButton(onClick = { playlistPicker = selectedVideos }) { Text("В плейлист") }
                    TextButton(onClick = { target = VideoDestination("move", selectedVideos) }) { Text("Перенести") }
                    TextButton(onClick = { target = VideoDestination("copy", selectedVideos) }) { Text("Копировать") }
                    TextButton(onClick = { delete(selectedVideos) }) { Text("Удалить") }
                }
            }
            var showVideoPath by remember(folder, selectedVolume) { mutableStateOf(false) }
            if ((tab == 0 && selectedVolume != null) || (tab == 2 && selectedPlaylist != null)) {
                Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        if (tab == 2) selectedPlaylist = null
                        else if (folder.isNotEmpty()) folder = folder.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                        else selectedVolume = null
                    }) { VakoVector(VakoIcon.BACK, "Назад", Modifier.width(24.dp).height(24.dp),
                        MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text(
                        if (tab == 2) selectedPlaylist.orEmpty()
                        else if (folder.isEmpty()) volumeTitle(selectedVolume!!) else folder.trimEnd('/').substringAfterLast('/'),
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold
                    )
                    if (tab == 0 && folder.isNotEmpty()) {
                        var menu by remember(folder) { mutableStateOf(false) }
                        VideoAction(VakoIcon.MORE, "Действия с текущей папкой", { menu = true })
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            Text("Навигация", modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall)
                            DropdownMenuItem(text = { Text("К накопителям") }, onClick = {
                                menu = false; selectedVolume = null; folder = ""
                            })
                            DropdownMenuItem(text = { Text(if (showVideoPath) "Скрыть полный путь" else "Показать полный путь") }, onClick = {
                                menu = false; showVideoPath = !showVideoPath
                            })
                            HorizontalDivider()
                            Text("Организация", modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall)
                            DropdownMenuItem(text = { Text("Плейлист из папки") }, onClick = {
                                menu = false; inputKind = "folder_playlist"; inputText = folder.trimEnd('/').substringAfterLast('/'); inputFolder = folder.trimEnd('/')
                            })
                            DropdownMenuItem(text = { Text("Переименовать видео в папке") }, onClick = {
                                menu = false; inputKind = "rename_folder"; inputText = folder.trimEnd('/').substringAfterLast('/'); inputFolder = folder.trimEnd('/')
                            })
                            DropdownMenuItem(text = { Text("Переместить видео в папке") }, onClick = {
                                menu = false; target = VideoDestination("move_folder", emptyList(), selectedVolume, folder.trimEnd('/'))
                            })
                            DropdownMenuItem(text = { Text("Копировать видео из папки") }, onClick = {
                                menu = false; target = VideoDestination("copy", folderVideos(selectedVolume!!, folder.trimEnd('/')))
                            })
                            HorizontalDivider()
                            Text("Удаление", modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall)
                            DropdownMenuItem(text = { Text("Удалить видео в папке") }, onClick = {
                                menu = false; delete(folderVideos(selectedVolume!!, folder.trimEnd('/')))
                            })
                        }
                    }
                }
                if (tab == 0 && folder.isNotEmpty() && showVideoPath) Text("${volumeTitle(selectedVolume!!)}/${folder.trimEnd('/')}",
                    modifier = Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall)
            }
            if (videos.isEmpty() && tab != 2) Text("Видео не найдено. Отдельный файл можно открыть через системный выбор.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (tab == 3 && history.isEmpty()) Text("История просмотра пока пуста.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (tab == 4 && favoriteUris.isEmpty()) Text("Избранных видео пока нет.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (tab == 5 && bookmarks.isEmpty()) Text("Закладок пока нет. Добавьте фрагмент из меню видеоплеера.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            val videoColumns = if (viewMode == 2 && LocalConfiguration.current.screenWidthDp >= 350) 3 else 2
            val videoGroups = remember(visibleVideos, viewMode, videoColumns) {
                if (viewMode == 0) visibleVideos.map(::listOf) else visibleVideos.chunked(videoColumns)
            }
            LazyColumn(Modifier.weight(1f), state = videoListState,
                contentPadding = PaddingValues(bottom = 80.dp)) {
                if (tab == 5) {
                    items(bookmarks, key = { "${it.uri}:${it.positionMs}" }) { mark ->
                        VideoRow(mark.label.ifBlank { mark.title }, "${mark.title} · ${VideoStore.formatDuration(mark.positionMs)}",
                            onClick = { openBookmark(mark) },
                            menu = listOf("Удалить закладку" to {
                                marks.removeBookmark(mark); bookmarks = marks.bookmarks()
                            }))
                    }
                } else if (tab == 2 && selectedPlaylist == null) {
                    items(playlistList, key = { it.name }) { playlist ->
                        VideoRow(playlist.name, "${playlist.items.size} видео",
                            checked = playlist.name in selectedPlaylists,
                            onClick = { if (selectedPlaylists.isNotEmpty()) selectedPlaylists =
                                if (playlist.name in selectedPlaylists) selectedPlaylists - playlist.name else selectedPlaylists + playlist.name
                                else selectedPlaylist = playlist.name },
                            onLongClick = { selectedPlaylists = selectedPlaylists + playlist.name },
                            menu = listOf(
                                "Переименовать" to { inputKind = "rename_playlist"; inputText = playlist.name; selectedPlaylist = playlist.name },
                                "Удалить плейлист" to { pendingPlaylistDelete = playlist.name }
                            ))
                    }
                } else {
                    items(folders) { name ->
                        val volume = selectedVolume
                        val path = if (volume == null) "" else (folder + name).trim('/')
                        VideoRow("▣  ${if (volume == null) volumeTitle(name) else name}",
                            if (volume == null) "Накопитель" else "Папка · ${folderCounts[name] ?: 0} видео",
                            checked = VideoFolderRef(volume ?: name, path) in selectedFolders,
                            onClick = {
                                val ref = VideoFolderRef(volume ?: name, path)
                                if (selectedFolders.isNotEmpty()) selectedFolders =
                                    if (ref in selectedFolders) selectedFolders - ref else selectedFolders + ref
                                else if (volume == null) selectedVolume = name else folder += "$name/"
                            },
                            onLongClick = { selectedFolders = selectedFolders + VideoFolderRef(volume ?: name, path) },
                            menu = if (volume == null) emptyList() else listOf(
                                "Плейлист из папки" to { inputKind = "folder_playlist"; inputText = name; inputFolder = path },
                                "Переименовать видео в папке" to { inputKind = "rename_folder"; inputText = name; inputFolder = path },
                                "Переместить видео в папке" to { target = VideoDestination("move_folder", emptyList(), volume, path) },
                                "Копировать видео из папки" to { target = VideoDestination("copy", folderVideos(volume, path)) },
                                "Удалить видео в папке" to { delete(folderVideos(volume, path)) }
                            ))
                    }
                    items(videoGroups, key = { "video:${it.first().uri}" }) { group ->
                      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                       group.forEach { video ->
                        val uri = video.uri.toString()
                        val saved = historyByUri[uri]?.positionMs ?: positions.getLong(uri, 0)
                        val details = buildString {
                            append(VideoStore.formatDuration(video.durationMs))
                            if (video.width > 0) append(" · ${video.width}×${video.height}")
                            if (saved > 10_000) append(" · Продолжить ${VideoStore.formatDuration(saved)}")
                        }
                        VideoRow(video.name, details,
                            thumbnailUri = video.uri, grid = viewMode != 0,
                            thumbnailVersion = "${video.sizeBytes}:${video.modifiedSeconds}",
                            modifier = if (viewMode == 0) Modifier.fillMaxWidth() else Modifier.weight(1f),
                            checked = uri in selectedUris,
                            onClick = { if (selectedUris.isNotEmpty()) selectedUris = if (uri in selectedUris) selectedUris - uri else selectedUris + uri else if (tab == 3) openRecent(history.first { it.uri == uri }, sorted(byFolder[VideoFolderRef(video.volume, video.path)].orEmpty())) else open(video, visibleVideos) },
                            onLongClick = { selectedUris = selectedUris + uri },
                            menu = buildList {
                                add("Выбрать" to { selectedUris = selectedUris + uri })
                                add("В плейлист…" to { playlistPicker = listOf(video) })
                                add((if (uri in favoriteUris) "Убрать из избранного" else "В избранное") to {
                                    marks.toggleFavorite(uri); favoriteUris = marks.favorites()
                                })
                                if (selectedPlaylist != null) {
                                    add("Убрать из плейлиста" to {
                                        playlists.remove(selectedPlaylist!!, uri); playlistList = playlists.all()
                                    })
                                    add("Выше" to { playlists.move(selectedPlaylist!!, uri, -1); playlistList = playlists.all() })
                                    add("Ниже" to { playlists.move(selectedPlaylist!!, uri, 1); playlistList = playlists.all() })
                                }
                                add("Переименовать" to { inputKind = "rename_video"; inputText = video.name.substringBeforeLast('.'); inputVideo = video })
                                add("Переместить…" to { target = VideoDestination("move", listOf(video)) })
                                add("Копировать…" to { target = VideoDestination("copy", listOf(video)) })
                                add("Поделиться" to { share(listOf(video)) })
                                add("Сведения" to { detail = video })
                                add("Удалить" to { delete(listOf(video)) })
                            })
                       }
                       if (viewMode != 0) repeat(videoColumns - group.size) { Spacer(Modifier.weight(1f)) }
                      }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = continueEntry != null && continueButtonVisible && selectedUris.isEmpty() &&
                selectedFolders.isEmpty() && selectedPlaylists.isEmpty(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            enter = fadeIn(animationSpec = tween(300)),
            exit = fadeOut(animationSpec = tween(300)),
        ) {
            FloatingActionButton(
                onClick = { continueEntry?.let { openRecent(it, continueQueue) } },
                modifier = Modifier.semantics { contentDescription = "Продолжить последнее видео" },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                VakoVector(VakoIcon.PLAY, null, Modifier.width(32.dp).height(32.dp),
                    MaterialTheme.colorScheme.onPrimary)
            }
        }
        }
        if (inputKind == "clear_history") {
            AlertDialog(onDismissRequest = { inputKind = "" }, title = { Text("Очистить историю видео?") },
                text = { Text("Список недавних просмотров будет удалён. Сами видео останутся на устройстве.") },
                confirmButton = { TextButton(onClick = { historyStore.clear(); history = emptyList(); inputKind = "" }) { Text("Очистить") } },
                dismissButton = { TextButton(onClick = { inputKind = "" }) { Text("Отмена") } })
        }
        if (inputKind.isNotEmpty() && inputKind != "clear_history") {
            val kind = inputKind
            AlertDialog(onDismissRequest = { inputKind = "" },
                title = { Text(when (kind) { "create_playlist", "folder_playlist" -> "Название видеоплейлиста"; "rename_playlist" -> "Переименовать плейлист"; "rename_video" -> "Переименовать видео"; "rename_folder" -> "Переименовать видео в папке"; else -> "Новая папка" }) },
                text = { OutlinedTextField(value = inputText, onValueChange = { inputText = it }, singleLine = true, label = { Text(if (kind == "new_destination") "Путь, например Movies/Мои видео" else "Название") }) },
                confirmButton = { TextButton(onClick = {
                    try {
                        when (kind) {
                            "create_playlist" -> playlists.create(inputText, newPlaylistItems)
                            "folder_playlist" -> playlists.create(inputText, folderVideos(selectedVolume!!, inputFolder!!).map { it.uri.toString() })
                            "rename_playlist" -> { playlists.rename(selectedPlaylist!!, inputText); selectedPlaylist = inputText.trim() }
                            "rename_video" -> write(listOf(VideoMediaManager.rename(inputVideo!!, inputText)), "Переименовано")
                            "rename_folder" -> {
                                write(VideoMediaManager.renameFolder(videos, selectedVolume!!, inputFolder!!, inputText), "Папка переименована")
                                if (folder.trimEnd('/') == inputFolder) folder = folder.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                            }
                            "new_destination" -> target?.let { action ->
                                val volume = action.folderVolume ?: action.videos.firstOrNull()?.volume ?: selectedVolume ?: "external_primary"
                                applyTarget(action, volume, inputText)
                            }
                        }
                        playlistList = playlists.all(); inputKind = ""
                    } catch (exception: Exception) { error = exception.localizedMessage ?: "Ошибка" }
                }) { Text("Сохранить") } },
                dismissButton = { TextButton(onClick = { inputKind = "" }) { Text("Отмена") } })
        }
        target?.takeIf { inputKind != "new_destination" }?.let { action ->
            val available = videos.map { it.volume to it.path }.filter { it.second.isNotBlank() }.distinct()
                .filter { action.mode == "copy" || it.first == (action.folderVolume ?: action.videos.firstOrNull()?.volume) }
                .filter { action.mode != "move_folder" || (it.second != action.folderPath && !it.second.startsWith("${action.folderPath}/")) }
                .sortedWith(compareBy({ it.first }, { it.second }))
            AlertDialog(onDismissRequest = { target = null }, title = { Text("Папка назначения") },
                text = { LazyColumn(Modifier.height(320.dp)) {
                    item { TextButton(onClick = { inputText = "Movies/Новая папка"; inputKind = "new_destination" }) { Text("+ Новая папка…") } }
                    items(available) { (volume, path) ->
                        TextButton(onClick = { applyTarget(action, volume, path) }) { Text("${volumeTitle(volume)}/$path", maxLines = 2) }
                    }
                } }, confirmButton = { TextButton(onClick = { target = null }) { Text("Закрыть") } })
        }
        playlistPicker?.let { picks ->
            AlertDialog(onDismissRequest = { playlistPicker = null }, title = { Text("Добавить в видеоплейлист") },
                text = { LazyColumn(Modifier.height(300.dp)) {
                    items(playlistList) { playlist ->
                        TextButton(onClick = {
                            playlists.add(playlist.name, picks.map { it.uri.toString() })
                            playlistList = playlists.all(); playlistPicker = null; selectedUris = emptySet()
                        }) { Text(playlist.name) }
                    }
                } }, confirmButton = { TextButton(onClick = { newPlaylistItems = picks.map { it.uri.toString() }; playlistPicker = null; inputKind = "create_playlist"; inputText = "" }) { Text("Новый плейлист") } },
                dismissButton = { TextButton(onClick = { playlistPicker = null }) { Text("Отмена") } })
        }
        detail?.let { video ->
            AlertDialog(onDismissRequest = { detail = null }, title = { Text(video.name) },
                text = { Text("${volumeTitle(video.volume)}/${video.path}\n${video.width}×${video.height} · ${VideoStore.formatDuration(video.durationMs)}\n${video.sizeBytes / 1024 / 1024} МБ") },
                confirmButton = { TextButton(onClick = { detail = null }) { Text("Закрыть") } })
        }
        pendingPlaylistDelete?.let { name ->
            AlertDialog(onDismissRequest = { pendingPlaylistDelete = null }, title = { Text("Удалить плейлист «$name»?") },
                text = { Text("Видео останутся на устройстве.") },
                confirmButton = { TextButton(onClick = {
                    playlists.delete(name); playlistList = playlists.all(); pendingPlaylistDelete = null
                    if (selectedPlaylist == name) selectedPlaylist = null
                }) { Text("Удалить") } },
                dismissButton = { TextButton(onClick = { pendingPlaylistDelete = null }) { Text("Отмена") } })
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun VideoAction(icon: VakoIcon, label: String, onClick: () -> Unit) {
        IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
            VakoVector(icon, null,
                Modifier.width(24.dp).height(24.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun VideoRow(title: String, details: String, onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
                         checked: Boolean = false, menu: List<Pair<String, () -> Unit>> = emptyList(),
                         thumbnailUri: Uri? = null, thumbnailVersion: String = "", grid: Boolean = false, modifier: Modifier = Modifier) {
        var open by remember { mutableStateOf(false) }
        if (grid && thumbnailUri != null) {
            Column(modifier.padding(vertical = 3.dp).vakoPanel(active = checked, shape = VakoUi.row)) {
                Box {
                    VideoThumbnails.Artwork(thumbnailUri, 320, 180, thumbnailVersion,
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(VakoUi.row)
                            .combinedClickable(onClick = onClick, onLongClick = onLongClick ?: { open = true }))
                    if (menu.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))) {
                        VideoAction(VakoIcon.MORE, "Действия с $title", { open = true })
                    }
                }
                Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick,
                    onLongClick = onLongClick ?: { open = true }).semantics { selected = checked }
                    .padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (checked) VakoVector(VakoIcon.CHECK, null, Modifier.width(18.dp).height(18.dp),
                            MaterialTheme.colorScheme.primary)
                        Text(title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold, color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                    Text(details, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            Row(modifier.fillMaxWidth().padding(vertical = 3.dp).vakoPanel(active = checked, shape = VakoUi.row)
                .padding(horizontal = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                if (thumbnailUri != null) VideoThumbnails.Artwork(thumbnailUri, 160, 90, thumbnailVersion,
                    Modifier.width(80.dp).height(48.dp).clip(VakoUi.row)
                        .combinedClickable(onClick = onClick, onLongClick = onLongClick ?: { open = true }))
                Column(Modifier.weight(1f).combinedClickable(onClick = onClick, onLongClick = onLongClick ?: { open = true })
                    .semantics { selected = checked }.padding(vertical = 10.dp, horizontal = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (checked) VakoVector(VakoIcon.CHECK, null, Modifier.width(18.dp).height(18.dp),
                            MaterialTheme.colorScheme.primary)
                        Text(title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold, color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                    Text(details, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (menu.isNotEmpty()) VideoAction(VakoIcon.MORE, "Действия с $title", { open = true })
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            menu.forEach { (label, action) -> DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() }) }
        }
    }

    private fun volumeTitle(name: String): String =
        if (name == "external_primary") "Память телефона" else "Карта памяти · $name"
}
