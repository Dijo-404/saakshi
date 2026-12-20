package saakshi.rider.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import saakshi.shared.backup.Backup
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
            Segment(it.id, it.start, it.end, SegmentKind.valueOf(it.kind), it.demo, it.distanceM)
        },
        payouts = dao.payoutsWith(PayoutRow.CONFIRMED).map {
            Payout(it.id, it.time, it.amountPaise, PayoutKind.valueOf(it.kind), it.sourcePkg, it.demo)
        },
        integrity = dao.allIntegrity().map {
            IntegrityEvent(it.id, it.time, IntegrityType.valueOf(it.type), it.minutes, it.demo)
        },
        pending = dao.payoutsWith(PayoutRow.PENDING).map { Pending(it.id, it.time) },
    )

    suspend fun tables(): Tables = Rows.tables(dao.allSegments(), dao.allPayouts(), dao.allIntegrity(), dao.allConsents())

    /** Adds the backup's rows not already here, in one transaction. Ids are new; demo and payout status are kept. */
    suspend fun restore(backup: Tables): Added = db.withTransaction {
        val fresh = Backup.fresh(tables(), Rows.normalised(backup))
        val segments = Rows.segments(fresh).also { if (it.isNotEmpty()) dao.insertSegments(it) }
        val payouts = dao.insertPayouts(Rows.payouts(fresh)).count { it != -1L }
        val integrity = Rows.integrity(fresh).also { addIntegrity(it) }
        Rows.consents(fresh).also { if (it.isNotEmpty()) dao.insertConsents(it) }
        Added(segments.size, payouts, integrity.size)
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
