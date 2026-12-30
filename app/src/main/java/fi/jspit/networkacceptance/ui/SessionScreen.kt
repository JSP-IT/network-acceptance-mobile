package fi.jspit.networkacceptance.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fi.jspit.networkacceptance.AppContainer
import fi.jspit.networkacceptance.R
import fi.jspit.networkacceptance.core.Check
import fi.jspit.networkacceptance.core.MAX_CHECKS
import fi.jspit.networkacceptance.core.totals
import fi.jspit.networkacceptance.data.Running
import kotlinx.coroutines.launch

@Composable
fun SessionScreen(
    container: AppContainer,
    id: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onCheck: (Long) -> Unit,
    onRun: (Long) -> Unit,
    onOpenCopy: (Long) -> Unit,
) {
    val repository = container.repository
    val session by remember(id) { repository.session(id) }.collectAsStateWithLifecycle(null)
    val checks by remember(id) { repository.checks(id) }.collectAsStateWithLifecycle(emptyList())
    val runs by remember(id) { repository.runs(id) }.collectAsStateWithLifecycle(emptyList())
    val running by container.runs.running.collectAsStateWithLifecycle()
    val here = running?.takeIf { it.sessionId == id }
    var asking by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val texts = rememberTexts()
    val current = session ?: return
    val copyName = stringResource(R.string.session_copy_name, current.name)

    Scaffold(
        topBar = {
            Bar(current.name, onBack) {
                IconButton(onEdit, enabled = here == null) { Icon(Icons.Outlined.Edit, stringResource(R.string.session_edit)) }
                var menu by remember { mutableStateOf(false) }
                IconButton({ menu = true }, enabled = here == null) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.session_copy)) }, onClick = {
                        menu = false
                        container.scope.launch { onOpenCopy(repository.copy(current, copyName)) }
                    })
                    DropdownMenuItem({ Text(stringResource(R.string.delete)) }, onClick = {
                        menu = false
                        deleting = true
                    })
                }
            }
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                    when {
                        here != null -> Progress(here, container.runs::cancel)
                        running != null -> Text(stringResource(R.string.running_other))
                        current.authorization.isBlank() -> OutlinedButton(onEdit, Modifier.fillMaxWidth().testTag("addPermission")) { Text(stringResource(R.string.start_missing_permission)) }
                        else -> Button({ asking = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("start"), enabled = checks.isNotEmpty()) {
                            Icon(Icons.Filled.PlayArrow, null)
                            Text(stringResource(R.string.start), Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (current.site.isNotBlank()) item { Text(current.site, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item { SectionTitle(stringResource(R.string.tests)) }
            if (checks.isEmpty()) item { Text(stringResource(R.string.tests_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            itemsIndexed(checks, key = { _, c -> "check-${c.id}" }) { i, saved ->
                Card(onClick = { onCheck(saved.id) }, enabled = here == null, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(saved.check.name, style = MaterialTheme.typography.titleSmall)
                            Text("${texts.kind(saved.check.kind)}  ${saved.check.target}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${stringResource(R.string.expected)}: ${texts.expected(saved.check)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (here != null) {
                            val result = here.results[i]
                            when {
                                result != null -> VerdictBadge(result.evaluation.verdict, texts.verdict(result.evaluation.verdict))
                                i == here.current -> CircularProgressIndicator(Modifier.padding(8.dp))
                            }
                        }
                    }
                }
            }
            if (here == null) {
                item {
                    if (checks.size < MAX_CHECKS) {
                        OutlinedButton({ onCheck(0) }, Modifier.fillMaxWidth().testTag("addCheck")) {
                            Icon(Icons.Filled.Add, null)
                            Text(stringResource(R.string.test_add), Modifier.padding(start = 8.dp))
                        }
                    } else {
                        Text(stringResource(R.string.tests_full, MAX_CHECKS))
                    }
                }
                item { SectionTitle(stringResource(R.string.results)) }
                if (runs.isEmpty()) item { Text(stringResource(R.string.results_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(runs, key = { "run-${it.id}" }) { run ->
                    val totals = run.results.totals()
                    Card(onClick = { onRun(run.id) }, modifier = Modifier.fillMaxWidth().testTag("run")) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(texts.time(run.startedAt), style = MaterialTheme.typography.titleSmall)
                            VerdictBadge(totals.verdict(), texts.totals(totals))
                        }
                    }
                }
            }
        }
    }

    if (asking) {
        StartDialog(checks.map { it.check }, current.authorization, onDismiss = { asking = false }) {
            asking = false
            container.runs.start(current, checks.map { it.check })
        }
    }
    if (deleting) {
        ConfirmDelete(stringResource(R.string.session_delete_title), stringResource(R.string.session_delete_body), { deleting = false }) {
            container.scope.launch { repository.deleteSession(id) }
            onBack()
        }
    }
}

@Composable
private fun Progress(running: Running, onStop: () -> Unit) {
    val done = running.results.size
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.running, running.current + 1, running.checks.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
        LinearProgressIndicator({ done.toFloat() / running.checks.size }, Modifier.fillMaxWidth())
        Text(stringResource(R.string.running_stay), style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onStop, Modifier.fillMaxWidth().testTag("stop")) {
            Icon(Icons.Filled.Stop, null)
            Text(stringResource(R.string.running_stop), Modifier.padding(start = 8.dp))
        }
    }
}

/** Shows exactly what will be contacted. The start button works only after the user says that it is allowed. */
@Composable
private fun StartDialog(checks: List<Check>, authorization: String, onDismiss: () -> Unit, onStart: () -> Unit) {
    var allowed by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(R.plurals.start_title, checks.size, checks.size)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.start_body))
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    checks.map { it.target }.distinct().forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
                Text(stringResource(R.string.start_permission_from, authorization), style = MaterialTheme.typography.bodyMedium)
                CheckRow(stringResource(R.string.start_permission), allowed, { allowed = it }, "allowed")
            }
        },
        confirmButton = { TextButton(onStart, enabled = allowed, modifier = Modifier.testTag("confirmStart")) { Text(stringResource(R.string.start)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
