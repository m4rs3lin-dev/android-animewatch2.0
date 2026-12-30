import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import ru.animemars.core.*
import ru.animemars.source.anilibria.AniLibriaSource
import ru.animemars.source.animevost.AnimeVostSource

/** Запуск на живых API: LIVE=1 gradle :source-anilibria:test */
class LiveTest {
    @Test
    fun sources() = runBlocking {
        assumeTrue(System.getenv("LIVE") == "1")
        for (s in listOf(AniLibriaSource(), AnimeVostSource())) {
            val latest = s.getLatest(1)
            val found = s.search("Наруто")
            val genres = s.getGenres()
            val catalog = s.getCatalog(CatalogFilter(genre = "Комедия"), 1)
            val details = s.getDetails(latest.first().ref.id)
            val eps = s.getEpisodes(latest.first().ref.id)
            val streams = s.getStreams(eps.first())
            println("${s.id}: latest=${latest.size} search=${found.map { it.title }} genres=${genres.size} catalog=${catalog.size}")
            println("  ${details.title} / ${details.originalTitle} ${details.year} ${details.poster} eps=${eps.size} ${streams.map { it.quality + " " + it.url.take(60) }}")
            assertTrue(streams.isNotEmpty())
        }
        val agg = Aggregator { listOf(AniLibriaSource(), AnimeVostSource()) }
        val r = agg.search("Наруто")
        println(r.items.map { it.title to it.items.size })
        println("errors ${r.errors}")
    }
}
