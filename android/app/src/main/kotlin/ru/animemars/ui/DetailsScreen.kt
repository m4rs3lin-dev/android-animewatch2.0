package ru.animemars.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.animemars.app
import ru.animemars.core.Episode
import ru.animemars.core.Title
import ru.animemars.player.KodikActivity
import ru.animemars.player.PlaybackSession
import ru.animemars.player.PlayerActivity
import ru.animemars.theme.AppButton
import ru.animemars.theme.AppCard
import ru.animemars.theme.LocalUi

fun startPlayback(context: Context, title: Title, episodes: List<Episode>, index: Int) {
    PlaybackSession.start(title, episodes, index)
    val target = if (episodes[index].sourceId == "kodik") KodikActivity::class.java else PlayerActivity::class.java
    context.startActivity(Intent(context, target))
}

@Composable
fun DetailsScreen(vm: DetailsViewModel, onBack: () -> Unit) {
    val state = vm.state ?: return
    val title = state.title
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    val favorites by app.library.favorites.collectAsStateWithLifecycle(emptyList())
    val progress by remember(title.key) { app.library.titleProgress(title.key) }.collectAsStateWithLifecycle(emptyList())
    val favorite = favorites.any { it.titleKey == title.key }
    val episodes = remember(state.episodes, state.voice) { vm.episodesOf(state.voice?.id) }
    var expanded by remember(title.key) { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize().systemBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                Spacer(Modifier.weight(1f))
                IconButton({ scope.launch { app.library.setFavorite(title, !favorite) } }) {
                    Icon(
                        if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        if (favorite) "Убрать из избранного" else "В избранное",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Poster(title.poster, Modifier.width(130.dp).aspectRatio(0.7f).clip(LocalUi.current.shape))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    title.originalTitle?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Text(listOfNotNull(title.year?.toString(), title.status).joinToString(" · "))
                    Text(
                        title.genres.joinToString(", "), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }
        title.description?.let { text ->
            item {
                Text(
                    text, Modifier.animateContentSize().clickable { expanded = !expanded },
                    maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item { Errors(state.errors) { vm.retry() } }
        if (state.loading) {
            item { Box(Modifier.fillMaxWidth(), Alignment.Center) { CircularProgressIndicator() } }
        } else if (state.voices.isEmpty()) {
            item { Message("Серии не найдены") }
        } else {
            val last = progress.firstOrNull()
            if (last != null) item {
                val voiceEpisodes = vm.episodesOf(last.voiceId)
                val index = voiceEpisodes.indexOfFirst { it.number == last.episode }
                if (index >= 0) {
                    // Если серия досмотрена — предлагаем следующую.
                    val finished = last.durationMs > 0 && last.positionMs > last.durationMs * 0.93
                    val next = if (finished && index + 1 < voiceEpisodes.size) index + 1 else index
                    AppButton(
                        "Продолжить: серия ${voiceEpisodes[next].label} · ${last.voiceName}" +
                            if (!finished && last.positionMs > 0) " с ${formatTime(last.positionMs)}" else "",
                        Modifier.fillMaxWidth(),
                    ) { startPlayback(context, title, voiceEpisodes, next) }
                }
            }
            item {
                Text("Озвучка и субтитры", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.voices.forEach { v ->
                        FilterChip(state.voice?.id == v.id, { vm.select(v) }, label = { Text(v.name) })
                    }
                }
                if (title.items.none { it.ref.sourceId == "kodik" }) {
                    Text(
                        "Студийная Банда, AniDUB и субтитры доступны через Kodik: добавьте свой токен в настройках " +
                            "(если токен уже есть — у Kodik этого тайтла не нашлось).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(episodes.size) { index ->
                val e = episodes[index]
                val seen = progress.firstOrNull { it.episode == e.number }
                AppCard(Modifier.fillMaxWidth(), onClick = { startPlayback(context, title, episodes, index) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Серия ${e.label}")
                            e.name?.takeIf { it != "${e.label} серия" }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall)
                            }
                            if (seen != null && seen.durationMs > 0) {
                                LinearProgressIndicator(
                                    progress = { (seen.positionMs.toFloat() / seen.durationMs).coerceIn(0f, 1f) },
                                    Modifier.fillMaxWidth().padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
