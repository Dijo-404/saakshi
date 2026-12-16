package saakshi.rider.earnings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PromptTest {
    @Test
    fun matchesParserContract() {
        val readme = File("../samples/README.md").readText()
        val block = readme.substringAfter("## LLM prompt").substringAfter("```\n").substringBefore("\n```")
        assertEquals(block, prompt("{title}", "{text}"))
    }

    @Test
    fun fillsTitleAndText() {
        val p = prompt("Payout credited", "₹1,240.50 credited")
        assertTrue(p.endsWith("Notification title: Payout credited\nNotification text: ₹1,240.50 credited\nJSON:"))
    }
}
