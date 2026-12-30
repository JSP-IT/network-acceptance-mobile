package fi.jspit.networkacceptance.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val site: String,
    val tester: String,
    /** Who has allowed the tests. They cannot be started without it. */
    val authorization: String,
    @ColumnInfo(name = "timeout_seconds") val timeoutSeconds: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "checks",
    foreignKeys = [ForeignKey(SessionEntity::class, ["id"], ["session_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("session_id")],
)
data class CheckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    val position: Int,
    /** The check as JSON. */
    val definition: String,
)

@Entity(
    tableName = "runs",
    foreignKeys = [ForeignKey(SessionEntity::class, ["id"], ["session_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("session_id")],
)
data class RunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "session_name") val sessionName: String,
    val site: String,
    val tester: String,
    val authorization: String,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "finished_at") val finishedAt: Long,
    /** Network details and results as JSON. */
    val network: String,
    val results: String,
    val conclusion: String,
)

@Dao
interface AcceptanceDao {
    @Query("SELECT * FROM sessions ORDER BY created_at DESC, id DESC")
    fun sessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun session(id: Long): Flow<SessionEntity?>

    @Query("SELECT * FROM checks WHERE session_id = :sessionId ORDER BY position, id")
    fun checks(sessionId: Long): Flow<List<CheckEntity>>

    @Query("SELECT * FROM checks WHERE session_id = :sessionId ORDER BY position, id")
    suspend fun checksNow(sessionId: Long): List<CheckEntity>

    @Query("SELECT * FROM runs WHERE session_id = :sessionId ORDER BY started_at DESC, id DESC")
    fun runs(sessionId: Long): Flow<List<RunEntity>>

    @Query("SELECT * FROM runs ORDER BY started_at DESC, id DESC")
    fun allRuns(): Flow<List<RunEntity>>

    @Query("SELECT * FROM runs WHERE id = :id")
    fun run(id: Long): Flow<RunEntity?>

    @Insert suspend fun insert(session: SessionEntity): Long

    @Update suspend fun update(session: SessionEntity)

    @Insert suspend fun insert(check: CheckEntity): Long

    @Insert suspend fun insertAll(checks: List<CheckEntity>)

    @Query("UPDATE checks SET definition = :definition WHERE id = :id")
    suspend fun updateCheck(id: Long, definition: String)

    @Insert suspend fun insert(run: RunEntity): Long

    @Query("UPDATE runs SET conclusion = :text WHERE id = :id")
    suspend fun setConclusion(id: Long, text: String)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("DELETE FROM checks WHERE id = :id")
    suspend fun deleteCheck(id: Long)

    @Query("DELETE FROM runs WHERE id = :id")
    suspend fun deleteRun(id: Long)

    @Query("DELETE FROM sessions")
    suspend fun deleteAll()

    /** A new session with the same checks and without results. */
    @Transaction
    suspend fun copy(session: SessionEntity, name: String, now: Long): Long {
        val id = insert(session.copy(id = 0, name = name, createdAt = now))
        insertAll(checksNow(session.id).map { it.copy(id = 0, sessionId = id) })
        return id
    }
}

@Database(entities = [SessionEntity::class, CheckEntity::class, RunEntity::class], version = 1)
abstract class AcceptanceDatabase : RoomDatabase() {
    abstract fun dao(): AcceptanceDao

    companion object {
        /** [name] is null in tests, which keep the data in memory. */
        fun open(context: Context, name: String? = "acceptance.db"): AcceptanceDatabase =
            if (name == null) {
                Room.inMemoryDatabaseBuilder(context, AcceptanceDatabase::class.java).build()
            } else {
                Room.databaseBuilder(context, AcceptanceDatabase::class.java, name).build()
            }
    }
}
