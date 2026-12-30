package ru.animemars.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.animemars.app
import ru.animemars.core.Title
import ru.animemars.core.TitleMatcher
import ru.animemars.data.Refs
import ru.animemars.data.SourceConfig
import ru.animemars.theme.AppButton
import ru.animemars.theme.AppCard

private fun restore(key: String, title: String, poster: String?, refs: String): Title? {
    val items = Refs.decode(refs)
    if (items.isEmpty()) return null
    val t = TitleMatcher.toTitle(items)
    return t.copy(key = key, title = title, poster = poster ?: t.poster)
}

@Composable
fun LibraryScreen(open: (Title) -> Unit) {
    val library = LocalContext.current.app.library
    val favorites by library.favorites.collectAsStateWithLifecycle(emptyList())
    val history by library.history.collectAsStateWithLifecycle(emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Column {
        TabRow(tab, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
            Tab(tab == 0, { tab = 0 }, text = { Text("Избранное") })
            Tab(tab == 1, { tab = 1 }, text = { Text("История") })
        }
        LazyVerticalGrid(
            GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (tab == 0) {
                if (favorites.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Message("Добавляйте тайтлы в избранное значком сердца")
                }
                items(favorites, key = { it.titleKey }) { f ->
                    TitleCard(f.title, f.poster, "") { restore(f.titleKey, f.title, f.poster, f.refs)?.let(open) }
                }
            } else {
                if (history.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Message("Здесь появится история просмотра") }
                items(history, key = { it.titleKey }) { p ->
                    val number = p.episode.toString().removeSuffix(".0")
                    TitleCard(p.title, p.poster, "Серия $number · ${formatTime(p.positionMs)}") {
                        restore(p.titleKey, p.title, p.poster, p.refs)?.let(open)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(onCustomize: () -> Unit) {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    val saved by app.prefs.sources.collectAsStateWithLifecycle(null)
    val user by app.prefs.userId.collectAsStateWithLifecycle(-1L)
    var name by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(user) { name = app.auth.name(user) }
    val current = saved ?: return
    var config by remember(current) { mutableStateOf(current) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Настройки", style = MaterialTheme.typography.titleLarge)
        AppCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Аккаунт: $name", Modifier.weight(1f))
                TextButton({ scope.launch { app.auth.logout() } }) { Text("Выйти") }
            }
        }
        AppButton("Оформление: цвета, фон, значок, плеер", Modifier.fillMaxWidth(), onClick = onCustomize)

        AppCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Источники", style = MaterialTheme.typography.titleMedium)
                fun apply(c: SourceConfig) {
                    config = c
                    message = null
                }
                Toggle("AniLibria", config.aniLibria) { apply(config.copy(aniLibria = it)) }
                Field("Адрес API AniLibria", config.aniLibriaUrl) { apply(config.copy(aniLibriaUrl = it)) }
                Toggle("AnimeVost", config.animeVost) { apply(config.copy(animeVost = it)) }
                Field("Адрес API AnimeVost", config.animeVostUrl) { apply(config.copy(animeVostUrl = it)) }
                Toggle("Kodik", config.kodik) { apply(config.copy(kodik = it)) }
                Field("Ваш токен Kodik", config.kodikToken) { apply(config.copy(kodikToken = it)) }
                Field("Адрес API Kodik", config.kodikUrl) { apply(config.copy(kodikUrl = it)) }
                Field("Адрес плеера Kodik", config.kodikPlayer) { apply(config.copy(kodikPlayer = it)) }
                AppButton("Сохранить", Modifier.fillMaxWidth()) {
                    scope.launch {
                        app.prefs.setSources(config)
                        message = "Сохранено"
                    }
                }
                TextButton({ config = SourceConfig(kodikToken = config.kodikToken) }) { Text("Вернуть стандартные адреса") }
                message?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }
            }
        }
        TextButton({ scope.launch { app.library.clearHistory(); message = "История очищена" } }) {
            Text("Очистить историю просмотра")
        }
    }
}

@Composable
fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
}
