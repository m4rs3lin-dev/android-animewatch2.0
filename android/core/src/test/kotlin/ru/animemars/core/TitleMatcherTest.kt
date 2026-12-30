package ru.animemars.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleMatcherTest {
    private fun anime(source: String, title: String, orig: String?, year: Int?) =
        Anime(SourceRef(source, title), title, orig, year)

    @Test
    fun mergesSameTitleFromDifferentSources() {
        val merged = TitleMatcher.merge(
            listOf(
                anime("a", "Наруто", "Naruto", 2002),
                anime("b", "Наруто", "NARUTO", 2002),
                anime("c", "Наруто: Ураганные хроники", "Naruto: Shippuuden", 2007),
            )
        )
        assertEquals(2, merged.size)
        assertEquals(2, merged[0].items.size)
    }

    @Test
    fun keepsSeasonsApart() {
        assertEquals(TitleMatcher.normalize("Название (второй сезон)"), TitleMatcher.normalize("Название 2 сезон"))
        val merged = TitleMatcher.merge(
            listOf(anime("a", "Title", "Title", 2020), anime("b", "Title 2nd Season", "Title Season 2", 2021))
        )
        assertEquals(2, merged.size)
    }
}
