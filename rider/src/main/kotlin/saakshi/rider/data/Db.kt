package saakshi.rider.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

const val CONSENTS_SQL =
    "CREATE TABLE IF NOT EXISTS `consents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`passportId` TEXT NOT NULL, `action` TEXT NOT NULL, `time` INTEGER NOT NULL, `note` TEXT)"

val MIGRATE_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(CONSENTS_SQL)
}

const val CHECKS_SQL =
    "CREATE TABLE IF NOT EXISTS `checks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, " +
        "`status` TEXT NOT NULL, `reason` TEXT, `passportId` TEXT, `weeklyPaise` INTEGER, `demo` INTEGER NOT NULL)"

val MIGRATE_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(CHECKS_SQL)
}

const val DISTANCE_SQL = "ALTER TABLE `segments` ADD COLUMN `distanceM` INTEGER NOT NULL DEFAULT 0"

val MIGRATE_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(DISTANCE_SQL)
}

val ORIGIN_SQL = listOf("segments", "payouts", "integrity").map { "ALTER TABLE `$it` ADD COLUMN `origin` TEXT NOT NULL DEFAULT ''" } +
    "ALTER TABLE `checks` ADD COLUMN `restoredWeeks` INTEGER NOT NULL DEFAULT 0"

val MIGRATE_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) = ORIGIN_SQL.forEach(db::execSQL)
}

val BANK_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `bank` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, " +
        "`amountPaise` INTEGER NOT NULL, `account` TEXT NOT NULL, `refHash` TEXT NOT NULL, `demo` INTEGER NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_bank_refHash` ON `bank` (`refHash`)",
)

val MIGRATE_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) = BANK_SQL.forEach(db::execSQL)
}

@Database(
    entities = [SegmentRow::class, PayoutRow::class, IntegrityRow::class, PassportRow::class, ConsentRow::class, CheckRow::class, BankRow::class],
    version = 6,
    exportSchema = false,
)
abstract class Db : RoomDatabase() {
    abstract fun events(): EventDao

    companion object {
        const val NAME = "saakshi.db"

        fun open(context: Context, key: ByteArray): Db {
            System.loadLibrary("sqlcipher")
            return Room.databaseBuilder(context, Db::class.java, NAME)
                .openHelperFactory(SupportOpenHelperFactory(key))
                .addMigrations(MIGRATE_1_2, MIGRATE_2_3, MIGRATE_3_4, MIGRATE_4_5, MIGRATE_5_6)
                .build()
        }
    }
}
