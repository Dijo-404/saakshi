package saakshi.rider.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

// @Serializable rows go into backups whole (D53): a new column with a default needs no backup change.
@Serializable
@Entity(tableName = "segments")
data class SegmentRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val start: Long,
    val end: Long,
    val kind: String,
    val provisional: Boolean = false,
    val speedKmh: Int? = null,
    val accuracyM: Int? = null,
    val fixes: Int = 0,
    val demo: Boolean = false,
    @ColumnInfo(defaultValue = "0") val distanceM: Long = 0,
)

@Serializable
@Entity(tableName = "payouts", indices = [Index(value = ["dedupe"], unique = true)])
data class PayoutRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val amountPaise: Long,
    val kind: String,
    val sourcePkg: String,
    val status: String = PENDING,
    val manual: Boolean = false,
    val demo: Boolean = false,
    val dedupe: String,
) {
    companion object {
        const val PENDING = "PENDING"
        const val CONFIRMED = "CONFIRMED"
        const val REJECTED = "REJECTED"
    }
}

@Serializable
@Entity(tableName = "integrity")
data class IntegrityRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val type: String,
    val minutes: Int = 0,
    val demo: Boolean = false,
)

@Entity(tableName = "passports")
data class PassportRow(
    @PrimaryKey val id: String,
    val issuedAt: Long,
    val demo: Boolean,
    val qr: String,
    val file: String,
)

@Serializable
@Entity(tableName = "consents")
data class ConsentRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val passportId: String,
    val action: String,
    val time: Long,
    val note: String? = null,
) {
    companion object {
        const val SHOWN_QR = "SHOWN_QR"
        const val SHARED_FILE = "SHARED_FILE"
    }
}

// Lender side: kept apart from the rider's own tables so "Delete my data" leaves it.
@Entity(tableName = "checks")
data class CheckRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val status: String,
    val reason: String? = null,
    val passportId: String? = null,
    val weeklyPaise: Long? = null,
    val demo: Boolean = false,
)
