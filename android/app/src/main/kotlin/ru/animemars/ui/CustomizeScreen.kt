package ru.animemars.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.animemars.R
import ru.animemars.app
import ru.animemars.player.SeekBar
import ru.animemars.player.TransportButtons
import ru.animemars.theme.*
import java.io.File

private val icons = listOf(
    Triple("IconMars", R.drawable.ic_fg_mars, R.color.bg_mars),
    Triple("IconViolet", R.drawable.ic_fg_violet, R.color.bg_violet),
    Triple("IconDark", R.drawable.ic_fg_dark, R.color.bg_dark),
    Triple("IconSakura", R.drawable.ic_fg_sakura, R.color.bg_sakura),
)

/** Включает один activity-alias и выключает остальные. */
private fun applyIcon(context: Context, name: String) {
    val pm = context.packageManager
    val selected = icons.firstOrNull { it.first == name }?.first ?: "IconMars"
    // Сначала включаем новый значок, чтобы приложение не осталось без него.
    icons.map { it.first }.sortedByDescending { it == selected }.forEach { alias ->
        pm.setComponentEnabledSetting(
            ComponentName(context.packageName, "ru.animemars.$alias"),
            if (alias == selected) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
}

/** Копирует выбранную картинку внутрь приложения. Имя уникально, чтобы предпросмотр обновлялся. */
private fun copyImage(context: Context, uri: Uri, prefix: String): String? = runCatching {
    val target = File(context.filesDir, "${prefix}_${System.currentTimeMillis()}")
    context.contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use(input::copyTo) }
    context.filesDir.listFiles { f -> f.name.startsWith("${prefix}_") && f != target }?.forEach { it.delete() }
    target.absolutePath
}.getOrNull()

@Composable
fun CustomizeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    val config by app.prefs.theme.collectAsStateWithLifecycle(LocalUi.current.config)

    fun update(block: (ThemeConfig) -> ThemeConfig) {
        scope.launch { app.prefs.setTheme(block(app.prefs.theme.first())) }
    }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    fun pick(prefix: String, uri: Uri?, apply: (ThemeConfig, String) -> ThemeConfig) {
        if (uri == null) return
        scope.launch {
            val path = withContext(Dispatchers.IO) { copyImage(context, uri, prefix) }
            if (path == null) toast("Не удалось открыть изображение") else update { apply(it, path) }
        }
    }

    val imageRequest = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val pickBackground = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        pick("background", uri) { c, path -> c.copy(background = "image", imagePath = path) }
    }
    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        pick("logo", uri) { c, path -> c.copy(logoPath = path) }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(config.toJson().toByteArray()) }
        }.onSuccess { toast("Тема сохранена") }.onFailure { toast("Ошибка сохранения") }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            ThemeConfig.parse(context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
        }.onSuccess { theme ->
            update { theme }
            applyIcon(context, theme.icon)
            toast("Тема загружена")
        }.onFailure { toast("Это не файл темы AnimeMars") }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
            Text("Оформление", style = MaterialTheme.typography.titleLarge)
        }
        Preview(config)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Section("Готовые темы") {
                Choices(ThemeConfig.presets.map { it.first to it.first }, "") { name ->
                    update { old ->
                        ThemeConfig.presets.first { it.first == name }.second.copy(logoPath = old.logoPath, icon = old.icon)
                    }
                }
            }
            Section("Тема") {
                Choices(listOf("dark" to "Тёмная", "light" to "Светлая", "system" to "Как в системе"), config.mode) { m ->
                    update { it.copy(mode = m) }
                }
            }
            val dark = LocalUi.current.dark
            val palette = if (dark) config.dark else config.light
            fun paint(block: (Palette) -> Palette) = update {
                if (dark) it.copy(dark = block(it.dark)) else it.copy(light = block(it.light))
            }
            Section("Цвета (${if (dark) "тёмная" else "светлая"} тема)") {
                ColorRow("Кнопки и акцент", palette.primary) { v -> paint { it.copy(primary = v) } }
                ColorRow("Текст на кнопках", palette.buttonText) { v -> paint { it.copy(buttonText = v) } }
                ColorRow("Дополнительный", palette.accent) { v -> paint { it.copy(accent = v) } }
                ColorRow("Фон", palette.background) { v -> paint { it.copy(background = v) } }
                ColorRow("Второй цвет градиента", palette.gradientEnd) { v -> paint { it.copy(gradientEnd = v) } }
                ColorRow("Нижняя панель", palette.navBar) { v -> paint { it.copy(navBar = v) } }
                ColorRow("Карточки и поля", palette.card) { v -> paint { it.copy(card = v) } }
                ColorRow("Основной текст", palette.text) { v -> paint { it.copy(text = v) } }
                ColorRow("Второстепенный текст", palette.textSecondary) { v -> paint { it.copy(textSecondary = v) } }
            }
            Section("Фон") {
                Choices(listOf("color" to "Цвет", "gradient" to "Градиент", "image" to "Изображение"), config.background) { b ->
                    if (b == "image" && config.imagePath == null) pickBackground.launch(imageRequest)
                    else update { it.copy(background = b) }
                }
                if (config.background == "image") {
                    OutlinedButton({ pickBackground.launch(imageRequest) }) { Text("Выбрать другое изображение") }
                    Range("Затемнение", config.dim, 0f..0.9f) { v -> update { it.copy(dim = v) } }
                    Range("Размытие", config.blur, 0f..25f) { v -> update { it.copy(blur = v) } }
                }
            }
            Section("Формы и шрифт") {
                Choices(listOf("rounded" to "Скруглённые", "cut" to "Срезанные"), config.shape) { s ->
                    update { it.copy(shape = s) }
                }
                Range("Скругление", config.corner.toFloat(), 0f..28f) { v -> update { it.copy(corner = v.toInt()) } }
                Range("Непрозрачность кнопок", config.buttonAlpha, 0.3f..1f) { v -> update { it.copy(buttonAlpha = v) } }
                Range("Непрозрачность карточек", config.cardAlpha, 0.2f..1f) { v -> update { it.copy(cardAlpha = v) } }
                Choices(
                    listOf("default" to "Обычный", "serif" to "С засечками", "mono" to "Моно", "cursive" to "Рукописный"),
                    config.font,
                ) { f -> update { it.copy(font = f) } }
            }
            Section("Логотип внутри приложения") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ pickLogo.launch(imageRequest) }) { Text("Выбрать") }
                    TextButton({ update { it.copy(logoPath = null) } }) { Text("Стандартный") }
                }
            }
            Section("Значок на рабочем столе") {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    icons.forEach { (name, foreground, color) ->
                        Box(
                            Modifier.size(64.dp).clip(CircleShape)
                                .background(androidx.compose.ui.res.colorResource(color))
                                .border(
                                    if (config.icon == name) 3.dp else 0.dp,
                                    if (config.icon == name) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    CircleShape,
                                )
                                .clickable {
                                    applyIcon(context, name)
                                    update { it.copy(icon = name) }
                                    toast("Значок изменится через несколько секунд")
                                }
                        ) { Image(painterResource(foreground), name, Modifier.fillMaxSize()) }
                    }
                }
            }
            Section("Плеер") {
                val p = config.player
                fun player(block: (PlayerStyle) -> PlayerStyle) = update { it.copy(player = block(it.player)) }
                ColorRow("Цвет кнопок", p.buttonColor) { v -> player { it.copy(buttonColor = v) } }
                ColorRow("Цвет прогресса", p.progressColor) { v -> player { it.copy(progressColor = v) } }
                Range("Размер кнопок", p.buttonSize.toFloat(), 36f..72f) { v -> player { it.copy(buttonSize = v.toInt()) } }
                Text("Расположение кнопок")
                Choices(listOf("center" to "По центру", "bottom" to "Внизу"), p.layout) { v -> player { it.copy(layout = v) } }
                Text("Шаг перемотки, секунд")
                Choices(listOf("5", "10", "15", "30", "60").map { it to it }, p.seekStep.toString()) { v ->
                    player { it.copy(seekStep = v.toInt()) }
                }
                Text("Полоса прогресса")
                Choices(
                    listOf("thin" to "Тонкая", "thick" to "Толстая", "segments" to "Сегменты", "wave" to "Волна"),
                    p.progressStyle,
                ) { v -> player { it.copy(progressStyle = v) } }
            }
            Section("Файл темы") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ export.launch("animemars-theme.json") }) { Text("Экспорт") }
                    OutlinedButton({ import.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }) {
                        Text("Импорт")
                    }
                }
                TextButton({
                    update { ThemeConfig() }
                    applyIcon(context, "IconMars")
                }) { Text("Сбросить к стандартной") }
            }
        }
    }
}

