package ru.animemars

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ActivityScenario
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ru.animemars.player.PlayerActivity
import java.io.File

/** Сквозная проверка интерфейса на живых API: LIVE=1 gradle :app:testDebugUnitTest */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class SmokeTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String, activity: Activity = rule.activity) {
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File("/tmp/tc/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        rule.waitUntil(60_000) {
            Thread.sleep(100)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(200, java.util.concurrent.TimeUnit.MILLISECONDS)
            rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun fullFlow() {
        assumeTrue(System.getenv("LIVE") == "1")
        waitFor(hasText("Нет аккаунта? Зарегистрироваться"))
        shot("1_login")
        rule.onNodeWithText("Нет аккаунта? Зарегистрироваться").performClick()
        rule.onNodeWithText("Логин").performTextInput("tester")
        rule.onNodeWithText("Пароль").performTextInput("secret12")
        rule.onNodeWithText("Повторите пароль").performTextInput("secret12")
        rule.onNodeWithText("Создать аккаунт").performClick()

        waitFor(hasText("Новинки"))
        waitFor(hasText("2026", substring = true))
        shot("2_home")

        rule.onNodeWithText("Каталог", useUnmergedTree = true).performClick()
        waitFor(hasText("Жанр: все"))
        rule.onNodeWithText("Поиск", useUnmergedTree = true).performClick()
        rule.onNodeWithText("Поиск по всем источникам").performTextInput("Наруто")
        waitFor(hasText("Наруто Ураганные хроники", substring = true))
        shot("3_search")
        rule.onAllNodesWithText("Наруто Ураганные хроники", substring = true)[0].performClick()
        waitFor(hasText("Озвучка и субтитры"))
        shot("4_details")
        rule.onNodeWithContentDescription("В избранное").performClick()
        waitFor(hasContentDescription("Убрать из избранного"))

        // Плеер открываем с той же сессией, что и по нажатию на серию.
        val app = rule.activity.app
        kotlinx.coroutines.runBlocking {
            val found = app.aggregator.search("Наруто").items.first()
            val episodes = app.aggregator.episodes(found.items).items
            val voice = episodes.first().voice.id
            ru.animemars.player.PlaybackSession.start(found, episodes.filter { it.voice.id == voice }, 0)
        }
        ActivityScenario.launch<PlayerActivity>(Intent(rule.activity, PlayerActivity::class.java)).use { scenario ->
            Thread.sleep(3000)
            scenario.onActivity { shot("5_player", it) }
        }

        rule.onNodeWithContentDescription("Назад").performClick()
        rule.onNodeWithText("Моё", useUnmergedTree = true).performClick()
        waitFor(hasText("Избранное"))
        shot("6_library")
        rule.onNodeWithText("Настройки", useUnmergedTree = true).performClick()
        waitFor(hasText("Аккаунт: tester"))
        shot("7_settings")
        rule.onNodeWithText("Оформление: цвета, фон, значок, плеер").performClick()
        waitFor(hasText("Готовые темы"))
        rule.onNodeWithText("Сакура").performScrollTo().performClick()
        rule.waitForIdle()
        Thread.sleep(500)
        shot("8_customize")
        rule.onNodeWithContentDescription("IconViolet").performScrollTo().performClick()
        rule.onNodeWithText("Сбросить к стандартной").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Назад").performClick()
        rule.onNodeWithText("Выйти").performClick()
        waitFor(hasText("Нет аккаунта? Зарегистрироваться"))
    }
}
