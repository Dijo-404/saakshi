package saakshi.rider.earnings

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import saakshi.rider.data.PayoutRow
import saakshi.shared.earnings.StatementEntry
import saakshi.shared.passport.Crypto
import saakshi.shared.time.Ist
import java.io.IOException
import java.time.temporal.ChronoUnit
import kotlin.math.abs

const val STATEMENT_SOURCE = "statement"
const val SAMPLE_MARKER = "Not a real account"

suspend fun pdfText(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
    PDFBoxResourceLoader.init(context)
    val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")
    input.use { PDDocument.load(it).use { doc -> PDFTextStripper().apply { sortByPosition = true }.getText(doc) } }
}

// The narration never leaves this function: rows keep only its hash, numbered so identical rows on one day stay distinct.
fun pendingRows(entries: List<StatementEntry>, demo: Boolean): List<PayoutRow> {
    val seen = HashMap<String, Int>()
    return entries.map { e ->
        val hash = Crypto.sha256(e.description.toByteArray()).joinToString("") { "%02x".format(it) }
        val key = "$STATEMENT_SOURCE|${e.time}|${e.amountPaise}|$hash"
        val n = seen.merge(key, 1, Int::plus)
        PayoutRow(
            time = e.time,
            amountPaise = e.amountPaise,
            kind = e.kind.name,
            sourcePkg = STATEMENT_SOURCE,
            status = PayoutRow.PENDING,
            dedupe = "$key|$n",
            demo = demo,
        )
    }
}

// A statement books money a day either side of the notification, so the same amount nearby is the same payout.
fun recorded(entries: List<StatementEntry>, rows: List<PayoutRow>): Set<Int> = entries.indices.filterTo(HashSet()) { i ->
    val day = Ist.date(entries[i].time)
    rows.any {
        it.sourcePkg != STATEMENT_SOURCE && it.status != PayoutRow.REJECTED && it.amountPaise == entries[i].amountPaise &&
            abs(ChronoUnit.DAYS.between(day, Ist.date(it.time))) <= 1
    }
}
