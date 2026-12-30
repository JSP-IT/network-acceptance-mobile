package fi.jspit.networkacceptance.data

import fi.jspit.networkacceptance.core.Check
import fi.jspit.networkacceptance.core.MAX_CHECKS
import fi.jspit.networkacceptance.core.Run
import fi.jspit.networkacceptance.core.TIMEOUT_SECONDS
import fi.jspit.networkacceptance.core.Totals
import fi.jspit.networkacceptance.core.oneLine
import fi.jspit.networkacceptance.core.totals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

data class SavedCheck(val id: Long, val check: Check)

/** A session in the list, with the totals of its latest run. */
data class SessionSummary(val session: SessionEntity, val last: Totals?, val lastAt: Long?)

const val MAX_CONCLUSION = 2000

class Repository(database: AcceptanceDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val dao = database.dao()
    private val json = Json { ignoreUnknownKeys = true }

    val sessions: Flow<List<SessionSummary>> = combine(dao.sessions(), dao.allRuns()) { sessions, runs ->
        val latest = runs.groupBy { it.sessionId }.mapValues { it.value.first() }
        sessions.map { s -> latest[s.id].let { r -> SessionSummary(s, r?.let { toRun(it).results.totals() }, r?.startedAt) } }
    }

    fun session(id: Long): Flow<SessionEntity?> = dao.session(id)

    fun checks(sessionId: Long): Flow<List<SavedCheck>> = dao.checks(sessionId).map { list -> list.map { SavedCheck(it.id, json.decodeFromString(it.definition)) } }

    fun runs(sessionId: Long): Flow<List<Run>> = dao.runs(sessionId).map { list -> list.map(::toRun) }

    fun run(id: Long): Flow<Run?> = dao.run(id).map { it?.let(::toRun) }

    /** Saves a new session (id 0) or changes one. Earlier runs keep the texts that they were made with. */
    suspend fun save(session: SessionEntity): Long {
        val clean = session.copy(
            name = session.name.oneLine(80), site = session.site.oneLine(120), tester = session.tester.oneLine(80),
            authorization = session.authorization.oneLine(200), timeoutSeconds = session.timeoutSeconds.coerceIn(TIMEOUT_SECONDS),
        )
        require(clean.name.isNotEmpty())
        if (clean.id == 0L) return dao.insert(clean.copy(createdAt = clock()))
        dao.update(clean)
        return clean.id
    }

    suspend fun copy(session: SessionEntity, name: String): Long = dao.copy(session, name.oneLine(80), clock())

    suspend fun deleteSession(id: Long) = dao.deleteSession(id)

    /** Returns false when the session already has the most checks that are allowed. */
    suspend fun addCheck(sessionId: Long, check: Check): Boolean {
        val existing = dao.checksNow(sessionId)
        if (existing.size >= MAX_CHECKS) return false
        dao.insert(CheckEntity(sessionId = sessionId, position = (existing.maxOfOrNull { it.position } ?: 0) + 1, definition = json.encodeToString(check)))
        return true
    }

    suspend fun updateCheck(id: Long, check: Check) = dao.updateCheck(id, json.encodeToString(check))

    suspend fun deleteCheck(id: Long) = dao.deleteCheck(id)

    suspend fun saveRun(run: Run): Long = dao.insert(
        RunEntity(
            sessionId = run.sessionId, sessionName = run.sessionName, site = run.site, tester = run.tester, authorization = run.authorization,
            startedAt = run.startedAt, finishedAt = run.finishedAt, network = json.encodeToString(run.network),
            results = json.encodeToString(run.results), conclusion = run.conclusion,
        ),
    )

    suspend fun setConclusion(runId: Long, text: String) = dao.setConclusion(runId, text.trim().take(MAX_CONCLUSION))

    suspend fun deleteRun(id: Long) = dao.deleteRun(id)

    suspend fun deleteAll() = dao.deleteAll()

    private fun toRun(e: RunEntity) = Run(
        e.id, e.sessionId, e.sessionName, e.site, e.tester, e.authorization, e.startedAt, e.finishedAt,
        json.decodeFromString(e.network), json.decodeFromString(e.results), e.conclusion,
    )
}
