package com.hellojgl.screenroulette

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TitleFeaturesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val firstTitle = Movie(42, "Fixture Premiere", "2024", "8.1", "A synopsis", null, setOf(18))
    private val links = TitleLinks("https://www.imdb.com/title/tt1234567/", "https://www.youtube.com/watch?v=12345678901")

    private class IsolatedSettings(context: Context) : ContextWrapper(context) {
        override fun getSharedPreferences(name: String, mode: Int) =
            super.getSharedPreferences("${name}_title_feature_test", mode)
    }

    private inner class FixtureCatalog : TitleCatalog {
        val calls = mutableListOf<Pair<Int, MovieFilters>>()
        override suspend fun recommendations(
            category: ContentCategory, excludedIds: Set<Int>, filters: MovieFilters, quantity: Int
        ): List<Movie> {
            calls.add(quantity to filters)
            val known = FilmClassification.entries.toSet()
            val candidates = (100..180).map {
                firstTitle.copy(id = it, title = "Roulette title $it", classifications = known)
            }
            return selectSpinRecommendations(candidates, excludedIds, filters, quantity)
        }

        override suspend fun search(query: String) = if (query == "Premiere") {
            listOf(WatchlistEntry(firstTitle, ContentCategory.FILMS))
        } else emptyList()

        override suspend fun ratings(movieId: Int, category: ContentCategory) = ImdbInfo("7.8", "92%")
        override suspend fun links(movieId: Int, category: ContentCategory) = links
        override suspend fun similar(movieId: Int, category: ContentCategory) = emptyList<Movie>()
    }

    @Test
    fun searchAndBackKeepTheSpinAndDisplayMovieRatings() {
        val context = IsolatedSettings(compose.activity)
        context.getSharedPreferences("screenroulette_settings", Context.MODE_PRIVATE).edit().clear().commit()
        val catalog = FixtureCatalog()
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MaterialTheme { ScreenRouletteScreen(AppearanceMode.DARK, {}, catalog) }
            }
        }
        compose.onNodeWithText("5 titles").assertIsDisplayed()
        compose.onNodeWithText("Search titles").performClick()
        compose.onNodeWithText("Title").performTextInput("Premiere")
        compose.onNodeWithText("Search TMDB").performClick()
        compose.onNodeWithText("Fixture Premiere").assertIsDisplayed()
        compose.onNodeWithText("TMDB: 8.1/10").assertIsDisplayed()
        compose.onNodeWithText("IMDb: 7.8/10").assertIsDisplayed()
        compose.onNodeWithText("Rotten Tomatoes: 92%").assertIsDisplayed()
        compose.onNodeWithText("Fixture Premiere").performClick()
        compose.onNodeWithText("♡ Favorite").assertIsDisplayed()
        compose.onNodeWithText("← Back").performClick()
        compose.onNodeWithText("Fixture Premiere").assertIsDisplayed()
        compose.onNodeWithText("← Back to recommendations").performClick()
        compose.onNodeWithText("5 titles").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, catalog.calls.size) }
    }

    @Test
    fun spinSettingsAndMultipleFilmCollectionsUseSavedPreferences() {
        val context = IsolatedSettings(compose.activity)
        val preferences = context.getSharedPreferences("screenroulette_settings", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        val catalog = FixtureCatalog()
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MaterialTheme { ScreenRouletteScreen(AppearanceMode.DARK, {}, catalog) }
            }
        }
        for (quantity in listOf(1, 3, 10, 5)) {
            compose.onNodeWithText("Settings").performClick()
            compose.onNodeWithText("Recommendations per spin").assertIsDisplayed()
            compose.onNodeWithText("$quantity").performClick()
            compose.onNodeWithText("Back").performClick()
            compose.onNodeWithContentDescription("Spin for new recommendations").performClick()
            compose.onNodeWithText("$quantity picks").assertIsDisplayed()
            assertEquals(quantity, compose.onAllNodesWithText("Roulette title", substring = true).fetchSemanticsNodes().size)
            assertEquals(quantity, preferences.getInt("spin_quantity", 0))
            compose.onNodeWithText("← Back").performClick()
        }
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("All Films").assertIsDisplayed()
        compose.onNodeWithText("Box Office").performClick()
        compose.onNodeWithText("Film Festivals").performClick()
        compose.onNodeWithText("Independent Cinema").performClick()
        compose.onNodeWithText("Apply Filters").performClick()
        compose.runOnIdle {
            assertEquals(FilmClassification.entries.toSet(), catalog.calls.last().second.filmClassifications)
            val json = JSONObject(preferences.getString("filters_FILMS", null)!!)
            assertEquals(3, json.getJSONArray("filmClassifications").length())
        }
    }

    @Test
    fun shareOffersBothLinksAndStartsAndroidChooser() {
        val catalog = FixtureCatalog()
        compose.setContent { MaterialTheme { ShareTitle(firstTitle, ContentCategory.FILMS, catalog) } }
        compose.onNodeWithText("Share").performClick()
        compose.onNodeWithText("IMDb Link").assertIsDisplayed()
        compose.onNodeWithText("YouTube Trailer").assertIsDisplayed()
        val outgoing = titleShareIntent(shareText(firstTitle, links, ShareChoice.BOTH)!!)
        assertEquals(Intent.ACTION_SEND, outgoing.action)
        assertEquals("text/plain", outgoing.type)
        assertTrue(outgoing.getStringExtra(Intent.EXTRA_TEXT)!!.startsWith("Fixture Premiere (2024)"))
        compose.onNodeWithText("Both").performClick()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        try {
            compose.waitUntil(5_000) {
                val active = automation.rootInActiveWindow?.packageName?.toString().orEmpty()
                active.endsWith("intentresolver") || active == "android"
            }
        } finally {
            automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
    }

    @Test
    fun searchMetadataDistinguishesMoviesAndSeriesWithTheSameId() {
        val results = parseTitleSearch(JSONObject("""
            {"results":[
              {"id":22,"media_type":"movie","title":"Documentary Film","genre_ids":[99]},
              {"id":22,"media_type":"tv","name":"Documentary Series","genre_ids":[99]},
              {"id":23,"media_type":"person","name":"An actor"},
              {"id":24,"media_type":"movie","title":"Adult title","adult":true}
            ]}
        """.trimIndent()))
        assertEquals(listOf(ContentCategory.DOCUMENTARIES, ContentCategory.TV_SERIES), results.map { it.category })
        val details = JSONObject("""
            {"revenue":90000,"release_dates":{"results":[{"release_dates":[
              {"type":1,"note":"Sundance Film Festival"},{"type":3,"note":"General release"}
            ]}]},"keywords":{"keywords":[{"name":"independent film"}]}}
        """.trimIndent())
        assertEquals(FilmClassification.entries.toSet(), filmClassifications(details))
    }

    @Test
    fun settingsPageShowsThemeAndFiltersAndAppliesUsRRating() {
        val context = IsolatedSettings(compose.activity)
        context.getSharedPreferences("screenroulette_settings", Context.MODE_PRIVATE)
            .edit().clear().commit()
        val catalog = FixtureCatalog()
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MaterialTheme { ScreenRouletteScreen(AppearanceMode.DARK, {}, catalog) }
            }
        }
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Black & Red").assertIsDisplayed()
        compose.onNodeWithText("Filters").assertIsDisplayed()
        compose.onNodeWithText("R-rated only").assertIsDisplayed().performClick()
        compose.onNodeWithText("Apply Filters").performClick()
        compose.runOnIdle {
            assertTrue(catalog.calls.last().second.rRatedOnly)
        }
    }

    @Test
    fun resultsShowAllPicksAndDetailsIncludeTrailerFavoriteAndShare() {
        val context = IsolatedSettings(compose.activity)
        val preferences = context.getSharedPreferences("screenroulette_settings", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        preferences.edit().putInt("spin_quantity", 5).commit()
        val catalog = FixtureCatalog()
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MaterialTheme { ScreenRouletteScreen(AppearanceMode.DARK, {}, catalog) }
            }
        }
        compose.onNodeWithContentDescription("Spin for new recommendations").performClick()
        compose.onNodeWithText("5 picks").assertIsDisplayed()
        assertEquals(5, compose.onAllNodesWithText("Roulette title", substring = true).fetchSemanticsNodes().size)
        compose.onAllNodesWithText("Roulette title", substring = true)[0].performClick()
        compose.onNodeWithText("Synopsis").assertIsDisplayed()
        compose.onNodeWithText("TMDB: 8.1/10").assertIsDisplayed()
        compose.onNodeWithText("♡ Favorite").assertIsDisplayed()
        compose.onNodeWithText("Share").assertIsDisplayed()
        compose.onNodeWithText("▶ Trailer").assertIsDisplayed()
    }
}
