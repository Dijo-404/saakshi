package saakshi.rider.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportTest {
    private val gb = 1L shl 30

    @Test
    fun needsRoomForFilesPlusMargin() {
        assertTrue(Import.fits(gb, 2 * gb))
        assertFalse(Import.fits(gb, gb))
        assertFalse(Import.fits(gb, gb + (63L shl 20)))
        assertTrue(Import.fits(0, 64L shl 20))
    }

    @Test
    fun picksOnlyModelFilesForTarget() {
        val names = listOf("gemma3-1b-it-int4.litertlm", "tiny.en-encoder.int8.onnx", "tiny.en-decoder.int8.onnx", "tiny.en-tokens.txt", "README.md", "../x.litertlm", ".hidden.litertlm")
        assertEquals(listOf("gemma3-1b-it-int4.litertlm"), names.filter(Target.LLM::wants))
        assertEquals(names.subList(1, 4), names.filter(Target.STT_TA::wants))
    }

    @Test
    fun speechPackNeedsEncoderDecoderAndTokens() {
        assertTrue(Target.STT_EN.complete(listOf("a-encoder.onnx", "a-decoder.onnx", "a-tokens.txt")))
        assertFalse(Target.STT_EN.complete(listOf("a-encoder.onnx", "a-tokens.txt")))
        assertFalse(Target.LLM.complete(emptyList()))
        assertFalse(Target.STT_TA.complete(listOf("encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt")))
    }
}
