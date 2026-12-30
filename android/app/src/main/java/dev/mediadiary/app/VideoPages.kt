package dev.mediadiary.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun VideoHomePage(nav: Nav) {
    val home = load("home") { Api.get<VideoHome>("/api/video/home") }
    val live by produceState<NowWatching?>(null) {
        while (true) {
            try {
                value = json.decodeFromString<NowWatching?>(Api.call("GET", "/api/video/now-watching"))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            delay(30_000)
        }
    }
    Page(
        stringResource(R.string.movies_tv),
        actions = { SettingsButton(nav) },
        button = {
            ExtendedFloatingActionButton(text = { Text(stringResource(R.string.search_add)) }, icon = { Icon(Icons.Default.Add, stringResource(R.string.search_add)) }, onClick = { nav.open("add") })
        },
    ) { padding ->
        Loaded(home, padding) { data ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                        for ((route, label) in listOf(
                            "calendar" to R.string.calendar, "history" to R.string.history, "library/watchlist" to R.string.watchlist,
                            "library/collection" to R.string.collection, "library/ratings" to R.string.ratings,
                            "library/movie" to R.string.movies, "library/show" to R.string.shows,
                        )) OutlinedButton({ nav.tab(route) }) { Text(stringResource(label)) }
                    }
                }
                live?.let { item { Watching(it, nav) } }
                shelf(R.string.continue_watching, data.progress, nav)
                shelf(R.string.up_next, data.next, nav) { nav.tab("progress") }
                shelf(R.string.watchlist, data.watchlist, nav) { nav.open("library/watchlist") }
                shelf(R.string.recently_watched, data.recent, nav) { nav.tab("history") }
                shelf(R.string.unwatched_collection, data.collection, nav) { nav.open("library/collection") }
                shelf(R.string.recently_rated, data.ratings, nav) { nav.open("library/ratings") }
                if (listOf(data.progress, data.next, data.watchlist, data.recent, data.collection, data.ratings).all { it.isEmpty() }) {
                    item { Empty(stringResource(R.string.nothing_yet)) }
                }
            }
        }
    }
}

@Composable
private fun Watching(now: NowWatching, nav: Nav) {
    Card(Modifier.padding(16.dp), { nav.title("progress/" + now.id) }) {
        Text(stringResource(R.string.now_playing), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        Text(now.title, fontWeight = FontWeight.SemiBold)
        if (now.detail.isNotEmpty()) Muted(now.detail)
        now.progress?.let { LinearProgressIndicator({ (it / 100).toFloat() }, Modifier.fillMaxWidth()) }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.shelf(label: Int, events: List<Event>, nav: Nav, more: (() -> Unit)? = null) {
    if (events.isEmpty()) return
    item(label) {
        SectionHead(stringResource(label), more)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(events, { it.source + it.id }) { Tile(it, Modifier.width(112.dp)) { nav.title(it) } }
        }
    }
}

@Composable
private fun Tile(e: Event, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick)) {
        Poster(e.source.ifEmpty { "library" } + "/" + e.id, e.title, Modifier.fillMaxWidth(), e.series, e.image)
        e.progress?.let { LinearProgressIndicator({ (it / 100).toFloat() }, Modifier.fillMaxWidth().padding(top = 4.dp), drawStopIndicator = {}) }
        Text(e.title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Muted(listOfNotNull(if (e.rating > 0) "★ ${e.rating}" else null, e.detail.ifEmpty { null }).joinToString(" · "))
    }
}

// ---- TV progress ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressPage(nav: Nav) {
    val shows = load("progress") { Api.get<List<ShowProgress>>("/api/video/tracking") }
    var filter by rememberSaveable { mutableStateOf("watching") }
    var search by rememberSaveable { mutableStateOf("") }
    val format = LocalFormat.current
    Page(stringResource(R.string.tv_progress), nav.back("progress"), { SettingsButton(nav) }) { padding ->
        Loaded(shows, padding) { all ->
            val known = all.any { it.watching && it.guide }
            val watching = all.filter { it.watching }
            val matches = all.filter { show ->
                (search.isBlank() || show.title.contains(search.trim(), true)) && when (filter) {
                    "all" -> true
                    "unfinished" -> show.unfinished
                    "caught" -> show.done
                    "upcoming" -> show.upcoming != null
                    else -> show.state == filter
                }
            }.sortedBy { if (it.watching) (if (it.next != null) 0 else 1) else 2 }
            fun count(n: Int) = if (known) format.number(n) else "—"
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((key, label, value) in listOf(
                                Triple("watching", R.string.watching, format.number(watching.size)),
                                Triple("unfinished", R.string.unfinished, count(watching.count { it.unfinished })),
                                Triple("caught", R.string.caught_up, count(watching.count { it.done })),
                            )) Stat(stringResource(label), value, Modifier.weight(1f), filter == key) { filter = key }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Stat(stringResource(R.string.episodes_left), count(watching.sumOf { it.remaining }), Modifier.weight(1f))
                            Stat(
                                stringResource(R.string.catch_up_time),
                                if (known) format.duration(watching.sumOf { it.minutes }) + (if (watching.any { it.unknown > 0 }) "+" else "") else "—", Modifier.weight(1f),
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(search, { search = it }, Modifier.weight(1f), placeholder = { Text(stringResource(R.string.find_show)) }, singleLine = true)
                            Choice(filter, listOf(
                                "all" to R.string.all_shows, "watching" to R.string.watching, "unfinished" to R.string.unfinished, "caught" to R.string.caught_up,
                                "upcoming" to R.string.upcoming, "planned" to R.string.planned, "paused" to R.string.paused,
                                "completed" to R.string.completed, "dropped" to R.string.dropped,
                            ).map { it.first to stringResource(it.second) }) { filter = it }
                        }
                    }
                }
                if (matches.isEmpty()) item { Empty(stringResource(R.string.no_shows)) }
                items(matches, { it.ref }) { show ->
                    // Look up missing or old episode lists once they are on screen.
                    LaunchedEffect(show.ref, show.guide && !show.stale) {
                        if (Api.me?.tmdb != true || show.guide && !show.stale) return@LaunchedEffect
                        try {
                            val fresh = Api.showProgress(show.ref)
                            shows.update { list -> list.map { if (it.ref == show.ref) fresh.copy(ref = show.ref) else it } }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                        }
                    }
                    ShowCard(show, nav)
                }
            }
        }
    }
}

