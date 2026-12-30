package fi.jspit.networkacceptance.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fi.jspit.networkacceptance.AppContainer
import fi.jspit.networkacceptance.R
import fi.jspit.networkacceptance.core.CheckInput
import fi.jspit.networkacceptance.core.Field
import fi.jspit.networkacceptance.core.Kind
import fi.jspit.networkacceptance.core.Validated
import fi.jspit.networkacceptance.core.validate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val inputSaver = listSaver<CheckInput, Any>(
    save = { listOf(it.kind.name, it.name, it.target, it.port, it.reachable, it.addresses, it.status, it.maxMillis, it.minCertificateDays) },
    restore = {
        CheckInput(
            Kind.valueOf(it[0] as String), it[1] as String, it[2] as String, it[3] as String, it[4] as Boolean,
            it[5] as String, it[6] as String, it[7] as String, it[8] as String,
        )
    },
)

@Composable
fun CheckScreen(container: AppContainer, sessionId: Long, id: Long, onBack: () -> Unit) {
    var input by rememberSaveable(stateSaver = inputSaver) { mutableStateOf(CheckInput()) }
    var loaded by rememberSaveable { mutableStateOf(id == 0L) }
    var wrong by rememberSaveable { mutableStateOf(listOf<String>()) }
    LaunchedEffect(id) {
        if (!loaded) {
            container.repository.checks(sessionId).first().find { it.id == id }?.let { input = CheckInput.of(it.check) }
            loaded = true
        }
    }

    fun change(next: CheckInput) {
        input = next
        // Once something was wrong, the messages follow the typing.
        if (wrong.isNotEmpty()) wrong = (next.validate() as? Validated.Invalid)?.fields?.map { it.name }.orEmpty()
    }

    @Composable
    fun error(field: Field, text: Int) = if (field.name in wrong) stringResource(text) else null

    Scaffold(topBar = { Bar(stringResource(if (id == 0L) R.string.test_new else R.string.test_edit), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice(
                listOf(Kind.DNS to R.string.kind_dns_short, Kind.TCP to R.string.kind_tcp_short, Kind.HTTPS to R.string.kind_https_short),
                input.kind, "kind",
            ) { change(input.copy(kind = it)) }
            Text(
                stringResource(
                    when (input.kind) {
                        Kind.DNS -> R.string.kind_dns
                        Kind.TCP -> R.string.kind_tcp
                        Kind.HTTPS -> R.string.kind_https
                    },
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (input.kind) {
                Kind.DNS -> Field(
                    input.target, { change(input.copy(target = it)) }, stringResource(R.string.target_dns), "target",
                    error = error(Field.TARGET, R.string.target_error_dns), hint = stringResource(R.string.target_hint_dns), keyboard = KeyboardType.Uri,
                )
                Kind.TCP -> {
                    Field(
                        input.target, { change(input.copy(target = it)) }, stringResource(R.string.target_tcp), "target",
                        error = error(Field.TARGET, R.string.target_error_tcp), hint = stringResource(R.string.target_hint_tcp), keyboard = KeyboardType.Uri,
                    )
                    Field(input.port, { change(input.copy(port = it)) }, stringResource(R.string.port), "port", error = error(Field.PORT, R.string.port_error), keyboard = KeyboardType.Number)
                }
                Kind.HTTPS -> Field(
                    input.target, { change(input.copy(target = it)) }, stringResource(R.string.target_https), "target",
                    error = error(Field.TARGET, R.string.target_error_https), hint = stringResource(R.string.target_hint_https), keyboard = KeyboardType.Uri,
                )
            }
            Field(input.name, { change(input.copy(name = it)) }, stringResource(R.string.test_name), "testName")

            SectionTitle(stringResource(R.string.expectation))
            Choice(listOf(true to R.string.expect_works, false to R.string.expect_blocked), input.reachable, "expect") { change(input.copy(reachable = it)) }
            if (!input.reachable) {
                Text(stringResource(if (input.kind == Kind.DNS) R.string.expect_blocked_dns_help else R.string.expect_blocked_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                if (input.kind == Kind.DNS) {
                    Field(
                        input.addresses, { change(input.copy(addresses = it)) }, stringResource(R.string.expect_addresses), "addresses",
                        help = stringResource(R.string.expect_addresses_help), error = error(Field.ADDRESSES, R.string.expect_addresses_error), keyboard = KeyboardType.Uri,
                    )
                }
                if (input.kind == Kind.HTTPS) {
                    Field(input.status, { change(input.copy(status = it)) }, stringResource(R.string.expect_status), "status", error = error(Field.STATUS, R.string.expect_status_error), keyboard = KeyboardType.Number)
                    Field(
                        input.minCertificateDays, { change(input.copy(minCertificateDays = it)) }, stringResource(R.string.expect_days), "days",
                        error = error(Field.CERTIFICATE_DAYS, R.string.expect_days_error), keyboard = KeyboardType.Number,
                    )
                }
                Field(input.maxMillis, { change(input.copy(maxMillis = it)) }, stringResource(R.string.expect_max), "max", error = error(Field.MAX_MILLIS, R.string.expect_max_error), keyboard = KeyboardType.Number)
            }
            Button(
                onClick = {
                    when (val v = input.validate()) {
                        is Validated.Invalid -> wrong = v.fields.map { it.name }
                        is Validated.Ok -> {
                            container.scope.launch { if (id == 0L) container.repository.addCheck(sessionId, v.check) else container.repository.updateCheck(id, v.check) }
                            onBack()
                        }
                    }
                },
                enabled = loaded,
                modifier = Modifier.fillMaxWidth().testTag("save"),
            ) { Text(stringResource(R.string.save)) }
            if (id != 0L) {
                TextButton({
                    container.scope.launch { container.repository.deleteCheck(id) }
                    onBack()
                }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.test_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
fun <T> Choice(options: List<Pair<T, Int>>, selected: T, tag: String, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected, onClick = { onSelect(value) }, shape = SegmentedButtonDefaults.itemShape(i, options.size),
                modifier = Modifier.testTag("$tag-$i"),
            ) { Text(stringResource(label)) }
        }
    }
}
