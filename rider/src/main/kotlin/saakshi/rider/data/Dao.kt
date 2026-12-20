package saakshi.rider.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Query("SELECT * FROM segments WHERE `end` > :from AND start < :to ORDER BY start")
    fun segments(from: Long, to: Long): Flow<List<SegmentRow>>

    // Provisional ones too: a restore must not lay old rows over a shift in progress.
    @Query("SELECT * FROM segments ORDER BY start")
    suspend fun everySegment(): List<SegmentRow>

    @Query("SELECT * FROM segments WHERE provisional = 0 ORDER BY start")
    suspend fun allSegments(): List<SegmentRow>

    @Insert
    suspend fun insertSegments(rows: List<SegmentRow>)

    @Query("DELETE FROM segments WHERE `end` > :from AND demo = :demo")
    suspend fun deleteSegmentsFrom(from: Long, demo: Boolean)

    @Transaction
    suspend fun replaceSegments(from: Long, demo: Boolean, rows: List<SegmentRow>) {
        deleteSegmentsFrom(from, demo)
        insertSegments(rows)
    }

    @Query("SELECT * FROM payouts ORDER BY time DESC")
    fun payouts(): Flow<List<PayoutRow>>

    @Query("SELECT * FROM payouts WHERE status = :status ORDER BY time")
    suspend fun payoutsWith(status: String): List<PayoutRow>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPayout(row: PayoutRow): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPayouts(rows: List<PayoutRow>): List<Long>

    @Query("SELECT * FROM payouts ORDER BY time")
    suspend fun allPayouts(): List<PayoutRow>

    @Query("UPDATE payouts SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: String)

    @Query("SELECT * FROM integrity ORDER BY time")
    suspend fun allIntegrity(): List<IntegrityRow>

    @Query("SELECT * FROM integrity WHERE time >= :from ORDER BY time DESC")
    fun integrity(from: Long): Flow<List<IntegrityRow>>

    @Insert
    suspend fun insertIntegrity(rows: List<IntegrityRow>)

    @Query("SELECT * FROM passports ORDER BY issuedAt DESC")
    fun passports(): Flow<List<PassportRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPassport(row: PassportRow)

    @Query("SELECT * FROM consents ORDER BY time DESC")
    fun consents(): Flow<List<ConsentRow>>

    @Insert
    suspend fun insertConsent(row: ConsentRow)

    @Insert
    suspend fun insertConsents(rows: List<ConsentRow>)

    @Query("SELECT * FROM consents ORDER BY time")
    suspend fun allConsents(): List<ConsentRow>

    @Query("SELECT * FROM bank ORDER BY time")
    fun bank(): Flow<List<BankRow>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBank(row: BankRow): Long

    @Query("DELETE FROM bank")
    suspend fun clearBank()

    @Query("DELETE FROM segments")
    suspend fun clearSegments()

    @Query("DELETE FROM payouts")
    suspend fun clearPayouts()

    @Query("DELETE FROM integrity")
    suspend fun clearIntegrity()

    @Query("DELETE FROM passports")
    suspend fun clearPassports()

    @Query("DELETE FROM consents")
    suspend fun clearConsents()

    @Transaction
    suspend fun clearRider() {
        clearSegments()
        clearPayouts()
        clearIntegrity()
        clearPassports()
        clearConsents()
        clearBank()
    }

    @Query("SELECT * FROM checks ORDER BY id DESC")
    fun checks(): Flow<List<CheckRow>>

    @Insert
    suspend fun insertCheck(row: CheckRow)

    @Query("DELETE FROM checks WHERE id NOT IN (SELECT id FROM checks ORDER BY id DESC LIMIT :keep)")
    suspend fun trimChecks(keep: Int)

    @Transaction
    suspend fun addCheck(row: CheckRow, keep: Int) {
        insertCheck(row)
        trimChecks(keep)
    }

    @Query("DELETE FROM checks")
    suspend fun clearChecks()
}
