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

@Database(
    entities = [SegmentRow::class, PayoutRow::class, IntegrityRow::class, PassportRow::class, ConsentRow::class],
    version = 2,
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
                .addMigrations(MIGRATE_1_2)
                .build()
        }
    }
}
