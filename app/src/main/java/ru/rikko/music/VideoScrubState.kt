package ru.rikko.music

/** Playback intent and position of one horizontal video gesture, independent of decoder readiness. */
internal class VideoScrubState {
    data class Session(
        val id: Long,
        val itemGeneration: Long,
        val startMs: Long,
        val previewMs: Long,
        val wantsPlayback: Boolean,
    )

    data class Finish(val id: Long, val targetMs: Long, val wantsPlayback: Boolean, val committed: Boolean)

    private var nextId = 0L
    var session: Session? = null
        private set

    fun begin(itemGeneration: Long, startMs: Long, wantsPlayback: Boolean): Session {
        check(session == null) { "A scrub is already active" }
        return Session(++nextId, itemGeneration, startMs.coerceAtLeast(0L), startMs.coerceAtLeast(0L), wantsPlayback)
            .also { session = it }
    }

    fun preview(id: Long, positionMs: Long): Session? {
        val current = session?.takeIf { it.id == id } ?: return null
        return current.copy(previewMs = positionMs.coerceAtLeast(0L)).also { session = it }
    }

    fun setPlaybackIntent(id: Long, wantsPlayback: Boolean): Session? {
        val current = session?.takeIf { it.id == id } ?: return null
        return current.copy(wantsPlayback = wantsPlayback).also { session = it }
    }

    fun finish(id: Long, itemGeneration: Long, commit: Boolean): Finish? {
        val current = session?.takeIf { it.id == id } ?: return null
        session = null
        if (current.itemGeneration != itemGeneration) return null
        return Finish(id, if (commit) current.previewMs else current.startMs, current.wantsPlayback, commit)
    }

    fun discard() { session = null }
}
