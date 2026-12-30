package ru.animemars.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun hexColor(hex: String, fallback: Color = Color.Magenta): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex.trim())) }.getOrDefault(fallback)

data class Ui(val config: ThemeConfig, val palette: Palette, val shape: Shape, val dark: Boolean)

val LocalUi = staticCompositionLocalOf { Ui(ThemeConfig(), MarsDark, RoundedCornerShape(14.dp), true) }

private fun Typography.withFont(f: FontFamily) = Typography(
    displayLarge.copy(fontFamily = f), displayMedium.copy(fontFamily = f), displaySmall.copy(fontFamily = f),
    headlineLarge.copy(fontFamily = f), headlineMedium.copy(fontFamily = f), headlineSmall.copy(fontFamily = f),
    titleLarge.copy(fontFamily = f), titleMedium.copy(fontFamily = f), titleSmall.copy(fontFamily = f),
    bodyLarge.copy(fontFamily = f), bodyMedium.copy(fontFamily = f), bodySmall.copy(fontFamily = f),
    labelLarge.copy(fontFamily = f), labelMedium.copy(fontFamily = f), labelSmall.copy(fontFamily = f),
)

@Composable
fun AppTheme(config: ThemeConfig, content: @Composable () -> Unit) {
    val dark = when (config.mode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }
    val p = if (dark) config.dark else config.light
    val bg = hexColor(p.background)
    val card = hexColor(p.card)
    val text = hexColor(p.text)
    val secondary = hexColor(p.textSecondary)
    val primary = hexColor(p.primary)
    val accent = hexColor(p.accent)
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = primary, onPrimary = hexColor(p.buttonText),
        secondary = accent, tertiary = accent,
        secondaryContainer = primary.copy(alpha = 0.3f), onSecondaryContainer = text,
        background = bg, onBackground = text,
        surface = card, onSurface = text,
        surfaceVariant = card, onSurfaceVariant = secondary,
        surfaceContainer = hexColor(p.navBar), surfaceContainerHigh = card,
        surfaceContainerHighest = card, surfaceContainerLow = card,
        outline = secondary.copy(alpha = 0.6f),
    )
    val corner = config.corner.dp
    val shape: Shape = if (config.shape == "cut") CutCornerShape(corner) else RoundedCornerShape(corner)
    val font = when (config.font) {
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        "cursive" -> FontFamily.Cursive
        else -> FontFamily.Default
    }
    CompositionLocalProvider(LocalUi provides Ui(config, p, shape, dark)) {
        MaterialTheme(colorScheme = scheme, typography = Typography().withFont(font), content = content)
    }
}

/** Простое размытие на уменьшенной копии — работает на всех версиях Android. */
private fun boxBlur(src: Bitmap, radius: Int): Bitmap {
    val w = src.width
    val h = src.height
    var from = IntArray(w * h).also { src.getPixels(it, 0, w, 0, 0, w, h) }
    var to = IntArray(w * h)
    repeat(4) { pass ->
        val horizontal = pass % 2 == 0
        for (y in 0 until h) for (x in 0 until w) {
            var r = 0
            var g = 0
            var b = 0
            var n = 0
            var k = -radius
            while (k <= radius) {
                val xx = if (horizontal) (x + k).coerceIn(0, w - 1) else x
                val yy = if (horizontal) y else (y + k).coerceIn(0, h - 1)
                val c = from[yy * w + xx]
                r += c shr 16 and 255
                g += c shr 8 and 255
                b += c and 255
                n++
                k++
            }
            to[y * w + x] = (255 shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
        from = to.also { to = from }
    }
    return Bitmap.createBitmap(from, w, h, Bitmap.Config.ARGB_8888)
}

fun loadImage(path: String, maxSide: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val ui = LocalUi.current
    val c = ui.config
    val bg = hexColor(ui.palette.background)
    val image by produceState<Bitmap?>(null, c.background, c.imagePath, c.blur) {
        value = if (c.background != "image" || c.imagePath == null) null else withContext(Dispatchers.Default) {
            val radius = c.blur.toInt()
            if (radius == 0) loadImage(c.imagePath, 1600)
            else loadImage(c.imagePath, 320)?.let { boxBlur(it, (radius / 2).coerceAtLeast(1)) }
        }
    }
    Box(modifier.background(bg)) {
        if (c.background == "gradient") {
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(bg, hexColor(ui.palette.gradientEnd)))))
        }
        image?.let {
            Image(
                it.asImageBitmap(), null, Modifier.matchParentSize(),
                contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
            )
            Box(Modifier.matchParentSize().background((if (ui.dark) Color.Black else Color.White).copy(alpha = c.dim)))
        }
        CompositionLocalProvider(LocalContentColor provides hexColor(ui.palette.text)) { content() }
    }
}

@Composable
fun AppButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val ui = LocalUi.current
    Button(
        onClick, modifier, enabled = enabled, shape = ui.shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = ui.config.buttonAlpha),
        ),
    ) { Text(text) }
}

@Composable
fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val ui = LocalUi.current
    val colors = CardDefaults.cardColors(
        containerColor = hexColor(ui.palette.card).copy(alpha = ui.config.cardAlpha),
        contentColor = hexColor(ui.palette.text),
    )
    if (onClick != null) Card(onClick, modifier, shape = ui.shape, colors = colors, content = content)
    else Card(modifier, shape = ui.shape, colors = colors, content = content)
}
