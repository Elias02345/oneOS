package app.oneos.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Vorhandene Sets müssen jede Änderung der Datenbank überstehen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `Aufträge aus Version 1 bleiben lesbar`() = runBlocking<Unit> {
        val schema = JSONObject(File("schemas/app.oneos.data.OneOsDatabase/1.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath("alt.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (index in 0 until tables.length()) {
                val table = tables.getJSONObject(index)
                val name = table.getString("tableName")
                old.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", name))
                val indices = table.optJSONArray("indices") ?: continue
                for (i in 0 until indices.length()) old.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", name))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (index in 0 until setup.length()) old.execSQL(setup.getString(index))
            old.execSQL("PRAGMA foreign_keys = OFF")
            old.execSQL("INSERT INTO batches (id, kind, state, provider, styleId, createdAt, acknowledged) VALUES (7, 'SET', 'FINISHED', 'TEST', 'stil', 1, 1)")
            old.execSQL("INSERT INTO jobs (batchId, iconId, position, state, versionId, costMicros) VALUES (7, 'a/b', 0, 'DONE', 3, 53000)")
            old.version = 1
        }

        val database = Room.databaseBuilder(context, OneOsDatabase::class.java, "alt.db").allowMainThreadQueries().build()
        val job = database.batches().jobs(7).single()
        database.close()

        assertThat(job).isEqualTo(JobEntity(7, "a/b", 0, JobState.DONE, versionId = 3, costMicros = 53_000))
    }
}
