package ru.rikko.music

/** One transition rule for the player screen and background media controls. */
internal object QueueNavigator {
    fun next(snapshot: SavedQueueStore.Snapshot, automatic: Boolean, choose: (Int) -> Int = { (0 until it).random() }): SavedQueueStore.Snapshot? {
        val size = snapshot.entries.size
        if (size == 0) return null
        if (automatic && snapshot.repeatMode == 2) return snapshot
        val current = snapshot.index.coerceIn(0, size - 1)
        if (!snapshot.shuffle) {
            val index = current + 1
            return when {
                index < size -> snapshot.copy(index = index)
                snapshot.repeatMode == 1 -> snapshot.copy(index = 0)
                else -> null
            }
        }
        val pending = snapshot.remaining.filter { it in 0 until size && it != current }.distinct().toMutableList()
        if (pending.isEmpty() && snapshot.repeatMode == 1) pending.addAll((0 until size).filter { it != current })
        if (pending.isEmpty()) return if (snapshot.repeatMode == 1) snapshot else null
        val chosen = choose(pending.size).coerceIn(0, pending.lastIndex)
        val next = pending.removeAt(chosen)
        return snapshot.copy(index = next, remaining = pending, history = (snapshot.history + current).takeLast(500))
    }

    fun previous(snapshot: SavedQueueStore.Snapshot): SavedQueueStore.Snapshot? {
        val size = snapshot.entries.size
        if (size == 0) return null
        val current = snapshot.index.coerceIn(0, size - 1)
        if (snapshot.shuffle) {
            val past = snapshot.history.filter { it in 0 until size }
            if (past.isEmpty()) return null
            return snapshot.copy(index = past.last(), remaining = listOf(current) + snapshot.remaining,
                history = past.dropLast(1))
        }
        return when {
            current > 0 -> snapshot.copy(index = current - 1)
            snapshot.repeatMode == 1 -> snapshot.copy(index = size - 1)
            else -> null
        }
    }
}
