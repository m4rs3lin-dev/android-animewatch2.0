package ru.animemars.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ru.animemars.app
import ru.animemars.core.*
import ru.animemars.data.AuthException

abstract class BaseViewModel(application: Application) : AndroidViewModel(application) {
    protected val app = application.app
}

class AuthViewModel(application: Application) : BaseViewModel(application) {
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
        private set

    fun submit(register: Boolean, login: String, password: String, repeat: String) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                if (register) app.auth.register(login, password, repeat) else app.auth.login(login, password)
            } catch (e: AuthException) {
                error = e.message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Ошибка: ${e.message}"
            } finally {
                busy = false
            }
        }
    }
}

data class ListState(
    val items: List<Title> = emptyList(),
    val errors: List<String> = emptyList(),
    val loading: Boolean = false,
    val canLoadMore: Boolean = false,
)

/** Общая логика постраничных списков: новинки, каталог и поиск. */
abstract class ListViewModel(application: Application) : BaseViewModel(application) {
    var state by mutableStateOf(ListState())
        protected set
    private var job: Job? = null
    private var page = 1

    protected abstract suspend fun fetch(page: Int): SourceResult<Title>
    protected open val paged = true

    fun reload(debounce: Long = 0) {
        page = 1
        run(debounce, append = false)
    }

    fun loadMore() {
        if (state.loading || !state.canLoadMore) return
        page++
        run(0, append = true)
    }

    fun clear() {
        job?.cancel()
        state = ListState()
    }

    private fun run(debounce: Long, append: Boolean) {
        job?.cancel()
        state = if (append) state.copy(loading = true) else ListState(loading = true)
        job = viewModelScope.launch {
            delay(debounce)
            val result = fetch(page)
            val old = if (append) state.items else emptyList()
            val keys = old.map { it.key }.toSet()
            val fresh = result.items.filter { it.key !in keys }
            state = ListState(old + fresh, result.errors, false, paged && fresh.isNotEmpty())
        }
    }
}

class HomeViewModel(application: Application) : ListViewModel(application) {
    override suspend fun fetch(page: Int) = app.aggregator.latest(page)

    init {
        viewModelScope.launch { app.prefs.sources.collect { reload() } }
    }
}

class CatalogViewModel(application: Application) : ListViewModel(application) {
    var genres by mutableStateOf<List<String>>(emptyList())
        private set
    var genre by mutableStateOf<String?>(null)
        private set
    var year by mutableStateOf<Int?>(null)
        private set

    override suspend fun fetch(page: Int) = app.aggregator.catalog(CatalogFilter(genre, year), page)

    init {
        viewModelScope.launch {
            app.prefs.sources.collect {
                reload()
                genres = app.aggregator.genres()
            }
        }
    }

    fun filter(newGenre: String?, newYear: Int?) {
        genre = newGenre
        year = newYear
        reload()
    }
}

class SearchViewModel(application: Application) : ListViewModel(application) {
    var query by mutableStateOf("")
        private set
    override val paged = false
    override suspend fun fetch(page: Int) = app.aggregator.search(query.trim())

    fun onQuery(value: String) {
        query = value
        if (value.trim().length >= 2) reload(debounce = 600) else clear()
    }
}

data class DetailsState(
    val title: Title,
    val episodes: List<Episode> = emptyList(),
    val voices: List<Voice> = emptyList(),
    val voice: Voice? = null,
    val errors: List<String> = emptyList(),
    val loading: Boolean = true,
)

class DetailsViewModel(application: Application) : BaseViewModel(application) {
    var state by mutableStateOf<DetailsState?>(null)
        private set
    private var job: Job? = null

    fun open(title: Title) {
        job?.cancel()
        state = DetailsState(title)
        job = viewModelScope.launch {
            val expanded = app.aggregator.expand(title)
            val details = app.aggregator.details(expanded.items)
            val detailed = expanded.items.map { item -> details.items.firstOrNull { it.ref == item.ref } ?: item }
            // Ключ тайтла не меняется, чтобы избранное и история не «разъезжались».
            val merged = TitleMatcher.toTitle(detailed).copy(key = title.key)
            state = state?.copy(title = merged)
            val eps = app.aggregator.episodes(detailed)
            val voices = eps.items.map { it.voice }.distinctBy { it.id }.sortedBy(::priority)
            val last = app.library.titleProgress(title.key).first().firstOrNull()
            state = DetailsState(
                merged, eps.items, voices,
                voices.firstOrNull { it.id == last?.voiceId } ?: voices.firstOrNull(),
                (expanded.errors + details.errors + eps.errors).distinct(), false,
            )
        }
    }

    fun retry() = state?.let { open(it.title) }

    fun select(voice: Voice) {
        state = state?.copy(voice = voice)
    }

    fun episodesOf(voiceId: String?): List<Episode> =
        state?.episodes.orEmpty().filter { it.voice.id == voiceId }.sortedBy { it.number }

    private fun priority(v: Voice): Int {
        val n = v.name.lowercase()
        return when {
            v.type == VoiceType.SUBTITLES -> 6
            "студийная банда" in n || "studio band" in n || "studioband" in n -> 0
            "anidub" in n || "анидаб" in n -> 1
            v.id == "anilibria" -> 2
            v.id == "animevost" -> 3
            else -> 4
        }
    }
}
