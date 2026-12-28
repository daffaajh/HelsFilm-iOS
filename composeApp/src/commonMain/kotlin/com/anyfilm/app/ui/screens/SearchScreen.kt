package com.anyfilm.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anyfilm.app.data.AppStorage
import com.anyfilm.app.data.Movie
import com.anyfilm.app.data.Provider
import com.anyfilm.app.data.TrendingTopics
import com.anyfilm.app.data.provider.SharedAniFamClient
import com.anyfilm.app.data.provider.SharedMovieBoxClient
import com.anyfilm.app.data.provider.parseMovieBoxPage
import com.anyfilm.app.theme.CanvasDark
import com.anyfilm.app.theme.EditorialType
import com.anyfilm.app.theme.Graphite
import com.anyfilm.app.theme.HairlineDark
import com.anyfilm.app.theme.JazeeraOrange
import com.anyfilm.app.theme.Spacing
import com.anyfilm.app.theme.TextHeadline
import com.anyfilm.app.theme.TextPrimary
import com.anyfilm.app.theme.TextSecondary
import com.anyfilm.app.ui.components.ChoicePill
import com.anyfilm.app.ui.components.ErrorBlock
import com.anyfilm.app.ui.components.LoadingBlock
import com.anyfilm.app.ui.components.NetworkImage
import com.anyfilm.app.ui.components.SectionEyebrow
import com.anyfilm.app.ui.components.friendlyErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MAX_SEARCH_SUGGESTIONS = 8
private const val MAX_SEARCH_HISTORY = 5
private const val SEARCH_HISTORY_KEY = "search_history"

/** Last few searched terms, newest first, persisted through [AppStorage]. */
private object SearchHistoryStore {
    fun load(): List<String> =
        AppStorage.getString(SEARCH_HISTORY_KEY)
            ?.split('\n')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            ?.take(MAX_SEARCH_HISTORY)
            .orEmpty()

    fun save(entries: List<String>) {
        val trimmed = entries
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_SEARCH_HISTORY)
        if (trimmed.isEmpty()) {
            AppStorage.remove(SEARCH_HISTORY_KEY)
        } else {
            AppStorage.putString(SEARCH_HISTORY_KEY, trimmed.joinToString("\n"))
        }
    }

    /**
     * Pushes [query] to the front. An entry that is just a prefix typed on the
     * way to this query (e.g. "bat" before "batman") is replaced, not kept.
     */
    fun record(query: String, current: List<String>): List<String> {
        val q = query.trim()
        if (q.length < 2) return current
        var rest = current.filterNot { it.equals(q, ignoreCase = true) }
        if (rest.firstOrNull()?.let { q.startsWith(it, ignoreCase = true) } == true) {
            rest = rest.drop(1)
        }
        val updated = (listOf(q) + rest).take(MAX_SEARCH_HISTORY)
        save(updated)
        return updated
    }

    fun remove(query: String, current: List<String>): List<String> {
        val updated = current.filterNot { it.equals(query, ignoreCase = true) }
        save(updated)
        return updated
    }
}

/**
 * Trending MovieBox titles, fetched once per app session and reused for the
 * local half of the search suggestions. Failures are cached too, so typing
 * never retries the request on every keystroke.
 */
private object TrendingSuggestionCache {
    private var movies: List<Movie>? = null

    suspend fun get(): List<Movie> {
        movies?.let { return it }
        val fetched = try {
            SharedMovieBoxClient.trendingMovies()
        } catch (c: CancellationException) {
            throw c
        } catch (_: Exception) {
            emptyList()
        }
        movies = fetched
        return fetched
    }
}

/**
 * Dedupes by provider+id and floats the closest title matches first:
 * exact → prefix → contains → rest, shorter titles first inside each bucket.
 */
internal fun rankSearchResults(query: String, items: List<Movie>): List<Movie> {
    val q = query.trim().lowercase()
    val distinct = items.distinctBy { "${it.provider}:${it.id}" }
    if (q.isEmpty()) return distinct
    return distinct.sortedWith(
        compareByDescending<Movie> { it.title.trim().lowercase() == q }
            .thenByDescending { it.title.lowercase().startsWith(q) }
            .thenByDescending { it.title.lowercase().contains(q) }
            .thenBy { it.title.length }
            .thenByDescending { it.year?.toIntOrNull() ?: 0 },
    )
}

/** Result ordering offered above the list. */
private enum class SearchSort(val label: String) {
    Relevance("Relevansi"),
    Newest("Terbaru"),
}

