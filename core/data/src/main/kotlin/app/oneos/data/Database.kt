package app.oneos.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "icons")
data class IconEntity(
    /** [app.oneos.model.LauncherKey.id] */
    @PrimaryKey val id: String,
    val label: String,
    /** Prägende Farbe des Originals. */
    val brandColor: Int,
    /** Weitere Farben des Originals als Hex, durch Komma getrennt. */
    val accents: String = "",
    /** Grundfläche des Originals, oben und unten. */
    val groundTop: Int = -1,
    val groundBottom: Int = -1,
    /** Zeitpunkt der letzten App-Aktualisierung, zu dem das Original gelesen wurde. */
    val sourceUpdatedAt: Long,
    val installed: Boolean = true,
    /** Ausgeschlossene Icons bleiben im Original. */
    val included: Boolean = true,
    /** Zusatz zum Prompt für diese App. */
    val note: String = "",
    val activeVersion: Long? = null,
)

@Entity(
    tableName = "versions",
    foreignKeys = [ForeignKey(IconEntity::class, ["id"], ["iconId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("iconId")],
)
data class VersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val iconId: String,
    val createdAt: Long,
    val provider: String,
    val model: String,
    val styleId: String,
    val prompt: String,
    val costMicros: Long?,
)

/** Bild, das den gewünschten Look zeigt. [owner] ist die ID eines Stils oder eines Icons. */
@Entity(tableName = "reference_images", indices = [Index("owner")])
data class ReferenceEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val owner: String)

@Entity(tableName = "styles")
data class StyleEntity(@PrimaryKey val id: String, val position: Int, val content: String)

enum class BatchKind {
    /** Drei Proben zur Freigabe. */
    SAMPLE,

    /** Alle ausgewählten Icons. */
    SET,

    /** Ein einzelnes Icon aus der Detailansicht. */
    SINGLE,
}

enum class BatchState {
    RUNNING,
    PAUSED,

    /** Angehalten, weil ein Problem erst gelöst werden muss. */
    STOPPED,
    FINISHED,
    CANCELLED,
}

@Entity(tableName = "batches")
data class BatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: BatchKind,
    val state: BatchState,
    val problem: String? = null,
    val provider: String,
    val styleId: String,
    val limitMicros: Long?,
    val createdAt: Long,
    /** Der Nutzer hat das Ergebnis gesehen. Erst dann verschwindet es aus der Set-Ansicht. */
    val acknowledged: Boolean = false,
)

enum class JobState { PENDING, RUNNING, DONE, FAILED }

