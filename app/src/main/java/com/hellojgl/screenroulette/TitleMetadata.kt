package com.hellojgl.screenroulette

import org.json.JSONObject
import java.util.Locale

enum class FilmClassification(val label: String) {
    BOX_OFFICE("Box Office"),
    FESTIVALS("Film Festivals"),
    INDEPENDENT("Independent Cinema")
}

internal fun filmMatchesClassifications(
    actual: Set<FilmClassification>,
    selected: Set<FilmClassification>
): Boolean = selected.isEmpty() || actual.any(selected::contains)

internal fun classifyFilm(
    reportedRevenue: Long,
    premiereNotes: List<String>,
    keywords: List<String>
): Set<FilmClassification> = buildSet {
    if (reportedRevenue > 0) add(FilmClassification.BOX_OFFICE)
    val festivalName = Regex(
        """\b(film festival|sundance|berlinale|cannes|tribeca|tiff|sxsw|venice days)\b""",
        RegexOption.IGNORE_CASE
    )
    if (premiereNotes.any(festivalName::containsMatchIn)) {
        add(FilmClassification.FESTIVALS)
    }
    if (keywords.any { it.trim().lowercase(Locale.ROOT) in independentFilmKeywords }) {
        add(FilmClassification.INDEPENDENT)
    }
}

internal val independentFilmKeywords = setOf("independent film", "independent cinema", "indie film")

internal fun filmClassifications(details: JSONObject): Set<FilmClassification> {
    val releaseGroups = details.optJSONObject("release_dates")?.optJSONArray("results")
    val premiereNotes = buildList {
        for (index in 0 until (releaseGroups?.length() ?: 0)) {
            val releases = releaseGroups?.optJSONObject(index)?.optJSONArray("release_dates")
            for (releaseIndex in 0 until (releases?.length() ?: 0)) {
                val release = releases?.optJSONObject(releaseIndex) ?: continue
                if (release.optInt("type") == 1) add(release.optString("note"))
            }
        }
    }
    val keywords = details.optJSONObject("keywords")?.optJSONArray("keywords")
    val tags = (0 until (keywords?.length() ?: 0)).mapNotNull {
        keywords?.optJSONObject(it)?.optString("name")
    }
    return classifyFilm(details.optLong("revenue"), premiereNotes, tags)
}

internal fun hasUsRRating(details: JSONObject): Boolean {
    val countries = details.optJSONObject("release_dates")?.optJSONArray("results")
    val evidence = buildList {
        for (index in 0 until (countries?.length() ?: 0)) {
            val country = countries?.optJSONObject(index) ?: continue
            val releases = country.optJSONArray("release_dates")
            val certifications = (0 until (releases?.length() ?: 0)).mapNotNull { releaseIndex ->
                releases?.optJSONObject(releaseIndex)?.optString("certification")
            }
            add(country.optString("iso_3166_1") to certifications)
        }
    }
    return hasUsRCertification(evidence)
}

internal fun hasUsRCertification(countries: List<Pair<String, List<String>>>): Boolean {
    return countries.any { (country, certifications) ->
        country == "US" && certifications.any { it.trim().equals("R", ignoreCase = true) }
    }
}

internal val spinQuantities = listOf(1, 3, 5, 10)
internal const val defaultSpinQuantity = 5
internal fun validSpinQuantity(quantity: Int): Int =
    quantity.takeIf(spinQuantities::contains) ?: defaultSpinQuantity

internal data class TitleLinks(val imdb: String? = null, val trailer: String? = null)
internal enum class ShareChoice(val label: String) {
    IMDB("IMDb Link"), TRAILER("YouTube Trailer"), BOTH("Both")
}

internal fun shareText(movie: Movie, links: TitleLinks, choice: ShareChoice): String? {
    val selected = when (choice) {
        ShareChoice.IMDB -> listOf(links.imdb ?: return null)
        ShareChoice.TRAILER -> listOf(links.trailer ?: return null)
        ShareChoice.BOTH -> listOf(links.imdb ?: return null, links.trailer ?: return null)
    }
    val year = movie.year.takeIf { it.toIntOrNull() != null } ?: "year unknown"
    return (listOf("${movie.title} ($year)") + selected).joinToString("\n")
}

internal interface TitleCatalog {
    suspend fun recommendations(
        category: ContentCategory, excludedIds: Set<Int>, filters: MovieFilters, quantity: Int
    ): List<Movie>
    suspend fun search(query: String): List<WatchlistEntry>
    suspend fun ratings(movieId: Int, category: ContentCategory): ImdbInfo
    suspend fun links(movieId: Int, category: ContentCategory): TitleLinks
    suspend fun similar(movieId: Int, category: ContentCategory): List<Movie>
}
