package saakshi.rider.passport

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import saakshi.rider.BuildConfig
import saakshi.rider.Graph
import saakshi.rider.data.PassportRow
import saakshi.shared.coach.Coach
import saakshi.shared.coach.Tip
import saakshi.shared.integrity.Anomalies
import saakshi.shared.integrity.Anomaly
import saakshi.shared.model.CaptureMode
import saakshi.shared.passport.AppInfo
import saakshi.shared.passport.Codec
import saakshi.shared.passport.Crypto
import saakshi.shared.passport.Disclosure
import saakshi.shared.passport.Passport
import saakshi.shared.passport.Payload
import saakshi.shared.scoring.Gate
import saakshi.shared.scoring.Refusal
import saakshi.shared.scoring.Scoring
import saakshi.shared.scoring.Week
import java.security.SecureRandom

sealed interface Issue {
    data class Refused(val reasons: List<Refusal>) : Issue

    /** [weeks]: the score's weekly rows behind the passport, for the unsigned JSON breakdown (D55). */
    data class Issued(val row: PassportRow, val payload: Payload, val ms: Long, val weeks: List<Week> = emptyList()) : Issue
}

/** [flags]: soft anomaly flags from the same inputs; shown, never signed, never a refusal. */
data class Coaching(val tips: List<Tip>, val demo: Boolean, val flags: List<Anomaly> = emptyList())

class Issuer(private val graph: Graph) {
    /** The last attempt, kept for the app's life so the passport stays on screen across tabs. */
    val last = MutableStateFlow<Result<Issue>?>(null)

    suspend fun issue(): Issue = withContext(Dispatchers.IO) {
        val started = SystemClock.elapsedRealtime()
        val now = System.currentTimeMillis()
        val inputs = graph.store.inputs()
        val prefs = graph.prefs
        val signer = graph.signer
        val subject = Crypto.subject(signer.publicKey)
        val score = Scoring.score(inputs.segments, inputs.payouts, inputs.integrity, asOf = now, fuelPaisePerKm = prefs.fuelPaisePerKm, self = subject)
        val reasons = Gate.check(score, inputs.integrity, inputs.pending, now)
        if (reasons.isNotEmpty()) return@withContext Issue.Refused(reasons)

        val payload = Passport.payload(
            score,
            subject,
            Passport.newId(SecureRandom()),
            now,
            AppInfo(graph.app.packageName, BuildConfig.VERSION_NAME),
            validDays = prefs.passportDays.takeIf { it in Passport.VALIDITY_DAYS } ?: 30,
            disclosure = if (prefs.passportBand) Disclosure.BAND else Disclosure.FULL,
        )
        val envelope = Passport.seal(payload, signer, withChain = true)
        val row = PassportRow(payload.id, now, payload.demo, qr = Codec.qr(envelope), file = Codec.file(envelope))
        graph.store.addPassport(row)
        Issue.Issued(row, payload, SystemClock.elapsedRealtime() - started, score.weeks)
    }

    /** Loan-readiness tips from the same inputs, score and gate as [issue] (D51); [Coaching.demo]: built from demo data. */
    suspend fun tips(): Coaching = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val inputs = graph.store.inputs()
        val score = Scoring.score(
            inputs.segments, inputs.payouts, inputs.integrity, asOf = now,
            fuelPaisePerKm = graph.prefs.fuelPaisePerKm, self = Crypto.subject(graph.signer.publicKey),
        )
        Coaching(
            Coach.tips(score, Gate.check(score, inputs.integrity, inputs.pending, now), inputs.integrity, inputs.pending.size, now),
            score.demo,
            Anomalies.check(inputs.payouts, inputs.segments, score.weeks, graph.prefs.work.mode == CaptureMode.PAYOUT_ONLY),
        )
    }
}
