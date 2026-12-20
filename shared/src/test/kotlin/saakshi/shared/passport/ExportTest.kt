package saakshi.shared.passport

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import saakshi.shared.scoring.Week
import java.time.LocalDate

class ExportTest {
    private val weeks = listOf(
        Week(LocalDate.of(2026, 12, 7), 600, 400, 3, 540_000, false, listOf(1), listOf(2), distanceM = 52_000),
        Week(LocalDate.of(2026, 12, 14), 0, 0, 0, 0, false, emptyList(), emptyList(), demo = true),
    )

    private fun file(disclosure: Disclosure) = Codec.file(Passport.seal(Fixtures.payloadV2(disclosure), SoftSigner(Fixtures.keyA), withChain = false))

    @Test
    fun fullCarriesPassportAndWeeks() {
        val file = file(Disclosure.FULL)
        val text = Export.json(file, weeks)
        assertEquals(Canonical.encode(Canonical.parse(text)), text)
        val root = Canonical.parse(text) as JsonObject
        assertEquals(setOf("schema", "passport", "weeks", "note"), root.keys)
        assertEquals(JsonPrimitive(Export.SCHEMA), root["schema"])
        assertEquals(Canonical.parse(file), root["passport"])
        assertEquals(Codec.read(file), Codec.read(Canonical.encode(root.getValue("passport"))))
        val first = (root["weeks"] as JsonArray)[0]
        assertEquals(
            """{"activeMin":600,"daysWorked":3,"demo":false,"distanceM":52000,"earningsPaise":540000,"weekStart":"2026-12-07"}""",
            Canonical.encode(first),
        )
        assertEquals(JsonPrimitive(true), ((root["weeks"] as JsonArray)[1] as JsonObject)["demo"])
        assertEquals(JsonPrimitive(Export.NOTE), root["note"])
    }

    @Test
    fun bandOmitsWeeks() {
        val file = file(Disclosure.BAND)
        val root = Canonical.parse(Export.json(file, weeks)) as JsonObject
        assertFalse("weeks" in root)
        assertEquals(JsonPrimitive(Export.NOTE_BAND), root["note"])
        assertFalse("weeks are" in Export.NOTE_BAND)
        assertFalse("540000" in Export.json(file, weeks))
        assertEquals(Canonical.parse(file), root["passport"])
    }
}
