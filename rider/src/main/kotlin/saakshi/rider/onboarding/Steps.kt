package saakshi.rider.onboarding

import saakshi.rider.role.Perm
import saakshi.rider.role.Role

enum class Step { LANGUAGE, ROLE, WORK, LOCATION, NOTIFY, ACCESS, MIC, KEEP }

private val ROLE_ONLY = setOf(Step.LANGUAGE, Step.ROLE)

fun steps(sdk: Int, role: Role? = Role.RIDER, riderOnly: Boolean = false) = Step.entries.filter {
    (it != Step.NOTIFY || sdk >= 33) && (if (it in ROLE_ONLY) !riderOnly else role?.can(Perm.RIDE) != false)
}

fun List<Step>.after(step: Step) = getOrNull(indexOf(step) + 1)

fun List<Step>.before(step: Step) = getOrNull(indexOf(step) - 1)
