package saakshi.rider.passport

import saakshi.rider.Graph
import saakshi.rider.data.PassportRow
import saakshi.shared.passport.Payload
import saakshi.shared.scoring.Refusal

sealed interface Issue {
    data class Refused(val reasons: List<Refusal>) : Issue
    data class Issued(val row: PassportRow, val payload: Payload) : Issue
}

class Issuer(private val graph: Graph) {
    suspend fun issue(): Issue = TODO()
}
