package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.audio.AudioOutput
import vn.bankmoneyspeaker.audio.AudioRouting
import vn.bankmoneyspeaker.audio.AudioRouting.TYPE_BLE_SPEAKER
import vn.bankmoneyspeaker.audio.AudioRouting.TYPE_BLUETOOTH_A2DP
import vn.bankmoneyspeaker.audio.AudioRouting.TYPE_BLUETOOTH_SCO
import vn.bankmoneyspeaker.audio.AudioRouting.TYPE_BUILTIN_SPEAKER
import vn.bankmoneyspeaker.audio.AudioRouting.TYPE_WIRED_HEADPHONES
import vn.bankmoneyspeaker.audio.OutputDevice
import vn.bankmoneyspeaker.audio.OutputKind

class AudioRoutingTest {
    private val speaker = OutputDevice(TYPE_BUILTIN_SPEAKER, "25053RT47C")
    private val jbl = OutputDevice(TYPE_BLUETOOTH_A2DP, "JBL Flip 5")

    @Test fun only_phone_speaker() {
        val o = AudioRouting.guessMediaOutput(listOf(speaker))
        assertEquals(AudioOutput(OutputKind.SPEAKER), o)
        assertEquals("Loa điện thoại", o.label)
        assertFalse(o.isBluetooth)
    }

    @Test fun bluetooth_speaker_wins_when_connected() {
        val o = AudioRouting.guessMediaOutput(listOf(speaker, jbl))
        assertTrue(o.isBluetooth)
        assertEquals("JBL Flip 5 (Bluetooth)", o.label)
        assertTrue(AudioRouting.guessMediaOutput(listOf(speaker, OutputDevice(TYPE_BLE_SPEAKER, "Loa LE"))).isBluetooth)
    }

    @Test fun bluetooth_sco_alone_is_for_calls_not_media() {
        assertEquals(OutputKind.SPEAKER, AudioRouting.guessMediaOutput(listOf(speaker, OutputDevice(TYPE_BLUETOOTH_SCO, "Tai nghe"))).kind)
    }

    @Test fun wired_headphones_beat_speaker() {
        assertEquals(OutputKind.WIRED, AudioRouting.guessMediaOutput(listOf(speaker, OutputDevice(TYPE_WIRED_HEADPHONES, null))).kind)
    }

    @Test fun blank_bluetooth_name_shows_generic_label() {
        assertEquals("Loa Bluetooth", AudioRouting.guessMediaOutput(listOf(OutputDevice(TYPE_BLUETOOTH_A2DP, "  "))).label)
    }

    @Test fun actual_route_from_android_13_is_trusted() {
        // Bluetooth connected but Android routes media to the speaker (e.g. user picked it in the output switcher).
        assertEquals(OutputKind.SPEAKER, AudioRouting.fromRoute(listOf(speaker), listOf(speaker, jbl)).kind)
        assertEquals("JBL Flip 5 (Bluetooth)", AudioRouting.fromRoute(listOf(jbl), listOf(speaker, jbl)).label)
        // No route info -> fall back to the guess.
        assertTrue(AudioRouting.fromRoute(emptyList(), listOf(speaker, jbl)).isBluetooth)
    }
}
