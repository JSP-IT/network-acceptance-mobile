package fi.jspit.networkacceptance.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fi.jspit.networkacceptance.AppContainer
import fi.jspit.networkacceptance.BuildConfig
import fi.jspit.networkacceptance.R
import fi.jspit.networkacceptance.data.Language
import fi.jspit.networkacceptance.data.ThemeMode
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(container: AppContainer, onBack: () -> Unit, onLicences: () -> Unit) {
    val settings = container.settings
    val preferences by settings.preferences.collectAsStateWithLifecycle()
    var language by remember { mutableStateOf(settings.language) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Only the exact location permission gives the name.
        denied = !container.reader.mayReadWifiName
        settings.update { it.copy(saveWifiName = !denied) }
    }

    Scaffold(topBar = { Bar(stringResource(R.string.settings), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(stringResource(R.string.language))
            Radios(listOf(Language.SYSTEM to stringResource(R.string.language_system), Language.FINNISH to "Suomi", Language.ENGLISH to "English"), language) {
                language = it
                settings.setLanguage(it)
            }
            SectionTitle(stringResource(R.string.theme))
            Radios(
                listOf(
                    ThemeMode.SYSTEM to stringResource(R.string.theme_system), ThemeMode.LIGHT to stringResource(R.string.theme_light),
                    ThemeMode.DARK to stringResource(R.string.theme_dark),
                ),
                preferences.theme,
            ) { mode -> settings.update { it.copy(theme = mode) } }
            SectionTitle(stringResource(R.string.network))
            Row(
                Modifier.fillMaxWidth().toggleable(preferences.saveWifiName, role = Role.Switch) { on ->
                    denied = false
                    when {
                        !on -> settings.update { it.copy(saveWifiName = false) }
                        container.reader.mayReadWifiName -> settings.update { it.copy(saveWifiName = true) }
                        else -> permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                }.testTag("wifiName"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.wifi_name_title))
                    Text(
                        stringResource(if (denied) R.string.wifi_name_denied else R.string.wifi_name_body), style = MaterialTheme.typography.bodySmall,
                        color = if (denied) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(preferences.saveWifiName, onCheckedChange = null)
            }
            SectionTitle(stringResource(R.string.data))
            Text(stringResource(R.string.data_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton({ deleting = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.data_delete), color = MaterialTheme.colorScheme.error) }
            SectionTitle(stringResource(R.string.about))
            Text(stringResource(R.string.about_body, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onLicences, Modifier.fillMaxWidth()) { Text(stringResource(R.string.licences)) }
        }
    }
    if (deleting) {
        ConfirmDelete(stringResource(R.string.data_delete_title), stringResource(R.string.data_delete_body), { deleting = false }) {
            container.runs.cancel()
            container.scope.launch { container.repository.deleteAll() }
        }
    }
}

@Composable
private fun <T> Radios(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(Modifier.selectableGroup()) {
        options.forEach { (value, label) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(value == selected, role = Role.RadioButton) { onSelect(value) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(value == selected, onClick = null)
                Text(label)
            }
        }
    }
}

@Composable
fun LicencesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lines = remember { context.assets.open("third-party-licences.txt").bufferedReader().use { it.readLines() } }
    Scaffold(topBar = { Bar(stringResource(R.string.licences), onBack) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            items(lines) { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
        }
    }
}
