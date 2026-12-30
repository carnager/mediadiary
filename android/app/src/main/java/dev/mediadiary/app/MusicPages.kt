package dev.mediadiary.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

private class MusicHome(val overview: Overview, val timeline: Timeline, val artists: List<Ranked>, val albums: List<Ranked>, val tracks: List<Ranked>)

@Composable
fun MusicPage(nav: Nav) {
    var period by rememberSaveable { mutableStateOf("week") }
    var date by rememberSaveable { mutableStateOf("") }
    var add by remember { mutableStateOf(false) }
    val home = load("music $period $date") {
        val range = query("period" to period, "date" to date)
        coroutineScope {
            val overview = async { Api.get<Overview>("/api/stats/overview?$range") }
            val timeline = async { Api.get<Timeline>("/api/stats/timeline?$range") }
            val top = listOf("artists", "albums", "tracks").map { async { Api.get<Top>("/api/stats/top/$it?$range&limit=10").items } }
            MusicHome(overview.await(), timeline.await(), top[0].await(), top[1].await(), top[2].await())
        }
    }
    val playing by produceState<Listen?>(null) {
        while (true) {
            try {
                value = Api.get<NowPlaying>("/api/now-playing").playing
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            delay(20_000)
        }
    }
    val format = LocalFormat.current
    Page(
        stringResource(R.string.music),
        actions = {
            IconButton({ nav.open("music-search") }) { Icon(Icons.Default.Search, stringResource(R.string.search_music)) }
            SettingsButton(nav)
        },
        button = { FloatingActionButton({ add = true }) { Icon(Icons.Default.Add, stringResource(R.string.add_listen)) } },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            Periods(period, home.data?.overview?.range, { period = it; date = "" }) { date = it }
            Loaded(home, PaddingValues()) { d ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                    playing?.let { now ->
                        item {
                            Card(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), { nav.item("track", now.trackId) }) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Art("/img/album/" + now.albumId, now.album, Modifier.width(56.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.now_playing), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                                        Text(now.track, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Muted(now.artist)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        val t = d.overview.current
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Stat(stringResource(R.string.listens), format.number(t.listens), Modifier.weight(1f)) { nav.tab("listens") }
                                Stat(stringResource(R.string.listening_time), format.duration((t.seconds / 60).toInt()), Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Stat(stringResource(R.string.artists), format.number(t.artists), Modifier.weight(1f))
                                Stat(stringResource(R.string.albums), format.number(t.albums), Modifier.weight(1f))
                                Stat(stringResource(R.string.new_artists), format.number(t.newArtists), Modifier.weight(1f))
                            }
                        }
                    }
                    item { Bars(d.timeline, format) }
                    if (d.artists.isEmpty()) item { Empty(stringResource(R.string.no_listens_period)) }
                    for ((kind, label, list) in listOf(Triple("artist", R.string.top_artists, d.artists), Triple("album", R.string.top_albums, d.albums))) {
                        if (list.isNotEmpty()) item(kind) {
                            SectionHead(stringResource(label)) { nav.tab("charts") }
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(list, { it.id }) { x ->
                                    Column(Modifier.width(112.dp).clickable { nav.item(kind, x.id) }) {
                                        Art("/img/$kind/${x.id}", x.label, Modifier.fillMaxWidth())
                                        Text(x.label, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Muted(listOf(x.artist, format.number(x.plays)).filter { it.isNotEmpty() }.joinToString(" · "))
                                    }
                                }
                            }
                        }
                    }
                    if (d.tracks.isNotEmpty()) item { SectionHead(stringResource(R.string.top_tracks)) { nav.tab("charts") } }
                    items(d.tracks, { "track" + it.id }) { RankRow("track", it, nav) }
                }
            }
        }
    }
    if (add) AddListen { add = false }
}

@Composable
private fun Periods(period: String, range: Range?, onPeriod: (String) -> Unit, onDate: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val options = listOf("week" to R.string.week, "month" to R.string.month, "year" to R.string.year, "all" to R.string.all)
            options.forEachIndexed { i, (key, label) ->
                SegmentedButton(key == period, { onPeriod(key) }, SegmentedButtonDefaults.itemShape(i, options.size), icon = {}) { Text(stringResource(label), maxLines = 1) }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(range?.let { LocalFormat.current.range(it) }.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            val prev = range?.prev.orEmpty()
            val next = range?.next.orEmpty()
            IconButton({ onDate(prev) }, enabled = prev.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous)) }
            IconButton({ onDate(next) }, enabled = next.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next)) }
        }
    }
}

