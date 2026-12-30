package ru.animemars.source.animevost

import kotlinx.serialization.json.JsonElement
import okhttp3.ResponseBody
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import ru.animemars.core.*

private interface AnimeVostApi {
    @GET("last")
    suspend fun last(@Query("page") page: Int, @Query("quantity") quantity: Int): ResponseBody

    @FormUrlEncoded
    @POST("search")
    suspend fun search(@Field("name") name: String): ResponseBody

    @FormUrlEncoded
    @POST("info")
    suspend fun info(@Field("id") id: String): ResponseBody

    @FormUrlEncoded
    @POST("playlist")
    suspend fun playlist(@Field("id") id: String): ResponseBody

    @GET("genres")
    suspend fun genres(): ResponseBody
}

class AnimeVostSource(private val baseUrl: String = DEFAULT_URL) : AnimeSource {
    override val id = ID
    override val displayName = "AnimeVost"

    private val api by lazy { Net.create(baseUrl, AnimeVostApi::class.java) }

    private fun parse(e: JsonElement): Anime {
        // Формат названия: "Русское / Original [1-13 из 13]"
        val full = (e["title"].str ?: "Без названия").substringBefore(" [").trim()
        return Anime(
            ref = SourceRef(ID, e["id"].str ?: throw SourceException("Неожиданный ответ API")),
            title = full.substringBefore(" / ").trim(),
            originalTitle = full.substringAfter(" / ", "").trim().ifBlank { null },
            year = e["year"].str?.take(4)?.toIntOrNull(),
            poster = e["urlImagePreview"].str,
            description = e["description"].str
                ?.replace(Regex("<br\\s*/?>"), "\n")?.replace(Regex("<[^>]+>"), "")
                ?.replace("&quot;", "\"")?.replace(Regex("\n{3,}"), "\n\n")?.trim(),
            genres = e["genre"].str?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
            status = e["title"].str?.substringAfter(" [", "")?.substringBefore("]")?.ifBlank { null },
        )
    }

    private fun list(e: JsonElement) = e["data"].arr.map(::parse)

    override suspend fun search(query: String): List<Anime> = try {
        list(api.search(query).json())
    } catch (e: retrofit2.HttpException) {
        if (e.code() == 404) emptyList() else throw e
    }

    override suspend fun getLatest(page: Int): List<Anime> = list(api.last(page, 30).json())

    /** В API нет фильтров, поэтому отбираем из ленты новинок (по 200 записей на страницу). */
    override suspend fun getCatalog(filter: CatalogFilter, page: Int): List<Anime> {
        if (filter.genre == null && filter.year == null) return getLatest(page)
        return list(api.last(page, 200).json()).filter { a ->
            (filter.year == null || a.year == filter.year) &&
                (filter.genre == null || a.genres.any { it.equals(filter.genre, ignoreCase = true) })
        }
    }

    override suspend fun getGenres(): List<String> {
        // Ответ содержит и служебные пункты (типы, годы) после заголовка "Тип".
        val map = api.genres().json().obj ?: return emptyList()
        return map.entries.sortedBy { it.key.toIntOrNull() ?: 0 }
            .mapNotNull { it.value.str }
            .takeWhile { it != "Тип" }
            .filter { it != "Жанр" }
    }

    override suspend fun getDetails(id: String): Anime =
        parse(api.info(id).json()["data"].arr.firstOrNull() ?: throw SourceException("Тайтл не найден"))

    override suspend fun getEpisodes(id: String): List<Episode> {
        val voice = Voice(ID, "AnimeVost")
        return api.playlist(id).json().arr.mapIndexed { index, e ->
            val name = e["name"].str.orEmpty()
            val markers = e["markers"]
            Episode(
                sourceId = ID,
                voice = voice,
                number = Regex("^\\s*(\\d+)").find(name)?.groupValues?.get(1)?.toDouble() ?: (index + 1).toDouble(),
                name = name,
                opening = segment(markers["opening"]["start"].double, markers["opening"]["end"].double),
                ending = segment(markers["ending"]["start"].double, markers["ending"]["end"].double),
                payload = listOfNotNull(
                    e["hd"].str?.let { "720p" to it },
                    e["std"].str?.let { "480p" to it },
                ).toMap(),
            )
        }.sortedBy { it.number }
    }

    override suspend fun getStreams(episode: Episode): List<VideoStream> =
        episode.payload.map { VideoStream(it.value, it.key, StreamType.MP4) }

    companion object {
        const val ID = "animevost"
        const val DEFAULT_URL = "https://api.animevost.org/v1"
    }
}
