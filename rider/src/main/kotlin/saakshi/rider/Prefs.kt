package saakshi.rider

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import saakshi.rider.role.Role
import saakshi.shared.model.SIM_PACKAGE
import saakshi.shared.model.WorkProfile
import java.security.SecureRandom

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("saakshi", Context.MODE_PRIVATE)

    var language: String
        get() = sp.getString("language", "") ?: ""
        set(v) = sp.edit { putString("language", v) }

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = sp.edit { putBoolean("onboarded", v) }

    var role: Role?
        get() = Role.of(sp.getString("role", null))
        set(v) = sp.edit { putString("role", v?.name) }

    // Rider permissions were walked through once; installs from before roles existed already did.
    var riderReady: Boolean
        get() = sp.getBoolean("riderReady", onboarded && !sp.contains("role"))
        set(v) = sp.edit { putBoolean("riderReady", v) }

    // Local only: picks the capture mode; never signed into the passport.
    var work: WorkProfile
        get() = WorkProfile.of(sp.getString("work", null))
        set(v) = sp.edit { putString("work", v.name) }

    var appLock: Boolean
        get() = sp.getBoolean("appLock", false)
        set(v) = sp.edit { putBoolean("appLock", v) }

    var sources: Set<String>
        get() = sp.getStringSet("sources", null) ?: if (BuildConfig.TOOLS) setOf(SIM_PACKAGE) else emptySet()
        set(v) = sp.edit { putStringSet("sources", v) }

    var shiftStart: Long
        get() = sp.getLong("shiftStart", 0)
        set(v) = sp.edit { putLong("shiftStart", v) }

    var suggestShift: Boolean
        get() = sp.getBoolean("suggestShift", false)
        set(v) = sp.edit { putBoolean("suggestShift", v) }

    var lastSuggest: Long
        get() = sp.getLong("lastSuggest", 0)
        set(v) = sp.edit { putLong("lastSuggest", v) }

    var lastBeat: Long
        get() = sp.getLong("lastBeat", 0)
        set(v) = sp.edit { putLong("lastBeat", v) }

    // 0 = no fuel line.
    var fuelPaisePerKm: Long
        get() = sp.getLong("fuelPaisePerKm", 0)
        set(v) = sp.edit { putLong("fuelPaisePerKm", v) }

    var passportDays: Int
        get() = sp.getInt("passportDays", 30)
        set(v) = sp.edit { putInt("passportDays", v) }

    var passportBand: Boolean
        get() = sp.getBoolean("passportBand", false)
        set(v) = sp.edit { putBoolean("passportBand", v) }

    val installId: ByteArray
        get() {
            sp.getString("installId", null)?.let { return Base64.decode(it, Base64.NO_WRAP) }
            val id = ByteArray(16).also { SecureRandom().nextBytes(it) }
            sp.edit { putString("installId", Base64.encodeToString(id, Base64.NO_WRAP)) }
            return id
        }

    fun wipe() {
        val keep = role
        val ready = riderReady
        val lock = appLock
        val job = work
        sp.edit {
            clear()
            putBoolean("onboarded", true)
            putString("role", keep?.name)
            putBoolean("riderReady", ready)
            putBoolean("appLock", lock)
            putString("work", job.name)
        }
    }
}