/** Listens over the period. Tap a bar to read its value. */
@Composable
private fun Bars(timeline: Timeline, format: Format) {
    val buckets = timeline.buckets
    val most = buckets.maxOfOrNull { it.listens } ?: 0
    if (most == 0) return
    var selected by remember(timeline) { mutableStateOf<Bucket?>(null) }
    fun label(b: Bucket) = parseDay(b.from)?.let {
        when (timeline.unit) {
            "month" -> format.month(it)
            "year" -> it.year.toString()
            else -> format.shortDay(it)
        }
    }.orEmpty()
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(110.dp), Arrangement.spacedBy(if (buckets.size > 40) 1.dp else 3.dp), Alignment.Bottom) {
            for (b in buckets) Box(Modifier.weight(1f).fillMaxHeight().clickable { selected = b.takeIf { it != selected } }, Alignment.BottomCenter) {
                val color = MaterialTheme.colorScheme.primary.copy(alpha = if (selected == null || selected == b) 1f else .4f)
                Box(Modifier.fillMaxWidth().fillMaxHeight(maxOf(b.listens.toFloat() / most, .01f)).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(color))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            val b = selected
            if (b != null) Muted(label(b) + " · " + pluralStringResource(R.plurals.listens, b.listens, format.number(b.listens)))
            else {
                Muted(label(buckets.first()), Modifier.weight(1f))
                Muted(label(buckets.last()))
            }
        }
    }
}

@Composable
private fun RankRow(kind: String, x: Ranked, nav: Nav) {
    val image = if (kind == "track") "/img/album/${x.albumId}".takeIf { x.albumId > 0 } else "/img/$kind/${x.id}"
    ItemRow(
        x.label, x.artist, { Art(image, x.label, Modifier) }, { nav.item(kind, x.id) },
    ) { Text(LocalFormat.current.number(x.plays), color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartsPage(nav: Nav) {
    var kind by rememberSaveable { mutableStateOf("artist") }
    var period by rememberSaveable { mutableStateOf("month") }
    var date by rememberSaveable { mutableStateOf("") }
    var range by remember { mutableStateOf<Range?>(null) }
    val chart = pages<Ranked, Int>("charts $kind $period $date") { offset ->
        val start = offset ?: 0
        val top = Api.get<Top>("/api/stats/top/${kind}s?" + query("period" to period, "date" to date, "offset" to start.toString(), "limit" to "50"))
        range = top.range
        top.items to (start + top.items.size).takeIf { top.items.isNotEmpty() && it < top.total }
    }
    Page(stringResource(R.string.charts), nav.back("charts"), { SettingsButton(nav) }) { padding ->
        Column(Modifier.padding(padding)) {
            val kinds = listOf("artist" to R.string.artists, "album" to R.string.albums, "track" to R.string.tracks)
            Periods(period, range, { period = it; date = "" }) { date = it }
            PrimaryTabRow(kinds.indexOfFirst { it.first == kind }) {
                for ((key, label) in kinds) Tab(key == kind, { kind = key }, text = { Text(stringResource(label)) })
            }
            Loaded(chart, PaddingValues()) {
                val state = rememberLazyListState()
                LoadMore(chart, state)
                LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(vertical = 8.dp)) {
                    if (chart.items.isEmpty()) item { Empty(stringResource(R.string.no_listens_period)) }
                    items(chart.items, { it.id }) { RankRow(kind, it, nav) }
                }
            }
        }
    }
}

@Composable
fun ListensPage(nav: Nav) {
    val listens = pages<Listen, Listen>("listens") { last ->
        val page = Api.get<Listens>("/api/listens?" + query("before" to last?.at?.toString(), "before_id" to last?.id?.toString()))
        page.listens to page.listens.lastOrNull().takeIf { page.more }
    }
    val format = LocalFormat.current
    Page(stringResource(R.string.listens), nav.back("listens"), { SettingsButton(nav) }) { padding ->
        Loaded(listens, padding) {
            val state = rememberLazyListState()
            LoadMore(listens, state)
            val days = remember(listens.items) { listens.items.groupBy { time(it.at).toLocalDate() } }
            LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 24.dp)) {
                if (days.isEmpty()) item { Empty(stringResource(R.string.nothing_yet)) }
                for ((day, rows) in days) {
                    item(day.toString()) { DayHead(format.dayHead(day)) }
                    items(rows, { it.id }) { ListenRow(it, nav, format.clock(it.at)) }
                }
            }
        }
    }
}