@Composable
private fun ShowCard(show: ShowProgress, nav: Nav) {
    val format = LocalFormat.current
    val act = rememberAction()
    var pick by remember { mutableStateOf(false) }
    val logged = stringResource(R.string.logged)
    Card(onClick = { nav.title(show.ref, true) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Poster(show.ref, show.title, Modifier.width(64.dp), true, show.image)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(show.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Muted(
                    if (show.aired > 0) listOfNotNull(
                        stringResource(R.string.watched_of, show.watched, show.aired),
                        if (show.remaining > 0) stringResource(R.string.left, show.remaining) else null,
                        if (show.minutes > 0) format.duration(show.minutes) + (if (show.unknown > 0) "+" else "") else null,
                    ).joinToString(" · ") else pluralStringResource(R.plurals.episodes_watched, show.watched, show.watched),
                )
                if (show.aired > 0) LinearProgressIndicator({ show.watched.toFloat() / show.aired }, Modifier.fillMaxWidth().padding(vertical = 4.dp), drawStopIndicator = {})
                show.next?.let { Muted(code(it.season, it.number) + " · " + it.name) }
                if (show.caughtUp) Text("✓ " + stringResource(R.string.caught_up), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                show.upcoming?.let { Muted(stringResource(R.string.airs, format.release(it.date)) + " · " + code(it.season, it.number)) }
            }
        }
        val next = show.next
        if (next != null) WatchButtons(R.string.mark_watched, { act { Api.logNext(show, null); logged.format(show.title, code(next.season, next.number)) } }) { pick = true }
        if (pick && next != null) DateDialog(next.date, { pick = false }) { at -> act { Api.logNext(show, at); logged.format(show.title, code(next.season, next.number)) } }
    }
}

@Composable
fun WatchButtons(label: Int, onNow: () -> Unit, onDate: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton(onNow) {
            Icon(Icons.Default.Check, null, Modifier.padding(end = 6.dp))
            Text(stringResource(label))
        }
        IconButton(onDate) { Icon(Icons.Default.Event, stringResource(R.string.choose_date)) }
    }
}

// ---- lists ----

