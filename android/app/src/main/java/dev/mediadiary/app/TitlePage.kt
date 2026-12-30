package dev.mediadiary.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant

/** An episode of the guide together with what the diary has about it. */
class GuideRow(val season: Int, val number: Int, val name: String, val date: String, val runtime: Int, val aired: Boolean, val media: JsonObject, val local: LocalEpisode?) {
    val watched get() = (local?.plays ?: 0) > 0
}

class Season(val number: Int, val name: String, val rows: List<GuideRow>)

/** Merges the episodes of the guide with those of the diary. */
fun seasons(info: TitleInfo, guide: Details?): List<Season> {
    val show = info.series?.media?.get("show") ?: return emptyList()
    val local = info.episodes.associateBy { it.season to it.number }
    val names = guide?.seasons.orEmpty().associate { it.number to it.name }
    val listed = guide?.seasons.orEmpty().flatMap { s ->
        s.episodes.map { ep ->
            val known = local[s.number to ep.number]
            GuideRow(
                s.number, ep.number, ep.name.ifEmpty { known?.name.orEmpty() }, ep.date, ep.runtime, ep.date.isNotEmpty() && ep.date <= info.today,
                known?.media ?: obj("show" to show, "episode" to obj("season" to s.number, "number" to ep.number, "title" to ep.name, "ids" to obj("tmdb" to ep.id))), known,
            )
        }
    }
    val found = listed.map { it.season to it.number }.toSet()
    val others = info.episodes.filter { (it.season to it.number) !in found }.map { GuideRow(it.season, it.number, it.name, "", 0, guide == null, it.media, it) }
    return (listed + others).groupBy { it.season }.map { (n, rows) -> Season(n, names[n].orEmpty(), rows.sortedBy { it.number }) }
        .sortedBy { if (it.number == 0) Int.MAX_VALUE else it.number }
}

private class Found(val details: Details?, val stale: Boolean, val done: Boolean)

