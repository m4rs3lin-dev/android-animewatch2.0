package ru.animemars.source.kodik

import kotlinx.serialization.json.JsonElement
import okhttp3.ResponseBody
import retrofit2.http.POST
import retrofit2.http.QueryMap
import ru.animemars.core.*

/** Эндпоинты /search и /list, параметры передаются в строке запроса. Нужен личный токен. */
private interface KodikApi {
    @POST("search")
    suspend fun search(@QueryMap query: Map<String, String>): ResponseBody

    @POST("list")
    suspend fun list(@QueryMap query: Map<String, String>): ResponseBody
}

class KodikSource(
    private val token: String,
    private val baseUrl: String = DEFAULT_URL,
    private val playerUrl: String = DEFAULT_PLAYER,
) : AnimeSource {
    override val id = ID
    override val displayName = "Kodik"

    private val api by lazy { Net.create(baseUrl, KodikApi::class.java) }

    private suspend fun call(search: Boolean, params: Map<String, String>): List<JsonElement> {
        if (token.isBlank()) throw SourceException("не указан токен (Настройки → Источники)")
        val query = params + ("token" to token.trim())
        val response = try {
            (if (search) api.search(query) else api.list(query)).json()
        } catch (e: retrofit2.HttpException) {
            throw SourceException(if (e.code() == 401) "токен отклонён" else "HTTP ${e.code()}")
        }
        response["error"].str?.let { throw SourceException(it) }
        return response["results"].arr
    }

    private fun itemId(e: JsonElement): String =
        e["shikimori_id"].str?.let { "shiki:$it" } ?: "id:${e["id"].str}"

    private fun idParams(id: String): Map<String, String> =
        if (id.startsWith("shiki:")) mapOf("shikimori_id" to id.removePrefix("shiki:"))
        else mapOf("id" to id.removePrefix("id:"))

    private fun parse(e: JsonElement): Anime {
        val data = e["material_data"]
        return Anime(
            ref = SourceRef(ID, itemId(e)),
            title = data["anime_title"].str ?: e["title"].str ?: "Без названия",
            originalTitle = e["title_orig"].str,
            year = e["year"].int,
            poster = (data["anime_poster_url"].str ?: data["poster_url"].str)
                ?.let { if (it.startsWith("//")) "https:$it" else it },
            description = data["anime_description"].str ?: data["description"].str,
            genres = data["anime_genres"].arr.mapNotNull { it.str },
            status = when (data["anime_status"].str) {
                "ongoing" -> "Выходит"
                "released" -> "Завершён"
                "anons" -> "Анонс"
                else -> null
            },
            shikimoriId = e["shikimori_id"].str,
        )
    }

    /** Kodik отдаёт по записи на каждую озвучку — схлопываем их в один тайтл. */
    private fun unique(results: List<JsonElement>) = results.map(::parse).distinctBy { it.ref.id }

    private val animeParams = mapOf("types" to "anime,anime-serial", "with_material_data" to "true", "limit" to "100")

    override suspend fun search(query: String): List<Anime> =
        unique(call(true, animeParams + ("title" to query)))

    override suspend fun getLatest(page: Int): List<Anime> =
        if (page > 1) emptyList()
        else unique(call(false, animeParams + mapOf("sort" to "updated_at")))

    override suspend fun getCatalog(filter: CatalogFilter, page: Int): List<Anime> {
        if (page > 1) return emptyList()
        val params = (animeParams + ("sort" to "updated_at")).toMutableMap()
        filter.year?.let { params["year"] = "$it" }
        filter.genre?.let { params["anime_genres"] = it.replaceFirstChar(Char::uppercase) }
        return unique(call(false, params))
    }

    /** Жанры берутся из других источников; фильтрация по имени поддерживается. */
    override suspend fun getGenres(): List<String> = emptyList()

    override suspend fun getDetails(id: String): Anime =
        parse(call(true, idParams(id) + ("with_material_data" to "true")).firstOrNull()
            ?: throw SourceException("Тайтл не найден"))

    override suspend fun findByShikimori(shikimoriId: String): Anime? =
        unique(call(true, mapOf("shikimori_id" to shikimoriId, "with_material_data" to "true"))).firstOrNull()

    override suspend fun getEpisodes(id: String): List<Episode> {
        val results = call(true, idParams(id) + mapOf("with_episodes" to "true", "limit" to "100"))
        return results.flatMap(::episodesOf)
            .distinctBy { it.voice.id to it.number }
            .sortedWith(compareBy<Episode> { priority(it.voice) }.thenBy { it.voice.name }.thenBy { it.number })
    }

    private fun episodesOf(e: JsonElement): List<Episode> {
        val translation = e["translation"]
        val type = if (translation["type"].str == "subtitles") VoiceType.SUBTITLES else VoiceType.VOICE
        val name = translation["title"].str ?: "Неизвестная"
        val voice = Voice(
            id = "kodik:${translation["id"].str}",
            name = if (type == VoiceType.SUBTITLES) "Субтитры: $name" else name,
            type = type,
        )
        fun episode(number: Double, title: String?, link: String) =
            Episode(ID, voice, number, title, payload = mapOf("link" to link))

        val seasons = e["seasons"].obj
        if (seasons.isNullOrEmpty()) {
            return listOfNotNull(e["link"].str?.let { episode(1.0, "Фильм", it) })
        }
        // Сезон 0 — спецвыпуски; берём обычные сезоны, если они есть.
        val regular = seasons.entries.filter { (it.key.toIntOrNull() ?: 0) > 0 }.ifEmpty { seasons.entries.toList() }
        var offset = 0.0
        return regular.sortedBy { it.key.toIntOrNull() ?: 0 }.flatMap { (season, value) ->
            val list = value["episodes"].obj?.entries.orEmpty().mapNotNull { (num, data) ->
                val link = data.str ?: data["link"].str ?: return@mapNotNull null
                val n = num.toDoubleOrNull() ?: return@mapNotNull null
                val label = if (regular.size > 1) "Сезон $season, серия $num" else null
                episode(offset + n, label, link)
            }.sortedBy { it.number }
            if (regular.size > 1) offset = list.lastOrNull()?.number ?: offset
            list
        }
    }

    private fun priority(voice: Voice): Int {
        val name = voice.name.lowercase()
        return when {
            voice.type == VoiceType.SUBTITLES -> 3
            "студийная банда" in name || "studio band" in name || "studioband" in name -> 0
            "anidub" in name || "анидаб" in name -> 1
            else -> 2
        }
    }

    /** Ссылка вида //kodikplayer.com/... открывается в официальном плеере Kodik. */
    override suspend fun getStreams(episode: Episode): List<VideoStream> {
        val link = episode.payload["link"] ?: throw SourceException("Нет ссылки на плеер")
        val path = link.substringAfter("//").substringAfter('/')
        return listOf(VideoStream(playerUrl.trim().trimEnd('/') + "/" + path, "auto", StreamType.EMBED))
    }

    companion object {
        const val ID = "kodik"
        const val DEFAULT_URL = "https://kodik-api.com"
        const val DEFAULT_PLAYER = "https://kodikplayer.com"
    }
}
