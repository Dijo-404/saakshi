package saakshi.rider.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [SegmentRow::class, PayoutRow::class, IntegrityRow::class, PassportRow::class],
    version = 1,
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
                .build()
        }
    }
}
