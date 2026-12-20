package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.speech.VoiceCatalog
import vn.bankmoneyspeaker.speech.VoiceInfo

class VoiceCatalogTest {
    private fun v(name: String, lang: String = "vi", network: Boolean = false, notInstalled: Boolean = false) =
        VoiceInfo(name, lang, network, notInstalled)

    private val googleLike = listOf(
        v("vi-vn-x-vif-local"), v("vi-vn-x-gft-local"), v("vi-vn-x-vic-network", network = true),
        v("vi-vn-x-vid-network"), v("vi-vn-language"), v("en-us-x-sfg-local", lang = "en"),
        v("vi-vn-x-vie-local", notInstalled = true), v("vi-vn-x-gft-local")
    )

    @Test fun only_offline_vietnamese_voices_sorted_and_numbered() {
        val opts = VoiceCatalog.options(googleLike)
        assertEquals(listOf("vi-vn-x-gft-local", "vi-vn-x-vie-local", "vi-vn-x-vif-local"), opts.map { it.name })
        assertEquals(listOf("Giọng 1 (gft)", "Giọng 2 (vie)", "Giọng 3 (vif)"), opts.map { it.label })
    }

    @Test fun network_voices_are_excluded_to_keep_amounts_on_device() {
        assertTrue(VoiceCatalog.options(googleLike).none { it.name.contains("network") })
    }

    @Test fun not_downloaded_voice_is_flagged() {
        val opts = VoiceCatalog.options(googleLike).associateBy { it.name }
        assertTrue(opts.getValue("vi-vn-x-vie-local").needsDownload)
        assertTrue(!opts.getValue("vi-vn-x-gft-local").needsDownload)
    }

    @Test fun no_vietnamese_voice_gives_empty_list() {
        assertTrue(VoiceCatalog.options(listOf(v("en-us-x-a-local", lang = "en"))).isEmpty())
    }

    @Test fun saved_voice_falls_back_to_default_when_missing() {
        val opts = VoiceCatalog.options(googleLike)
        assertEquals("vi-vn-x-gft-local", VoiceCatalog.resolve("vi-vn-x-gft-local", opts))
        assertNull(VoiceCatalog.resolve("vi-vn-x-old-local", opts))
        assertNull(VoiceCatalog.resolve(null, opts))
    }

    @Test fun short_code_and_pitch_clamp() {
        assertEquals("gft", VoiceCatalog.shortCode("vi-vn-x-gft-local"))
        assertEquals("custom voice", VoiceCatalog.shortCode("custom voice"))
        assertEquals(0.5f, VoiceCatalog.clampPitch(0.1f))
        assertEquals(2.0f, VoiceCatalog.clampPitch(9f))
        assertEquals(1.0f, VoiceCatalog.clampPitch(Float.NaN))
    }
}
