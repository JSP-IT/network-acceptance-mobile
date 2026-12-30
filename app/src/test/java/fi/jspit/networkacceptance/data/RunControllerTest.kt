package fi.jspit.networkacceptance.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fi.jspit.networkacceptance.core.Check
import fi.jspit.networkacceptance.core.Kind
import fi.jspit.networkacceptance.core.Measurement
import fi.jspit.networkacceptance.core.MAX_CHECKS
import fi.jspit.networkacceptance.core.NetworkInfo
import fi.jspit.networkacceptance.core.Outcome
import fi.jspit.networkacceptance.core.PAUSE_MILLIS
import fi.jspit.networkacceptance.core.Prober
import fi.jspit.networkacceptance.core.Reason
import fi.jspit.networkacceptance.core.Transport
import fi.jspit.networkacceptance.core.Verdict
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RunControllerTest {
    private val db = AcceptanceDatabase.open(ApplicationProvider.getApplicationContext<Context>(), null)
    private val repository = Repository(db) { 1000 }
    private val probed = mutableListOf<Pair<String, Long>>()
    private var prober = Prober { check, _ ->
        probed += check.target to System.nanoTime()
        Measurement(Outcome.OK, 1000, 3)
    }

    private fun controller() = RunController(CoroutineScope(Dispatchers.Default), repository, { c, t -> prober.probe(c, t) }, { NetworkInfo(Transport.WIFI) }, { 1000 })

    @After fun close() = db.close()

    private val checks = listOf(Check(Kind.TCP, "one", "192.0.2.1", 1), Check(Kind.TCP, "two", "192.0.2.2", 2), Check(Kind.TCP, "three", "192.0.2.3", 3))

    private suspend fun session(authorization: String = "Order 1"): SessionEntity {
        val id = repository.save(SessionEntity(name = "S", site = "", tester = "", authorization = authorization, timeoutSeconds = 5, createdAt = 0))
        checks.forEach { repository.addCheck(id, it) }
        return repository.session(id).first()!!
    }

    @Test
    fun `nothing is contacted before start or without permission`() = runBlocking {
        val c = controller()
        val s = session()
        repository.checks(s.id).first()
        assertTrue(probed.isEmpty())
        assertFalse(c.start(session(authorization = " "), checks))
        assertFalse(c.start(s, emptyList()))
        assertNull(c.running.value)
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `one test at a time with a pause, and the run is saved`() = runBlocking {
        val c = controller()
        val s = session()
        assertTrue(c.start(s, checks))
        val id = withTimeout(10_000) { c.finished.filterNotNull().first() }
        assertEquals(listOf("192.0.2.1:1", "192.0.2.2:2", "192.0.2.3:3"), probed.map { it.first })
        probed.zipWithNext { a, b -> assertTrue((b.second - a.second) / 1_000_000 >= PAUSE_MILLIS - 5) }
        val run = repository.run(id).first()!!
        assertEquals("Order 1", run.authorization)
        assertEquals(checks, run.results.map { it.check })
        // Later changes to the session do not change the results.
        repository.save(s.copy(name = "Other", authorization = "Order 2"))
        assertEquals("S" to "Order 1", repository.run(id).first()!!.let { it.sessionName to it.authorization })
    }

    @Test
    fun `an interrupted run is saved and never looks accepted`() = runBlocking {
        val second = CompletableDeferred<Unit>()
        prober = Prober { check, _ ->
            if (check.name == "two") {
                second.complete(Unit)
                awaitCancellation()
            }
            Measurement(Outcome.OK, 1000, 3)
        }
        val c = controller()
        c.start(session(), checks)
        withTimeout(10_000) { second.await() }
        assertFalse("only one run at a time", c.start(session(), checks))
        c.cancel()
        val run = repository.run(withTimeout(10_000) { c.finished.filterNotNull().first() }).first()!!
        assertEquals(listOf(Verdict.PASS, Verdict.NOT_RUN, Verdict.NOT_RUN), run.results.map { it.evaluation.verdict })
        assertEquals(listOf(Reason.CANCELLED), run.results[1].evaluation.reasons)
    }

    @Test
    fun `copies, limits and deleting`() = runBlocking {
        val s = session()
        val copy = repository.copy(s, "Copy")
        assertEquals(checks, repository.checks(copy).first().map { it.check })
        repeat(MAX_CHECKS - checks.size) { assertTrue(repository.addCheck(s.id, checks[0])) }
        assertFalse(repository.addCheck(s.id, checks[0]))
        val c = controller()
        c.start(repository.session(copy).first()!!, checks.take(1))
        val run = withTimeout(10_000) { c.finished.filterNotNull().first() }
        repository.setConclusion(run, " Fine. ")
        assertEquals("Fine.", repository.run(run).first()!!.conclusion)
        assertEquals(1, repository.sessions.first().count { it.last?.accepted == true })
        repository.deleteSession(copy)
        assertNull(repository.run(run).first())
        assertTrue(repository.checks(copy).first().isEmpty())
        assertEquals(1, repository.sessions.first().size)
    }
}
