package com.hellojgl.screenroulette

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException

internal fun titleShareIntent(text: String): Intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_TEXT, text)
}

private fun openShareSheet(context: Context, text: String) {
    context.startActivity(Intent.createChooser(titleShareIntent(text), "Share title"))
}

@Composable
internal fun ShareTitle(
    movie: Movie,
    category: ContentCategory,
    catalog: TitleCatalog,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var open by remember(movie.id, category) { mutableStateOf(false) }
    var links by remember(movie.id, category) { mutableStateOf<TitleLinks?>(null) }
    var failed by remember(movie.id, category) { mutableStateOf(false) }
    TextButton(
        onClick = { failed = false; open = true },
        modifier = modifier.semantics { contentDescription = "Share ${movie.title}" }
    ) { Text(if (compact) "↗" else "Share") }

    if (!open) return
    LaunchedEffect(movie.id, category, catalog) {
        if (links != null) return@LaunchedEffect
        try {
            links = catalog.links(movie.id, category)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Share ${movie.title}") },
        text = {
            Column {
                when {
                    failed -> Text("Unable to load share links. Try again.")
                    links == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    links?.imdb == null && links?.trailer == null -> Text("No IMDb link or trailer is available.")
                }
                ShareChoice.entries.forEach { choice ->
                    val text = links?.let { shareText(movie, it, choice) }
                    TextButton(
                        enabled = text != null,
                        onClick = {
                            if (text != null) {
                                open = false
                                openShareSheet(context, text)
                            }
                        }
                    ) { Text(choice.label) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } }
    )
}

@Composable
internal fun TrailerTitle(
    movie: Movie,
    category: ContentCategory,
    catalog: TitleCatalog,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var requestId by remember(movie.id, category) { mutableStateOf(0) }
    var loading by remember(movie.id, category) { mutableStateOf(false) }
    LaunchedEffect(movie.id, category, catalog, requestId) {
        if (requestId == 0) return@LaunchedEffect
        loading = true
        val trailerUrl = try {
            catalog.links(movie.id, category).trailer
                ?: "https://www.youtube.com/results?search_query=${Uri.encode("${movie.title} ${movie.year} official trailer")}"
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            "https://www.youtube.com/results?search_query=${Uri.encode("${movie.title} ${movie.year} official trailer")}"
        }
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(trailerUrl)))
        } catch (_: Exception) {
            Toast.makeText(context, "No app is available to open the trailer", Toast.LENGTH_SHORT).show()
        } finally {
            loading = false
        }
    }
    TextButton(
        enabled = !loading,
        onClick = { requestId++ },
        modifier = modifier.semantics { contentDescription = "Watch trailer for ${movie.title}" }
    ) {
        Text(if (loading) "…" else if (compact) "▶" else "▶ Trailer")
    }
}

@Composable
internal fun TitleRatings(
    movie: Movie,
    category: ContentCategory,
    catalog: TitleCatalog,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    var external by remember(movie.id, category, catalog) { mutableStateOf(ImdbInfo()) }
    LaunchedEffect(movie.id, category, catalog) {
        try {
            external = catalog.ratings(movie.id, category)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            external = ImdbInfo()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("TMDB: ${ratingOutOfTen(movie.rating)}", style = MaterialTheme.typography.labelMedium, color = color)
        Text("IMDb: ${ratingOutOfTen(external.imdbRating)}", style = MaterialTheme.typography.labelMedium, color = color)
        Text("Rotten Tomatoes: ${external.rottenTomatoes}", style = MaterialTheme.typography.labelMedium, color = color)
    }
}

internal fun ratingOutOfTen(value: String): String =
    if (value.toDoubleOrNull()?.let { it in 0.0..10.0 } == true) "$value/10" else "N/A"

@Composable
internal fun TitleSearchScreen(
    padding: PaddingValues,
    query: String,
    submittedQuery: String,
    results: List<WatchlistEntry>,
    loading: Boolean,
    error: String?,
    catalog: TitleCatalog,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onBack: () -> Unit,
    onTitleSelected: (WatchlistEntry) -> Unit
) {
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("← Back to recommendations") }
        Text("Search titles", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Title") },
            placeholder = { Text("Film, series or documentary") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); onSearch() })
        )
        Button(onClick = { focus.clearFocus(); onSearch() }, enabled = query.isNotBlank()) {
            Text("Search TMDB")
        }
        when {
            error != null -> Text(error, color = MaterialTheme.colorScheme.error)
            loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            submittedQuery.isBlank() -> Text("Enter the name of a film, series or documentary.")
            results.isEmpty() -> Text("No titles found for “$submittedQuery”.")
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(results, key = { "${it.category.name}:${it.movie.id}" }) { entry ->
                MovieCard(entry.movie, entry.category, "", catalog) { onTitleSelected(entry) }
            }
        }
    }
}
