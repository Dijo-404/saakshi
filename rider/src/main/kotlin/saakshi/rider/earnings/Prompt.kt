package saakshi.rider.earnings

fun prompt(title: String, text: String): String = """
You extract money events from delivery-app notifications.
Return ONLY JSON: {"kind":"PAYOUT|INCENTIVE|TIP|DEDUCTION|NONE","amount":"<amount as written>"}
Rules:
- PAYOUT: money the rider earned or received for work.
- INCENTIVE: bonus, incentive or allowance already given.
- TIP: tip from a customer.
- DEDUCTION: money taken away (fee, penalty, reversal, deduction).
- NONE: offers, targets, future or possible money, ads, summaries, cash the rider must hand over.
- amount = the rupee amount exactly as written in the text (digits and an optional decimal point). NONE → "0".
Notification title: $title
Notification text: $text
JSON:
""".trimIndent()
