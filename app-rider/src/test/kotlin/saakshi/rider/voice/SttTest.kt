package saakshi.rider.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class SttTest {
    @Test
    fun prefersInt8Files() = assertEquals(
        Whisper("/m/small-encoder.int8.onnx", "/m/small-decoder.int8.onnx", "/m/small-tokens.txt"),
        whisper(
            listOf(
                "/m/small-encoder.onnx",
                "/m/small-encoder.int8.onnx",
                "/m/small-decoder.onnx",
                "/m/small-decoder.int8.onnx",
                "/m/small-tokens.txt",
                "/m/README.md",
            ),
        ),
    )

    @Test
    fun acceptsFullPrecisionOnly() = assertEquals(
        Whisper("/m/tiny-encoder.onnx", "/m/tiny-decoder.onnx", "/m/tiny-tokens.txt"),
        whisper(listOf("/m/tiny-tokens.txt", "/m/tiny-decoder.onnx", "/m/tiny-encoder.onnx")),
    )

    @Test
    fun missingPartMeansUnavailable() =
        assertEquals(null, whisper(listOf("/m/tiny-encoder.onnx", "/m/tiny-decoder.onnx")))
}