/** Category & genre filter chips: support both result filtering and 1-tap exploration. */
private enum class ExploreChip(val label: String, val exploreQuery: String?) {
    Semua("Semua", null),
    Film("Film", "movie"),
    Serial("Serial", "series"),
    Anime("Anime", "anime"),
    Drakor("Drakor", "korean"),
    Action("Action", "action"),
    Horror("Horror", "horror"),
    SciFi("Sci-Fi", "sci-fi"),
    Komedi("Komedi", "comedy"),
    Year2025("2025", "2025"),
}

private fun filterResultsByChip(items: List<Movie>, chip: ExploreChip): List<Movie> = when (chip) {
    ExploreChip.Semua -> items
    ExploreChip.Anime -> items.filter { it.provider == Provider.AniFam }
    ExploreChip.Film, ExploreChip.Serial -> items.filter { it.provider == Provider.MovieBox }
    ExploreChip.Year2025 -> items.filter { it.year?.contains("2025") == true }
    ExploreChip.Drakor,
    ExploreChip.Action,
    ExploreChip.Horror,
    ExploreChip.SciFi,
    ExploreChip.Komedi,
    -> items
}

/**
 * Relevance keeps the order from [rankSearchResults]. Newest orders by year
 * because [Movie] carries no release date; undated titles go last.
 */
