package ru.animemars.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import ru.animemars.core.Title
import ru.animemars.theme.AppButton
import ru.animemars.theme.AppCard
import ru.animemars.theme.LocalUi
import java.io.File

@Composable
fun Logo(size: Int = 36) {
    val path = LocalUi.current.config.logoPath
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (path != null && File(path).exists()) {
            AsyncImage(File(path), "Логотип", Modifier.size(size.dp).clip(LocalUi.current.shape), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Default.PlayCircle, null, Modifier.size(size.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(10.dp))
        Text("AnimeMars", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Poster(url: String?, modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        AsyncImage(url, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
fun TitleCard(title: String, poster: String?, caption: String, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Poster(poster, Modifier.fillMaxWidth().aspectRatio(0.7f))
        Column(Modifier.padding(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                caption, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun Errors(errors: List<String>, onRetry: (() -> Unit)? = null) {
    if (errors.isEmpty()) return
    AppCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.padding(12.dp)) {
            errors.forEach { Text("⚠ $it", style = MaterialTheme.typography.bodySmall) }
            if (onRetry != null) TextButton(onRetry) { Text("Повторить") }
        }
    }
}

@Composable
fun Message(text: String) {
    Text(
        text, Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun TitleGrid(
    state: ListState,
    onOpen: (Title) -> Unit,
    onRetry: () -> Unit,
    onMore: () -> Unit,
    empty: String = "Ничего не найдено",
    header: @Composable () -> Unit = {},
) {
    LazyVerticalGrid(
        GridCells.Adaptive(108.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                header()
                Errors(state.errors, onRetry)
            }
        }
        items(state.items, key = { it.key + it.items.first().ref }) { t ->
            val sources = t.items.map { it.ref.sourceId }.distinct().size
            val caption = listOfNotNull(t.year?.toString(), if (sources > 1) "$sources ист." else null).joinToString(" · ")
            TitleCard(t.title, t.poster, caption) { onOpen(t) }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                when {
                    state.loading -> CircularProgressIndicator()
                    state.canLoadMore -> AppButton("Показать ещё", onClick = onMore)
                    state.items.isEmpty() -> Message(empty)
                }
            }
        }
    }
}