/** Watchlist, collection, ratings, or all movies or shows with an entry. */
@Composable
fun LibraryPage(nav: Nav, list: String) {
    val browse = list == "movie" || list == "show"
    var sort by rememberSaveable { mutableStateOf("") }
    val titles = pages<Event, Int>("$list $sort") { offset ->
        val path = if (browse) "titles" else "library/$list"
        val start = offset ?: 0
        val page = Api.get<EventPage>("/api/video/$path?" + query("offset" to start.toString(), "kind" to list.takeIf { browse }, "sort" to sort))
        page.events to (start + page.events.size).takeIf { page.events.isNotEmpty() && it < page.total }
    }
    val label = when (list) {
        "watchlist" -> R.string.watchlist
        "collection" -> R.string.collection
        "ratings" -> R.string.ratings
        "movie" -> R.string.movies
        else -> R.string.shows
    }
    Page(stringResource(label), nav.back("library")) { padding ->
        Loaded(titles, padding) {
            LazyVerticalGrid(
                GridCells.Adaptive(104.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!browse) item(span = { GridItemSpan(maxLineSpan) }) {
                    Row { Choice(sort, listOfNotNull(
                        "" to R.string.newest_first, "oldest" to R.string.oldest_first, "title" to R.string.by_title, ("rating" to R.string.highest_rated).takeIf { list == "ratings" },
                    ).map { it.first to stringResource(it.second) }) { sort = it } }
                }
                if (titles.items.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Empty(stringResource(R.string.nothing_yet)) }
                itemsIndexed(titles.items, { _, e -> e.source + e.id }) { index, e ->
                    if (index == titles.items.size - 1) LaunchedEffect(index) { titles.loadMore() }
                    Tile(e, Modifier) { nav.title(e.copy(series = e.series || e.kind == "show")) }
                }
            }
        }
    }
}

@Composable
fun HistoryPage(nav: Nav) {
    val history = pages<Event, String>("history") { before ->
        val page = Api.get<EventPage>("/api/diary?" + query("module" to "video", "period" to "all", "before" to before))
        page.events to page.next.ifEmpty { null }
    }
    var remove by remember { mutableStateOf<Event?>(null) }
    val act = rememberAction()
    val format = LocalFormat.current
    Page(stringResource(R.string.history), nav.back("history"), { SettingsButton(nav) }) { padding ->
        Loaded(history, padding) {
            val state = rememberLazyListState()
            LoadMore(history, state)
            val days = remember(history.items) { history.items.groupBy { time(it.at).toLocalDate() } }
            LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 24.dp)) {
                if (days.isEmpty()) item { Empty(stringResource(R.string.nothing_yet)) }
                for ((day, watches) in days) {
                    item(day.toString()) { DayHead(format.dayHead(day)) }
                    items(watches, { it.id }) { e ->
                        ItemRow(
                            e.title, listOf(e.detail.ifEmpty { stringResource(R.string.movie) }, format.clock(e.at)).joinToString(" · "),
                            { Poster("history/" + e.id, e.title, Modifier, image = e.image) }, { nav.title("history/" + e.id) },
                        ) { IconButton({ remove = e }) { Icon(Icons.Default.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) } }
                    }
                }
            }
        }
    }
    remove?.let { e ->
        Confirm(stringResource(R.string.delete_entry, e.title, format.stamp(e.at)), stringResource(R.string.delete), { remove = null }) {
            act { Api.edit("DELETE", "/api/video/history/" + e.id); null }
        }
    }
}

// ---- calendar ----