private fun applySearchSort(items: List<Movie>, sort: SearchSort): List<Movie> = when (sort) {
    SearchSort.Relevance -> items
    SearchSort.Newest -> items.sortedWith(
        compareByDescending<Movie> { it.year?.toIntOrNull() ?: Int.MIN_VALUE }
            .thenBy { it.title.lowercase() },
    )
}

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpen: (Movie) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Movie>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var noResults by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var suggestions by remember { mutableStateOf<List<Movie>>(emptyList()) }
    var history by remember { mutableStateOf(SearchHistoryStore.load()) }
    var activeChip by remember { mutableStateOf(ExploreChip.Semua) }
    var sort by remember { mutableStateOf(SearchSort.Relevance) }
    // Catalog paging for the current query: the page already shown and whether more may exist.
    var movieBoxPage by remember { mutableStateOf(0) }
    var hasMoreMovieBox by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var loadMoreError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    // Debounced suggestions while the query is still short (1-2 chars). Keyed
    // on the query so a new keystroke cancels the previous job.
    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.length !in 1..2) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        val local = rankSearchResults(
            trimmed,
            TrendingSuggestionCache.get().filter { it.title.contains(trimmed, ignoreCase = true) },
        )
        val aniFam = try {
            SharedAniFamClient.searchSuggest(trimmed)
        } catch (c: CancellationException) {
            throw c
        } catch (_: Exception) {
            emptyList()
        }
        suggestions = (aniFam + local)
            .distinctBy { "${it.provider}:${it.id}" }
            .take(MAX_SEARCH_SUGGESTIONS)
    }

    val isExploring = query.trim().length < 2 && activeChip != ExploreChip.Semua

    LaunchedEffect(query, activeChip, reload) {
        val trimmed = query.trim()
        if (trimmed.length < 2 && activeChip == ExploreChip.Semua) {
            results = emptyList()
            error = null
            noResults = false
            loading = false
            movieBoxPage = 0
            hasMoreMovieBox = false
            loadMoreError = null
            return@LaunchedEffect
        }
        if (trimmed.length >= 2) {
            delay(450)
        }
        loading = true
        error = null
        noResults = false
        loadMoreError = null

        if (trimmed.length < 2) {
            // 1-tap category exploration when search input is empty.
            var failure: Throwable? = null
            val explored = try {
                when (activeChip) {
                    ExploreChip.Film -> SharedMovieBoxClient.homeSections(2).flatMap { it.movies }
                    ExploreChip.Serial -> SharedMovieBoxClient.homeSections(5).flatMap { it.movies }
                    ExploreChip.Anime -> {
                        val animeHome = runCatching { SharedAniFamClient.homeSections().flatMap { it.movies } }
                            .getOrDefault(emptyList())
                        if (animeHome.isNotEmpty()) animeHome
                        else SharedMovieBoxClient.homeSections(8).flatMap { it.movies }
                    }
                    ExploreChip.Year2025 -> SharedMovieBoxClient.searchMovies("2025")
                        .sortedByDescending { it.year == "2025" }
                    else -> SharedMovieBoxClient.searchMovies(activeChip.exploreQuery ?: activeChip.label)
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                failure = e
                emptyList()
            }
            results = explored.distinctBy { "${it.provider}:${it.id}" }
            movieBoxPage = 0
            hasMoreMovieBox = false
            if (results.isEmpty()) {
                if (failure != null) error = failure.message ?: "Network error" else noResults = true
            }
            loading = false
            return@LaunchedEffect
        }

        history = SearchHistoryStore.record(trimmed, history)
        val effectiveQuery = when (activeChip) {
            ExploreChip.Drakor,
            ExploreChip.Action,
            ExploreChip.Horror,
            ExploreChip.SciFi,
            ExploreChip.Komedi,
            -> "$trimmed ${activeChip.exploreQuery}"
            else -> trimmed
        }
        // Old keystrokes must not overwrite newer ones: let cancellation propagate.
        var movieBoxFailure: Throwable? = null
        val movieBox = try {
            SharedMovieBoxClient.searchMovies(effectiveQuery)
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            movieBoxFailure = e
            emptyList()
        }
        val aniFam = try {
            SharedAniFamClient.search(effectiveQuery)
        } catch (c: CancellationException) {
            throw c
        } catch (_: Exception) {
            emptyList()
        }
        results = rankSearchResults(trimmed, movieBox + aniFam)
        movieBoxPage = if (movieBoxFailure == null) 1 else 0
        hasMoreMovieBox = movieBoxFailure == null && movieBox.isNotEmpty()
        if (results.isEmpty()) {
            if (movieBoxFailure != null) {
                error = movieBoxFailure.message ?: "Network error"
            } else {
                noResults = true
            }
        }
        loading = false
    }

    // Appends the next MovieBox page without touching the results already on screen.
    val loadMoreMovieBox: () -> Unit = {
        val keyword = query.trim()
        val basePage = movieBoxPage
        if (!loadingMore && hasMoreMovieBox && keyword.length >= 2) {
            loadingMore = true
            loadMoreError = null
            scope.launch {
                try {
                    val next = parseMovieBoxPage(SharedMovieBoxClient.search(keyword, basePage + 1))
                    // A newer search may have landed while this page was in flight.
                    if (query.trim() == keyword && movieBoxPage == basePage) {
                        movieBoxPage = basePage + 1
                        if (next.isEmpty()) {
                            hasMoreMovieBox = false
                        } else {
                            results = rankSearchResults(keyword, results + next)
                        }
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    if (query.trim() == keyword && movieBoxPage == basePage) {
                        loadMoreError = e.message ?: "Gagal memuat halaman berikutnya."
                    }
                } finally {
                    loadingMore = false
                }
            }
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(CanvasDark),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onBack)
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("‹ Back", style = EditorialType.bodySm, color = TextSecondary)
        }
        HorizontalDivider(color = HairlineDark)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.lg, bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                textStyle = EditorialType.headlineMd.copy(color = TextHeadline),
                cursorBrush = SolidColor(JazeeraOrange),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                decorationBox = { innerTextField ->
                    Column {
                        if (query.isEmpty()) {
                            Text("Search films…", style = EditorialType.headlineMd, color = TextSecondary)
                        }
                        innerTextField()
                        Spacer(Modifier.height(Spacing.md))
                        HorizontalDivider(color = HairlineDark)
                    }
                },
            )
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier.size(44.dp).clickable { query = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✕", style = EditorialType.bodySm, color = TextSecondary)
                }
            }
        }

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = JazeeraOrange,
                trackColor = Graphite,
            )
        }

        // Horizontal filter & 1-tap category exploration chips.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExploreChip.entries.forEach { chip ->
                ChoicePill(chip.label, selected = activeChip == chip) {
                    activeChip = if (activeChip == chip && chip != ExploreChip.Semua) {
                        ExploreChip.Semua
                    } else {
                        chip
                    }
                }
            }
        }

        if (suggestions.isNotEmpty()) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = "Saran pencarian",
                    style = EditorialType.caption,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                )
                suggestions.forEach { item ->
                    SearchSuggestionRow(item) { query = item.title }
                }
                HorizontalDivider(color = HairlineDark)
            }
        }

        when {
            query.trim().length < 2 && !isExploring -> {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
                ) {
                    if (history.isNotEmpty() && suggestions.isEmpty()) {
                        SearchHistorySection(
                            history = history,
                            onPick = { query = it },
                            onRemove = { history = SearchHistoryStore.remove(it, history) },
                        )
                        Spacer(Modifier.height(Spacing.md))
                    }
                    SectionEyebrow("Trending")
                    Spacer(Modifier.height(Spacing.md))
                    TrendingTopics.chunked(3).forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                            modifier = Modifier.padding(vertical = Spacing.xs),
                        ) {
                            row.forEach { topic ->
                                Text(
                                    text = topic,
                                    style = EditorialType.bodySm,
                                    color = TextPrimary,
                                    modifier = Modifier.clickable { query = topic },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(Spacing.md))
                    Text(
                        text = "Ketik minimal 2 huruf atau pilih kategori di atas untuk menjelajah.",
                        style = EditorialType.caption,
                        color = TextSecondary,
                    )
                }
            }

            error != null -> ErrorBlock(error!!) { reload++ }

            noResults -> NoResults(if (isExploring) activeChip.label else query) { query = it }

            loading && results.isEmpty() -> LoadingBlock(
                label = if (isExploring) "Memuat kategori ${activeChip.label}…" else "Mencari…",
            )

            else -> {
                val filteredResults = if (isExploring) results else filterResultsByChip(results, activeChip)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Urutkan", style = EditorialType.caption, color = TextSecondary)
                    SearchSort.entries.forEach { option ->
                        ChoicePill(option.label, selected = sort == option) { sort = option }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isExploring) {
                            "Eksplorasi ${activeChip.label} · ${filteredResults.size} hasil"
                        } else {
                            "${filteredResults.size} hasil" +
                                if (activeChip != ExploreChip.Semua) " · ${activeChip.label}" else ""
                        },
                        style = EditorialType.caption,
                        color = TextSecondary,
                    )
                }
                val visibleResults = applySearchSort(filteredResults, sort)
                if (visibleResults.isEmpty()) {
                    Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.lg)) {
                        Text(
                            text = "Tidak ada hasil untuk filter ${activeChip.label}.",
                            style = EditorialType.bodySm,
                            color = TextSecondary,
                        )
                    }
                } else {
                    LazyColumn(Modifier.weight(1f)) {
                        items(visibleResults, key = { "${it.provider}:${it.id}" }) { item ->
                            SearchResultRow(item) { onOpen(item) }
                            HorizontalDivider(color = HairlineDark)
                        }
                        if (!isExploring &&
                            activeChip != ExploreChip.Anime &&
                            (hasMoreMovieBox || loadingMore || loadMoreError != null)
                        ) {
                            item {
                                LoadMoreMovieBoxRow(
                                    loading = loadingMore,
                                    error = loadMoreError,
                                    onClick = loadMoreMovieBox,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoResults(query: String, onSuggestion: (String) -> Unit) {
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg, vertical = Spacing.xl),
    ) {
        SectionEyebrow("Tidak ditemukan")
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = "\"$query\" tidak ditemukan.",
            style = EditorialType.headlineSm,
            color = TextHeadline,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text("Coba ejaan lain atau salah satu judul trending:", style = EditorialType.bodySm, color = TextSecondary)
        Spacer(Modifier.height(Spacing.md))
        TrendingTopics.take(6).chunked(3).forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.padding(vertical = Spacing.xs),
            ) {
                row.forEach { topic ->
                    ChoicePill(topic, selected = false) { onSuggestion(topic) }
                }
            }
        }
    }
}

@Composable
private fun SearchHistorySection(
    history: List<String>,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        SectionEyebrow("Pencarian terakhir")
        Spacer(Modifier.height(Spacing.sm))
        history.forEach { term ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(term) }
                    .padding(start = Spacing.lg, end = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = term,
                    style = EditorialType.bodySm,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier.size(36.dp).clickable { onRemove(term) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✕", style = EditorialType.caption, color = TextSecondary)
                }
            }
        }
    }
}

