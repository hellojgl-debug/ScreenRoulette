package com.hellojgl.screenroulette

import android.os.Bundle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.delay

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.hellojgl.screenroulette.ui.theme.ScreenRouletteTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.json.JSONArray
import java.util.Calendar
import java.util.Locale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion


// Static roulette loading indicator
@Composable
// SCREENROULETTE_TOUCH_ACCESSIBILITY_V2
private fun RouletteLoadingIndicator() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(
            modifier = Modifier.size(42.dp)
        ) {
            val radius = size.minDimension / 2f
            val centre = Offset(
                size.width / 2f,
                size.height / 2f
            )

            drawCircle(
                color = Color(0xFFEF5350),
                radius = radius
            )

            drawCircle(
                color = Color(0xFF09090B),
                radius = radius * 0.87f
            )

            for (index in 0 until 12) {
                drawArc(
                    color = if (index % 2 == 0) {
                        Color(0xFFE53935)
                    } else {
                        Color(0xFF181818)
                    },
                    startAngle = index * 30f - 90f,
                    sweepAngle = 27.5f,
                    useCenter = true,
                    style = androidx.compose.ui.graphics.drawscope.Fill,
                    topLeft = Offset(
                        centre.x - radius * 0.79f,
                        centre.y - radius * 0.79f
                    ),
                    size = androidx.compose.ui.geometry.Size(
                        radius * 1.58f,
                        radius * 1.58f
                    )
                )
            }

            drawCircle(
                color = Color(0xFFEF5350),
                radius = radius * 0.20f
            )

            drawCircle(
                color = Color(0xFF09090B),
                radius = radius * 0.11f
            )
        }

        Spacer(Modifier.width(12.dp))

        Text(
            "Finding recommendations...",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

data class Movie(
    val id: Int,
    val title: String,
    val year: String,
    val rating: String,
    val overview: String,
    val posterPath: String?,
    val genreIds: Set<Int>,
    val originalLanguage: String = "",
    val classifications: Set<FilmClassification> = emptySet(),
    val isRatedR: Boolean = false
)

// Step 46: Persistent Watchlist
data class WatchlistEntry(
    val movie: Movie,
    val category: ContentCategory
)

private fun loadWatchlist(context: Context): List<WatchlistEntry> {
    return runCatching {
        val raw = context.getSharedPreferences(
            "screenroulette_watchlist", Context.MODE_PRIVATE
        ).getString("entries", "[]") ?: "[]"
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val movieJson = item.getJSONObject("movie")
                val genres = movieJson.optJSONArray("genres")
                val genreIds = mutableSetOf<Int>()
                if (genres != null) {
                    for (j in 0 until genres.length()) {
                        genreIds.add(genres.getInt(j))
                    }
                }
                add(
                    WatchlistEntry(
                        movie = Movie(
                            id = movieJson.getInt("id"),
                            title = movieJson.getString("title"),
                            year = movieJson.optString("year"),
                            rating = movieJson.optString("rating"),
                            overview = movieJson.optString("overview"),
                            posterPath = movieJson.optString("poster")
                                .takeIf { it.isNotBlank() },
                            genreIds = genreIds,
                            originalLanguage =
                                movieJson.optString("language")
                        ),
                        category = ContentCategory.valueOf(
                            item.getString("category")
                        )
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

private fun saveWatchlist(
    context: Context,
    entries: List<WatchlistEntry>
) {
    val array = JSONArray()
    entries.forEach { entry ->
        val movie = entry.movie
        val movieJson = JSONObject().apply {
            put("id", movie.id)
            put("title", movie.title)
            put("year", movie.year)
            put("rating", movie.rating)
            put("overview", movie.overview)
            put("poster", movie.posterPath ?: "")
            put("genres", JSONArray(movie.genreIds.toList()))
            put("language", movie.originalLanguage)
        }
        array.put(
            JSONObject().apply {
                put("category", entry.category.name)
                put("movie", movieJson)
            }
        )
    }
    context.getSharedPreferences(
        "screenroulette_watchlist", Context.MODE_PRIVATE
    ).edit().putString("entries", array.toString()).apply()
}

data class ImdbInfo(
    val imdbRating: String = "N/A",
    val rottenTomatoes: String = "N/A"
)

data class MovieGenre(
    val id: Int,
    val name: String
)

data class MovieFilters(
    val genreIds: Set<Int>,
    val matchAll: Boolean,
    val startYear: Int,
    val endYear: Int,
    val minRating: Double = 0.0,
    val originalLanguageFilter: String = "all",
    val streamingRegion: String = "",
    val streamingProviderId: Int = 0,
    val filmClassifications: Set<FilmClassification> = emptySet(),
    val rRatedOnly: Boolean = false
)

private val movieGenres = listOf(
    MovieGenre(28, "Action"),
    MovieGenre(12, "Adventure"),
    MovieGenre(16, "Animation"),
    MovieGenre(35, "Comedy"),
    MovieGenre(80, "Crime"),
    MovieGenre(99, "Documentary"),
    MovieGenre(18, "Drama"),
    MovieGenre(10751, "Family"),
    MovieGenre(14, "Fantasy"),
    MovieGenre(36, "History"),
    MovieGenre(27, "Horror"),
    MovieGenre(10402, "Music"),
    MovieGenre(9648, "Mystery"),
    MovieGenre(10749, "Romance"),
    MovieGenre(878, "Science Fiction"),
    MovieGenre(10770, "TV Movie"),
    MovieGenre(53, "Thriller"),
    MovieGenre(10752, "War"),
    MovieGenre(37, "Western")
)

private val genreNames = movieGenres.associate {
    it.id to it.name
}

// Step 4: Roulette button styling
private val httpClient = OkHttpClient()

// Performance optimisation 2: TMDB response cache
private data class CachedTmdbResponse(
    val json: String,
    val savedAt: Long
)

private val tmdbCache =
    java.util.concurrent.ConcurrentHashMap<String, CachedTmdbResponse>()

private const val TMDB_CACHE_DURATION_MS = 10 * 60 * 1000L

private fun shouldCacheTmdb(path: String): Boolean {
    return path.startsWith("watch/providers/") ||
        path.endsWith("/watch/providers") ||
        path.endsWith("/similar") ||
        path.endsWith("/external_ids") ||
        path.matches(Regex("(movie|tv)/[0-9]+")) ||
        path == "search/keyword"
}


private fun saveCategoryFilters(
    context: Context,
    category: ContentCategory,
    filters: MovieFilters
) {
    val data = JSONObject().apply {
        put("genreIds", JSONArray(filters.genreIds.sorted()))
        put("matchAll", filters.matchAll)
        put("startYear", filters.startYear)
        put("endYear", filters.endYear)
        put("minRating", filters.minRating)
        put("originalLanguageFilter", filters.originalLanguageFilter)
        put("streamingRegion", filters.streamingRegion)
        put("streamingProviderId", filters.streamingProviderId)
        put("filmClassifications", JSONArray(filters.filmClassifications.map { it.name }.sorted()))
        put("rRatedOnly", filters.rRatedOnly)
    }

    context.getSharedPreferences(
        "screenroulette_settings",
        Context.MODE_PRIVATE
    ).edit()
        .putString("filters_${category.name}", data.toString())
        .apply()
}

private fun loadCategoryFilters(
    context: Context,
    category: ContentCategory,
    fallback: MovieFilters
): MovieFilters {
    val raw = context.getSharedPreferences(
        "screenroulette_settings",
        Context.MODE_PRIVATE
    ).getString("filters_${category.name}", null) ?: return fallback

    return runCatching {
        val data = JSONObject(raw)
        val genres = data.optJSONArray("genreIds")
        val genreIds = mutableSetOf<Int>()

        if (genres != null) {
            for (i in 0 until genres.length()) {
                genreIds.add(genres.getInt(i))
            }
        }

        val from = data.optInt("startYear", fallback.startYear)
        val to = data.optInt("endYear", fallback.endYear)

        require(
            from >= 1874 &&
            from <= to &&
            to <= Calendar.getInstance().get(Calendar.YEAR)
        )

        val region = data.optString("streamingRegion", "")
            .takeIf { code ->
                streamingCountries.any { it.first == code }
            } ?: ""

        MovieFilters(
            genreIds = genreIds,
            matchAll = data.optBoolean("matchAll", false),
            startYear = from,
            endYear = to,
            minRating = data.optDouble("minRating", 0.0)
                .coerceIn(0.0, 9.0),
            originalLanguageFilter =
                data.optString("originalLanguageFilter", "all")
                    .takeIf {
                        it in setOf("all", "en", "international")
                    } ?: "all",
            streamingRegion = region,
            streamingProviderId =
                if (region.isBlank()) 0
                else data.optInt("streamingProviderId", 0)
                    .coerceAtLeast(0),
            filmClassifications = if (category == ContentCategory.FILMS) {
                val values = data.optJSONArray("filmClassifications")
                (0 until (values?.length() ?: 0)).mapNotNull { index ->
                    FilmClassification.entries.firstOrNull { it.name == values?.optString(index) }
                }.toSet()
            } else emptySet(),
            rRatedOnly = category == ContentCategory.FILMS && data.optBoolean("rRatedOnly", false)
        )
    }.getOrDefault(fallback)
}

private val streamingCountries = listOf(
    "" to "Worldwide (no restriction)",
    "US" to "United States",
    "GB" to "United Kingdom",
    "ZA" to "South Africa",
    "CA" to "Canada",
    "AU" to "Australia",
    "NZ" to "New Zealand",
    "IE" to "Ireland",
    "IN" to "India",
    "DE" to "Germany",
    "FR" to "France",
    "ES" to "Spain",
    "IT" to "Italy",
    "NL" to "Netherlands",
    "JP" to "Japan",
    "KR" to "South Korea",
    "BR" to "Brazil"
)

data class StreamingProvider(val id: Int, val name: String)

data class StreamingAvailability(
    val subscription: List<String> = emptyList(),
    val rent: List<String> = emptyList(),
    val buy: List<String> = emptyList()
)

private suspend fun fetchStreamingProviders(
    category: ContentCategory,
    region: String
): List<StreamingProvider> {
    if (region.isBlank()) return emptyList()
    val type = if (category == ContentCategory.TV_SERIES) "tv" else "movie"
    val json = tmdbRequest(
        "watch/providers/$type",
        mapOf("watch_region" to region, "language" to "en-US")
    )
    val results = json.optJSONArray("results") ?: return emptyList()
    return buildList {
        for (i in 0 until results.length()) {
            val item = results.getJSONObject(i)
            val id = item.optInt("provider_id")
            val name = item.optString("provider_name")
            if (id > 0 && name.isNotBlank()) {
                add(StreamingProvider(id, name))
            }
        }
    }.distinctBy { it.id }.sortedBy { it.name.lowercase(Locale.ROOT) }
}

private suspend fun fetchStreamingAvailability(
    movieId: Int,
    category: ContentCategory,
    region: String
): StreamingAvailability {
    if (region.isBlank()) return StreamingAvailability()
    val type = if (category == ContentCategory.TV_SERIES) "tv" else "movie"
    val response = tmdbRequest("$type/$movieId/watch/providers")
    val country = response.optJSONObject("results")
        ?.optJSONObject(region) ?: return StreamingAvailability()
    fun names(key: String): List<String> {
        val array = country.optJSONArray(key) ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val name = array.getJSONObject(i).optString("provider_name")
                if (name.isNotBlank()) add(name)
            }
        }.distinct().sorted()
    }
    return StreamingAvailability(
        subscription = (names("flatrate") + names("free") + names("ads")).distinct().sorted(),
        rent = names("rent"),
        buy = names("buy")
    )
}

// Step 6: Optimised poster sizes
private fun posterUrl(
    path: String?,
    large: Boolean = false
): String? {
    if (path.isNullOrBlank()) return null
    val width = if (large) "w500" else "w185"
    return "https://image.tmdb.org/t/p/$width$path"
}

private fun genreLabel(movie: Movie): String {
    val names = movie.genreIds
        .mapNotNull { genreNames[it] }
        .sorted()

    return if (names.isEmpty()) {
        "Genres unavailable"
    } else {
        names.joinToString(", ")
    }
}

private fun activeFilterLabel(filters: MovieFilters): String {
    val genres = if (filters.genreIds.isEmpty()) {
        "All genres"
    } else {
        filters.genreIds
            .mapNotNull { genreNames[it] }
            .sorted()
            .joinToString(", ")
    }

    val matching = if (filters.matchAll) {
        "Match All"
    } else {
        "Match Any"
    }

    return "$genres | $matching | " +
            "${filters.startYear}-${filters.endYear} | " +
            "TMDB >= ${String.format(Locale.US, "%.1f", filters.minRating)} | " +
            (when (filters.originalLanguageFilter) {
                "en" -> "English only"
                "international" -> "Non-English only"
                else -> "All languages"
            }) + " | " +
            (streamingCountries.firstOrNull {
                it.first == filters.streamingRegion
            }?.second ?: "Worldwide") +
            (if (filters.streamingProviderId > 0) " | Streaming provider selected" else "") +
            (if (filters.filmClassifications.isNotEmpty()) {
                filters.filmClassifications.joinToString(prefix = " | ", separator = " or ") { it.label }
            } else "") +
            (if (filters.rRatedOnly) " | US R-rated films" else "")
}

private suspend fun tmdbRequest(
    path: String,
    parameters: Map<String, String> = emptyMap()
): JSONObject = withContext(Dispatchers.IO) {
    val token = BuildConfig.TMDB_API_KEY

    require(token.isNotBlank()) {
        "TMDB token is missing from local.properties"
    }

    val urlBuilder =
        "https://api.themoviedb.org/3/$path"
            .toHttpUrl()
            .newBuilder()

    parameters.forEach { (key, value) ->
        urlBuilder.addQueryParameter(key, value)
    }

    val url = urlBuilder.build()
    val cacheKey = url.toString()
    val cacheEnabled = shouldCacheTmdb(path)

    if (cacheEnabled) {
        val cached = tmdbCache[cacheKey]
        if (
            cached != null &&
            android.os.SystemClock.elapsedRealtime() -
                cached.savedAt < TMDB_CACHE_DURATION_MS
        ) {
            return@withContext JSONObject(cached.json)
        }
    }

    val request = Request.Builder()
        .url(url)
        .header("Authorization", "Bearer $token")
        .build()

    httpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
            throw Exception("TMDB HTTP ${response.code}")
        }

        val body = response.body?.string()
            ?: throw Exception("Empty TMDB response")

        val parsed = JSONObject(body)

        if (cacheEnabled) {
            if (tmdbCache.size >= 150) {
                tmdbCache.clear()
            }

            tmdbCache[cacheKey] = CachedTmdbResponse(
                json = body,
                savedAt = android.os.SystemClock.elapsedRealtime()
            )
        }

        parsed
    }
}

private fun parseMovies(json: JSONObject): List<Movie> {
    val results = json.getJSONArray("results")

    return buildList {
        for (i in 0 until results.length()) {
            val item = results.getJSONObject(i)
            val date = item.optString("release_date")

            val rating = if (
                item.isNull("vote_average") ||
                item.optInt("vote_count") == 0
            ) {
                "N/A"
            } else {
                String.format(
                    Locale.US,
                    "%.1f",
                    item.optDouble("vote_average")
                )
            }

            val genres = mutableSetOf<Int>()
            val genreArray = item.optJSONArray("genre_ids")

            if (genreArray != null) {
                for (j in 0 until genreArray.length()) {
                    genres.add(genreArray.getInt(j))
                }
            }

            add(
                Movie(
                    id = item.getInt("id"),
                    title = item.optString("title", "Unknown"),
                    year = date.take(4).ifBlank { "N/A" },
                    rating = rating,
                    overview = item.optString("overview", ""),
                    posterPath = item.optString("poster_path")
                        .takeIf {
                            it.isNotBlank() && it != "null"
                        },
                    genreIds = genres,
                    originalLanguage =
                        item.optString("original_language", "")
                )
            )
        }
    }
}


private val tvGenreNames = mapOf(
    10759 to "Action & Adventure",
    16 to "Animation",
    35 to "Comedy",
    80 to "Crime",
    99 to "Documentary",
    18 to "Drama",
    10751 to "Family",
    10762 to "Kids",
    9648 to "Mystery",
    10763 to "News",
    10764 to "Reality",
    10765 to "Sci-Fi & Fantasy",
    10766 to "Soap",
    10767 to "Talk",
    10768 to "War & Politics",
    37 to "Western"
)

private fun parseTitles(
    json: JSONObject,
    category: ContentCategory
): List<Movie> {
    if (category != ContentCategory.TV_SERIES) {
        return parseMovies(json)
    }

    val results = json.getJSONArray("results")

    return buildList {
        for (i in 0 until results.length()) {
            val item = results.getJSONObject(i)
            val date = item.optString("first_air_date")
            val genres = mutableSetOf<Int>()
            val array = item.optJSONArray("genre_ids")

            if (array != null) {
                for (j in 0 until array.length()) {
                    genres.add(array.getInt(j))
                }
            }

            val votes = item.optInt("vote_count")
            val rating = if (votes > 0) {
                String.format(
                    Locale.US,
                    "%.1f",
                    item.optDouble("vote_average")
                )
            } else {
                "N/A"
            }

            add(
                Movie(
                    id = item.getInt("id"),
                    title = item.optString("name", "Unknown"),
                    year = date.take(4).ifBlank { "N/A" },
                    rating = rating,
                    overview = item.optString("overview", ""),
                    posterPath = item.optString("poster_path")
                        .takeIf { it.isNotBlank() && it != "null" },
                    genreIds = genres,
                    originalLanguage =
                        item.optString("original_language", "")
                )
            )
        }
    }
}

private fun titleGenreLabel(
    movie: Movie,
    category: ContentCategory
): String {
    val names = if (category == ContentCategory.TV_SERIES) {
        tvGenreNames
    } else {
        genreNames
    }

    return movie.genreIds
        .mapNotNull { names[it] }
        .sorted()
        .joinToString(", ")
        .ifBlank { "Genres unavailable" }
}

private suspend fun fetchCategoryRecommendations(
    category: ContentCategory,
    excludedIds: Set<Int>,
    filters: MovieFilters,
    quantity: Int
): List<Movie> {
    val diagnosticStart = android.os.SystemClock.elapsedRealtime()
    var diagnosticPages = 0
    var diagnosticExcluded = 0
    var diagnosticParsed = 0
    var diagnosticFailedPages = 0

    val isTV = category == ContentCategory.TV_SERIES

    val effectiveGenres = if (
        category == ContentCategory.DOCUMENTARIES
    ) {
        setOf(99)
    } else {
        filters.genreIds
    }

    val effectiveFilters = filters.copy(
        genreIds = effectiveGenres,
        matchAll = if (
            category == ContentCategory.DOCUMENTARIES
        ) false else filters.matchAll,
        filmClassifications = if (category == ContentCategory.FILMS) filters.filmClassifications else emptySet(),
        rRatedOnly = category == ContentCategory.FILMS && filters.rRatedOnly
    )
    val selectedFilmTypes = effectiveFilters.filmClassifications
    val needsMovieMetadata = selectedFilmTypes.isNotEmpty() || effectiveFilters.rRatedOnly
    val baseFilters = effectiveFilters.copy(filmClassifications = emptySet(), rRatedOnly = false)

    val parameters = mutableMapOf(
        "language" to "en-US",
        "sort_by" to "popularity.desc",
        "vote_count.gte" to "100"
    )

    if (filters.originalLanguageFilter == "en") {
        parameters["with_original_language"] = "en"
    }

    if (filters.minRating > 0.0) {
        parameters["vote_average.gte"] =
            filters.minRating.toString()
    }

    if (effectiveFilters.rRatedOnly) {
        parameters["certification_country"] = "US"
        parameters["certification"] = "R"
    }

    if (filters.streamingRegion.isNotBlank() &&
        filters.streamingProviderId > 0) {
        parameters["watch_region"] = filters.streamingRegion
        parameters["with_watch_providers"] =
            filters.streamingProviderId.toString()
        parameters["with_watch_monetization_types"] = "flatrate|free|ads"
    }

    if (isTV) {
        parameters["first_air_date.gte"] =
            "${filters.startYear}-01-01"
        parameters["first_air_date.lte"] =
            "${filters.endYear}-12-31"
    } else {
        parameters["primary_release_date.gte"] =
            "${filters.startYear}-01-01"
        parameters["primary_release_date.lte"] =
            "${filters.endYear}-12-31"
    }

    if (effectiveGenres.isNotEmpty()) {
        parameters["with_genres"] = effectiveGenres
            .sorted()
            .joinToString(
                if (effectiveFilters.matchAll) "," else "|"
            )
    }

    when (selectedFilmTypes.singleOrNull()) {
        FilmClassification.BOX_OFFICE -> parameters["sort_by"] = "revenue.desc"
        FilmClassification.FESTIVALS -> parameters["with_release_type"] = "1"
        FilmClassification.INDEPENDENT -> {
            val keywordIds = tmdbRequest("search/keyword", mapOf("query" to "independent film"))
                .optJSONArray("results")
            val exactIds = (0 until (keywordIds?.length() ?: 0)).mapNotNull { index ->
                keywordIds?.optJSONObject(index)?.takeIf {
                    it.optString("name").trim().lowercase(Locale.ROOT) in independentFilmKeywords
                }?.optInt("id")?.takeIf { it > 0 }
            }
            if (exactIds.isNotEmpty()) parameters["with_keywords"] = exactIds.joinToString("|")
        }
        null -> Unit
    }
    if (selectedFilmTypes.isNotEmpty()) parameters.remove("vote_count.gte")

    val endpoint = if (isTV) "discover/tv" else "discover/movie"

    val first = tmdbRequest(
        endpoint,
        parameters + ("page" to "1")
    )

    val totalPages = first.optInt("total_pages", 1)
        .coerceIn(1, 500)

    val candidates = mutableListOf<Movie>()
    val candidateIds = mutableSetOf<Int>()
    val pendingClassification = mutableListOf<Movie>()
    var classificationLookups = 0
    val classificationBudget = maxOf(40, quantity * 10)

    suspend fun classifyCandidates() {
        val eligible = pendingClassification.shuffled().take(classificationBudget - classificationLookups)
        pendingClassification.clear()
        for (batch in eligible.chunked(6)) {
            if (candidates.size >= quantity * 4) break
            classificationLookups += batch.size
            kotlinx.coroutines.coroutineScope {
                batch.map { movie ->
                    async {
                        try {
                            val metadata = tmdbRequest(
                                "movie/${movie.id}", mapOf("append_to_response" to "release_dates,keywords")
                            )
                            movie.copy(
                                classifications = filmClassifications(metadata),
                                isRatedR = hasUsRRating(metadata)
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                }.awaitAll().filterNotNull().filter {
                    filmMatchesClassifications(it.classifications, selectedFilmTypes) &&
                        (!effectiveFilters.rRatedOnly || it.isRatedR)
                }.let(candidates::addAll)
            }
        }
    }

    fun collect(response: JSONObject) {
        diagnosticPages++
        parseTitles(response, category).forEach { title ->
            diagnosticParsed++
            if (title.id in excludedIds) diagnosticExcluded++
            if (
                title.id !in excludedIds &&
                title.id !in candidateIds &&
                movieMatchesFilters(title, baseFilters)
            ) {
                if (!needsMovieMetadata) candidates.add(title)
                else pendingClassification.add(title)
                candidateIds.add(title.id)
            }
        }
    }

    collect(first)
    if (pendingClassification.isNotEmpty()) classifyCandidates()

    // Prefer early results in classified lists since revenue and explicit tags are sparse.
    val remainingPages = if (selectedFilmTypes.isEmpty()) {
        (2..totalPages).shuffled().take(40)
    } else {
        (2..minOf(totalPages, 12)).shuffled()
    }

    for (batch in remainingPages.chunked(4)) {
        if (candidates.size >= quantity * 4 || classificationLookups >= classificationBudget) break

        kotlinx.coroutines.coroutineScope {
            batch.map { page ->
                async {
                    try {
                        tmdbRequest(
                            endpoint,
                            parameters + ("page" to page.toString())
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w(
                            "ScreenRouletteSpin",
                            "TMDB discovery page $page failed",
                            e
                        )
                        null
                    }
                }
            }.awaitAll().forEach { response ->
                if (response == null) {
                    diagnosticFailedPages++
                } else {
                    collect(response)
                }
            }
        }
        if (pendingClassification.isNotEmpty()) classifyCandidates()
    }

    val elapsed = android.os.SystemClock.elapsedRealtime() -
        diagnosticStart

    android.util.Log.d(
        "ScreenRouletteSpin",
        "category=$category " +
        "pages=$diagnosticPages " +
        "parsed=$diagnosticParsed " +
        "failedPages=$diagnosticFailedPages " +
        "excluded=$diagnosticExcluded " +
        "eligible=${candidates.size} " +
        "previouslySeen=${excludedIds.size} " +
        "durationMs=$elapsed"
    )

    if (candidates.isEmpty() && diagnosticFailedPages > 0) {
        throw java.io.IOException(
            "Some film requests failed and no matching " +
            "recommendations could be retrieved. " +
            "Please check your connection and try again."
        )
    }

    return selectSpinRecommendations(
        candidates = candidates,
        excludedIds = emptySet(),
        filters = effectiveFilters,
        limit = quantity
    )
}

internal fun selectSpinRecommendations(
    candidates: List<Movie>,
    excludedIds: Set<Int>,
    filters: MovieFilters,
    limit: Int = defaultSpinQuantity
): List<Movie> {
    if (limit <= 0) return emptyList()

    return candidates
        .asSequence()
        .filter { it.id !in excludedIds }
        .filter { movieMatchesFilters(it, filters) }
        .distinctBy { it.id }
        .toList()
        .shuffled()
        .take(limit)
}

private suspend fun fetchSimilarMovies(
    movieId: Int,
    category: ContentCategory
): List<Movie> {
    val response = tmdbRequest(
        if (category == ContentCategory.TV_SERIES) {
            "tv/$movieId/similar"
        } else {
            "movie/$movieId/similar"
        },
        mapOf(
            "language" to "en-US",
            "page" to "1"
        )
    )

    return parseTitles(response, category)
        .filter { it.id != movieId }
        .distinctBy { it.id }
        .take(3)
}

private data class CachedRatings(val info: ImdbInfo, val savedAt: Long)
private val ratingsCache = java.util.concurrent.ConcurrentHashMap<String, CachedRatings>()
private val youtubeVideoKey = Regex("[A-Za-z0-9_-]{11}")
private val imdbTitleId = Regex("tt[0-9]+")

private fun titlePath(movieId: Int, category: ContentCategory): String =
    if (category == ContentCategory.TV_SERIES) "tv/$movieId" else "movie/$movieId"

private suspend fun fetchTitleLinks(movieId: Int, category: ContentCategory): TitleLinks {
    val details = tmdbRequest(
        titlePath(movieId, category), mapOf("append_to_response" to "external_ids,videos")
    )
    val imdbId = details.optJSONObject("external_ids")?.optString("imdb_id")
    val videos = details.optJSONObject("videos")?.optJSONArray("results")
    val trailers = (0 until (videos?.length() ?: 0)).mapNotNull { videos?.optJSONObject(it) }
        .filter { it.optString("site") == "YouTube" && it.optString("type") == "Trailer" &&
            youtubeVideoKey.matches(it.optString("key")) }
    val trailer = trailers.firstOrNull { it.optBoolean("official") } ?: trailers.firstOrNull()
    return TitleLinks(
        imdbId?.takeIf(imdbTitleId::matches)?.let { "https://www.imdb.com/title/$it/" },
        trailer?.optString("key")?.let { "https://www.youtube.com/watch?v=$it" }
    )
}

internal fun parseTitleSearch(json: JSONObject): List<WatchlistEntry> {
    val results = json.optJSONArray("results") ?: return emptyList()
    return (0 until results.length()).mapNotNull { index ->
        val item = results.optJSONObject(index) ?: return@mapNotNull null
        if (item.optInt("id") <= 0 || item.optBoolean("adult")) return@mapNotNull null
        val category = when (item.optString("media_type")) {
            "movie" -> ContentCategory.FILMS
            "tv" -> ContentCategory.TV_SERIES
            else -> return@mapNotNull null
        }
        val movie = parseTitles(JSONObject().put("results", JSONArray().put(item)), category).single()
        WatchlistEntry(
            movie,
            if (category == ContentCategory.FILMS && 99 in movie.genreIds) {
                ContentCategory.DOCUMENTARIES
            } else category
        )
    }.distinctBy { titlePath(it.movie.id, it.category) }
}

private object NetworkTitleCatalog : TitleCatalog {
    override suspend fun recommendations(category: ContentCategory, excludedIds: Set<Int>, filters: MovieFilters, quantity: Int) =
        fetchCategoryRecommendations(category, excludedIds, filters, validSpinQuantity(quantity))

    override suspend fun search(query: String): List<WatchlistEntry> = parseTitleSearch(
        tmdbRequest("search/multi", mapOf("query" to query, "include_adult" to "false"))
    )

    override suspend fun ratings(movieId: Int, category: ContentCategory) = fetchImdbInfo(movieId, category)

    override suspend fun links(movieId: Int, category: ContentCategory) = fetchTitleLinks(movieId, category)

    override suspend fun similar(movieId: Int, category: ContentCategory) = fetchSimilarMovies(movieId, category)
}

private suspend fun fetchImdbInfo(
    movieId: Int,
    category: ContentCategory
): ImdbInfo =
    withContext(Dispatchers.IO) {
        val omdbKey = BuildConfig.OMDB_API_KEY

        if (omdbKey.isBlank()) {
            return@withContext ImdbInfo()
        }

        val key = titlePath(movieId, category)
        val now = android.os.SystemClock.elapsedRealtime()
        ratingsCache[key]?.let {
            if (now - it.savedAt < TMDB_CACHE_DURATION_MS) return@withContext it.info
        }
        val externalIds = tmdbRequest("$key/external_ids")

        val imdbId = externalIds.optString("imdb_id")

        if (!imdbTitleId.matches(imdbId)) {
            return@withContext ImdbInfo().also { cacheRatings(key, it) }
        }

        val url = "https://www.omdbapi.com/"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("apikey", omdbKey)
            .addQueryParameter("i", imdbId)
            .build()

        val request = Request.Builder()
            .url(url)
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw Exception("OMDb HTTP ${response.code}")
            }

            val body = response.body?.string()
                ?: throw Exception("Empty OMDb response")

            val json = JSONObject(body)

            if (json.optString("Response") == "False") {
                throw Exception(
                    json.optString("Error", "OMDb lookup failed")
                )
            }

            val imdb = json.optString("imdbRating")
                .takeUnless {
                    it.isBlank() || it == "N/A"
                } ?: "N/A"

            var rotten = "N/A"

            val ratings = json.optJSONArray("Ratings")

            if (ratings != null) {
                for (i in 0 until ratings.length()) {
                    val item = ratings.getJSONObject(i)

                    if (
                        item.optString("Source") ==
                        "Rotten Tomatoes"
                    ) {
                        rotten = item.optString(
                            "Value",
                            "N/A"
                        )
                        break
                    }
                }
            }

            ImdbInfo(
                imdbRating = imdb,
                rottenTomatoes = rotten.takeIf { it.matches(Regex("[0-9]{1,3}%")) &&
                    it.dropLast(1).toInt() in 0..100 } ?: "N/A"
            ).also { cacheRatings(key, it) }
        }
    }

private fun cacheRatings(key: String, ratings: ImdbInfo) {
    if (ratingsCache.size >= 150) ratingsCache.clear()
    ratingsCache[key] = CachedRatings(ratings, android.os.SystemClock.elapsedRealtime())
}

enum class ContentCategory {
    FILMS,
    TV_SERIES,
    DOCUMENTARIES
}

enum class AppearanceMode {
    DARK,
    LIGHT,
    SYSTEM
}



// ScreenRoulette static splash screen
// Static roulette artwork
@Composable
private fun RouletteSplashScreen() {
    // Static roulette wheel, no animation.
    val wheelAngle = 127f
    val ballAngleDegrees = -127f

    val backdrop = Color(0xFF09090B)
    val gold = Color(0xFFEF5350)
    val red = Color(0xFFC62828)
    val black = Color(0xFF171719)

    val numbers = remember {
        listOf(
            0, 32, 15, 19, 4, 21, 2, 25, 17, 34,
            6, 27, 13, 36, 11, 30, 8, 23, 10, 5,
            24, 16, 33, 1, 20, 14, 31, 9, 22, 18,
            29, 7, 28, 12, 35, 3, 26
        )
    }

    val redNumbers = remember {
        setOf(
            1, 3, 5, 7, 9, 12, 14, 16, 18,
            19, 21, 23, 25, 27, 30, 32, 34, 36
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(backdrop)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "SCREENROULETTE",
            style = MaterialTheme.typography.headlineMedium,
            color = gold
        )

        Spacer(Modifier.height(34.dp))

        Box(
            modifier = Modifier.size(300.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                val cx = size.width / 2f
                val cy = size.height / 2f
                val sweep = 360f / numbers.size

                drawCircle(
                    color = gold,
                    radius = radius
                )

                drawCircle(
                    color = Color(0xFF33210F),
                    radius = radius * 0.965f
                )

                drawCircle(
                    color = gold,
                    radius = radius * 0.92f
                )

                drawCircle(
                    color = black,
                    radius = radius * 0.895f
                )

                // Rotate numbered wheel clockwise.
                rotate(
                    degrees = wheelAngle,
                    pivot = Offset(cx, cy)
                ) {
                    for (i in numbers.indices) {
                        val number = numbers[i]

                        val colour = when {
                            number == 0 -> Color(0xFF7F1D1D)
                            number in redNumbers -> red
                            else -> black
                        }

                        drawArc(
                            color = colour,
                            startAngle = -90f +
                                i * sweep - sweep / 2f,
                            sweepAngle = sweep - 0.8f,
                            useCenter = true,
                            topLeft = Offset(
                                cx - radius * 0.86f,
                                cy - radius * 0.86f
                            ),
                            size = androidx.compose.ui.geometry.Size(
                                radius * 1.72f,
                                radius * 1.72f
                            )
                        )
                    }

                    // SCREENROULETTE_ACCESSIBLE_POCKETS_V1
                    // Pocket boundaries remain visible without colour.
                    drawCircle(
                        color = Color(0xFFFFE6A3),
                        radius = radius * 0.86f,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 1.5.dp.toPx()
                        )
                    )

                    drawCircle(
                        color = gold,
                        radius = radius * 0.63f
                    )

                    drawCircle(
                        color = Color(0xFF56371A),
                        radius = radius * 0.605f
                    )

                    drawCircle(
                        color = gold,
                        radius = radius * 0.20f
                    )

                    drawCircle(
                        color = Color(0xFFFFE7A5),
                        radius = radius * 0.085f
                    )

                    // Draw the real European pocket numbers.
                    drawContext.canvas.nativeCanvas.apply {
                        val paint = android.graphics.Paint(
                            android.graphics.Paint.ANTI_ALIAS_FLAG
                        ).apply {
                            color = android.graphics.Color.WHITE
                            textAlign =
                                android.graphics.Paint.Align.CENTER
                            textSize = radius * 0.105f
                            typeface = android.graphics.Typeface
                                .create(
                                    android.graphics.Typeface.DEFAULT,
                                    android.graphics.Typeface.BOLD
                                )
                        }

                        for (i in numbers.indices) {
                            val theta = Math.toRadians(
                                (-90.0 + i * sweep)
                            )
                            val textRadius = radius * 0.755f
                            val x = cx +
                                kotlin.math.cos(theta).toFloat() *
                                textRadius
                            val y = cy +
                                kotlin.math.sin(theta).toFloat() *
                                textRadius

                            drawText(
                                numbers[i].toString(),
                                x,
                                y - (paint.ascent() +
                                    paint.descent()) / 2f,
                                paint
                            )
                        }
                    }
                }

                // Ball travels anticlockwise independently.
                val ballAngle = Math.toRadians(
                    (-90.0 + ballAngleDegrees)
                )
                val ballRadius = radius * 0.93f
                val ballX = cx +
                    kotlin.math.cos(ballAngle).toFloat() *
                    ballRadius
                val ballY = cy +
                    kotlin.math.sin(ballAngle).toFloat() *
                    ballRadius

                drawCircle(
                    color = Color(0xFF444444),
                    radius = 10.dp.toPx(),
                    center = Offset(
                        ballX + 2.dp.toPx(),
                        ballY + 2.dp.toPx()
                    )
                )

                drawCircle(
                    color = Color.White,
                    radius = 8.dp.toPx(),
                    center = Offset(ballX, ballY)
                )

                drawCircle(
                    color = Color(0xFFE6E6E6),
                    radius = 3.dp.toPx(),
                    center = Offset(
                        ballX - 2.dp.toPx(),
                        ballY - 2.dp.toPx()
                    )
                )
            }
        }

        Spacer(Modifier.height(34.dp))

        Text(
            text = "Winners know what to watch.",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White
        )

        Spacer(Modifier.height(12.dp))

        Text(
            text = "LET THE WHEEL DECIDE",
            style = MaterialTheme.typography.labelLarge,
            color = gold
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val preferences = getSharedPreferences(
            "screenroulette_settings",
            MODE_PRIVATE
        )

        setContent {
            var appearance by remember {
                mutableStateOf(
                    runCatching {
                        AppearanceMode.valueOf(
                            preferences.getString(
                                "appearance",
                                "DARK"
                            ) ?: "DARK"
                        )
                    }.getOrDefault(AppearanceMode.DARK)
                )
            }

            val systemDark = isSystemInDarkTheme()

            val useDarkTheme = when (appearance) {
                AppearanceMode.DARK -> true
                AppearanceMode.LIGHT -> false
                AppearanceMode.SYSTEM -> systemDark
            }

            var showSplash by remember {
                mutableStateOf(true)
            }

            var initialRecommendationsFinished by remember {
                mutableStateOf(false)
            }

            LaunchedEffect(initialRecommendationsFinished) {
                if (initialRecommendationsFinished) {
                    delay(1000)
                    showSplash = false
                }
            }

            LaunchedEffect(Unit) {
                delay(5000)
                showSplash = false
            }

            ScreenRouletteTheme(
                darkTheme = useDarkTheme,
                dynamicColor = false
            ) {
                Box(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Keep the main screen composed immediately.
                    // Its initial TMDB request starts during the splash.
                    ScreenRouletteScreen(
                        appearance = appearance,
                        onInitialLoadFinished = {
                            initialRecommendationsFinished = true
                        },
                        onAppearanceChange = { selected ->
                            appearance = selected
                            preferences.edit()
                                .putString("appearance", selected.name)
                                .apply()
                        }
                    )

                    // The static splash covers the main screen
                    // without delaying its initial data loading.
                    if (showSplash) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF09090B))
                        ) {
                            RouletteSplashScreen()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ScreenRouletteScreen(
    appearance: AppearanceMode,
    onAppearanceChange: (AppearanceMode) -> Unit,
    catalog: TitleCatalog = NetworkTitleCatalog,
    onInitialLoadFinished: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedCategory by remember {
        mutableStateOf(ContentCategory.FILMS)
    }

    val currentYear = remember {
        Calendar.getInstance().get(Calendar.YEAR)
    }

    val defaultFilters = remember {
        MovieFilters(
            genreIds = emptySet(),
            matchAll = false,
            startYear = 1990,
            endYear = currentYear
        )
    }

    val initialFilters = remember(context, defaultFilters) {
        loadCategoryFilters(
            context,
            ContentCategory.FILMS,
            defaultFilters
        )
    }

    var activeFilters by remember {
        mutableStateOf(initialFilters)
    }

    val categoryGenres = when (selectedCategory) {
        ContentCategory.FILMS -> movieGenres
        ContentCategory.TV_SERIES -> tvGenreNames
            .map { (id, name) -> MovieGenre(id, name) }
            .sortedBy { it.name }
        ContentCategory.DOCUMENTARIES ->
            listOf(MovieGenre(99, "Documentary"))
    }

    val savedCategoryFilters = remember(context, defaultFilters) {
        mutableStateMapOf<ContentCategory, MovieFilters>().apply {
            ContentCategory.values().forEach { category ->
                this[category] = loadCategoryFilters(
                    context, category, defaultFilters
                )
            }
        }
    }

    var selectedGenres by remember {
        mutableStateOf(initialFilters.genreIds)
    }
    var selectedFilmTypes by remember { mutableStateOf(initialFilters.filmClassifications) }
    var rRatedOnly by remember { mutableStateOf(initialFilters.rRatedOnly) }
    val settings = remember(context) {
        context.getSharedPreferences("screenroulette_settings", Context.MODE_PRIVATE)
    }
    var spinQuantity by remember(settings) {
        mutableIntStateOf(validSpinQuantity(settings.getInt("spin_quantity", defaultSpinQuantity)))
    }

    var matchAll by remember {
        mutableStateOf(initialFilters.matchAll)
    }

    var startYearText by remember {
        mutableStateOf(initialFilters.startYear.toString())
    }

    var endYearText by remember {
        mutableStateOf(initialFilters.endYear.toString())
    }

    var minimumRating by remember {
        mutableFloatStateOf(initialFilters.minRating.toFloat())
    }

    var originalLanguageFilter by remember {
        mutableStateOf(initialFilters.originalLanguageFilter)
    }

    var streamingRegion by remember { mutableStateOf(initialFilters.streamingRegion) }
    var streamingProviderId by remember { mutableIntStateOf(initialFilters.streamingProviderId) }
    var streamingProviders by remember {
        mutableStateOf<List<StreamingProvider>>(emptyList())
    }
    var streamingProvidersLoading by remember { mutableStateOf(false) }
    var streamingProvidersError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedCategory, streamingRegion) {
        streamingProviders = emptyList()
        streamingProvidersError = null
        if (streamingRegion.isNotBlank()) {
            streamingProvidersLoading = true
            try {
                streamingProviders = fetchStreamingProviders(
                    selectedCategory, streamingRegion
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                streamingProvidersError = e.message
            } finally {
                streamingProvidersLoading = false
            }
        }
    }

    var filtersExpanded by remember {
        mutableStateOf(false)
    }
    var spinScreenOpen by remember { mutableStateOf(false) }
    var spinPage by remember { mutableIntStateOf(0) }

    var recommendations by remember {
        mutableStateOf<List<Movie>>(emptyList())
    }

    var seenIds by remember {
        mutableStateOf(emptySet<Int>())
    }

    var rollNumber by remember {
        mutableIntStateOf(0)
    }

    var loading by remember {
        mutableStateOf(false)
    }

    var error by remember {
        mutableStateOf<String?>(null)
    }

    val navigationStack = remember {
        mutableStateListOf<WatchlistEntry>()
    }

    val selectedTitle = navigationStack.lastOrNull()
    val selectedMovie = selectedTitle?.movie

    val watchlist = remember(context) {
        mutableStateListOf<WatchlistEntry>().apply {
            addAll(loadWatchlist(context))
        }
    }
    var showWatchlist by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var searchRequest by remember { mutableIntStateOf(0) }
    var searchResults by remember { mutableStateOf<List<WatchlistEntry>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    fun closeSearch() {
        showSearch = false
        searchQuery = ""
        submittedQuery = ""
        searchResults = emptyList()
        searchLoading = false
        searchError = null
    }

    LaunchedEffect(showSearch, searchRequest) {
        if (!showSearch || submittedQuery.isBlank()) return@LaunchedEffect
        searchLoading = true
        searchError = null
        searchResults = emptyList()
        try {
            searchResults = catalog.search(submittedQuery)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            searchError = e.message ?: "Search is unavailable. Try again."
        } finally {
            searchLoading = false
        }
    }

    fun toggleWatchlist(movie: Movie, category: ContentCategory) {
        val existing = watchlist.indexOfFirst {
            it.movie.id == movie.id && it.category == category
        }
        if (existing >= 0) {
            watchlist.removeAt(existing)
        } else {
            watchlist.add(WatchlistEntry(movie, category))
        }
        saveWatchlist(context, watchlist.toList())
    }

    val recommendationListState = rememberLazyListState()

    fun goBack() {
        if (navigationStack.isNotEmpty()) {
            navigationStack.removeAt(
                navigationStack.lastIndex
            )
        }
    }

    BackHandler(
        enabled = filtersExpanded || spinScreenOpen || navigationStack.isNotEmpty() || showWatchlist || showSearch
    ) {
        when {
            navigationStack.isNotEmpty() -> goBack()
            filtersExpanded -> filtersExpanded = false
            spinScreenOpen -> spinScreenOpen = false
            showSearch -> closeSearch()
            else -> showWatchlist = false
        }
    }

    // A new request is triggered whenever the active
    // filters or roll number changes.
    LaunchedEffect(selectedCategory, activeFilters, rollNumber) {
        val spinStart = android.os.SystemClock.elapsedRealtime()
        var spinRetried = false
        val quantity = spinQuantity

        loading = true
        error = null
        recommendations = emptyList()

        try {
            val newMovies = catalog.recommendations(
                category = selectedCategory,
                excludedIds = seenIds,
                filters = activeFilters,
                quantity = quantity
            )

            // Final verification before displaying films.
            val verifiedMovies = newMovies.filter {
                movieMatchesFilters(
                    it,
                    if (selectedCategory == ContentCategory.DOCUMENTARIES) {
                        activeFilters.copy(
                            genreIds = setOf(99),
                            matchAll = false
                        )
                    } else {
                        activeFilters
                    }
                )
            }

            if (verifiedMovies.isEmpty() && seenIds.isNotEmpty()) {
                // Retry once without the previously viewed history.
                // This does not trigger another LaunchedEffect.
                spinRetried = true
                val retryMovies = catalog.recommendations(
                    category = selectedCategory,
                    excludedIds = emptySet(),
                    filters = activeFilters,
                    quantity = quantity
                )

                val retryVerified = retryMovies.filter {
                    movieMatchesFilters(
                        it,
                        if (selectedCategory == ContentCategory.DOCUMENTARIES) {
                            activeFilters.copy(
                                genreIds = setOf(99),
                                matchAll = false
                            )
                        } else {
                            activeFilters
                        }
                    )
                }

                if (retryVerified.isNotEmpty()) {
                    recommendations = retryVerified
                    seenIds = retryVerified.map { it.id }.toSet()

                    android.util.Log.d(
                        "ScreenRouletteSpin",
                        "Recommendation history reset after exhaustion"
                    )
                } else {
                    error = "No matching recommendations found. " +
                        "Try broader filters."
                }
            } else if (verifiedMovies.isEmpty()) {
                error = "No matching recommendations found. " +
                    "Try broader filters."
            } else {
                recommendations = verifiedMovies
                seenIds = seenIds + verifiedMovies.map { it.id }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Unable to load films"
        } finally {
            val spinDuration =
                android.os.SystemClock.elapsedRealtime() - spinStart

            android.util.Log.d(
                "ScreenRouletteSpin",
                "SPIN_PERFORMANCE " +
                    "category=$selectedCategory " +
                    "durationMs=$spinDuration " +
                    "results=${recommendations.size} " +
                    "historyRetry=$spinRetried " +
                    "success=${error == null}"
            )

            loading = false
            onInitialLoadFinished()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->

        if (selectedMovie == null && showSearch) {
            TitleSearchScreen(
                padding = innerPadding,
                query = searchQuery,
                submittedQuery = submittedQuery,
                results = searchResults,
                loading = searchLoading,
                error = searchError,
                catalog = catalog,
                onQueryChange = { searchQuery = it },
                onSearch = {
                    submittedQuery = searchQuery.trim()
                    if (submittedQuery.isNotBlank()) searchRequest++
                },
                onBack = ::closeSearch,
                onTitleSelected = { navigationStack.add(it) }
            )
        } else if (selectedMovie == null && spinScreenOpen) {
            SpinResultsScreen(
                movies = recommendations,
                category = selectedCategory,
                currentPage = spinPage,
                loading = loading,
                error = error,
                streamingRegion = activeFilters.streamingRegion,
                catalog = catalog,
                padding = innerPadding,
                onBack = { spinScreenOpen = false },
                onPageChange = { spinPage = it },
                onMovieSelected = { navigationStack.add(WatchlistEntry(it, selectedCategory)) }
            )
        } else if (selectedMovie == null && showWatchlist) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                TextButton(onClick = { showWatchlist = false }) {
                    Text("← Back to recommendations")
                }
                Text(
                    "My Watchlist (${watchlist.size})",
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(Modifier.height(12.dp))

                if (watchlist.isEmpty()) {
                    Text("No saved titles yet.")
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            watchlist.toList(),
                            key = { "${it.category.name}_${it.movie.id}" }
                        ) { entry ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement =
                                        Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        entry.movie.title,
                                        style =
                                            MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        "${entry.category.name.replace('_', ' ')}" +
                                            " • ${entry.movie.year}"
                                    )
                                    Row(
                                        horizontalArrangement =
                                            Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(onClick = {
                                            navigationStack.add(entry)
                                        }) {
                                            Text("View details")
                                        }
                                        OutlinedButton(onClick = {
                                            toggleWatchlist(
                                                entry.movie, entry.category
                                            )
                                        }) {
                                            Text("Remove")
                                        }
                                    }
                                    ShareTitle(entry.movie, entry.category, catalog)
                                }
                            }
                        }
                    }
                }
            }
        } else if (selectedMovie == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("ScreenRoulette", style = MaterialTheme.typography.headlineMedium)
                        Text("Winners know what to watch.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary)
                    }
                    OutlinedButton(onClick = { filtersExpanded = true }) {
                        Text("Settings")
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showWatchlist = true },
                        modifier = Modifier.weight(1f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary
                        ),
                        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text("My Watchlist (${watchlist.size})")
                    }
                    OutlinedButton(onClick = { showSearch = true }) { Text("Search titles") }
                }

                Text(
                    "What would you like to watch?",
                    style = MaterialTheme.typography.titleMedium
                )

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val categories = listOf(
                        ContentCategory.FILMS to "Films",
                        ContentCategory.TV_SERIES to "TV Series",
                        ContentCategory.DOCUMENTARIES to "Documentaries"
                    )

                    categories.forEach { (category, label) ->
                        if (selectedCategory == category) {
                            Button(
                                onClick = {
                                    if (selectedCategory != category) {
                                        val restored =
                                            savedCategoryFilters[category]
                                                ?: defaultFilters

                                        selectedCategory = category
                                        activeFilters = restored
                                        selectedGenres =
                                            restored.genreIds
                                        selectedFilmTypes = restored.filmClassifications
                                        rRatedOnly = restored.rRatedOnly
                                        matchAll = restored.matchAll
                                        minimumRating =
                                            restored.minRating.toFloat()
                                        originalLanguageFilter =
                                            restored.originalLanguageFilter
                                        streamingRegion = restored.streamingRegion
                                        streamingProviderId = restored.streamingProviderId
                                        startYearText =
                                            restored.startYear.toString()
                                        endYearText =
                                            restored.endYear.toString()

                                        seenIds = emptySet()
                                        recommendations = emptyList()
                                        navigationStack.clear()
                                        filtersExpanded = false
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(
                                    horizontal = 4.dp,
                                    vertical = 10.dp
                                )
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    if (selectedCategory != category) {
                                        val restored =
                                            savedCategoryFilters[category]
                                                ?: defaultFilters

                                        selectedCategory = category
                                        activeFilters = restored
                                        selectedGenres =
                                            restored.genreIds
                                        selectedFilmTypes = restored.filmClassifications
                                        rRatedOnly = restored.rRatedOnly
                                        matchAll = restored.matchAll
                                        minimumRating =
                                            restored.minRating.toFloat()
                                        originalLanguageFilter =
                                            restored.originalLanguageFilter
                                        streamingRegion = restored.streamingRegion
                                        streamingProviderId = restored.streamingProviderId
                                        startYearText =
                                            restored.startYear.toString()
                                        endYearText =
                                            restored.endYear.toString()

                                        seenIds = emptySet()
                                        recommendations = emptyList()
                                        navigationStack.clear()
                                        filtersExpanded = false
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(
                                    horizontal = 4.dp,
                                    vertical = 10.dp
                                )
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                if (selectedCategory != ContentCategory.FILMS) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (selectedCategory == ContentCategory.TV_SERIES) {
                            "Showing television series from TMDB."
                        } else {
                            "Showing documentary films from TMDB."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("ACTIVE FILTERS", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary)
                        Text(
                            if (selectedCategory == ContentCategory.DOCUMENTARIES) {
                                activeFilterLabel(activeFilters.copy(genreIds = setOf(99), matchAll = false))
                            } else activeFilterLabel(activeFilters),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }

                // Step 41: Worldwide Discovery shortcut
                if (
                    activeFilters.streamingRegion.isNotBlank() ||
                    activeFilters.streamingProviderId != 0
                ) {
                    Spacer(Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            val updated = activeFilters.copy(
                                streamingRegion = "",
                                streamingProviderId = 0
                            )

                            activeFilters = updated
                            streamingRegion = ""
                            streamingProviderId = 0

                            savedCategoryFilters[selectedCategory] = updated
                            saveCategoryFilters(
                                context,
                                selectedCategory,
                                updated
                            )

                            seenIds = emptySet()
                            recommendations = emptyList()
                            navigationStack.clear()
                            filtersExpanded = false
                        },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🌍 Switch to Worldwide Discovery")
                    }
                }

                if (filtersExpanded) {
                    Dialog(
                        onDismissRequest = { filtersExpanded = false },
                        properties = DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = { filtersExpanded = false }) {
                                        Text("Back")
                                    }
                                    Text(
                                        "Settings",
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement =
                            Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text("Appearance", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    AppearanceMode.DARK to "Black & Red",
                                    AppearanceMode.LIGHT to "Light",
                                    AppearanceMode.SYSTEM to "System"
                                ).forEach { (mode, label) ->
                                    FilterChip(
                                        selected = appearance == mode,
                                        onClick = { onAppearanceChange(mode) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Recommendations per spin", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                spinQuantities.forEach { quantity ->
                                    FilterChip(
                                        selected = spinQuantity == quantity,
                                        onClick = {
                                            spinQuantity = quantity
                                            settings.edit().putInt("spin_quantity", quantity).apply()
                                        },
                                        label = { Text("$quantity") }
                                    )
                                }
                            }
                            HorizontalDivider()
                            Text("Filters", style = MaterialTheme.typography.titleLarge)
                        }
                        if (selectedCategory == ContentCategory.FILMS) {
                            item {
                                Text("Film collections", style = MaterialTheme.typography.titleLarge)
                                Text("Select any collection. Films may appear in more than one.")
                                val options = listOf(null) + FilmClassification.entries
                                options.chunked(2).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { type ->
                                            FilterChip(
                                                selected = if (type == null) selectedFilmTypes.isEmpty()
                                                    else type in selectedFilmTypes,
                                                onClick = {
                                                    selectedFilmTypes = when {
                                                        type == null -> emptySet()
                                                        type in selectedFilmTypes -> selectedFilmTypes - type
                                                        else -> selectedFilmTypes + type
                                                    }
                                                },
                                                label = { Text(type?.label ?: "All Films") },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { rRatedOnly = !rRatedOnly },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = rRatedOnly,
                                        onCheckedChange = { rRatedOnly = it }
                                    )
                                    Column {
                                        Text("R-rated only")
                                        Text(
                                            "Uses the US MPAA R certification from TMDB.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            Text(
                                when (selectedCategory) {
                                    ContentCategory.FILMS ->
                                        "Film Genres"
                                    ContentCategory.TV_SERIES ->
                                        "TV Series Genres"
                                    ContentCategory.DOCUMENTARIES ->
                                        "Documentary"
                                },
                                style = MaterialTheme
                                    .typography.titleLarge
                            )

                            Text(
                                "Select one or more genres."
                            )
                        }

                        items(categoryGenres) { genre ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(
                                        enabled = selectedCategory !=
                                            ContentCategory.DOCUMENTARIES
                                    ) {
                                        selectedGenres =
                                            if (
                                                genre.id in selectedGenres
                                            ) {
                                                selectedGenres - genre.id
                                            } else {
                                                selectedGenres + genre.id
                                            }
                                    },
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    enabled = selectedCategory !=
                                        ContentCategory.DOCUMENTARIES,
                                    checked = if (
                                        selectedCategory ==
                                        ContentCategory.DOCUMENTARIES
                                    ) {
                                        true
                                    } else {
                                        genre.id in selectedGenres
                                    },
                                    onCheckedChange = { checked ->
                                        selectedGenres =
                                            if (checked) {
                                                selectedGenres + genre.id
                                            } else {
                                                selectedGenres - genre.id
                                            }
                                    }
                                )

                                Text(genre.name)
                            }
                        }

                        item {
                            if (
                                selectedCategory ==
                                ContentCategory.DOCUMENTARIES
                            ) {
                                Text(
                                    "Documentary is automatically selected."
                                )
                            } else {
                                Text(
                                    "Choose Match Any or Match All below."
                                )
                            }
                        }

                        item {
                            Text(
                                "Genre matching",
                                style = MaterialTheme
                                    .typography.titleMedium
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .selectable(
                                        selected = !matchAll,
                                        onClick = { matchAll = false },
                                        role = androidx.compose.ui.semantics.Role.RadioButton
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = !matchAll,
                                    onClick = null
                                )
                                Text("Match Any")
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .selectable(
                                        selected = matchAll,
                                        onClick = { matchAll = true },
                                        role = androidx.compose.ui.semantics.Role.RadioButton
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = matchAll,
                                    onClick = null
                                )
                                Text("Match All")
                            }
                        }

                        item {
                            Spacer(Modifier.height(8.dp))

                            Text(
                                "Original Language",
                                style = MaterialTheme.typography.titleMedium
                            )

                            listOf(
                                "all" to "All languages",
                                "en" to "English only",
                                "international" to "Non-English only"
                            ).forEach { (value, label) ->
                                Row(
                                    verticalAlignment =
                                        Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected =
                                            originalLanguageFilter == value,
                                        onClick = {
                                            originalLanguageFilter = value
                                        }
                                    )

                                    Text(
                                        text = label,
                                        modifier = Modifier.clickable {
                                            originalLanguageFilter = value
                                        }
                                    )
                                }
                            }
                        }

                        item {
                            Text(
                                "Streaming Availability",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "Worldwide discovery is unrestricted. Select a country and " +
                                    "a service to filter titles included with streaming.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            var countryMenuOpen by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(onClick = { countryMenuOpen = true }) {
                                    Text(streamingCountries.firstOrNull {
                                        it.first == streamingRegion
                                    }?.second ?: "Choose country")
                                }
                                DropdownMenu(
                                    expanded = countryMenuOpen,
                                    onDismissRequest = { countryMenuOpen = false }
                                ) {
                                    streamingCountries.forEach { (code, name) ->
                                        DropdownMenuItem(
                                            text = { Text(name) },
                                            onClick = {
                                                streamingRegion = code
                                                streamingProviderId = 0
                                                countryMenuOpen = false
                                            }
                                        )
                                    }
                                }
                            }
                            if (streamingRegion.isNotBlank()) {
                                if (streamingProvidersLoading) {
                                    LinearProgressIndicator(Modifier.fillMaxWidth())
                                }
                                streamingProvidersError?.let {
                                    Text("Providers unavailable: $it")
                                }
                                var providerMenuOpen by remember { mutableStateOf(false) }
                                Box {
                                    OutlinedButton(
                                        onClick = { providerMenuOpen = true },
                                        enabled = !streamingProvidersLoading
                                    ) {
                                        Text(
                                            streamingProviders.firstOrNull {
                                                it.id == streamingProviderId
                                            }?.name ?: "Any service (no provider filter)"
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = providerMenuOpen,
                                        onDismissRequest = { providerMenuOpen = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Any service (no provider filter)") },
                                            onClick = {
                                                streamingProviderId = 0
                                                providerMenuOpen = false
                                            }
                                        )
                                        streamingProviders.forEach { provider ->
                                            DropdownMenuItem(
                                                text = { Text(provider.name) },
                                                onClick = {
                                                    streamingProviderId = provider.id
                                                    providerMenuOpen = false
                                                }
                                            )
                                        }
                                    }
                                }
                                Text(
                                    if (streamingProviderId == 0)
                                        "Country selected for availability details; " +
                                            "recommendations are not restricted by service."
                                    else
                                        "Recommendations must be listed for subscription, " +
                                            "free or ad-supported streaming on this service.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        item {
                            Spacer(Modifier.height(8.dp))

                            Text(
                                "Minimum TMDB Rating",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                String.format(
                                    Locale.US,
                                    "%.1f / 10",
                                    minimumRating
                                ),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Slider(
                                value = minimumRating,
                                onValueChange = { minimumRating = it },
                                valueRange = 0f..9f,
                                steps = 17,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(
                                if (minimumRating == 0f) {
                                    "No minimum rating"
                                } else {
                                    "Only titles rated at least " +
                                        String.format(
                                            Locale.US,
                                            "%.1f",
                                            minimumRating
                                        ) +
                                        " on TMDB"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        item {
                            Text(
                                "Release years",
                                style = MaterialTheme
                                    .typography.titleMedium
                            )

                            Row(
                                horizontalArrangement =
                                    Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = startYearText,
                                    onValueChange = {
                                        startYearText =
                                            it.filter { char ->
                                                char.isDigit()
                                            }.take(4)
                                    },
                                    label = { Text("From") },
                                    keyboardOptions =
                                        KeyboardOptions(
                                            keyboardType =
                                                KeyboardType.Number
                                        ),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )

                                OutlinedTextField(
                                    value = endYearText,
                                    onValueChange = {
                                        endYearText =
                                            it.filter { char ->
                                                char.isDigit()
                                            }.take(4)
                                    },
                                    label = { Text("To") },
                                    keyboardOptions =
                                        KeyboardOptions(
                                            keyboardType =
                                                KeyboardType.Number
                                        ),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }


                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Step 45: Reset applied filters
                        OutlinedButton(
                            onClick = {
                                val reset = defaultFilters

                                selectedGenres = reset.genreIds
                                selectedFilmTypes = reset.filmClassifications
                                rRatedOnly = reset.rRatedOnly
                                matchAll = reset.matchAll
                                startYearText = reset.startYear.toString()
                                endYearText = reset.endYear.toString()
                                minimumRating = reset.minRating.toFloat()
                                originalLanguageFilter =
                                    reset.originalLanguageFilter
                                streamingRegion = reset.streamingRegion
                                streamingProviderId =
                                    reset.streamingProviderId

                                savedCategoryFilters[selectedCategory] = reset
                                saveCategoryFilters(
                                    context,
                                    selectedCategory,
                                    reset
                                )

                                seenIds = emptySet()
                                recommendations = emptyList()
                                navigationStack.clear()
                                filtersExpanded = false

                                if (activeFilters == reset) {
                                    rollNumber++
                                } else {
                                    activeFilters = reset
                                }
                            },
                            enabled = !loading,
                            modifier = Modifier.weight(1f),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.error
                            ),
                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Reset to Defaults")
                        }

                        Button(
                            onClick = {
                                val from = startYearText.toIntOrNull()
                                val to = endYearText.toIntOrNull()

                                if (
                                    from == null ||
                                    to == null ||
                                    from < 1874 ||
                                    to > currentYear ||
                                    from > to
                                ) {
                                    error = "Enter a valid year range between 1874 and $currentYear."
                                } else {
                                    val newFilters = MovieFilters(
                                        genreIds = selectedGenres.toSet(),
                                        matchAll = matchAll,
                                        startYear = from,
                                        endYear = to,
                                        minRating = minimumRating.toDouble(),
                                        originalLanguageFilter =
                                            originalLanguageFilter,
                                        streamingRegion = streamingRegion,
                                        streamingProviderId = streamingProviderId,
                                        filmClassifications = if (selectedCategory == ContentCategory.FILMS) {
                                            selectedFilmTypes
                                        } else emptySet(),
                                        rRatedOnly = selectedCategory == ContentCategory.FILMS && rRatedOnly
                                    )

                                    savedCategoryFilters[selectedCategory] =
                                        newFilters
                                    saveCategoryFilters(
                                        context,
                                        selectedCategory,
                                        newFilters
                                    )

                                    seenIds = emptySet()
                                    recommendations = emptyList()
                                    filtersExpanded = false

                                    if (newFilters == activeFilters) {
                                        rollNumber++
                                    } else {
                                        activeFilters = newFilters
                                    }
                                }
                            },
                            enabled = !loading,
                            modifier = Modifier.weight(1f),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text("Apply Filters")
                        }
                    }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))

                Button(
                        // SCREENROULETTE_ACCESSIBILITY_STEP25
                        onClick = {
                            spinPage = 0
                            spinScreenOpen = true
                            rollNumber++
                        },
                        modifier = Modifier.semantics {
                            contentDescription =
                                "Spin for new recommendations"
                        }.fillMaxWidth().heightIn(min = 58.dp),
                        enabled = !loading,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("SPIN  •  $spinQuantity PICKS", style = MaterialTheme.typography.titleMedium)
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${recommendations.size} titles",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics {
                            liveRegion =
                                androidx.compose.ui.semantics.LiveRegionMode.Polite
                        }
                    )

                Spacer(Modifier.height(12.dp))

                if (loading) {
                    RouletteLoadingIndicator()
                    Spacer(Modifier.height(12.dp))
                }

                error?.let {
                    Text(
                        it,
                        modifier = Modifier.semantics {
                            liveRegion =
                                androidx.compose.ui.semantics.LiveRegionMode.Assertive
                        },
                        color = MaterialTheme.colorScheme.error
                    )

                    Spacer(Modifier.height(12.dp))
                }

                if (!filtersExpanded && recommendations.isNotEmpty()) {
                    val preview = recommendations.first()
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                spinPage = 0
                                spinScreenOpen = true
                            },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MoviePoster(preview, Modifier.width(92.dp).height(138.dp), large = true)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("LATEST SPIN", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary)
                                Text(preview.title, style = MaterialTheme.typography.titleLarge,
                                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("${preview.year}  •  TMDB ${preview.rating}/10",
                                    style = MaterialTheme.typography.bodySmall)
                                Text("View all ${recommendations.size} picks  →",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        } else {
            MovieDetailsScreen(
                movie = selectedMovie,
                category = selectedTitle.category,
                streamingRegion = savedCategoryFilters[selectedTitle.category]?.streamingRegion.orEmpty(),
                padding = innerPadding,
                catalog = catalog,
                onBack = { goBack() },
                isWatchlisted = watchlist.any {
                    it.movie.id == selectedMovie.id &&
                        it.category == selectedTitle.category
                },
                onToggleWatchlist = {
                    toggleWatchlist(selectedMovie, selectedTitle.category)
                },
                onMovieSelected = {
                    navigationStack.add(WatchlistEntry(it, selectedTitle.category))
                }
            )
        }
    }
}

@Composable
private fun MoviePoster(
    movie: Movie,
    modifier: Modifier = Modifier,
    large: Boolean = false
) {
    val context = LocalContext.current
    val url = posterUrl(movie.posterPath, large)

    if (url == null) {
        Surface(
            modifier = modifier,
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "No poster",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        val request = remember(context, url) {
            coil3.request.ImageRequest.Builder(context)
                .data(url)
                .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                .build()
        }

        AsyncImage(
            model = request,
            contentDescription = "Poster for ${movie.title}",
            modifier = modifier,
            contentScale = ContentScale.Crop,
            placeholder = androidx.compose.ui.res.painterResource(
                android.R.drawable.ic_menu_gallery
            ),
            error = androidx.compose.ui.res.painterResource(
                android.R.drawable.ic_menu_report_image
            )
        )
    }
}

// Step 42: Compact recommendation cards
// Step 43: Streaming availability on cards
@Composable
internal fun MovieCard(
    movie: Movie,
    category: ContentCategory,
    streamingRegion: String,
    catalog: TitleCatalog,
    onClick: () -> Unit
) {
    var availability by remember(
        movie.id, category, streamingRegion
    ) {
        mutableStateOf<StreamingAvailability?>(null)
    }

    var availabilityLoading by remember(
        movie.id, category, streamingRegion
    ) {
        mutableStateOf(streamingRegion.isNotBlank())
    }

    var availabilityError by remember(
        movie.id, category, streamingRegion
    ) {
        mutableStateOf(false)
    }

    LaunchedEffect(movie.id, category, streamingRegion) {
        availability = null
        availabilityError = false
        availabilityLoading = streamingRegion.isNotBlank()

        if (streamingRegion.isNotBlank()) {
            try {
                availability = fetchStreamingAvailability(
                    movie.id,
                    category,
                    streamingRegion
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                availabilityError = true
            } finally {
                availabilityLoading = false
            }
        }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            MoviePoster(
                movie = movie,
                modifier = Modifier
                    .width(90.dp)
                    .height(135.dp)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    text = if (category == ContentCategory.TV_SERIES && 99 in movie.genreIds) {
                        "Documentary series • ${movie.year}"
                    } else if (category == ContentCategory.TV_SERIES) {
                        "TV Series • ${movie.year}"
                    } else if (category == ContentCategory.DOCUMENTARIES) {
                        "Documentary • ${movie.year}"
                    } else {
                        "Film • ${movie.year}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                TitleRatings(movie, category, catalog)
                if (movie.originalLanguage.isNotBlank()) {
                    Text(
                        movie.originalLanguage.uppercase(Locale.ROOT),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = titleGenreLabel(movie, category),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (streamingRegion.isNotBlank()) {
                    HorizontalDivider()

                    val streamingText = when {
                        availabilityLoading ->
                            "Checking streaming services…"

                        availabilityError ->
                            "Streaming information unavailable"

                        availability == null ->
                            "Streaming information unavailable"

                        availability!!.subscription.isNotEmpty() ->
                            "Streaming: " +
                                availability!!.subscription.joinToString(", ")

                        else ->
                            "No streaming information reported"
                    }

                    Text(
                        text = streamingText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                ShareTitle(movie, category, catalog)
                Text(
                    text = "View details",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun SpinResultsScreen(
    movies: List<Movie>,
    category: ContentCategory,
    currentPage: Int,
    loading: Boolean,
    error: String?,
    streamingRegion: String,
    catalog: TitleCatalog,
    padding: PaddingValues,
    onBack: () -> Unit,
    onPageChange: (Int) -> Unit,
    onMovieSelected: (Movie) -> Unit
) {
    val movie = movies.getOrNull(currentPage)
    var streamingInfo by remember(movie?.id, category, streamingRegion) {
        mutableStateOf<String?>(null)
    }
    LaunchedEffect(movie?.id, category, streamingRegion) {
        streamingInfo = null
        if (movie != null && streamingRegion.isNotBlank()) {
            streamingInfo = try {
                val availability = fetchStreamingAvailability(movie.id, category, streamingRegion)
                availability.subscription.takeIf { it.isNotEmpty() }
                    ?.joinToString(", ")?.let { "Streaming: $it" }
                    ?: "No streaming information reported"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "Streaming information unavailable"
            }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF09090B))
            .padding(padding)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("← Back") }
            Spacer(Modifier.weight(1f))
            Text(
                if (movies.isNotEmpty()) "${currentPage + 1} / ${movies.size}" else "YOUR PICKS",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(12.dp))
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(MaterialTheme.colorScheme.primary))
        AnimatedContent(
            targetState = movie,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                (fadeIn(tween(420)) + slideInHorizontally(tween(420)) { it / 7 }) togetherWith
                    fadeOut(tween(180))
            },
            label = "spin-film-reveal"
        ) { revealedMovie ->
            if (revealedMovie != null) {
                Box(Modifier.fillMaxSize()) {
                    MoviePoster(
                        movie = revealedMovie,
                        modifier = Modifier.fillMaxSize(),
                        large = true
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x18000000),
                                        Color(0x4D000000),
                                        Color(0xF5000000)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "${category.name.replace('_', ' ')}  •  ${revealedMovie.year}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            revealedMovie.title,
                            style = MaterialTheme.typography.headlineLarge,
                            color = Color.White
                        )
                        TitleRatings(
                            revealedMovie,
                            category,
                            catalog,
                            color = Color.White
                        )
                        Text(
                            revealedMovie.overview.ifBlank { "A title selected for your next movie night." },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFE6E1E1),
                            maxLines = 4,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        streamingInfo?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onMovieSelected(revealedMovie) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Details") }
                            ShareTitle(revealedMovie, category, catalog)
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (loading) RouletteLoadingIndicator()
                    Spacer(Modifier.height(18.dp))
                    Text(
                        if (loading) "The roulette is choosing…" else error ?: "No films to show",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    if (!loading) {
                        Spacer(Modifier.height(18.dp))
                        TextButton(onClick = onBack) { Text("Back to home") }
                    }
                }
            }
        }
        if (movies.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111113))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(
                    onClick = { onPageChange((currentPage - 1).coerceAtLeast(0)) },
                    enabled = currentPage > 0
                ) { Text("Previous") }
                Text("${currentPage + 1} of ${movies.size}", color = Color.White)
                Button(
                    onClick = { onPageChange((currentPage + 1).coerceAtMost(movies.lastIndex)) },
                    enabled = currentPage < movies.lastIndex
                ) { Text("Next") }
            }
        }
    }
}

@Composable
private fun MovieDetailsScreen(
    movie: Movie,
    category: ContentCategory,
    streamingRegion: String,
    padding: PaddingValues,
    catalog: TitleCatalog,
    onBack: () -> Unit,
    isWatchlisted: Boolean,
    onToggleWatchlist: () -> Unit,
    onMovieSelected: (Movie) -> Unit
) {
    var streamingAvailability by remember(movie.id, streamingRegion) {
        mutableStateOf<StreamingAvailability?>(null)
    }
    var streamingError by remember(movie.id, streamingRegion) {
        mutableStateOf<String?>(null)
    }
    var streamingLoading by remember(movie.id, streamingRegion) {
        mutableStateOf(false)
    }

    LaunchedEffect(movie.id, category, streamingRegion) {
        streamingAvailability = null
        streamingError = null
        if (streamingRegion.isNotBlank()) {
            streamingLoading = true
            try {
                streamingAvailability = fetchStreamingAvailability(
                    movie.id, category, streamingRegion
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                streamingError = e.message
            } finally {
                streamingLoading = false
            }
        }
    }

    var similarMovies by remember(movie.id, category) {
        mutableStateOf<List<Movie>>(emptyList())
    }



    var similarLoading by remember(movie.id, category) {
        mutableStateOf(true)
    }



    var similarError by remember(movie.id, category) {
        mutableStateOf<String?>(null)
    }



    LaunchedEffect(movie.id, category, catalog) {
        similarLoading = true
        similarError = null

        try {
            similarMovies = catalog.similar(movie.id, category)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            similarError =
                e.message ?: "Unable to load similar films"
        } finally {
            similarLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
    ) {
        TextButton(
            onClick = onBack,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Text("← Back")
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = 24.dp
            ),
            verticalArrangement =
                Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    movie.title,
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            item {
                Button(
                    onClick = onToggleWatchlist,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (isWatchlisted) {
                            "Remove from Watchlist"
                        } else {
                            "Save to Watchlist"
                        }
                    )
                }
            }

            item {
                MoviePoster(
                    movie = movie,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    large = true
                )
            }

            item {
                Text(
                    "Release year: ${movie.year}"
                )

                Text(
                    "Genres: ${titleGenreLabel(movie, category)}"
                )
            }

            item {
                TitleRatings(movie, category, catalog)
                ShareTitle(movie, category, catalog)
            }

            item {
                Text(
                    "Streaming availability",
                    style = MaterialTheme.typography.titleLarge
                )
                if (streamingRegion.isBlank()) {
                    Text("Worldwide discovery. Select a country in Filters " +
                        "to see streaming availability.")
                } else if (streamingLoading) {
                    CircularProgressIndicator()
                } else if (streamingError != null) {
                    Text("Availability unavailable: $streamingError")
                } else {
                    val availability = streamingAvailability ?: StreamingAvailability()
                    Text("Country: " + (
                        streamingCountries.firstOrNull { it.first == streamingRegion }
                            ?.second ?: streamingRegion
                    ))
                    Text("Subscription / free / ads: " +
                        availability.subscription.ifEmpty { listOf("Not listed") }
                            .joinToString(", "))
                    Text(
                        "Provider information supplied by TMDB/JustWatch; " +
                            "availability may change.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            item {
                Text(
                    "Synopsis",
                    style = MaterialTheme.typography.titleLarge
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    movie.overview.ifBlank {
                        "No synopsis available."
                    }
                )
            }

            item {
                Text(
                    "You Might Also Like",
                    style = MaterialTheme.typography.titleLarge
                )
            }

            if (similarLoading) {
                item {
                    CircularProgressIndicator()
                }
            } else if (similarError != null) {
                item {
                    Text(
                        "Similar films unavailable: $similarError",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else if (similarMovies.isEmpty()) {
                item {
                    Text("No similar films found.")
                }
            } else {
                items(
                    similarMovies,
                    key = { it.id }
                ) { similar ->
                    MovieCard(
                        movie = similar,
                        category = category,
                        streamingRegion = streamingRegion,
                        catalog = catalog
                    ) {
                        onMovieSelected(similar)
                    }
                }
            }
        }
    }
}
