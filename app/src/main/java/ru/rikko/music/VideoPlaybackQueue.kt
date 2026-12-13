package ru.rikko.music

import java.io.File
import java.util.UUID

/** Keeps the complete queue out of the activity Intent and supports activity recreation. */
internal object VideoPlaybackQueue {
    private val idPattern = Regex("[0-9a-f-]{36}")
    @Volatile private var latest: Pair<String, List<String>>? = null

    fun save(cacheDir: File, items: List<String>): String {
        val dir = File(cacheDir, "video-queues")
        check(dir.isDirectory || dir.mkdirs()) { "Не удалось создать очередь видео" }
        val id = UUID.randomUUID().toString()
        val file = File(dir, id)
        try {
            file.bufferedWriter().use { writer ->
                items.forEach { uri -> writer.appendLine(uri) }
            }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        latest = id to items
        dir.listFiles()?.sortedByDescending(File::lastModified)
            ?.filterNot { it == file }?.drop(7)?.forEach { it.delete() }
        return id
    }

    fun load(cacheDir: File, id: String): List<String> {
        if (!idPattern.matches(id)) return emptyList()
        latest?.let { if (it.first == id) return it.second }
        return runCatching { File(File(cacheDir, "video-queues"), id).readLines() }
            .getOrDefault(emptyList())
    }
}
