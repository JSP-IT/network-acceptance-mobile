package fi.jspit.networkacceptance.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fi.jspit.networkacceptance.AppContainer
import fi.jspit.networkacceptance.R
import fi.jspit.networkacceptance.core.TIMEOUT_SECONDS
import fi.jspit.networkacceptance.core.Totals
import fi.jspit.networkacceptance.core.Verdict
import fi.jspit.networkacceptance.data.SessionEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

fun Totals.verdict() = when {
    accepted -> Verdict.PASS
    fail > 0 -> Verdict.FAIL
    else -> Verdict.INCONCLUSIVE
}

@Composable
fun SessionsScreen(container: AppContainer, onOpen: (Long) -> Unit, onNew: () -> Unit, onSettings: () -> Unit) {
    // Null until the database has answered, so that the empty state does not flash.
    val sessions by container.repository.sessions.collectAsStateWithLifecycle(null)
    val texts = rememberTexts()
    Scaffold(
        topBar = { Bar(stringResource(R.string.app_name), null) { IconButton(onSettings) { Icon(Icons.Outlined.Settings, stringResource(R.string.settings)) } } },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onNew, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(stringResource(R.string.session_new)) }, modifier = Modifier.testTag("newSession"))
        },
    ) { padding ->
        val list = sessions ?: return@Scaffold
        if (list.isEmpty()) {
            EmptyState(Icons.Outlined.Checklist, stringResource(R.string.sessions_empty_title), stringResource(R.string.sessions_empty_body), Modifier.padding(padding).padding(top = 48.dp))
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list, key = { it.session.id }) { s ->
                Card(onClick = { onOpen(s.session.id) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(s.session.name, style = MaterialTheme.typography.titleMedium)
                        if (s.session.site.isNotBlank()) Text(s.session.site, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (s.last != null && s.lastAt != null) {
                            VerdictBadge(s.last.verdict(), texts.totals(s.last))
                            Text(stringResource(R.string.last_run, texts.time(s.lastAt)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            VerdictBadge(Verdict.NOT_RUN, stringResource(R.string.never_run))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SessionEditScreen(container: AppContainer, id: Long, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    var loaded by rememberSaveable { mutableStateOf(id == 0L) }
    var name by rememberSaveable { mutableStateOf("") }
    var site by rememberSaveable { mutableStateOf("") }
    var tester by rememberSaveable { mutableStateOf("") }
    var authorization by rememberSaveable { mutableStateOf("") }
    var timeout by rememberSaveable { mutableStateOf("5") }
    var createdAt by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(id) {
        if (!loaded) {
            container.repository.session(id).first()?.let {
                name = it.name
                site = it.site
                tester = it.tester
                authorization = it.authorization
                timeout = it.timeoutSeconds.toString()
                createdAt = it.createdAt
            }
            loaded = true
        }
    }
    val seconds = timeout.trim().toIntOrNull()?.takeIf { it in TIMEOUT_SECONDS }
    Scaffold(topBar = { Bar(stringResource(if (id == 0L) R.string.session_new else R.string.session_edit), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(name, { name = it }, stringResource(R.string.session_name), "name", hint = stringResource(R.string.session_name_hint))
            Field(site, { site = it }, stringResource(R.string.session_site), "site")
            Field(tester, { tester = it }, stringResource(R.string.session_tester), "tester")
            Field(authorization, { authorization = it }, stringResource(R.string.session_authorization), "authorization", help = stringResource(R.string.session_authorization_help))
            val label = stringResource(R.string.session_timeout)
            Field(timeout, { timeout = it }, label, "timeout", error = label.takeIf { seconds == null }, keyboard = KeyboardType.Number)
            Button(
                onClick = {
                    container.scope.launch {
                        onSaved(container.repository.save(SessionEntity(id, name, site, tester, authorization, seconds ?: 5, createdAt)))
                    }
                },
                enabled = loaded && name.isNotBlank() && seconds != null,
                modifier = Modifier.fillMaxWidth().testTag("save"),
            ) { Text(stringResource(R.string.save)) }
        }
    }
}
