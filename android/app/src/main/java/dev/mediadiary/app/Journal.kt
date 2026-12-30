package dev.mediadiary.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** One block for each day: what was watched, and how much was listened to. */
@Composable
fun JournalPage(nav: Nav) {
    val format = LocalFormat.current
    val days = pages<Day, String>("journal") { before ->
        val page = Api.get<Journal>("/api/diary/days?" + query("period" to "all", "before" to before))
        page.days to page.next.ifEmpty { null }
    }
    Page(stringResource(R.string.journal), actions = { SettingsButton(nav) }) { padding ->
        Loaded(days, padding) {
            val state = rememberLazyListState()
            LoadMore(days, state)
            LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 24.dp)) {
                if (days.items.isEmpty()) item { Empty(stringResource(R.string.nothing_yet)) }
                for (day in days.items) {
                    item(day.date) { parseDay(day.date)?.let { DayHead(format.dayHead(it)) } }
                    day.music?.takeIf { it.listens > 0 }?.let { music ->
                        item(day.date + "music") {
                            ItemRow(
                                pluralStringResource(R.plurals.listens, music.listens, format.number(music.listens)),
                                music.artists.joinToString(", ") { it.name } +
                                    (music.artistCount - music.artists.size).let { if (it > 0) " " + stringResource(R.string.and_more, it) else "" },
                                { Art(music.albums.firstOrNull()?.let { "/img/album/${it.id}" } ?: "", music.artists.firstOrNull()?.name.orEmpty(), Modifier) },
                                onClick = { nav.tab("listens") },
                            )
                        }
                    }
                    // A series watched in one go is one line.
                    val groups = day.watches.groupBy { if (it.kind == "episode") it.title else it.id.toString() }.values.toList()
                    items(groups, { day.date + it.first().id }) { group ->
                        val first = group.first()
                        val episode = first.kind == "episode"
                        ItemRow(
                            first.title,
                            if (group.size > 1) pluralStringResource(R.plurals.episodes, group.size, format.number(group.size))
                            else (first.detail.ifEmpty { stringResource(R.string.movie) }) + " · " + format.clock(first.at),
                            { Poster("history/" + first.id, first.title, Modifier, image = first.image) },
                            onClick = { nav.title("history/" + first.id, episode && group.size > 1) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DayHead(text: String) {
    HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 14.dp, bottom = 4.dp), Arrangement.Start) {
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}