@Composable
private fun Preview(config: ThemeConfig) {
    AppBackground(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(LocalUi.current.shape)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Logo(28)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppCard(Modifier.weight(1f)) {
                    Column(Modifier.padding(10.dp)) {
                        Text("Карточка тайтла")
                        Text(
                            "2026 · Выходит", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                AppButton("Смотреть") {}
            }
            Column(Modifier.fillMaxWidth().background(Color.Black).padding(horizontal = 8.dp, vertical = 4.dp)) {
                val style = config.player.copy(buttonSize = config.player.buttonSize * 3 / 4)
                TransportButtons(style, false, true, true, modifier = Modifier.align(Alignment.CenterHorizontally))
                SeekBar(0.4f, config.player)
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Choices(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> FilterChip(value == selected, { onSelect(value) }, label = { Text(label) }) }
    }
}

/** Значение применяется после отпускания ползунка, чтобы не писать настройки на каждый пиксель. */
@Composable
private fun Range(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onDone: (Float) -> Unit) {
    var current by remember(value) { mutableFloatStateOf(value) }
    val shown = if (range.endInclusive <= 1f) "${(current * 100).toInt()}%" else current.toInt().toString()
    Column {
        Text("$label: $shown", style = MaterialTheme.typography.bodySmall)
        Slider(current, { current = it }, valueRange = range, onValueChangeFinished = { onDone(current) })
    }
}

private fun toHex(color: Color) = "#%06X".format(color.toArgb() and 0xFFFFFF)

@Composable
private fun ColorRow(label: String, hex: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Box(Modifier.size(28.dp).background(hexColor(hex), CircleShape).border(1.dp, Color.Gray, CircleShape))
    }
    if (open) ColorDialog(label, hex, { open = false }) { onChange(it); open = false }
}

@Composable
private fun ColorDialog(label: String, initial: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val valid = Regex("^#[0-9a-fA-F]{6}$").matches(text)
    val color = if (valid) hexColor(text) else hexColor(initial)
    val hsv = remember(color) { FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var brightness by remember { mutableFloatStateOf(hsv[2]) }
    fun sync() {
        text = toHex(Color.hsv(hue.coerceIn(0f, 360f), saturation, brightness))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(44.dp).background(color))
                Text("Оттенок")
                Slider(hue, { hue = it; sync() }, valueRange = 0f..360f)
                Text("Насыщенность")
                Slider(saturation, { saturation = it; sync() })
                Text("Яркость")
                Slider(brightness, { brightness = it; sync() })
                OutlinedTextField(text, { text = it.trim() }, label = { Text("HEX") }, singleLine = true, isError = !valid)
            }
        },
        confirmButton = { TextButton({ onPick(text.uppercase()) }, enabled = valid) { Text("Применить") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } },
    )
}
