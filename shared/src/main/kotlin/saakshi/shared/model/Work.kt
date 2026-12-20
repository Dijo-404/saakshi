package saakshi.shared.model

// How a shift is captured. Local setting only; never part of the signed passport.
enum class CaptureMode { MOTION, VISITS, PAYOUT_ONLY }

enum class WorkProfile(val mode: CaptureMode) {
    DELIVERY(CaptureMode.MOTION),
    RIDE_HAILING(CaptureMode.MOTION),
    LOGISTICS(CaptureMode.MOTION),
    HOME_SERVICES(CaptureMode.VISITS),
    CARE_DOMESTIC(CaptureMode.VISITS),
    FREELANCE_ONLINE(CaptureMode.PAYOUT_ONLY),
    ;

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: DELIVERY
    }
}