@Composable
private fun ListenRow(listen: Listen, nav: Nav, time: String) {
    val act = rememberAction()
    var ask by remember { mutableStateOf(false) }
    ItemRow(
        listen.track, listen.artist + " · " + time,
        { Art("/img/album/${listen.albumId}".takeIf { listen.albumId > 0 }, listen.album.ifEmpty { listen.artist }, Modifier) }, { nav.item("track", listen.trackId) },
    ) {
        LoveButton(listen.trackId, listen.loved)
        IconButton({ ask = true }) { Icon(Icons.Default.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (ask) Confirm(stringResource(R.string.delete_entry, listen.track, LocalFormat.current.stamp(listen.at)), stringResource(R.string.delete), { ask = false }) {
        act { Api.edit("DELETE", "/api/listens/" + listen.id); null }
    }
}

@Composable
private fun LoveButton(track: Long, loved: Boolean) {
    val act = rememberAction()
    IconButton({ act { Api.edit(if (loved) "DELETE" else "PUT", "/api/tracks/$track/love"); null } }) {
        if (loved) Icon(Icons.Default.Favorite, stringResource(R.string.unlove), tint = MaterialTheme.colorScheme.primary)
        else Icon(Icons.Default.FavoriteBorder, stringResource(R.string.love), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MusicItemPage(nav: Nav, kind: String, id: Long) {
    val page = load("item") { Api.get<MusicPage>("/api/${kind}s/$id") }
    val format = LocalFormat.current
    val item = page.data?.let { it.artist ?: it.album ?: it.track }
    Page(item?.let { it.name.ifEmpty { it.title } }.orEmpty(), nav.back("item"), { if (kind == "track" && item != null) LoveButton(id, item.loved) }) { padding ->
        Loaded(page, padding) { d ->
            if (item == null) return@Loaded
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Row(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                        val image = if (kind == "track") "/img/album/${item.albumId}" else "/img/$kind/$id"
                        Art(image, item.name.ifEmpty { item.title }, Modifier.width(120.dp).then(if (kind == "artist") Modifier.clip(CircleShape) else Modifier))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(pluralStringResource(R.plurals.listens, item.plays, format.number(item.plays)), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            if (item.artist.isNotEmpty()) Text(item.artist, Modifier.clickable { nav.item("artist", item.artistId) }, color = MaterialTheme.colorScheme.primary)
                            if (item.album.isNotEmpty() && item.albumId > 0) Text(item.album, Modifier.clickable { nav.item("album", item.albumId) }, color = MaterialTheme.colorScheme.primary)
                            if (item.first > 0) Muted(stringResource(R.string.first_listen, format.date(item.first)))
                            if (item.last > 0) Muted(stringResource(R.string.last_listen, format.date(item.last)))
                        }
                    }
                }
                if (d.albums.isNotEmpty()) item { SectionHead(stringResource(R.string.albums)) }
                items(d.albums.take(20), { "album" + it.id }) { RankRow("album", it, nav) }
                if (d.tracks.isNotEmpty()) item { SectionHead(stringResource(R.string.tracks)) }
                items(d.tracks.take(50), { "track" + it.id }) { RankRow("track", it.copy(albumId = if (kind == "album") id else it.albumId), nav) }
                if (d.recent.isNotEmpty()) item { SectionHead(stringResource(R.string.recent_listens)) }
                items(d.recent.take(20), { "listen" + it.id }) { ListenRow(it, nav, format.stamp(it.at)) }
            }
        }
    }
}

@Composable
fun MusicSearchPage(nav: Nav) {
    var text by rememberSaveable { mutableStateOf("") }
    var searched by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(text) {
        delay(300)
        searched = text.trim()
    }
    val found = load("search $searched") { if (searched.isEmpty()) MusicSearch() else Api.get<MusicSearch>("/api/search?" + query("q" to searched)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (text.isEmpty()) focus.requestFocus() }
    Page(stringResource(R.string.search), nav.back("music-search")) { padding ->
        Column(Modifier.padding(padding)) {
            OutlinedTextField(
                text, { text = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
                placeholder = { Text(stringResource(R.string.search_music)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { searched = text.trim() }),
            )
            Loaded(found, PaddingValues()) { d ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    for ((kind, label, list) in listOf(Triple("artist", R.string.artists, d.artists), Triple("album", R.string.albums, d.albums), Triple("track", R.string.tracks, d.tracks))) {
                        if (list.isNotEmpty()) item(kind) { SectionHead(stringResource(label)) }
                        items(list, { kind + it.id }) { RankRow(kind, it, nav) }
                    }
                    if (searched.isNotEmpty() && d.artists.isEmpty() && d.albums.isEmpty() && d.tracks.isEmpty()) item { Empty(stringResource(R.string.no_matches)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddListen(onDismiss: () -> Unit) {
    var artist by rememberSaveable { mutableStateOf("") }
    var track by rememberSaveable { mutableStateOf("") }
    var album by rememberSaveable { mutableStateOf("") }
    var pick by remember { mutableStateOf(false) }
    val act = rememberAction()
    val saved = stringResource(R.string.saved)
    val ready = artist.isNotBlank() && track.isNotBlank()
    fun save(at: Long) = act {
        Api.edit("POST", "/api/listens", obj("artist" to artist.trim(), "track" to track.trim(), "album" to album.trim(), "listened_at" to at))
        onDismiss()
        saved
    }
    ModalBottomSheet(onDismiss) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp).imePadding(), Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.add_listen), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(artist, { artist = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.artist)) }, singleLine = true)
            OutlinedTextField(track, { track = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.track)) }, singleLine = true)
            OutlinedTextField(album, { album = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.album_optional)) }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ save(System.currentTimeMillis() / 1000) }, enabled = ready) { Text(stringResource(R.string.just_now)) }
                OutlinedButton({ pick = true }, enabled = ready) { Text(stringResource(R.string.choose_date)) }
            }
        }
    }
    if (pick) DateDialog(onDismiss = { pick = false }) { save(it) }
}