@Entity(
    tableName = "jobs",
    primaryKeys = ["batchId", "iconId"],
    foreignKeys = [
        ForeignKey(BatchEntity::class, ["id"], ["batchId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(IconEntity::class, ["id"], ["iconId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("iconId")],
)
data class JobEntity(
    val batchId: Long,
    val iconId: String,
    val position: Int,
    val state: JobState = JobState.PENDING,
    val problem: String? = null,
    val versionId: Long? = null,
    val costMicros: Long? = null,
    /** Beginn und Ende des letzten Versuchs. Daraus entstehen laufende Zeit und Restzeit. */
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
)

@Dao
interface IconDao {
    @Query("SELECT * FROM icons WHERE installed = 1 ORDER BY label COLLATE NOCASE, id")
    fun installed(): Flow<List<IconEntity>>

    @Query("SELECT * FROM icons")
    suspend fun all(): List<IconEntity>

    @Query("SELECT * FROM icons WHERE id = :id")
    suspend fun find(id: String): IconEntity?

    @Query("SELECT * FROM icons WHERE id = :id")
    fun observe(id: String): Flow<IconEntity?>

    @Upsert
    suspend fun upsert(icon: IconEntity)

    @Query("UPDATE icons SET installed = 0 WHERE id IN (:ids)")
    suspend fun markRemoved(ids: List<String>)

    @Query("UPDATE icons SET included = :included WHERE id = :id")
    suspend fun setIncluded(id: String, included: Boolean)

    @Query("UPDATE icons SET note = :note WHERE id = :id")
    suspend fun setNote(id: String, note: String)

    @Query("UPDATE icons SET activeVersion = :version WHERE id = :id")
    suspend fun setActiveVersion(id: String, version: Long?)
}

@Dao
interface VersionDao {
    @Insert
    suspend fun insert(version: VersionEntity): Long

    @Query("SELECT * FROM versions WHERE iconId = :iconId ORDER BY id DESC")
    fun observe(iconId: String): Flow<List<VersionEntity>>

    @Query("SELECT * FROM versions WHERE id = :id")
    suspend fun find(id: Long): VersionEntity?

    @Query("DELETE FROM versions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT id FROM versions")
    suspend fun ids(): List<Long>

    /** Durchschnitt der letzten Bilder, damit Schätzungen mit der Nutzung genauer werden. */
    @Query("SELECT AVG(costMicros) FROM (SELECT costMicros FROM versions WHERE model = :model AND costMicros > 0 ORDER BY id DESC LIMIT 30)")
    suspend fun averageCost(model: String): Double?
}

@Dao
interface ReferenceDao {
    @Query("SELECT * FROM reference_images WHERE owner = :owner ORDER BY id")
    fun observe(owner: String): Flow<List<ReferenceEntity>>

    @Query("SELECT * FROM reference_images WHERE owner = :owner ORDER BY id")
    suspend fun of(owner: String): List<ReferenceEntity>

    @Insert
    suspend fun insert(reference: ReferenceEntity): Long

    @Query("DELETE FROM reference_images WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface StyleDao {
    @Query("SELECT * FROM styles ORDER BY position, id")
    fun observe(): Flow<List<StyleEntity>>

    @Query("SELECT * FROM styles ORDER BY position, id")
    suspend fun all(): List<StyleEntity>

    @Query("SELECT * FROM styles WHERE id = :id")
    suspend fun find(id: String): StyleEntity?

    @Upsert
    suspend fun upsert(style: StyleEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(styles: List<StyleEntity>)

    @Query("DELETE FROM styles WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface BatchDao {
    @Insert
    suspend fun insert(batch: BatchEntity): Long

    @Insert
    suspend fun insertJobs(jobs: List<JobEntity>)

    @Query("SELECT * FROM batches WHERE id = :id")
    suspend fun find(id: Long): BatchEntity?

    @Query("SELECT * FROM batches ORDER BY id DESC LIMIT 1")
    fun latest(): Flow<BatchEntity?>

    @Query("SELECT * FROM batches WHERE state IN ('RUNNING', 'PAUSED', 'STOPPED') ORDER BY id DESC LIMIT 1")
    suspend fun open(): BatchEntity?

    @Query("SELECT * FROM jobs WHERE batchId = :batchId ORDER BY position")
    fun observeJobs(batchId: Long): Flow<List<JobEntity>>

    @Query("SELECT * FROM jobs WHERE batchId = :batchId ORDER BY position")
    suspend fun jobs(batchId: Long): List<JobEntity>

    @Query("UPDATE batches SET state = :state, problem = :problem WHERE id = :id")
    suspend fun setState(id: Long, state: BatchState, problem: String?)

    @Query("UPDATE batches SET limitMicros = :limitMicros WHERE id = :id")
    suspend fun setLimit(id: Long, limitMicros: Long?)

    @Query("UPDATE batches SET acknowledged = 1 WHERE id = :id")
    suspend fun acknowledge(id: Long)

    @Query("SELECT * FROM jobs WHERE batchId = :batchId AND state = 'PENDING' ORDER BY position LIMIT 1")
    suspend fun nextPending(batchId: Long): JobEntity?

    @Query("UPDATE jobs SET state = :state, problem = :problem, versionId = :versionId, costMicros = :costMicros WHERE batchId = :batchId AND iconId = :iconId")
    suspend fun setJob(batchId: Long, iconId: String, state: JobState, problem: String?, versionId: Long?, costMicros: Long?)

    @Query("UPDATE jobs SET startedAt = :startedAt, finishedAt = :finishedAt WHERE batchId = :batchId AND iconId = :iconId")
    suspend fun setTimes(batchId: Long, iconId: String, startedAt: Long?, finishedAt: Long?)

    @Query("UPDATE jobs SET state = 'PENDING' WHERE batchId = :batchId AND state = 'RUNNING'")
    suspend fun releaseRunning(batchId: Long)

    @Query("UPDATE jobs SET state = 'PENDING', problem = NULL WHERE batchId = :batchId AND state = 'FAILED'")
    suspend fun retryFailed(batchId: Long)

    @Query("SELECT COALESCE(SUM(costMicros), 0) FROM jobs WHERE batchId = :batchId")
    suspend fun spent(batchId: Long): Long

    /** Vergibt einen Auftrag nur, solange der Batch läuft. */
    @Transaction
    suspend fun take(batchId: Long, now: Long): JobEntity? {
        if (find(batchId)?.state != BatchState.RUNNING) return null
        val job = nextPending(batchId) ?: return null
        setJob(batchId, job.iconId, JobState.RUNNING, null, job.versionId, job.costMicros)
        setTimes(batchId, job.iconId, now, null)
        return job.copy(startedAt = now)
    }

    @Transaction
    suspend fun create(batch: BatchEntity, iconIds: List<String>): Long {
        val id = insert(batch)
        insertJobs(iconIds.mapIndexed { index, iconId -> JobEntity(id, iconId, index) })
        return id
    }
}

@Database(
    entities = [
        IconEntity::class, VersionEntity::class, ReferenceEntity::class, StyleEntity::class, BatchEntity::class,
        JobEntity::class,
    ],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class OneOsDatabase : RoomDatabase() {
    abstract fun icons(): IconDao
    abstract fun versions(): VersionDao
    abstract fun references(): ReferenceDao
    abstract fun styles(): StyleDao
    abstract fun batches(): BatchDao
}
