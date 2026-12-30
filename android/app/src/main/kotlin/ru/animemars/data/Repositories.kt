package ru.animemars.data

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import ru.animemars.core.*
import ru.animemars.source.anilibria.AniLibriaSource
import ru.animemars.source.animevost.AnimeVostSource
import ru.animemars.source.kodik.KodikSource
import ru.animemars.theme.ThemeConfig
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val Context.dataStore by preferencesDataStore("settings")

data class SourceConfig(
    val aniLibria: Boolean = true,
    val animeVost: Boolean = true,
    val kodik: Boolean = true,
    val aniLibriaUrl: String = AniLibriaSource.DEFAULT_URL,
    val animeVostUrl: String = AnimeVostSource.DEFAULT_URL,
    val kodikUrl: String = KodikSource.DEFAULT_URL,
    val kodikPlayer: String = KodikSource.DEFAULT_PLAYER,
    val kodikToken: String = "",
)

class Prefs(private val context: Context) {
    private val userKey = longPreferencesKey("user")
    private val themeKey = stringPreferencesKey("theme")
    private val aniOn = booleanPreferencesKey("aniOn")
    private val vostOn = booleanPreferencesKey("vostOn")
    private val kodikOn = booleanPreferencesKey("kodikOn")
    private val aniUrl = stringPreferencesKey("aniUrl")
    private val vostUrl = stringPreferencesKey("vostUrl")
    private val kodikUrl = stringPreferencesKey("kodikUrl")
    private val kodikPlayer = stringPreferencesKey("kodikPlayer")
    private val kodikToken = stringPreferencesKey("kodikToken")

    /** -1 — пользователь не вошёл. */
    val userId: Flow<Long> = context.dataStore.data.map { it[userKey] ?: -1L }.distinctUntilChanged()

    suspend fun setUser(id: Long) {
        context.dataStore.edit { it[userKey] = id }
    }

    val theme: Flow<ThemeConfig> =
        context.dataStore.data.map { it[themeKey] }.distinctUntilChanged().map { ThemeConfig.parseOrDefault(it) }

    suspend fun setTheme(theme: ThemeConfig) {
        context.dataStore.edit { it[themeKey] = theme.toJson() }
    }

    val sources: Flow<SourceConfig> = context.dataStore.data.map {
        val d = SourceConfig()
        SourceConfig(
            it[aniOn] ?: true, it[vostOn] ?: true, it[kodikOn] ?: true,
            it[aniUrl] ?: d.aniLibriaUrl, it[vostUrl] ?: d.animeVostUrl,
            it[kodikUrl] ?: d.kodikUrl, it[kodikPlayer] ?: d.kodikPlayer,
            it[kodikToken] ?: "",
        )
    }.distinctUntilChanged()

    suspend fun setSources(c: SourceConfig) {
        val d = SourceConfig()
        context.dataStore.edit {
            it[aniOn] = c.aniLibria
            it[vostOn] = c.animeVost
            it[kodikOn] = c.kodik
            it[aniUrl] = c.aniLibriaUrl.trim().ifBlank { d.aniLibriaUrl }
            it[vostUrl] = c.animeVostUrl.trim().ifBlank { d.animeVostUrl }
            it[kodikUrl] = c.kodikUrl.trim().ifBlank { d.kodikUrl }
            it[kodikPlayer] = c.kodikPlayer.trim().ifBlank { d.kodikPlayer }
            it[kodikToken] = c.kodikToken.trim()
        }
    }
}

class SourceRegistry(private val prefs: Prefs) {
    private var cached: Pair<SourceConfig, List<AnimeSource>>? = null

