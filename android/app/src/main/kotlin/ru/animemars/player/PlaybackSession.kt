package ru.animemars.player

import ru.animemars.core.Episode
import ru.animemars.core.Title
import ru.animemars.data.Progress

/** Что сейчас смотрим. Живёт в памяти процесса. */
object PlaybackSession {
    var title: Title? = null
        private set
    var episodes: List<Episode> = emptyList()
        private set
    var index: Int = 0

    fun start(title: Title, episodes: List<Episode>, index: Int) {
        this.title = title
        this.episodes = episodes
        this.index = index
    }

    /** С какого места продолжать; досмотренные серии начинаются сначала. */
    fun resumePosition(saved: Progress?): Long {
        if (saved == null || saved.positionMs < 5_000) return 0
        if (saved.durationMs > 0 && saved.positionMs > saved.durationMs * 0.93) return 0
        return saved.positionMs
    }
}
