package ru.rikko.music

import org.json.JSONArray
import org.json.JSONObject

/** Backup contains only local playlist names and media references, never account credentials. */
internal object PlaylistBackup {
    data class Playlist(val name: String, val items: List<String>)
    data class Data(val audio: List<Playlist>, val video: List<Playlist>)

    fun encode(data: Data): String = JSONObject()
        .put("format", "vako-local-playlists")
        .put("version", 1)
        .put("audio", encodePlaylists(data.audio))
        .put("video", encodePlaylists(data.video))
        .toString(2)

    fun decode(text: String): Data {
        require(text.length <= 4_000_000) { "Файл резервной копии слишком большой" }
        val root = JSONObject(text)
        require(root.optString("format") == "vako-local-playlists" && root.optInt("version") == 1) {
            "Неподдерживаемый формат резервной копии"
        }
        return Data(decodePlaylists(root.optJSONArray("audio")), decodePlaylists(root.optJSONArray("video")))
    }

    fun importedName(original: String, existing: Set<String>): String {
        if (original !in existing) return original
        var index = 2
        while (true) {
            val candidate = "$original (импорт $index)"
            if (candidate !in existing) return candidate
            index++
        }
    }

    private fun encodePlaylists(playlists: List<Playlist>) = JSONArray().also { array ->
        playlists.forEach { array.put(JSONObject().put("name", it.name).put("items", JSONArray(it.items))) }
    }

    private fun decodePlaylists(array: JSONArray?): List<Playlist> {
        if (array == null) return emptyList()
        require(array.length() <= 256) { "Слишком много плейлистов" }
        var total = 0
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val name = item.getString("name").trim()
            require(name.isNotEmpty() && name.length <= 120) { "Некорректное название плейлиста" }
            val values = item.getJSONArray("items")
            total += values.length()
            require(total <= 30_000) { "Слишком много файлов в плейлистах" }
            Playlist(name, (0 until values.length()).map { values.getString(it) }
                .filter { it.startsWith("content://") && it.length <= 2048 }.distinct())
        }
    }
}