@Composable
fun TitlePage(nav: Nav, start: String, asSeries: Boolean, startSeason: Int) {
    var ref by rememberSaveable { mutableStateOf(start) }
    val info = load("title $ref") { Api.get<TitleInfo>("/api/video/title/$ref") }
    val data = info.data
    val series = data?.series != null && (asSeries || data.entry.kind == "show")
    val episode = !series && data?.entry?.kind == "episode"
    // A page is opened with one entry of the title. When a change removes that
    // entry, such as a resume point, go on with another one.
    LaunchedEffect(info.error) {
        val old = info.data
        if (old != null && (info.error as? ApiException)?.code == 404) {
            val other = (old.watches.map { "history/" + it.id } + old.episodes.map { it.ref }).find { it != ref }
            if (other != null) ref = other else nav.back("title")?.invoke()
        }
    }
    // Guides can take a while, so the page does not wait for them.
    val found by produceState(Found(null, false, false), ref, data != null, series) {
        if (data == null) return@produceState
        value = try {
            if (Api.me?.tmdb != true) Found(null, false, true)
            else if (episode) Found(Api.details(ref), false, true)
            else Api.get<Guide>("/api/video/guide/$ref").let { Found(it.guide, it.stale, true) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Found(null, false, true)
        }
    }
    val name = found.details?.let { if (it.title.isEmpty()) null else it.title + if (it.year > 0) " (${it.year})" else "" }
        ?: (if (series) data?.seriesTitle else data?.entry?.title).orEmpty()
    var season by rememberSaveable { mutableIntStateOf(startSeason) }
    Page(name, nav.back("title")) { padding ->
        Loaded(info, padding) { d ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                item { Hero(d, found, ref, series, episode, name, nav) { ref = it } }
                if (series) episodes(seasons(d, found.details), found, season, { season = it }, nav)
                else watches(d.watches)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hero(d: TitleInfo, found: Found, ref: String, series: Boolean, episode: Boolean, name: String, nav: Nav, onMoved: (String) -> Unit) {
    val format = LocalFormat.current
    val act = rememberAction()
    var pick by remember { mutableStateOf(false) }
    var full by rememberSaveable { mutableStateOf(false) }
    val saved = stringResource(R.string.saved)
    val details = found.details
    val state = if (series) d.series!! else TitleState(d.media, d.watchlist, d.collection, d.rating)
    fun finish(at: Long?) = act {
        val result = Api.edit("POST", "/api/video/finish/$ref?link=1", obj("watched_at" to at?.let { Instant.ofEpochSecond(it).toString() }))
        Api.decode<Finished>(result).let { if (it.id > 0) onMoved("history/" + it.id) }
        saved
    }
    if (!details?.backdrop.isNullOrEmpty()) Art(details!!.backdrop, name, Modifier.fillMaxWidth(), 16f / 9, 0.dp)
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Poster(ref, name, Modifier.width(96.dp), series, details?.image.orEmpty())
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (episode) Text(details?.episode?.ifEmpty { null } ?: d.entry.detail)
                Muted(listOfNotNull(
                    details?.genres?.take(3)?.joinToString(", ")?.ifEmpty { null },
                    details?.runtime?.takeIf { it > 0 }?.let { stringResource(R.string.minutes, it) },
                    (if (episode) details?.aired else details?.release)?.let(format::release)?.ifEmpty { null },
                ).joinToString(" · "), lines = 3)
                d.progress?.takeIf { !series }?.let {
                    Muted(stringResource(R.string.percent_complete, it.toInt()))
                    LinearProgressIndicator({ (it / 100).toFloat() }, Modifier.fillMaxWidth())
                }
            }
        }
        if (!series) WatchButtons(if (d.watches.isEmpty()) R.string.mark_watched else R.string.log_rewatch, { finish(null) }) { pick = true }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            ListChip("watchlist", R.string.watchlist, state.watchlist, state.media, act)
            if (!series) ListChip("collection", R.string.collection, state.collection, state.media, act)
            Choice(state.rating, (0..10).map { it to if (it == 0) stringResource(R.string.unrated) else "★ $it" }) {
                act { Api.setList("ratings", state.media, it > 0, it); null }
            }
            if (series) Choice(d.tracking.ifEmpty { "auto" }, listOf(
                "auto" to R.string.automatic, "watching" to R.string.watching, "planned" to R.string.planned, "paused" to R.string.paused,
                "completed" to R.string.completed, "dropped" to R.string.dropped,
            ).map { it.first to stringResource(it.second) }) { act { Api.edit("PUT", "/api/video/tracking/$ref", obj("state" to it)); null } }
        }
        if (episode && d.series != null) OutlinedButton({ nav.title(ref, true) }) { Text(stringResource(R.string.all_episodes)) }
        val overview = details?.overview.orEmpty()
        if (overview.isNotEmpty()) {
            var cut by remember { mutableStateOf(false) }
            Text(
                overview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (full) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis, onTextLayout = { cut = it.hasVisualOverflow },
            )
            if (cut) TextButton({ full = true }, contentPadding = PaddingValues()) { Text(stringResource(R.string.read_more)) }
        }
        if (found.stale) Muted(stringResource(R.string.saved_dates), lines = 2)
    }
    if (pick) DateDialog((if (episode) details?.aired else details?.release).orEmpty(), { pick = false }) { finish(it) }
}

@Composable
private fun ListChip(list: String, label: Int, on: Boolean, media: JsonObject, act: (suspend () -> String?) -> Unit) {
    FilterChip(on, { act { Api.setList(list, media, !on); null } }, { Text(stringResource(label)) }, leadingIcon = if (on) ({ Icon(Icons.Default.Check, null) }) else null)
}

