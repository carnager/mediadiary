package dev.mediadiary.app

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

val LocalFormat = staticCompositionLocalOf<Format> { error("no format") }

private val DarkBase = darkColorScheme(
    background = Color(0xFF0F1014), onBackground = Color(0xFFECEAE6),
    surface = Color(0xFF0F1014), onSurface = Color(0xFFECEAE6),
    onSurfaceVariant = Color(0xFFA9A8A4),
    surfaceVariant = Color(0xFF2A2E37),
    surfaceContainerLowest = Color(0xFF0F1014), surfaceContainerLow = Color(0xFF14161B),
    surfaceContainer = Color(0xFF14161B), surfaceContainerHigh = Color(0xFF20232A), surfaceContainerHighest = Color(0xFF2A2E37),
    outline = Color(0xFF5B5E66), outlineVariant = Color(0xFF2A2C32),
    error = Color(0xFFFF8A80),
)
private val LightBase = lightColorScheme(
    background = Color(0xFFF6F3EE), onBackground = Color(0xFF1D1B18),
    surface = Color(0xFFF6F3EE), onSurface = Color(0xFF1D1B18),
    onSurfaceVariant = Color(0xFF5F5B55),
    surfaceVariant = Color(0xFFE7E1D8),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEFEBE4), surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE7E1D8),
    outline = Color(0xFF8F8A82), outlineVariant = Color(0xFFDDD7CD),
)

/** Each diary keeps the accent color it has on the web. */
@Composable
fun DiaryTheme(video: Boolean, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val accent = if (video) (if (dark) Color(0xFF4FD1B2) else Color(0xFF087C70)) else (if (dark) Color(0xFFFF6F4E) else Color(0xFFC74322))
    val base = if (dark) DarkBase else LightBase
    val onAccent = if (dark) Color(0xFF14100E) else Color.White
    val soft = if (dark) (if (video) Color(0xFF1B3833) else Color(0xFF3D221C)) else (if (video) Color(0xFFCDE6E1) else Color(0xFFF6D8CE))
    MaterialTheme(
        base.copy(
            primary = accent, onPrimary = onAccent, primaryContainer = soft, onPrimaryContainer = base.onSurface,
            secondary = accent, onSecondary = onAccent, secondaryContainer = soft, onSecondaryContainer = base.onSurface,
            tertiary = accent, onTertiary = onAccent,
        ),
        content = content,
    )
}

// ---- pages ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    back: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    button: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        // The bottom bar of the app already keeps clear of the system bars.
        contentWindowInsets = TopAppBarDefaults.windowInsets,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    if (back != null) IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = actions,
            )
        },
        floatingActionButton = button,
        content = content,
    )
}

/** Shows the data, or why there is none. Pull down to load again. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Loaded(load: Load<T>, padding: PaddingValues, content: @Composable (T) -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(load.busy) { if (!load.busy) pulled = false }
    PullToRefreshBox(pulled && load.busy, { pulled = true; load.refresh() }, Modifier.fillMaxSize().padding(padding)) {
        val data = load.data
        val error = load.error
        when {
            data != null -> content(data)
            error != null -> Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(LocalFormat.current.error(error), textAlign = TextAlign.Center)
                OutlinedButton(load::refresh, Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.try_again)) }
            }
            else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
    val context = LocalContext.current
    val format = LocalFormat.current
    LaunchedEffect(load.error) {
        val error = load.error
        if (error != null && load.data != null && (error as? ApiException)?.code != 404) Toast.makeText(context, format.error(error), Toast.LENGTH_SHORT).show()
    }
}

/** Loads the next page shortly before the end of the list. */
@Composable
fun LoadMore(pages: Pages<*, *>, state: LazyListState) {
    val near by remember(state) {
        derivedStateOf { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= state.layoutInfo.totalItemsCount - 12 }
    }
    LaunchedEffect(near, pages.items.size) { if (near && pages.error == null) pages.loadMore() }
}

@Composable
fun Empty(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

/** Runs a change and shows a message when it fails. */
@Composable
fun rememberAction(): (suspend () -> String?) -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val format = LocalFormat.current
    var busy by remember { mutableStateOf(false) }
    return { block ->
        if (!busy) {
            busy = true
            scope.launch {
                try {
                    block()?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(context, format.error(e), Toast.LENGTH_LONG).show()
                } finally {
                    busy = false
                }
            }
        }
    }
}

