package saakshi.rider.onboarding

enum class Step { LANGUAGE, LOCATION, NOTIFY, ACCESS, MIC, KEEP }

fun steps(sdk: Int) = Step.entries.filter { it != Step.NOTIFY || sdk >= 33 }

fun List<Step>.after(step: Step) = getOrNull(indexOf(step) + 1)

fun List<Step>.before(step: Step) = getOrNull(indexOf(step) - 1)
