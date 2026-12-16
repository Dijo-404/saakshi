package saakshi.rider.voice

import android.Manifest
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

object Recorder {
    const val RATE = 16_000
    private const val MAX_SAMPLES = RATE * 10

    // Audio lives only in this array; it is never written to disk.
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    suspend fun record(held: AtomicBoolean): FloatArray = withContext(Dispatchers.IO) {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(min, RATE / 2),
        )
        val pcm = ShortArray(MAX_SAMPLES)
        var n = 0
        try {
            check(rec.state == AudioRecord.STATE_INITIALIZED) { "AudioRecord not initialised" }
            rec.startRecording()
            while (n < MAX_SAMPLES && held.get()) {
                ensureActive()
                val read = rec.read(pcm, n, minOf(RATE / 10, MAX_SAMPLES - n))
                if (read < 0) error("AudioRecord read $read")
                n += read
            }
        } finally {
            if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop()
            rec.release()
        }
        FloatArray(n) { pcm[it] / 32768f }
    }
}
