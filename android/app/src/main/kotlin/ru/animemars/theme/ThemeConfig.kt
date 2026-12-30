package ru.animemars.theme

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Цвета хранятся строками #RRGGBB — так их удобно править в экспортированном JSON. */
@Serializable
data class Palette(
    val primary: String,
    val buttonText: String,
    val accent: String,
    val background: String,
    val gradientEnd: String,
    val navBar: String,
    val card: String,
    val text: String,
    val textSecondary: String,
)

@Serializable
data class PlayerStyle(
    val buttonColor: String = "#FFFFFF",
    val progressColor: String = "#E2532F",
    val buttonSize: Int = 52,
    val layout: String = "center",
    val seekStep: Int = 10,
    val progressStyle: String = "thin",
)

val MarsDark = Palette("#E2532F", "#FFFFFF", "#FFB36B", "#120C0C", "#3A150E", "#1C1212", "#241818", "#F7ECE8", "#B5A19B")
val MarsLight = Palette("#C2401F", "#FFFFFF", "#9A4A12", "#FFF7F3", "#FFDCCB", "#FFEDE6", "#FFFFFF", "#241411", "#76605A")

@Serializable
data class ThemeConfig(
    val mode: String = "dark",
    val dark: Palette = MarsDark,
    val light: Palette = MarsLight,
    val background: String = "gradient",
    val imagePath: String? = null,
    val dim: Float = 0.45f,
    val blur: Float = 0f,
    val logoPath: String? = null,
    val shape: String = "rounded",
    val corner: Int = 14,
    val buttonAlpha: Float = 1f,
    val cardAlpha: Float = 0.9f,
    val font: String = "default",
    val player: PlayerStyle = PlayerStyle(),
    val icon: String = "IconMars",
) {
    fun toJson(): String = json.encodeToString(this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

        fun parse(text: String): ThemeConfig = json.decodeFromString<ThemeConfig>(text).sanitized()

        fun parseOrDefault(text: String?): ThemeConfig =
            text?.let { runCatching { parse(it) }.getOrNull() } ?: ThemeConfig()

        /** Готовые темы. */
        val presets: List<Pair<String, ThemeConfig>> = listOf(
            "Марс" to ThemeConfig(),
            "Неон" to ThemeConfig(
                dark = Palette("#8B5CF6", "#FFFFFF", "#22D3EE", "#0B0820", "#2A1460", "#140F2E", "#1B1540", "#F1EEFF", "#A49DCB"),
                shape = "cut", corner = 10, player = PlayerStyle(progressColor = "#22D3EE", progressStyle = "segments"),
            ),
            "Сакура" to ThemeConfig(
                mode = "light",
                light = Palette("#DB2777", "#FFFFFF", "#9D174D", "#FFF1F6", "#FBCFE8", "#FFE4EF", "#FFFFFF", "#3B0A21", "#8A5A6F"),
                corner = 24, player = PlayerStyle(progressColor = "#F472B6", progressStyle = "wave"),
            ),
            "Океан" to ThemeConfig(
                dark = Palette("#0EA5E9", "#00131F", "#5EEAD4", "#06141F", "#0B3A4F", "#0A1C2A", "#102636", "#E6F6FF", "#8FB0C3"),
                player = PlayerStyle(progressColor = "#38BDF8", progressStyle = "thick"),
            ),
            "AMOLED" to ThemeConfig(
                dark = Palette("#FFFFFF", "#000000", "#A3A3A3", "#000000", "#000000", "#000000", "#0D0D0D", "#F5F5F5", "#8A8A8A"),
                background = "color", cardAlpha = 1f, corner = 6,
            ),
        )
    }

    private fun sanitized() = copy(
        dim = dim.coerceIn(0f, 0.9f),
        blur = blur.coerceIn(0f, 25f),
        corner = corner.coerceIn(0, 28),
        buttonAlpha = buttonAlpha.coerceIn(0.3f, 1f),
        cardAlpha = cardAlpha.coerceIn(0.2f, 1f),
        player = player.copy(
            buttonSize = player.buttonSize.coerceIn(36, 72),
            seekStep = player.seekStep.coerceIn(5, 60),
        ),
    )
}