// ---- parts ----

@Composable
fun SectionHead(text: String, more: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (more != null) TextButton(more) { Text(stringResource(R.string.view_all)) }
    }
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, lines: Int = 1) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    Surface(
        modifier.clip(RoundedCornerShape(12.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        RoundedCornerShape(12.dp),
        if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Muted(label)
        }
    }
}

/** A square or poster with the first letter until the image is there. */
@Composable
fun Art(image: String?, title: String, modifier: Modifier, ratio: Float = 1f, radius: Dp = 6.dp) {
    val hue = Math.floorMod(title.hashCode(), 360).toFloat()
    Box(
        modifier.aspectRatio(ratio).clip(RoundedCornerShape(radius))
            .background(Brush.verticalGradient(listOf(Color.hsv(hue, .35f, .42f), Color.hsv((hue + 40) % 360, .4f, .24f)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(title.take(1).uppercase(), color = Color.White.copy(alpha = .75f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (!image.isNullOrEmpty()) AsyncImage(Api.image(image), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** The poster of a title. It is looked up on TMDB when the server did not name one. */
@Composable
fun Poster(ref: String, title: String, modifier: Modifier, series: Boolean = false, image: String = "") {
    val found by produceState(image.ifEmpty { Api.knownDetails(ref, series)?.image.orEmpty() }, ref, series, image) {
        if (value.isEmpty()) value = Api.details(ref, series)?.image.orEmpty()
    }
    Art(found, title, modifier, 2f / 3)
}

/** Text with a menu of choices. */
@Composable
fun <T> Choice(selected: T, options: List<Pair<T, String>>, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton({ open = true }, contentPadding = PaddingValues(start = 14.dp, end = 8.dp)) {
            Text(options.find { it.first == selected }?.second.orEmpty(), maxLines = 1)
            Icon(Icons.Default.KeyboardArrowDown, null, Modifier.padding(start = 4.dp).size(18.dp))
        }
        DropdownMenu(open, { open = false }) {
            for ((value, label) in options) DropdownMenuItem({ Text(label) }, { open = false; if (value != selected) onSelect(value) })
        }
    }
}

@Composable
fun Confirm(text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(action, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Asks for a day and then a time that is not in the future. `release` is offered as a shortcut. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(release: String = "", onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val now = remember { LocalDateTime.now() }
    val released = remember(release) { parseDay(release)?.takeIf { !it.isAfter(now.toLocalDate()) } }
    var day by rememberSaveable { mutableStateOf<Long?>(null) }
    val dates = rememberDatePickerState(
        initialSelectedDateMillis = now.toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        selectableDates = remember {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= now.toInstant(ZoneOffset.UTC).toEpochMilli()
            }
        },
    )
    val clock = rememberTimePickerState(now.hour, now.minute)
    val picked = day
    if (picked == null) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton({ day = dates.selectedDateMillis }, enabled = dates.selectedDateMillis != null) { Text(stringResource(R.string.next)) } },
            dismissButton = {
                if (released != null) TextButton({ day = released.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }) { Text(stringResource(R.string.release_day)) }
                TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
            },
        ) { DatePicker(dates) }
        return
    }
    val date: LocalDate = Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate()
    val at = date.atTime(LocalTime.of(clock.hour, clock.minute)).atZone(ZoneId.systemDefault()).toEpochSecond()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(LocalFormat.current.date(date)) },
        text = { TimePicker(clock) },
        confirmButton = { Button({ onDismiss(); onPick(at) }, enabled = at <= System.currentTimeMillis() / 1000) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton({ day = null }) { Text(stringResource(R.string.back)) } },
    )
}

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        RoundedCornerShape(12.dp), MaterialTheme.colorScheme.surfaceContainerHigh,
    ) { Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp), content = content) }
}

/** Image, two lines of text and something at the end. */
@Composable
fun ItemRow(
    title: String,
    detail: String,
    art: @Composable () -> Unit,
    onClick: (() -> Unit)? = null,
    end: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.width(44.dp)) { art() }
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            if (detail.isNotEmpty()) Muted(detail)
        }
        end()
    }
}
