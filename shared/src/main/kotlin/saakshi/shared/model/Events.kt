package saakshi.shared.model

/** AT_JOB: still time in a VISITS or PAYOUT_ONLY shift with no ride nearby. Shown and counted as a shift, never as active minutes. */
enum class SegmentKind { RIDING, DROP_OFF, WAITING, OFF_SHIFT, AT_JOB }

data class Segment(
    val id: Long,
    val start: Long,
    val end: Long,
    val kind: SegmentKind,
    val demo: Boolean = false,
    val distanceM: Long = 0,
    val origin: String = "",
)

enum class PayoutKind { PAYOUT, INCENTIVE, TIP, DEDUCTION }

data class Payout(
    val id: Long,
    val time: Long,
    val amountPaise: Long,
    val kind: PayoutKind,
    val sourcePkg: String,
    val demo: Boolean = false,
    val origin: String = "",
)

data class Pending(val id: Long, val time: Long)

enum class IntegrityType { MOCK_FIX, TELEPORT, MOTION_MISMATCH }

data class IntegrityEvent(
    val id: Long,
    val time: Long,
    val type: IntegrityType,
    val minutes: Int = 0,
    val demo: Boolean = false,
)

// Source id for payouts posted by the in-app Payout Sim (dev and demo builds); always demo.
const val SIM_PACKAGE = "in.saakshi.payoutsim"
