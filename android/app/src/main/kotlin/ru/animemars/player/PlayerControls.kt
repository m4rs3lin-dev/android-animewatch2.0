package ru.animemars.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import ru.animemars.theme.PlayerStyle
import ru.animemars.theme.hexColor

@Composable
fun TransportButtons(
    style: PlayerStyle,
    playing: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit = {},
    onBack: () -> Unit = {},
    onToggle: () -> Unit = {},
    onForward: () -> Unit = {},
    onNext: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val color = hexColor(style.buttonColor, Color.White)
    val size = style.buttonSize

    @Composable
    fun button(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, big: Boolean, enabled: Boolean, onClick: () -> Unit) {
        val box = if (big) size + 12 else size
        IconButton(
            onClick, Modifier.size(box.dp).background(Color.Black.copy(alpha = 0.4f), CircleShape), enabled = enabled,
        ) {
            Icon(icon, label, Modifier.size((box * 0.6f).dp), tint = if (enabled) color else color.copy(alpha = 0.3f))
        }
    }

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        button(Icons.Default.SkipPrevious, "Предыдущая серия", false, hasPrevious, onPrevious)
        button(Icons.Default.FastRewind, "Назад на ${style.seekStep} с", false, true, onBack)
        button(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Пауза/пуск", true, true, onToggle)
        button(Icons.Default.FastForward, "Вперёд на ${style.seekStep} с", false, true, onForward)
        button(Icons.Default.SkipNext, "Следующая серия", false, hasNext, onNext)
    }
}

/** Полоса прогресса в четырёх стилях: thin, thick, segments, wave. */
@Composable
fun SeekBar(fraction: Float, style: PlayerStyle, modifier: Modifier = Modifier, onSeek: (Float) -> Unit = {}) {
    val color = hexColor(style.progressColor)
    var drag by remember { mutableStateOf<Float?>(null) }
    val seek by rememberUpdatedState(onSeek)
    Canvas(
        modifier.fillMaxWidth().height(32.dp)
            .pointerInput(Unit) {
                detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { drag?.let(seek); drag = null },
                    onDragCancel = { drag = null },
                ) { change, _ -> drag = (change.position.x / size.width).coerceIn(0f, 1f) }
            }
    ) {
        val f = (drag ?: fraction).coerceIn(0f, 1f)
        val y = size.height / 2
        val x = size.width * f
        val back = Color.White.copy(alpha = 0.3f)
        when (style.progressStyle) {
            "thick" -> {
                val h = 12.dp.toPx()
                val r = CornerRadius(h / 2)
                drawRoundRect(back, Offset(0f, y - h / 2), Size(size.width, h), r)
                drawRoundRect(color, Offset(0f, y - h / 2), Size(x, h), r)
            }
            "segments" -> {
                val count = 40
                val step = size.width / count
                repeat(count) { i ->
                    drawRect(
                        if ((i + 0.5f) / count <= f) color else back,
                        Offset(i * step, y - 4.dp.toPx()), Size(step - 2.dp.toPx(), 8.dp.toPx()),
                    )
                }
            }
            "wave" -> {
                val path = Path().apply {
                    moveTo(0f, y)
                    var px = 0f
                    while (px < x) {
                        lineTo(px, y + kotlin.math.sin(px / 8.dp.toPx() * 1.6f) * 4.dp.toPx())
                        px += 3f
                    }
                }
                drawLine(back, Offset(x, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round)
                drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(color, 7.dp.toPx(), Offset(x, y))
            }
            else -> {
                drawLine(back, Offset(0f, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round)
                drawLine(color, Offset(0f, y), Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
                drawCircle(color, 7.dp.toPx(), Offset(x, y))
            }
        }
    }
}
