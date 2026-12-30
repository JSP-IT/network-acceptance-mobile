package fi.jspit.networkacceptance.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fi.jspit.networkacceptance.AppContainer
import fi.jspit.networkacceptance.BuildConfig
import fi.jspit.networkacceptance.R
import fi.jspit.networkacceptance.core.ExportOptions
import fi.jspit.networkacceptance.core.Result
import fi.jspit.networkacceptance.core.Run
import fi.jspit.networkacceptance.core.fileName
import fi.jspit.networkacceptance.core.reduced
import fi.jspit.networkacceptance.core.toJson
import fi.jspit.networkacceptance.core.totals
import fi.jspit.networkacceptance.data.MAX_CONCLUSION
import fi.jspit.networkacceptance.device.PdfReport
import fi.jspit.networkacceptance.device.ReportFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.ZoneId

private const val PDF = "application/pdf"
private const val JSON = "application/json"

@Composable
fun RunScreen(container: AppContainer, id: Long, onBack: () -> Unit) {
    val run by remember(id) { container.repository.run(id) }.collectAsStateWithLifecycle(null)
    val texts = rememberTexts()
    var deleting by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var exporting by rememberSaveable { mutableStateOf(false) }
    val messages = remember { SnackbarHostState() }
    val r = run ?: return
    val totals = r.results.totals()

    Scaffold(
        topBar = { Bar(texts.time(r.startedAt), onBack) { IconButton({ deleting = true }) { Icon(Icons.Outlined.Delete, stringResource(R.string.delete)) } } },
        snackbarHost = { SnackbarHost(messages) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { exporting = true }, icon = { Icon(Icons.Outlined.Share, null) }, text = { Text(stringResource(R.string.report_share)) }, modifier = Modifier.testTag("export"))
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { VerdictBanner(totals.verdict(), stringResource(if (totals.accepted) R.string.accepted else R.string.not_accepted), "${r.sessionName}: ${texts.totals(totals)}") }
            items(r.results) { ResultCard(it, texts) }
            item { SectionTitle(stringResource(R.string.conclusion)) }
            item {
                Card(onClick = { editing = true }, modifier = Modifier.fillMaxWidth().testTag("conclusion")) {
                    Text(
                        r.conclusion.ifBlank { stringResource(R.string.conclusion_none) }, Modifier.padding(14.dp),
                        color = if (r.conclusion.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            item { SectionTitle(stringResource(R.string.network)) }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        texts.network(r.network, withMissingName = true).forEach { (label, value) -> LabelledText(label, value) }
                        if (r.network.proxy) Text(stringResource(R.string.net_proxy), style = MaterialTheme.typography.bodySmall)
                        LabelledText(stringResource(R.string.session_authorization), r.authorization)
                        if (r.tester.isNotBlank()) LabelledText(stringResource(R.string.session_tester), r.tester)
                    }
                }
            }
        }
    }

    if (deleting) {
        ConfirmDelete(stringResource(R.string.run_delete_title), stringResource(R.string.run_delete_body), { deleting = false }) {
            container.scope.launch { container.repository.deleteRun(id) }
            onBack()
        }
    }
    if (editing) {
        var text by rememberSaveable { mutableStateOf(r.conclusion) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.conclusion)) },
            text = {
                Column(Modifier.imePadding().verticalScroll(rememberScrollState())) {
                    Field(text, { text = it.take(MAX_CONCLUSION) }, stringResource(R.string.conclusion), "conclusionText", help = stringResource(R.string.conclusion_help), singleLine = false)
                }
            },
            confirmButton = {
                TextButton({
                    container.scope.launch { container.repository.setConclusion(id, text) }
                    editing = false
                }, Modifier.testTag("saveConclusion")) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton({ editing = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (exporting) ExportDialog(r, messages) { exporting = false }
}

@Composable
private fun ResultCard(result: Result, texts: Texts) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(result.check.name, style = MaterialTheme.typography.titleSmall)
            Text("${texts.kind(result.check.kind)}  ${result.check.target}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val verdict = result.evaluation.verdict
            VerdictBadge(verdict, (listOf(texts.verdict(verdict)) + result.evaluation.reasons.map(texts::reason)).joinToString(" · "))
            LabelledText(stringResource(R.string.expected), texts.expected(result.check))
            LabelledText(stringResource(R.string.measured), texts.measured(result.check, result.measurement))
            result.measurement?.let(texts::certificate)?.let { LabelledText(stringResource(R.string.certificate), it) }
        }
    }
}

@Composable
private fun ExportDialog(run: Run, messages: SnackbarHostState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    var pdf by rememberSaveable { mutableStateOf(true) }
    var tester by rememberSaveable { mutableStateOf(true) }
    var network by rememberSaveable { mutableStateOf(true) }
    var wifiName by rememberSaveable { mutableStateOf(false) }
    var addresses by rememberSaveable { mutableStateOf(true) }
    val failed = stringResource(R.string.report_failed)
    val saved = stringResource(R.string.report_saved)

    fun content(): ByteArray {
        val reduced = run.reduced(ExportOptions(tester, network, wifiName, addresses))
        return if (pdf) PdfReport(resources, BuildConfig.VERSION_NAME, zone).write(reduced) else reduced.toJson(BuildConfig.VERSION_NAME, zone).toByteArray()
    }

    fun save(uri: Uri?) {
        if (uri == null) return
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    ReportFiles(context).save(uri, content())
                    true
                } catch (_: IOException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }
            onDismiss()
            messages.showSnackbar(if (ok) saved else failed)
        }
    }

    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF), ::save)
    val saveJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(JSON), ::save)
    val name = run.fileName(if (pdf) "pdf" else "json", zone)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.report)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Choice(listOf(true to R.string.format_pdf, false to R.string.format_json), pdf, "format") { pdf = it }
                SectionTitle(stringResource(R.string.report_include))
                if (run.tester.isNotBlank()) CheckRow(stringResource(R.string.include_tester), tester, { tester = it }, "includeTester")
                CheckRow(stringResource(R.string.include_network), network, { network = it }, "includeNetwork")
                if (run.network.wifiName != null) CheckRow(stringResource(R.string.include_wifi_name), wifiName && network, { wifiName = it }, "includeWifiName", enabled = network)
                CheckRow(stringResource(R.string.include_addresses), addresses, { addresses = it }, "includeAddresses")
                Text(stringResource(R.string.include_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton({
                scope.launch {
                    try {
                        val intent = withContext(Dispatchers.IO) { ReportFiles(context).share(name, if (pdf) PDF else JSON, content()) }
                        context.startActivity(Intent.createChooser(intent, null))
                        onDismiss()
                    } catch (_: IOException) {
                        onDismiss()
                        messages.showSnackbar(failed)
                    }
                }
            }, Modifier.testTag("share")) { Text(stringResource(R.string.action_share)) }
        },
        dismissButton = {
            TextButton({
                try {
                    if (pdf) savePdf.launch(name) else saveJson.launch(name)
                } catch (_: ActivityNotFoundException) {
                    scope.launch { messages.showSnackbar(failed) }
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
    )
}