/** Trailing row of the MovieBox results: fetches the next page while keeping what is shown. */
@Composable
private fun LoadMoreMovieBoxRow(
    loading: Boolean,
    error: String?,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = JazeeraOrange,
                trackColor = Graphite,
            )
            Spacer(Modifier.height(Spacing.sm))
            Text("Memuat lebih banyak…", style = EditorialType.caption, color = TextSecondary)
        } else {
            ChoicePill("Muat lebih banyak", selected = false, onClick = onClick)
        }
        if (error != null) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = friendlyErrorMessage(error),
                style = EditorialType.caption,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun SearchSuggestionRow(item: Movie, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NetworkImage(
            url = item.posterUrl,
            modifier = Modifier.width(32.dp).height(48.dp),
            contentDescription = item.title,
        )
        Spacer(Modifier.width(Spacing.md))
        Text(
            text = item.title,
            style = EditorialType.bodySm,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SearchResultRow(item: Movie, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NetworkImage(
            url = item.posterUrl,
            modifier = Modifier.width(56.dp).height(80.dp),
            contentDescription = item.title,
        )
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = EditorialType.headlineSm,
                color = TextHeadline,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.year.isNullOrBlank()) {
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = item.year,
                    style = EditorialType.caption,
                    color = TextSecondary,
                )
            }
        }
        Text("›", style = EditorialType.headlineSm, color = TextSecondary)
    }
}
