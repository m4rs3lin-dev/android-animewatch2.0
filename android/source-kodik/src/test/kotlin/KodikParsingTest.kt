import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.animemars.source.kodik.KodikSource

/** Разбор ответа в формате из документации сообщества (без настоящего токена). */
class KodikParsingTest {
    private fun result(id: Int, name: String, type: String) =
        """{"id":"serial-$id","shikimori_id":"20","title":"Наруто","translation":{"id":$id,"title":"$name","type":"$type"},
        "seasons":{"1":{"link":"//kodikplayer.com/season/$id","episodes":{"2":"//kodikplayer.com/seria/${id}2/h/720p","1":"//kodikplayer.com/seria/${id}1/h/720p"}}}}"""

    @Test
    fun voicesAndEpisodes() = runBlocking {
        val server = MockWebServer()
        val body = """{"results":[${result(1, "Субтитры X", "subtitles")},${result(2, "AniDUB", "voice")},${result(3, "Студийная Банда", "voice")}]}"""
        server.enqueue(MockResponse().setBody(body))
        server.start()
        val source = KodikSource("test", server.url("/").toString())
        val episodes = source.getEpisodes("shiki:20")
        assertEquals(listOf("Студийная Банда", "AniDUB", "Субтитры: Субтитры X"), episodes.map { it.voice.name }.distinct())
        assertEquals(listOf(1.0, 2.0), episodes.take(2).map { it.number })
        assertEquals("https://kodikplayer.com/seria/31/h/720p", source.getStreams(episodes.first()).first().url)
        server.shutdown()
    }
}