    suspend fun sources(): List<AnimeSource> {
        val c = prefs.sources.first()
        cached?.let { if (it.first == c) return it.second }
        val list = buildList {
            if (c.aniLibria) add(AniLibriaSource(c.aniLibriaUrl))
            if (c.animeVost) add(AnimeVostSource(c.animeVostUrl))
            // Без токена Kodik не участвует в общих списках, чтобы не показывать постоянную ошибку.
            if (c.kodik && c.kodikToken.isNotBlank()) add(KodikSource(c.kodikToken, c.kodikUrl, c.kodikPlayer))
        }
        cached = c to list
        return list
    }
}

class AuthException(message: String) : Exception(message)

/** Локальные аккаунты: пароль хранится только как PBKDF2-хеш с солью. */
class AuthRepository(private val users: UserDao, private val prefs: Prefs) {
    private fun hash(password: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, 120_000, 256)).encoded

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    suspend fun register(login: String, password: String, repeat: String) = withContext(Dispatchers.IO) {
        val name = login.trim().lowercase()
        if (name.length < 3) throw AuthException("Логин — минимум 3 символа")
        if (password.length < 6) throw AuthException("Пароль — минимум 6 символов")
        if (password != repeat) throw AuthException("Пароли не совпадают")
        if (users.byLogin(name) != null) throw AuthException("Такой логин уже занят")
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.setUser(users.insert(User(login = name, salt = encode(salt), hash = encode(hash(password, salt)))))
    }

    suspend fun login(login: String, password: String) = withContext(Dispatchers.IO) {
        val user = users.byLogin(login.trim().lowercase())
        val ok = user != null && MessageDigest.isEqual(
            hash(password, Base64.decode(user.salt, Base64.NO_WRAP)),
            Base64.decode(user.hash, Base64.NO_WRAP),
        )
        if (!ok) throw AuthException("Неверный логин или пароль")
        prefs.setUser(user!!.id)
    }

    suspend fun logout() = prefs.setUser(-1)

    suspend fun name(id: Long): String = users.byId(id)?.login.orEmpty()
}

/** Сериализация ссылок тайтла для избранного и истории. */
object Refs {
    fun encode(items: List<Anime>): String = buildJsonArray {
        items.forEach { a ->
            addJsonObject {
                put("s", a.ref.sourceId)
                put("i", a.ref.id)
                put("t", a.title)
                put("o", a.originalTitle)
                put("y", a.year)
                put("p", a.poster)
                put("k", a.shikimoriId)
            }
        }
    }.toString()

    fun decode(json: String): List<Anime> = runCatching {
        Json.parseToJsonElement(json).arr.map {
            Anime(
                SourceRef(it["s"].str!!, it["i"].str!!), it["t"].str.orEmpty(), it["o"].str,
                it["y"].int, it["p"].str, shikimoriId = it["k"].str,
            )
        }
    }.getOrDefault(emptyList())
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryRepository(private val dao: LibraryDao, private val prefs: Prefs) {
    private suspend fun user() = prefs.userId.first()

    val favorites: Flow<List<Favorite>> = prefs.userId.flatMapLatest { dao.favorites(it) }
    val history: Flow<List<Progress>> = prefs.userId.flatMapLatest { dao.history(it) }
    fun titleProgress(key: String): Flow<List<Progress>> = prefs.userId.flatMapLatest { dao.titleProgress(it, key) }

    suspend fun setFavorite(title: Title, on: Boolean) {
        if (on) dao.addFavorite(
            Favorite(user(), title.key, title.title, title.poster, Refs.encode(title.items), System.currentTimeMillis())
        ) else dao.removeFavorite(user(), title.key)
    }

    suspend fun position(key: String, episode: Double): Progress? = dao.progress(user(), key, episode)

    suspend fun save(title: Title, episode: Episode, positionMs: Long, durationMs: Long) {
        dao.save(
            Progress(
                user(), title.key, episode.number, episode.voice.id, episode.voice.name, title.title,
                title.poster, Refs.encode(title.items), positionMs, durationMs, System.currentTimeMillis(),
            )
        )
    }

    suspend fun clearHistory() = dao.clearHistory(user())
}
