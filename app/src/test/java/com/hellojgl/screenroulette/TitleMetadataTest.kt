package com.hellojgl.screenroulette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleMetadataTest {
    private val movie = Movie(1, "Example", "2024", "8.0", "", null, emptySet())

    @Test
    fun classificationsUseIndependentEvidenceAndCanOverlap() {
        val all = classifyFilm(5_000, listOf("Toronto International Film Festival"), listOf("Independent Film"))
        assertEquals(FilmClassification.entries.toSet(), all)
        assertTrue(filmMatchesClassifications(all, setOf(FilmClassification.FESTIVALS)))
        assertTrue(filmMatchesClassifications(all, emptySet()))
        assertFalse(filmMatchesClassifications(setOf(FilmClassification.BOX_OFFICE), setOf(FilmClassification.FESTIVALS)))
        assertTrue(filmMatchesClassifications(setOf(FilmClassification.BOX_OFFICE),
            setOf(FilmClassification.FESTIVALS, FilmClassification.BOX_OFFICE)))
    }

    @Test
    fun unknownMetadataCannotSatisfySpecialCollections() {
        assertTrue(classifyFilm(0, listOf("Premiere"), listOf("low budget", "film festival")).isEmpty())
    }

    @Test
    fun onlyUsCertificationRMatchesRRatedFilter() {
        assertTrue(hasUsRCertification(listOf("US" to listOf("R"))))
        assertFalse(hasUsRCertification(listOf("US" to listOf("PG-13"))))
        assertFalse(hasUsRCertification(listOf("ZA" to listOf("R"))))

        val rOnly = MovieFilters(emptySet(), false, 1990, 2026, rRatedOnly = true)
        assertTrue(movieMatchesFilters(movie.copy(isRatedR = true), rOnly))
        assertFalse(movieMatchesFilters(movie, rOnly))
    }

    @Test
    fun shareChoicesIncludeTheTitleYearAndOnlyRequestedLinks() {
        val links = TitleLinks("https://www.imdb.com/title/tt1234567/", "https://www.youtube.com/watch?v=12345678901")
        assertEquals("Example (2024)\n${links.imdb}", shareText(movie, links, ShareChoice.IMDB))
        assertEquals("Example (2024)\n${links.trailer}", shareText(movie, links, ShareChoice.TRAILER))
        assertEquals("Example (2024)\n${links.imdb}\n${links.trailer}", shareText(movie, links, ShareChoice.BOTH))
        assertNull(shareText(movie, links.copy(trailer = null), ShareChoice.BOTH))
        assertEquals("N/A", ratingOutOfTen("N/A"))
        assertEquals("8.0/10", ratingOutOfTen("8.0"))
    }
}
