package dev.mediadiary.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.CancellationException

@Composable
fun App() {
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var change by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        if (Api.server.isEmpty() || Api.me != null) return@LaunchedEffect
        error = null
        try {
            Api.refreshMe()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e
        }
    }
    val me = Api.me
    val failed = error
    when {
        Api.server.isEmpty() || change || me?.authenticated == false -> Login { change = false }
        me != null -> key(me.username, me.modules) { Diary(me) }
        failed != null -> Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text(LocalFormat.current.error(failed), textAlign = TextAlign.Center)
            Muted(Api.server, Modifier.padding(top = 4.dp))
            Button({ attempt++ }, Modifier.padding(top = 16.dp)) { Text(stringResource(R.string.try_again)) }
            TextButton({ change = true }) { Text(stringResource(R.string.change_server)) }
        }
        else -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
    }
}

@Composable
private fun Login(onDone: () -> Unit) {
    var server by rememberSaveable { mutableStateOf(Api.server) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var submitted by remember { mutableIntStateOf(0) }
    val format = LocalFormat.current
    val wrong = stringResource(R.string.wrong_login)
    val needed = stringResource(R.string.login_needed)
    LaunchedEffect(submitted) {
        if (submitted == 0) return@LaunchedEffect
        busy = true
        message = null
        try {
            if (Api.login(server, username, password)) onDone() else message = needed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = if (e is ApiException && e.code == 401) wrong else format.error(e)
        }
        busy = false
    }
    val submit = { if (!busy && server.isNotBlank()) submitted++ }
    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                server, { server = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.server)) },
                placeholder = { Text("diary.example.org") }, singleLine = true,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                username, { username = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.username)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Text, imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                password, { password = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.password)) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() }),
            )
            message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(submit, Modifier.fillMaxWidth(), enabled = !busy && server.isNotBlank()) { Text(stringResource(R.string.log_in)) }
        }
    }
}

private class Tab(val route: String, val label: Int, val icon: ImageVector)

private fun tabs(me: Me): List<Tab> {
    val home = Tab("video", R.string.home, Icons.Default.Movie)
    val progress = Tab("progress", R.string.progress, Icons.Default.PlayCircle)
    return when {
        me.music && me.video -> listOf(
            Tab("video", R.string.movies_tv, Icons.Default.Movie), progress, Tab("music", R.string.music, Icons.Default.MusicNote), Tab("journal", R.string.journal, Icons.AutoMirrored.Filled.MenuBook),
        ).let { if (me.homeModule == "music") listOf(it[2], it[0], it[1], it[3]) else it }
        me.video -> listOf(home, progress, Tab("calendar", R.string.calendar, Icons.Default.CalendarMonth), Tab("history", R.string.history, Icons.Default.History))
        else -> listOf(
            Tab("music", R.string.overview, Icons.Default.MusicNote), Tab("charts", R.string.charts, Icons.Default.BarChart),
            Tab("listens", R.string.listens, Icons.Default.History),
        )
    }
}

/** Where the pages lead to. */
class Nav(private val controller: NavHostController, private val main: Set<String>) {
    /** Null on the pages of the bottom bar. */
    fun back(route: String): (() -> Unit)? = if (route in main) null else ({ controller.popBackStack() })
    fun open(route: String) = controller.navigate(route)
    fun tab(route: String) = if (route !in main) open(route) else controller.navigate(route) {
        popUpTo(controller.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    fun title(ref: String, series: Boolean = false, season: Int = -1) = open("title/$ref?series=$series&season=$season")
    fun title(e: Event) = title(e.source.ifEmpty { "library" } + "/" + e.id, e.series, e.season.takeIf { e.series } ?: -1)
    fun item(kind: String, id: Long) = open("item/$kind/$id")
}

@Composable
private fun Diary(me: Me) {
    val controller = rememberNavController()
    val tabs = remember { tabs(me) }
    val nav = remember { Nav(controller, tabs.map { it.route }.toSet()) }
    val entry by controller.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (tabs.any { it.route == route }) DiaryTheme(route !in setOf("music", "charts", "listens") && (route != "journal" || me.homeModule == "video")) {
                NavigationBar {
                    for (tab in tabs) NavigationBarItem(tab.route == route, { nav.tab(tab.route) }, { Icon(tab.icon, null) }, label = { Text(stringResource(tab.label), maxLines = 1) })
                }
            }
        },
    ) { padding ->
        NavHost(controller, tabs.first().route, Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable("video") { DiaryTheme(true) { VideoHomePage(nav) } }
            composable("progress") { DiaryTheme(true) { ProgressPage(nav) } }
            composable("calendar") { DiaryTheme(true) { CalendarPage(nav) } }
            composable("history") { DiaryTheme(true) { HistoryPage(nav) } }
            composable("library/{list}") { DiaryTheme(true) { LibraryPage(nav, it.arguments!!.getString("list")!!) } }
            composable("add") { DiaryTheme(true) { AddPage(nav) } }
            composable(
                "title/{source}/{id}?series={series}&season={season}",
                listOf(navArgument("series") { type = NavType.BoolType; defaultValue = false }, navArgument("season") { type = NavType.IntType; defaultValue = -1 }),
            ) {
                val args = it.arguments!!
                DiaryTheme(true) { TitlePage(nav, args.getString("source") + "/" + args.getString("id"), args.getBoolean("series"), args.getInt("season")) }
            }
            composable("music") { DiaryTheme(false) { MusicPage(nav) } }
            composable("charts") { DiaryTheme(false) { ChartsPage(nav) } }
            composable("listens") { DiaryTheme(false) { ListensPage(nav) } }
            composable("music-search") { DiaryTheme(false) { MusicSearchPage(nav) } }
            composable("item/{kind}/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
                DiaryTheme(false) { MusicItemPage(nav, it.arguments!!.getString("kind")!!, it.arguments!!.getLong("id")) }
            }
            composable("journal") { DiaryTheme(me.homeModule == "video") { JournalPage(nav) } }
            composable("settings") { SettingsPage(nav) }
        }
    }
}
