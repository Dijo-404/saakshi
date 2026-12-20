package saakshi.rider.role

import androidx.annotation.StringRes
import saakshi.rider.BuildConfig
import saakshi.rider.R

enum class Perm { RIDE, VERIFY, SIMULATE }

enum class Role(@param:StringRes val label: Int, @param:StringRes val about: Int, val perms: Set<Perm>) {
    RIDER(R.string.role_rider, R.string.role_rider_about, setOf(Perm.RIDE)),
    LENDER(R.string.role_lender, R.string.role_lender_about, setOf(Perm.VERIFY)),
    TESTER(R.string.role_tester, R.string.role_tester_about, Perm.entries.toSet()),
    ;

    fun can(perm: Perm) = perm in perms

    companion object {
        fun offered(tools: Boolean = BuildConfig.TOOLS) = if (tools) entries.toList() else listOf(RIDER, LENDER)

        fun of(name: String?, tools: Boolean = BuildConfig.TOOLS) = entries.firstOrNull { it.name == name }?.takeIf { it in offered(tools) }
    }
}
