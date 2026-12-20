package saakshi.rider.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import saakshi.shared.backup.Tables
import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.model.Payout
import saakshi.shared.model.PayoutKind
import saakshi.shared.model.Pending
import saakshi.shared.model.Segment
import saakshi.shared.model.SegmentKind

data class Inputs(
    val segments: List<Segment>,
    val payouts: List<Payout>,
    val integrity: List<IntegrityEvent>,
    val pending: List<Pending>,
)

data class Added(val segments: Int, val payouts: Int, val events: Int)

class Store(private val db: Db) {
    private val dao = db.events()

    fun segments(from: Long, to: Long): Flow<List<SegmentRow>> = dao.segments(from, to)

    suspend fun replaceSegments(from: Long, demo: Boolean, rows: List<SegmentRow>) =
        dao.replaceSegments(from, demo, rows)

    suspend fun addSegments(rows: List<SegmentRow>) = dao.insertSegments(rows)

    fun payouts(): Flow<List<PayoutRow>> = dao.payouts()

    suspend fun addPayout(row: PayoutRow): Boolean = dao.insertPayout(row) != -1L

    suspend fun addPayouts(rows: List<PayoutRow>) {
        dao.insertPayouts(rows)
    }

    suspend fun setStatus(id: Long, status: String) = dao.setStatus(id, status)

    fun bank(): Flow<List<BankRow>> = dao.bank()

    // False when the same credit (same ref hash) was already recorded.
    suspend fun addBank(row: BankRow): Boolean = dao.insertBank(row) != -1L

    fun integrity(from: Long): Flow<List<IntegrityRow>> = dao.integrity(from)

    suspend fun addIntegrity(rows: List<IntegrityRow>) {
        if (rows.isNotEmpty()) dao.insertIntegrity(rows)
    }

    fun passports(): Flow<List<PassportRow>> = dao.passports()

    suspend fun addPassport(row: PassportRow) = dao.insertPassport(row)

    fun consents(): Flow<List<ConsentRow>> = dao.consents()

    suspend fun addConsent(row: ConsentRow) = dao.insertConsent(row)

    suspend fun inputs(): Inputs = Inputs(
        segments = dao.allSegments().map {
            Segment(it.id, it.start, it.end, SegmentKind.valueOf(it.kind), it.demo, it.distanceM, it.origin)
        },
        payouts = dao.payoutsWith(PayoutRow.CONFIRMED).map {
            Payout(it.id, it.time, it.amountPaise, PayoutKind.valueOf(it.kind), it.sourcePkg, it.demo, it.origin)
        },
        integrity = dao.allIntegrity().map {
            IntegrityEvent(it.id, it.time, IntegrityType.valueOf(it.type), it.minutes, it.demo)
        },
        pending = dao.payoutsWith(PayoutRow.PENDING).map { Pending(it.id, it.time) },
    )

    suspend fun tables(): Tables = Rows.tables(dao.allSegments(), dao.allPayouts(), dao.allIntegrity(), dao.allConsents())

    /**
     * Adds the backup's rows not already here, in one transaction (D53). [demo]: the backup's key was not
     * attested, so every row is stored as demo. [origin]: the backup key's subject, kept on each restored row.
     */
    suspend fun restore(backup: Tables, demo: Boolean, origin: String): Added = db.withTransaction {
        val stored = Batch(dao.everySegment(), dao.allPayouts(), dao.allIntegrity(), dao.allConsents())
        val fresh = Rows.fresh(stored, Rows.batch(backup, demo, origin))
        if (fresh.segments.isNotEmpty()) dao.insertSegments(fresh.segments)
        val payouts = dao.insertPayouts(fresh.payouts).count { it != -1L }
        addIntegrity(fresh.integrity)
        if (fresh.consents.isNotEmpty()) dao.insertConsents(fresh.consents)
        Added(fresh.segments.size, payouts, fresh.integrity.size)
    }

    fun checks(): Flow<List<CheckRow>> = dao.checks()

    suspend fun addCheck(row: CheckRow, keep: Int) = dao.addCheck(row, keep)

    suspend fun clearChecks() {
        dao.clearChecks()
        compact()
    }

    // Rider tables only: the lender's check history survives "Delete my data".
    suspend fun wipe() {
        dao.clearRider()
        compact()
    }

    // As clearAllTables did: so deleted rows do not linger in free pages.
    private fun compact() = db.openHelper.writableDatabase.run {
        query("PRAGMA wal_checkpoint(FULL)").close()
        execSQL("VACUUM")
    }
}
