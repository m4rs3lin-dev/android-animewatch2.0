package ru.animemars.source.anilibria

import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap
import ru.animemars.core.*

/** Документация: https://anilibria.top/api/docs/v1 */
private interface AniLibriaApi {
    @GET("anime/releases/latest")
    suspend fun latest(@Query("limit") limit: Int): ResponseBody

    @GET("anime/catalog/releases")
    suspend fun catalog(@QueryMap query: Map<String, String>): ResponseBody

    @GET("anime/releases/{id}")
    suspend fun release(@Path("id") id: String): ResponseBody

    @GET("anime/catalog/references/genres")
    suspend fun genres(): ResponseBody
}

class AniLibriaSource(private val baseUrl: String = DEFAULT_URL) : AnimeSource {
    override val id = ID
    override val displayName = "AniLibria"

    private val api by lazy { Net.create(baseUrl, AniLibriaApi::class.java) }
    private val host get() = baseUrl.trim().trimEnd('/').substringBefore("/api/")
    private var genreIds: Map<String, Int> = emptyMap()

    private fun absolute(path: String?): String? =
        path?.let { if (it.startsWith("http")) it else host + it }

    private fun parse(e: kotlinx.serialization.json.JsonElement): Anime = Anime(
        ref = SourceRef(ID, e["id"].str ?: throw SourceException("Неожиданный ответ API")),
        title = e["name"]["main"].str ?: e["name"]["english"].str ?: "Без названия",
        originalTitle = e["name"]["english"].str,
        year = e["year"].int,
        poster = absolute(e["poster"]["optimized"]["src"].str ?: e["poster"]["src"].str),
        description = e["description"].str,
        genres = e["genres"].arr.mapNotNull { it["name"].str },
        shikimoriId = e["shikimori"]["id"].str,
        status = if (e["is_ongoing"].str == "true") "Выходит" else "Завершён",
    )

    override suspend fun search(query: String): List<Anime> =
        api.catalog(mapOf("limit" to "20", "f[search]" to query)).json()["data"].arr.map(::parse)

    override suspend fun getLatest(page: Int): List<Anime> =
        if (page <= 1) api.latest(30).json().arr.map(::parse)
        else api.catalog(mapOf("page" to "$page", "limit" to "30", "f[sorting]" to "FRESH_AT_DESC"))
            .json()["data"].arr.map(::parse)

    override suspend fun getCatalog(filter: CatalogFilter, page: Int): List<Anime> {
        val query = mutableMapOf("page" to "$page", "limit" to "30", "f[sorting]" to "FRESH_AT_DESC")
        filter.genre?.let { name ->
            if (genreIds.isEmpty()) getGenres()
            query["f[genres]"] = genreIds[name.lowercase()]?.toString() ?: return emptyList()
        }
        filter.year?.let {
            query["f[years][from_year]"] = "$it"
            query["f[years][to_year]"] = "$it"
        }
        return api.catalog(query).json()["data"].arr.map(::parse)
    }

    override suspend fun getGenres(): List<String> {
        val list = api.genres().json().arr
        genreIds = list.mapNotNull { g ->
            val name = g["name"].str ?: return@mapNotNull null
            name.lowercase() to (g["id"].int ?: return@mapNotNull null)
        }.toMap()
        return list.mapNotNull { it["name"].str }
    }

    override suspend fun getDetails(id: String): Anime = parse(api.release(id).json())

    override suspend fun getEpisodes(id: String): List<Episode> {
        val voice = Voice(ID, "AniLibria")
        return api.release(id).json()["episodes"].arr.map { e ->
            val payload = listOf("480" to "hls_480", "720" to "hls_720", "1080" to "hls_1080")
                .mapNotNull { (q, key) -> e[key].str?.let { q to it } }.toMap()
            Episode(
                sourceId = ID,
                voice = voice,
                number = e["ordinal"].double ?: 0.0,
                name = e["name"].str,
                opening = segment(e["opening"]["start"].double, e["opening"]["stop"].double),
                ending = segment(e["ending"]["start"].double, e["ending"]["stop"].double),
                payload = payload,
            )
        }.sortedBy { it.number }
    }

    override suspend fun getStreams(episode: Episode): List<VideoStream> =
        episode.payload.entries.sortedByDescending { it.key.toInt() }
            .map { VideoStream(it.value, "${it.key}p", StreamType.HLS) }

    companion object {
        const val ID = "anilibria"
        const val DEFAULT_URL = "https://anilibria.top/api/v1"
    }
}
