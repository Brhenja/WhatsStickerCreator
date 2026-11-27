package dev.stickercreator.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class PcmTest {
    @Test fun resamplesPadsAndClips() {
        val out = Pcm.fit(shortArrayOf(0, 20000), 24_000, 6, 2f)
        assertEquals(listOf<Short>(0, 20000, 32767, 32767, 0, 0), out.toList())
    }

    @Test fun waveformIsNormalised() {
        val wave = Pcm.waveform(ShortArray(640) { if (it < 320) 100 else 50 })
        assertEquals(64, wave.size)
        assertEquals(100, wave[0].toInt())
        assertEquals(50, wave[63].toInt())
        assertEquals(0, Pcm.waveform(ShortArray(0))[0].toInt())
    }
}
