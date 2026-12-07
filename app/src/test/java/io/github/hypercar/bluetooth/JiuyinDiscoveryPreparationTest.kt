package io.github.hypercar.bluetooth

import org.junit.Assert.*
import org.junit.Test

class JiuyinDiscoveryPreparationTest {
    private val mac = "00:88:21:04:58:04"
    @Test fun allThreeLocalServicesMustBeRegistered() {
        for (primary in listOf(false, true)) for (discovery in listOf(false, true)) for (phone in listOf(false, true)) {
            assertEquals(primary && discovery && phone, JiuyinDiscoveryPreparation.ready(primary, discovery, phone))
        }
    }
    @Test fun explicitUnbondedTargetCanPrepare() {
        assertEquals("bt:jiuyin:$mac", JiuyinDiscoveryPreparation.key(true, mac, true, true))
        assertEquals("bt:jiuyin:$mac", JiuyinDiscoveryPreparation.key(true, "  $mac  ", true, true))
        assertEquals("bt:jiuyin:AA:BB:CC:DD:EE:FF", JiuyinDiscoveryPreparation.key(true, "aa:bb:cc:dd:ee:ff", true, true))
    }
    @Test fun noAutomaticOrStaleOrIncompletePreparation() {
        assertNull(JiuyinDiscoveryPreparation.key(false, mac, true, true))
        assertNull(JiuyinDiscoveryPreparation.key(true, mac, false, true))
        assertNull(JiuyinDiscoveryPreparation.key(true, mac, true, false))
        assertNull(JiuyinDiscoveryPreparation.key(true, null, true, true))
        assertNull(JiuyinDiscoveryPreparation.key(true, "not-a-mac", true, true))
    }
}
