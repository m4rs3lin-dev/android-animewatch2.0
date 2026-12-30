package ru.animemars.core

/** Ссылка на тайтл в конкретном источнике. */
data class SourceRef(val sourceId: String, val id: String)

data class Anime(
    val ref: SourceRef,
    val title: String,
    val originalTitle: String? = null,
    val year: Int? = null,
    val poster: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val status: String? = null,
    val shikimoriId: String? = null,
)

enum class VoiceType { VOICE, SUBTITLES }

data class Voice(val id: String, val name: String, val type: VoiceType = VoiceType.VOICE)

/** Интервал в секундах (опенинг / эндинг). */
data class Segment(val start: Int, val end: Int)

data class Episode(
    val sourceId: String,
    val voice: Voice,
    val number: Double,
    val name: String?,
    val opening: Segment? = null,
    val ending: Segment? = null,
    /** Данные, нужные источнику для получения потоков. */
    val payload: Map<String, String> = emptyMap(),
) {
    val label: String
        get() = if (number == number.toInt().toDouble()) number.toInt().toString() else number.toString()
}

enum class StreamType { HLS, MP4, EMBED }

data class VideoStream(val url: String, val quality: String, val type: StreamType)

data class CatalogFilter(val genre: String? = null, val year: Int? = null)

interface AnimeSource {
    val id: String
    val displayName: String

    suspend fun search(query: String): List<Anime>
    suspend fun getLatest(page: Int): List<Anime>
    suspend fun getDetails(id: String): Anime

    /** Точный поиск по Shikimori ID, если источник это умеет. */
    suspend fun findByShikimori(shikimoriId: String): Anime? = null
    suspend fun getEpisodes(id: String): List<Episode>
    suspend fun getStreams(episode: Episode): List<VideoStream>

    /** Каталог с фильтрами по жанру и году. */
    suspend fun getCatalog(filter: CatalogFilter, page: Int): List<Anime>

    /** Названия жанров, по которым источник умеет фильтровать. */
    suspend fun getGenres(): List<String>
}

class SourceException(message: String, cause: Throwable? = null) : Exception(message, cause)
