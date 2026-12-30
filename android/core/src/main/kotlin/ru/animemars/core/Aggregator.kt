package ru.animemars.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout

/** Тайтл, объединённый из нескольких источников. */
data class Title(
    val key: String,
    val title: String,
    val originalTitle: String?,
    val year: Int?,
    val poster: String?,
    val description: String?,
    val genres: List<String>,
    val status: String?,
    val items: List<Anime>,
)

data class SourceResult<T>(val items: List<T>, val errors: List<String>)

object TitleMatcher {
    private val seasonWords = listOf("первый", "второй", "третий", "четвертый", "пятый", "шестой", "седьмой")

    fun normalize(raw: String): String {
        var s = raw.lowercase().replace('ё', 'е')
        s = s.replace(Regex("\\[[^]]*]"), " ")
        seasonWords.forEachIndexed { i, w -> s = s.replace(Regex("$w сезон"), "${i + 1} сезон") }
        s = s.replace(Regex("(\\d+)\\s*(st|nd|rd|th)\\s+season"), "season $1")
        s = s.replace(Regex("(\\d+)\\s*[-й]*\\s*сезон"), "season $1")
        s = s.replace(Regex("сезон\\s*(\\d+)"), "season $1")
        s = s.replace(Regex("\\btv[- ]?(\\d+)\\b"), "season $1")
        s = s.replace(Regex("\\bseason 1\\b"), " ").replace(Regex("\\btv\\b|\\bтв\\b"), " ")
        s = s.replace(Regex("season (\\d+)"), "$1")
        return s.filter { it.isLetterOrDigit() }
    }

    fun keys(anime: Anime): Set<String> = buildSet {
        anime.shikimoriId?.let { add("shiki:$it") }
        listOfNotNull(anime.title, anime.originalTitle)
            .map(::normalize).filter { it.length > 1 }.forEach(::add)
    }

    private fun yearsCompatible(a: Int?, b: Int?) = a == null || b == null || kotlin.math.abs(a - b) <= 1

    fun matches(a: Anime, b: Anime): Boolean {
        if (a.shikimoriId != null && b.shikimoriId != null) return a.shikimoriId == b.shikimoriId
        return yearsCompatible(a.year, b.year) && keys(a).any { it in keys(b) }
    }

    /** Объединяет тайтлы, сохраняя порядок первого появления. */
    fun merge(list: List<Anime>): List<Title> {
        val groups = mutableListOf<MutableList<Anime>>()
        for (anime in list) {
            val group = groups.firstOrNull { g -> g.any { matches(it, anime) } }
            if (group == null) groups += mutableListOf(anime)
            else if (group.none { it.ref == anime.ref }) group += anime
        }
        return groups.map(::toTitle)
    }

    fun toTitle(items: List<Anime>): Title {
        val main = items.first()
        val original = items.firstNotNullOfOrNull { it.originalTitle }
        return Title(
            key = normalize(original ?: main.title).ifBlank { "${main.ref.sourceId}:${main.ref.id}" },
            title = main.title,
            originalTitle = original,
            year = items.firstNotNullOfOrNull { it.year },
            poster = items.firstNotNullOfOrNull { it.poster },
            description = items.mapNotNull { it.description }.maxByOrNull { it.length },
            genres = items.map { it.genres }.maxByOrNull { it.size }.orEmpty(),
            status = items.firstNotNullOfOrNull { it.status },
            items = items,
        )
    }
}

/** Опрашивает источники параллельно. Ошибка одного не влияет на остальные. */
class Aggregator(private val sources: suspend () -> List<AnimeSource>) {

    private suspend fun <T> fanOut(
        only: Set<String>? = null,
        block: suspend (AnimeSource) -> List<T>,
    ): SourceResult<T> = coroutineScope {
        val results = sources().filter { only == null || it.id in only }.map { source ->
            async {
                try {
                    withTimeout(35_000) { block(source) } to null
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    emptyList<T>() to "${source.displayName}: превышено время ожидания"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyList<T>() to "${source.displayName}: ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }.awaitAll()
        SourceResult(results.flatMap { it.first }, results.mapNotNull { it.second })
    }

    /** Чередует результаты источников, чтобы ни один не занимал всю выдачу. */
    private fun interleave(list: List<Anime>): List<Anime> {
        val lanes = list.groupBy { it.ref.sourceId }.values.toList()
        val max = lanes.maxOfOrNull { it.size } ?: 0
        return (0 until max).flatMap { i -> lanes.mapNotNull { it.getOrNull(i) } }
    }

    private fun SourceResult<Anime>.merged() = SourceResult(TitleMatcher.merge(interleave(items)), errors)

    suspend fun search(query: String) = fanOut { it.search(query) }.merged()
    suspend fun latest(page: Int) = fanOut { it.getLatest(page) }.merged()
    suspend fun catalog(filter: CatalogFilter, page: Int) = fanOut { it.getCatalog(filter, page) }.merged()

    suspend fun genres(): List<String> =
        fanOut { it.getGenres() }.items.map { g -> g.replaceFirstChar { it.uppercase() } }.distinct().sorted()

    /** Ищет тот же тайтл в остальных источниках. */
    suspend fun expand(title: Title): SourceResult<Anime> {
        val have = title.items.map { it.ref.sourceId }.toSet()
        val missing = sources().map { it.id }.filter { it !in have }.toSet()
        val query = title.title.substringBefore(" / ").substringBefore(" [").trim()
        val found = fanOut(missing) { source ->
            val exact = title.items.firstNotNullOfOrNull { it.shikimoriId }?.let { source.findByShikimori(it) }
            if (exact != null) return@fanOut listOf(exact)
            var hits = source.search(query)
            if (hits.none { h -> title.items.any { TitleMatcher.matches(it, h) } } && title.originalTitle != null) {
                hits = source.search(title.originalTitle)
            }
            listOfNotNull(hits.firstOrNull { h -> title.items.any { TitleMatcher.matches(it, h) } })
        }
        return SourceResult(title.items + found.items, found.errors)
    }

    suspend fun details(items: List<Anime>): SourceResult<Anime> = fanOut(items.map { it.ref.sourceId }.toSet()) { s ->
        items.filter { it.ref.sourceId == s.id }.map { s.getDetails(it.ref.id) }
    }

    suspend fun episodes(items: List<Anime>): SourceResult<Episode> =
        fanOut(items.map { it.ref.sourceId }.toSet()) { s ->
            s.getEpisodes(items.first { it.ref.sourceId == s.id }.ref.id)
        }

    suspend fun streams(episode: Episode): List<VideoStream> =
        sources().firstOrNull { it.id == episode.sourceId }?.getStreams(episode)
            ?: throw SourceException("Источник отключён")
}
