package saakshi.rider

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
import saakshi.rider.role.Role
import saakshi.shared.model.SIM_PACKAGE

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("saakshi", Context.MODE_PRIVATE)

    var language: String
        get() = sp.getString("language", "") ?: ""
        set(v) = sp.edit().putString("language", v).apply()

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = sp.edit().putBoolean("onboarded", v).apply()

    var role: Role?
        get() = Role.of(sp.getString("role", null))
        set(v) = sp.edit().putString("role", v?.name).apply()

    // Rider permissions were walked through once; installs from before roles existed already did.
    var riderReady: Boolean
        get() = sp.getBoolean("riderReady", onboarded && !sp.contains("role"))
        set(v) = sp.edit().putBoolean("riderReady", v).apply()

    var appLock: Boolean
        get() = sp.getBoolean("appLock", false)
        set(v) = sp.edit().putBoolean("appLock", v).apply()

    var sources: Set<String>
        get() = sp.getStringSet("sources", null) ?: if (BuildConfig.TOOLS) setOf(SIM_PACKAGE) else emptySet()
        set(v) = sp.edit().putStringSet("sources", v).apply()

    var shiftStart: Long
        get() = sp.getLong("shiftStart", 0)
        set(v) = sp.edit().putLong("shiftStart", v).apply()

    var suggestShift: Boolean
        get() = sp.getBoolean("suggestShift", false)
        set(v) = sp.edit().putBoolean("suggestShift", v).apply()

    var lastSuggest: Long
        get() = sp.getLong("lastSuggest", 0)
        set(v) = sp.edit().putLong("lastSuggest", v).apply()

    var lastBeat: Long
        get() = sp.getLong("lastBeat", 0)
        set(v) = sp.edit().putLong("lastBeat", v).apply()

    // 0 = no fuel line.
    var fuelPaisePerKm: Long
        get() = sp.getLong("fuelPaisePerKm", 0)
        set(v) = sp.edit().putLong("fuelPaisePerKm", v).apply()

    var passportDays: Int
        get() = sp.getInt("passportDays", 30)
        set(v) = sp.edit().putInt("passportDays", v).apply()

    var passportBand: Boolean
        get() = sp.getBoolean("passportBand", false)
        set(v) = sp.edit().putBoolean("passportBand", v).apply()

    val installId: ByteArray
        get() {
            sp.getString("installId", null)?.let { return Base64.decode(it, Base64.NO_WRAP) }
            val id = ByteArray(16).also { SecureRandom().nextBytes(it) }
            sp.edit().putString("installId", Base64.encodeToString(id, Base64.NO_WRAP)).apply()
            return id
        }

    fun wipe() {
        val keep = role
        val ready = riderReady
        val lock = appLock
        sp.edit().clear()
            .putBoolean("onboarded", true)
            .putString("role", keep?.name)
            .putBoolean("riderReady", ready)
            .putBoolean("appLock", lock)
            .apply()
    }
}
