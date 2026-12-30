package fi.jspit.networkacceptance.core

import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

/** The result of one check, with a copy of the check as it was. */
@Serializable
data class Result(val check: Check, val measurement: Measurement?, val evaluation: Evaluation)

/** Time between two tests, so that a session never becomes a burst of traffic. */
const val PAUSE_MILLIS = 250L

/** The allowed limit for one test, in seconds. */
val TIMEOUT_SECONDS = 1..30

/** Runs the checks one after another. Each result goes to [onResult] as soon as it is ready. */
suspend fun runChecks(checks: List<Check>, timeoutSeconds: Int, prober: Prober, onStart: (Int) -> Unit = {}, onResult: (Int, Result) -> Unit) {
    require(checks.size <= MAX_CHECKS && timeoutSeconds in TIMEOUT_SECONDS)
    checks.forEachIndexed { i, check ->
        if (i > 0) delay(PAUSE_MILLIS)
        onStart(i)
        val m = prober.probe(check, timeoutSeconds * 1000)
        onResult(i, Result(check, m, evaluate(check, m)))
    }
}

fun notRun(check: Check) = Result(check, null, Evaluation(Verdict.NOT_RUN))

data class Totals(val pass: Int, val fail: Int, val open: Int) {
    val all: Int get() = pass + fail + open

    /** Accepted only when every test was run and passed. */
    val accepted: Boolean get() = all > 0 && pass == all
}

fun List<Result>.totals() = Totals(
    pass = count { it.evaluation.verdict == Verdict.PASS },
    fail = count { it.evaluation.verdict == Verdict.FAIL },
    open = count { it.evaluation.verdict == Verdict.INCONCLUSIVE || it.evaluation.verdict == Verdict.NOT_RUN },
)
