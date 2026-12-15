package io.github.hypercar.headunit

import org.junit.Assert.*
import org.junit.Test

class JiuyinProfileTest {
    @Test fun localDiagnosticProfilePreservesGenericProtocolAndBluetooth() {
        val p = HeadUnitProfiles.JIUYIN_M752
        assertFalse(p.verified)
        assertFalse(p.dropProfilesBeforeIap2)
        assertFalse(p.allowOutboundIap2)
        assertTrue(p.requireAirplayActivation)
        assertFalse(HeadUnitProfiles.GENERIC.requireAirplayActivation)
        assertFalse(p.offersCompatibilityCaff)
        assertEquals(p, p.withCompatibilityCaff("00:88:21:04:58:04"))
        assertTrue(p.airplayAudioEnabled)
        assertEquals("generic", p.protocolProfileId)
        assertEquals(listOf(p), HeadUnitPicker.search(HeadUnitProfiles.builtin, "九音 M752"))
        val remote = p.copy(dropProfilesBeforeIap2 = true, allowOutboundIap2 = true)
        val catalog = RemoteProfiles.mergeCatalog(HeadUnitProfiles.builtin,
            RemoteProfiles.Parsed(RemoteProfiles.SCHEMA, listOf(remote)))
        val selected = catalog.select(p.id)
        assertFalse(selected.remote)
        assertEquals(p, selected.profile)
        assertFalse(RemoteProfiles.canOverrideBuiltin(p.id, Int.MAX_VALUE))
    }
}
