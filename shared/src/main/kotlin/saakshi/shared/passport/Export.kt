package saakshi.shared.passport

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import saakshi.shared.scoring.Week

/** Offline JSON for lender systems (D55): the exact `.saakshi` object plus an unsigned weekly breakdown. */
object Export {
    const val SCHEMA = "saakshi.income-summary/1"
    const val NOTE = "Only the passport is signed; weeks are an unsigned breakdown from the same records."
    const val NOTE_BAND = "Only the passport is signed; weekly figures are left out because the rider chose to show a range."

    fun json(file: String, weeks: List<Week>): String {
        val passport = Canonical.parse(file) as JsonObject
        // A range passport hides exact income; weekly figures would give it away.
        val band = (passport["p"] as JsonObject)["disclosure"] == JsonPrimitive(Disclosure.BAND.name)
        val fields = buildMap {
            put("schema", JsonPrimitive(SCHEMA))
            put("passport", passport)
            if (!band) put("weeks", JsonArray(weeks.map(::week)))
            put("note", JsonPrimitive(if (band) NOTE_BAND else NOTE))
        }
        return Canonical.encode(JsonObject(fields))
    }

    private fun week(w: Week) = JsonObject(
        mapOf(
            "weekStart" to JsonPrimitive(w.monday.toString()),
            "earningsPaise" to JsonPrimitive(w.earningsPaise),
            "activeMin" to JsonPrimitive(w.activeMin),
            "daysWorked" to JsonPrimitive(w.daysWorked),
            "distanceM" to JsonPrimitive(w.distanceM),
            "demo" to JsonPrimitive(w.demo),
        ),
    )
}
