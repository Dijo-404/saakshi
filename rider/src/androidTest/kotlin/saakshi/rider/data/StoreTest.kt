package saakshi.rider.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import saakshi.shared.model.IntegrityType
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.SegmentKind
import java.security.SecureRandom

/** The SQLCipher-encrypted Room store round-trips on the phone, in its own file so the app's saakshi.db is untouched. */
@RunWith(AndroidJUnit4::class)
class StoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "store-test.db"
    private val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private lateinit var db: Db

    @Before
    fun open() {
        System.loadLibrary("sqlcipher")
        context.deleteDatabase(name)
        db = Room.databaseBuilder(context, Db::class.java, name).openHelperFactory(SupportOpenHelperFactory(key)).build()
    }

    @After
    fun close() {
        db.close()
        context.deleteDatabase(name)
    }

    @Test
    fun roundTrip() = runBlocking {
        val store = Store(db)
        val t = 1_797_483_600_000L
        store.addSegments(listOf(SegmentRow(start = t, end = t + 600_000, kind = "RIDING", demo = true, distanceM = 4_200)))
        assertTrue(store.addPayout(PayoutRow(time = t + 700_000, amountPaise = 124_050, kind = "PAYOUT", sourcePkg = "in.saakshi.payoutsim", status = PayoutRow.CONFIRMED, demo = true, dedupe = "n01")))
        assertFalse("same dedupe key stored twice", store.addPayout(PayoutRow(time = t + 700_000, amountPaise = 124_050, kind = "PAYOUT", sourcePkg = "in.saakshi.payoutsim", demo = true, dedupe = "n01")))
        store.addPayout(PayoutRow(time = t + 800_000, amountPaise = 5_000, kind = "TIP", sourcePkg = "in.saakshi.payoutsim", demo = true, dedupe = "n02"))
        store.addIntegrity(listOf(IntegrityRow(time = t + 100, type = "MOCK_FIX", demo = true)))

        val inputs = store.inputs()
        val segment = inputs.segments.single()
        assertEquals(SegmentKind.RIDING, segment.kind)
        assertEquals(4_200L, segment.distanceM)
        assertTrue(segment.demo)
        val payout = inputs.payouts.single()
        assertEquals(124_050L, payout.amountPaise)
        assertEquals(PayoutKind.PAYOUT, payout.kind)
        assertTrue(payout.demo)
        assertEquals(1, inputs.pending.size)
        assertEquals(IntegrityType.MOCK_FIX, inputs.integrity.single().type)

        store.wipe()
        val empty = store.inputs()
        assertTrue(empty.segments.isEmpty() && empty.payouts.isEmpty() && empty.integrity.isEmpty() && empty.pending.isEmpty())
    }

    @Test
    fun fileIsEncryptedAtRest() = runBlocking {
        Store(db).addSegments(listOf(SegmentRow(start = 1, end = 2, kind = "WAITING", demo = true)))
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
        val header = context.getDatabasePath(name).inputStream().use { it.readNBytes(16) }
        assertFalse("database file is plain SQLite", header.decodeToString().startsWith("SQLite format 3"))
    }
}
