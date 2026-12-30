package fi.jspit.networkacceptance.data

import fi.jspit.networkacceptance.core.Check
import fi.jspit.networkacceptance.core.Evaluation
import fi.jspit.networkacceptance.core.NetworkInfo
import fi.jspit.networkacceptance.core.Prober
import fi.jspit.networkacceptance.core.Reason
import fi.jspit.networkacceptance.core.Result
import fi.jspit.networkacceptance.core.Run
import fi.jspit.networkacceptance.core.Verdict
import fi.jspit.networkacceptance.core.notRun
import fi.jspit.networkacceptance.core.runChecks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The tests that are running now. [results] has the finished ones by their place in [checks]. */
data class Running(val sessionId: Long, val checks: List<Check>, val current: Int, val results: Map<Int, Result>)

/**
 * Runs the tests of one session at a time. [start] is the only place in the application that begins to use the network,
 * and only the start button calls it. The activity calls [cancel] when the application goes to the background.
 */
class RunController(
    private val scope: CoroutineScope,
    private val repository: Repository,
    private val prober: Prober,
    private val network: () -> NetworkInfo,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val state = MutableStateFlow<Running?>(null)
    private val finishedRun = MutableStateFlow<Long?>(null)
    private var job: Job? = null

    val running: StateFlow<Running?> = state.asStateFlow()

    /** The id of a run that was just saved, until the screen has shown it. */
    val finished: StateFlow<Long?> = finishedRun.asStateFlow()

    fun shown() {
        finishedRun.value = null
    }

    /** Returns false when nothing was started: tests are running, there are none, or nobody has allowed them. */
    fun start(session: SessionEntity, checks: List<Check>): Boolean {
        if (job?.isActive == true || checks.isEmpty() || session.authorization.isBlank()) return false
        val startedAt = clock()
        state.value = Running(session.id, checks, 0, emptyMap())
        job = scope.launch {
            val info = network()
            try {
                runChecks(
                    checks, session.timeoutSeconds, prober,
                    onStart = { i -> state.update { it?.copy(current = i) } },
                    onResult = { i, r -> state.update { it?.copy(results = it.results + (i to r)) } },
                )
            } finally {
                withContext(NonCancellable) {
                    val now = state.value
                    val done = now?.results.orEmpty()
                    val results = checks.mapIndexed { i, c ->
                        done[i] ?: if (i == now?.current) Result(c, null, Evaluation(Verdict.NOT_RUN, listOf(Reason.CANCELLED))) else notRun(c)
                    }
                    finishedRun.value = repository.saveRun(
                        Run(0, session.id, session.name, session.site, session.tester, session.authorization, startedAt, clock(), info, results, ""),
                    )
                    state.value = null
                }
            }
        }
        return true
    }

    fun cancel() {
        job?.cancel()
    }
}