@Composable
fun CalendarPage(nav: Nav) {
    var month by rememberSaveable { mutableStateOf("") }
    val releases = load("calendar $month") { Api.get<Releases>("/api/video/calendar?" + query("month" to month)) }
    var left by remember { mutableIntStateOf(0) }
    val act = rememberAction()
    val format = LocalFormat.current
    Page(stringResource(R.string.calendar), nav.back("calendar"), {
        val pending = releases.data?.pending.orEmpty()
        if (left > 0) Muted(stringResource(R.string.to_go, left), Modifier.padding(end = 12.dp))
        else if (pending.isNotEmpty() && Api.me?.tmdb == true) IconButton({
            act {
                left = pending.size
                try {
                    coroutineScope { pending.map { async { Api.syncGuide(it); left-- } }.forEach { it.await() } }
                } finally {
                    left = 0
                    Api.changed()
                }
                null
            }
        }) { Icon(Icons.Default.Refresh, stringResource(R.string.refresh_dates)) }
        SettingsButton(nav)
    }) { padding ->
        Loaded(releases, padding) { data ->
            val shown = YearMonth.parse(data.month)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ month = shown.minusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous)) }
                        Text(format.month(shown.atDay(1)), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        IconButton({ month = shown.plusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next)) }
                    }
                }
                if (data.events.isEmpty()) item { Empty(stringResource(R.string.no_releases)) }
                for ((date, events) in data.events.groupBy { it.date }) {
                    item(date) {
                        val day = parseDay(date) ?: LocalDate.now()
                        DayHead(format.dayHead(day) + if (date == data.today) " · " + stringResource(R.string.today) else "")
                    }
                    items(events) { e ->
                        val series = e.kind == "show"
                        ItemRow(
                            e.title, if (series) code(e.season, e.number) + " · " + e.name else stringResource(R.string.movie),
                            { Poster(e.ref, e.title, Modifier, series, e.image) }, { nav.title(e.ref, series, if (series) e.season else -1) },
                        ) { if (e.watched) Icon(Icons.Default.Check, stringResource(R.string.watched), tint = MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        }
    }
}

// ---- search and add ----

private class Results(val local: List<Event>, val movies: List<Details>, val shows: List<Details>)

/** Finds titles of the diary and on TMDB, to log them or put them on the watchlist. */
@Composable
fun AddPage(nav: Nav) {
    var text by rememberSaveable { mutableStateOf("") }
    var searched by rememberSaveable { mutableStateOf("") }
    var chosen by remember { mutableStateOf<Details?>(null) }
    val tmdb = Api.me?.tmdb == true
    val results = load("add $searched") {
        if (searched.isEmpty()) return@load Results(emptyList(), emptyList(), emptyList())
        coroutineScope {
            val local = async { Api.get<EventPage>("/api/video/titles?" + query("q" to searched)).events }
            // The titles of the diary are worth showing without TMDB as well.
            suspend fun find(kind: String) = if (!tmdb) emptyList() else runCatching { Api.get<List<Details>>("/api/video/search?" + query("kind" to kind, "q" to searched)) }
                .onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
            val movies = async { find("movie") }
            val shows = async { find("tv") }
            Results(local.await().distinctBy { it.title + (it.kind == "movie") }, movies.await(), shows.await())
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (text.isEmpty()) focus.requestFocus() }
    Page(stringResource(R.string.search_add), nav.back("add")) { padding ->
        Column(Modifier.padding(padding)) {
            OutlinedTextField(
                text, { text = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
                placeholder = { Text(stringResource(R.string.search_video)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { searched = text.trim() }),
            )
            Loaded(results, PaddingValues()) { found ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (found.local.isNotEmpty()) item { SectionHead(stringResource(R.string.in_your_diary)) }
                    items(found.local) { e ->
                        val series = e.kind != "movie"
                        ItemRow(e.title, stringResource(if (series) R.string.show else R.string.movie), { Poster(e.source.ifEmpty { "library" } + "/" + e.id, e.title, Modifier, series, e.image) }, { nav.title(e.source.ifEmpty { "library" } + "/" + e.id, series) })
                    }
                    for ((label, list) in listOf(R.string.movies to found.movies, R.string.shows to found.shows)) {
                        if (list.isNotEmpty()) item { SectionHead(stringResource(label) + " · TMDB") }
                        items(list) { d -> ItemRow(d.title, if (d.year > 0) d.year.toString() else "", { Art(d.image, d.title, Modifier, 2f / 3) }, { chosen = d }) }
                    }
                    if (searched.isNotEmpty() && found.local.isEmpty() && found.movies.isEmpty() && found.shows.isEmpty()) item { Empty(stringResource(R.string.no_matches)) }
                }
            }
        }
    }
    chosen?.let { d -> AddSheet(d) { chosen = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSheet(d: Details, onDismiss: () -> Unit) {
    val series = d.kind == "tv"
    var season by rememberSaveable { mutableStateOf("1") }
    var number by rememberSaveable { mutableStateOf("1") }
    var pick by remember { mutableStateOf(false) }
    val act = rememberAction()
    val saved = stringResource(R.string.saved)
    val known = stringResource(R.string.already_logged)
    val item = obj("title" to d.title, "year" to d.year, "ids" to obj("tmdb" to d.id))
    val s = season.toIntOrNull()
    val n = number.toIntOrNull()?.takeIf { it > 0 }
    fun log(at: Long?) = act {
        val media = if (series) obj("show" to item, "episode" to obj("season" to s, "number" to n)) else obj("movie" to item)
        val added = Api.log(listOf(media), at)
        onDismiss()
        if (added.movies + added.episodes > 0) saved else known
    }
    ModalBottomSheet(onDismiss) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Art(d.image, d.title, Modifier.width(72.dp), 2f / 3)
                Column(Modifier.weight(1f)) {
                    Text(d.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (d.year > 0) Muted(d.year.toString())
                    Muted(d.overview, Modifier.padding(top = 4.dp), 4)
                }
            }
            if (series) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val digits = KeyboardOptions(keyboardType = KeyboardType.Number)
                OutlinedTextField(season, { season = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.season)) }, isError = s == null, singleLine = true, keyboardOptions = digits)
                OutlinedTextField(number, { number = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.episode)) }, isError = n == null, singleLine = true, keyboardOptions = digits)
            }
            if (!series || s != null && n != null) WatchButtons(R.string.mark_watched, { log(null) }) { pick = true }
            OutlinedButton({
                act {
                    Api.setList("watchlist", obj((if (series) "show" else "movie") to item), true)
                    onDismiss()
                    saved
                }
            }) { Text(stringResource(R.string.add_watchlist)) }
        }
    }
    if (pick) DateDialog(d.release, { pick = false }) { log(it) }
}
