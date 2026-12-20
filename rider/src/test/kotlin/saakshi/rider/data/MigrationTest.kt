package saakshi.rider.data

import androidx.room.RoomOpenDelegate
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class MigrationTest {
    private inline fun <reified T> recorder(crossinline on: (String, Array<Any?>?) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> on(method.name, args) } as T

    private fun roomSchema(): List<String> {
        val sql = mutableListOf<String>()
        val statement = recorder<SQLiteStatement> { name, _ -> if (name == "step") false else null }
        val connection = recorder<SQLiteConnection> { name, args ->
            if (name == "prepare") statement.also { sql += args!![0] as String } else null
        }
        val create = Db_Impl::class.java.getDeclaredMethod("createOpenDelegate").apply { isAccessible = true }
        (create.invoke(Db_Impl()) as RoomOpenDelegate).createAllTables(connection)
        return sql
    }

    @Test
    fun migrationCreatesConsentsExactlyAsRoomExpects() {
        val executed = mutableListOf<String>()
        val db = recorder<SupportSQLiteDatabase> { name, args -> if (name == "execSQL") executed += args!![0] as String; null }
        MIGRATE_1_2.migrate(db)

        assertEquals(listOf(CONSENTS_SQL), executed)
        assertTrue(CONSENTS_SQL in roomSchema())
        assertEquals(1, MIGRATE_1_2.startVersion)
        assertEquals(2, MIGRATE_1_2.endVersion)
    }

    @Test
    fun migrationAddsDistanceExactlyAsRoomExpects() {
        val executed = mutableListOf<String>()
        val db = recorder<SupportSQLiteDatabase> { name, args -> if (name == "execSQL") executed += args!![0] as String; null }
        MIGRATE_3_4.migrate(db)

        assertEquals(listOf(DISTANCE_SQL), executed)
        val segments = roomSchema().single { it.contains("TABLE IF NOT EXISTS `segments`") }
        assertTrue(segments, "`distanceM` INTEGER NOT NULL DEFAULT 0" in segments)
        assertEquals(3, MIGRATE_3_4.startVersion)
        assertEquals(4, MIGRATE_3_4.endVersion)
    }

    @Test
    fun migrationCreatesChecksExactlyAsRoomExpects() {
        val executed = mutableListOf<String>()
        val db = recorder<SupportSQLiteDatabase> { name, args -> if (name == "execSQL") executed += args!![0] as String; null }
        MIGRATE_2_3.migrate(db)

        assertEquals(listOf(CHECKS_SQL), executed)
        // MIGRATE_4_5 adds restoredWeeks later.
        val later = CHECKS_SQL.dropLast(1) + ", `restoredWeeks` INTEGER NOT NULL DEFAULT 0)"
        assertTrue(later in roomSchema())
        assertEquals(2, MIGRATE_2_3.startVersion)
        assertEquals(3, MIGRATE_2_3.endVersion)
    }

    @Test
    fun migrationAddsOriginExactlyAsRoomExpects() {
        val executed = mutableListOf<String>()
        val db = recorder<SupportSQLiteDatabase> { name, args -> if (name == "execSQL") executed += args!![0] as String; null }
        MIGRATE_4_5.migrate(db)

        assertEquals(ORIGIN_SQL, executed)
        val schema = roomSchema()
        listOf("segments", "payouts", "integrity").forEach { t ->
            val create = schema.single { it.contains("TABLE IF NOT EXISTS `$t`") }
            assertTrue(create, "`origin` TEXT NOT NULL DEFAULT ''" in create)
        }
        val checks = schema.single { it.contains("TABLE IF NOT EXISTS `checks`") }
        assertTrue(checks, "`restoredWeeks` INTEGER NOT NULL DEFAULT 0" in checks)
        assertEquals(4, MIGRATE_4_5.startVersion)
        assertEquals(5, MIGRATE_4_5.endVersion)
    }

    @Test
    fun migrationCreatesBankExactlyAsRoomExpects() {
        val executed = mutableListOf<String>()
        val db = recorder<SupportSQLiteDatabase> { name, args -> if (name == "execSQL") executed += args!![0] as String; null }
        MIGRATE_5_6.migrate(db)

        assertEquals(BANK_SQL, executed)
        assertTrue(roomSchema().containsAll(BANK_SQL))
        assertEquals(5, MIGRATE_5_6.startVersion)
        assertEquals(6, MIGRATE_5_6.endVersion)
    }
}
