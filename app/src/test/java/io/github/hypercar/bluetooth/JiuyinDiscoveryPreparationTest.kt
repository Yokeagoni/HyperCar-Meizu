package io.github.hypercar.bluetooth

import org.junit.Assert.*
import org.junit.Test

class JiuyinDiscoveryPreparationTest {
    private val mac = "00:88:21:04:58:04"
    @Test fun bothLocalServicesMustBeRegistered() {
        assertFalse(JiuyinDiscoveryPreparation.ready(false, false))
        assertFalse(JiuyinDiscoveryPreparation.ready(true, false))
        assertFalse(JiuyinDiscoveryPreparation.ready(false, true))
        assertTrue(JiuyinDiscoveryPreparation.ready(true, true))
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
