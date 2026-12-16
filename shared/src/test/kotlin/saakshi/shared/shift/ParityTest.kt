package saakshi.shared.shift

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Test
import saakshi.shared.replay.LogCsv

// ml/core/signal.py produced parity.json from parity.csv; training windows must match what the app classifies.
class ParityTest {
    @Test
    fun pythonWindowsMatchKotlin() {
        val fixtures = File("../ml/tests/fixtures")
        val expected = Json.parseToJsonElement(File(fixtures, "parity.json").readText()).jsonObject["windows"]!!.jsonArray

        val resampler = Resampler(25)
        var windower = Windower()
        var last: Long? = null
        val actual = ArrayList<Window>()
        for (row in LogCsv.parse(File(fixtures, "parity.csv").readLines().asSequence())) {
            for (s in resampler.push(row.sample)) {
                if (last.let { it != null && s.t - it > 1_000 }) windower = Windower()
                last = s.t
                windower.push(s, null)?.let { actual += it }
            }
        }

        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEachIndexed { i, (e, a) ->
            val w = e.jsonObject
            assertEquals("start $i", w["start"]!!.jsonPrimitive.long, a.start)
            assertEquals("end $i", w["end"]!!.jsonPrimitive.long, a.end)
            w["data"]!!.jsonArray.forEachIndexed { c, channel ->
                channel.jsonArray.forEachIndexed { k, v ->
                    assertEquals("window $i channel $c sample $k", v.jsonPrimitive.double, a.data[c][k].toDouble(), 1e-4)
                }
            }
        }
    }
}
