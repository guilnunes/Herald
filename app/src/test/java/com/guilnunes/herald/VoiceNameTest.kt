package com.guilnunes.herald

import com.guilnunes.herald.player.VoiceCatalog
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceNameTest {
    @Test
    fun googleVoiceNamesBecomeShortLabels() {
        assertEquals("Voice AFS", VoiceCatalog.friendlyName("pt-br-x-afs-local"))
        assertEquals("Voice IOL", VoiceCatalog.friendlyName("en-us-x-iol-network"))
    }

    @Test
    fun otherEngineNamesAreTidied() {
        assertEquals("pt BR faber medium", VoiceCatalog.friendlyName("pt_BR-faber-medium"))
        assertEquals("pf dora", VoiceCatalog.friendlyName("kokoro/pf_dora"))
    }
}