private fun LazyListScope.watches(watches: List<Event>) {
    if (watches.isEmpty()) return
    item { SectionHead(pluralStringResource(R.plurals.watches, watches.size, watches.size)) }
    items(watches, { it.id }) { watch ->
        val format = LocalFormat.current
        val act = rememberAction()
        var ask by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(format.stamp(watch.at), Modifier.weight(1f))
            IconButton({ ask = true }) { Icon(Icons.Default.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (ask) Confirm(stringResource(R.string.delete_entry, watch.title, format.stamp(watch.at)), stringResource(R.string.delete), { ask = false }) {
            act { Api.edit("DELETE", "/api/video/history/" + watch.id); null }
        }
    }
}

private fun LazyListScope.episodes(seasons: List<Season>, found: Found, chosen: Int, onChoose: (Int) -> Unit, nav: Nav) {
    if (seasons.isEmpty()) {
        item { Empty(stringResource(if (found.done) R.string.no_episodes else R.string.loading)) }
        return
    }
    val regular = seasons.filter { it.number > 0 }.flatMap { it.rows }.filter { it.aired }
    val next = regular.find { !it.watched }
    val season = seasons.find { it.number == chosen } ?: seasons.find { it.number == next?.season } ?: seasons.last { it.number > 0 || seasons.size == 1 }
    item("progress") {
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            if (regular.isNotEmpty()) {
                Muted(stringResource(R.string.watched_of, regular.count { it.watched }, regular.size))
                LinearProgressIndicator({ regular.count { it.watched }.toFloat() / regular.size }, Modifier.fillMaxWidth(), drawStopIndicator = {})
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                for (s in seasons) FilterChip(s.number == season.number, { onChoose(s.number) }, {
                    Text(if (s.number == 0) stringResource(R.string.specials) else stringResource(R.string.season_n, s.number))
                }, trailingIcon = { Muted("${s.rows.count { it.watched }}/${s.rows.size}") })
            }
            // Until the guide is there, it is unknown which episodes have aired.
            val open = season.rows.filter { it.aired && !it.watched }
            if (found.done && open.size > 1) MarkAll(open)
        }
    }
    items(season.rows, { "${it.season} ${it.number}" }) { EpisodeRow(it, found.done, nav) }
}

@Composable
private fun MarkAll(open: List<GuideRow>) {
    val act = rememberAction()
    var ask by remember { mutableStateOf(false) }
    val saved = stringResource(R.string.saved)
    val text = pluralStringResource(R.plurals.mark_episodes, open.size, open.size)
    OutlinedButton({ ask = true }) { Text(text) }
    if (ask) DateDialog(onDismiss = { ask = false }) { at -> act { Api.log(open.map { it.media }, at, onlyUnwatched = true); saved } }
}

@Composable
private fun EpisodeRow(ep: GuideRow, ready: Boolean, nav: Nav) {
    val format = LocalFormat.current
    val act = rememberAction()
    var menu by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    val local = ep.local
    ItemRow(
        ep.name.ifEmpty { stringResource(R.string.episode_n, ep.number) },
        listOfNotNull(
            format.release(ep.date).ifEmpty { null }, if (ep.runtime > 0) stringResource(R.string.minutes, ep.runtime) else null,
            local?.watches?.firstOrNull()?.let { "✓ " + format.date(it.at) },
        ).joinToString(" · "),
        { Muted(code(ep.season, ep.number)) },
        local?.let { { nav.title(it.ref) } },
    ) {
        if (ep.watched) Icon(Icons.Default.Check, stringResource(R.string.watched), tint = MaterialTheme.colorScheme.primary)
        else if (ep.aired && ready) TextButton({ act { Api.log(listOf(ep.media), null, onlyUnwatched = true); null } }) { Text(stringResource(R.string.watched)) }
        if (ep.watched || ep.aired && ready) {
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.watched_on)) }, { menu = false; pick = true })
                    if (ep.watched) DropdownMenuItem({ Text(stringResource(R.string.mark_unwatched)) }, { menu = false; ask = true })
                }
            }
        }
    }
    if (pick) DateDialog(ep.date, { pick = false }) { at -> act { Api.log(listOf(ep.media), at); null } }
    if (ask) Confirm(stringResource(R.string.unwatch_question, code(ep.season, ep.number)), stringResource(R.string.mark_unwatched), { ask = false }) {
        act {
            Api.edit("DELETE", "/api/video/history", obj("ids" to JsonArray(local!!.watches.map { JsonPrimitive(it.id) })))
            null
        }
    }
}
