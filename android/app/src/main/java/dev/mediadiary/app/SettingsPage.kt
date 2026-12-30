package dev.mediadiary.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun SettingsButton(nav: Nav) {
    IconButton({ nav.open("settings") }) { Icon(Icons.Default.Settings, stringResource(R.string.settings)) }
}

@Composable
fun SettingsPage(nav: Nav) {
    val settings = load("settings") { Api.get<Settings>("/api/settings") }
    val me = Api.me ?: return
    val act = rememberAction()
    val context = LocalContext.current
    fun save(vararg fields: Pair<String, Any?>) = act {
        Api.edit("PUT", "/api/settings", obj(*fields))
        Api.refreshMe()
        null
    }
    Page(stringResource(R.string.settings), nav.back("settings")) { padding ->
        Loaded(settings, padding) { s ->
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Card {
                    Text(me.username, fontWeight = FontWeight.SemiBold)
                    Muted(Api.server.substringAfter("://"))
                    OutlinedButton({ act { Api.logout(); null } }) { Text(stringResource(R.string.log_out)) }
                }
                Card {
                    Text(stringResource(R.string.language), fontWeight = FontWeight.SemiBold)
                    Choice(s.language, listOf("" to stringResource(R.string.same_as_device), "en" to "English", "de" to "Deutsch")) { save("language" to it) }
                }
                if (me.serverModules.size > 1) Card {
                    Text(stringResource(R.string.diaries), fontWeight = FontWeight.SemiBold)
                    Muted(stringResource(R.string.diaries_hint), lines = 4)
                    for (module in me.serverModules) {
                        val used = module in s.modules
                        // One has to stay.
                        val fixed = used && s.modules.size == 1
                        val toggle = { save("modules" to (if (used) s.modules - module else me.serverModules.filter { it in s.modules || it == module }).joinToString(",")) }
                        Row(Modifier.fillMaxWidth().clickable(enabled = !fixed, onClick = toggle), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(used, { toggle() }, enabled = !fixed)
                            Text(stringResource(if (module == "music") R.string.music else R.string.movies_tv))
                        }
                    }
                    if (me.modules.size > 1) {
                        Text(stringResource(R.string.default_diary), Modifier.padding(top = 4.dp), fontWeight = FontWeight.SemiBold)
                        Choice(me.homeModule, listOf("music" to stringResource(R.string.music), "video" to stringResource(R.string.movies_tv))) { save("home_module" to it) }
                    }
                }
                Card(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Api.server + "/settings"))) }) {
                    Text(stringResource(R.string.more_settings), fontWeight = FontWeight.SemiBold)
                    Muted(stringResource(R.string.more_settings_hint), lines = 3)
                }
                Muted("mediadiary ${BuildConfig.VERSION_NAME} · Server ${me.version}")
                if (me.video) Text(stringResource(R.string.tmdb_credit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
