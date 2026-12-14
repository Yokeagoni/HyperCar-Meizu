package io.github.hypercar.carui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalProfileOptionsTest {
    @Test fun capturePreferenceIsScoped() {
        assertTrue(LocalProfileOptions.phonePlaybackOnly("jiuyin_m752", false))
        assertFalse(LocalProfileOptions.phonePlaybackOnly("jiuyin_m752", true))
        for (id in listOf(null, "", "bmw_id85", "m2pro", "generic", "jiuyin_m752_other")) {
            assertFalse(LocalProfileOptions.phonePlaybackOnly(id, false))
            assertFalse(LocalProfileOptions.phonePlaybackOnly(id, true))
        }
    }
    @Test fun publicLauncherIsScopedToBaidu() {
        assertTrue(LocalProfileOptions.publicBaiduLauncher("jiuyin_m752", "baidu"))
        for (provider in listOf(null, "amap", "google")) {
            assertFalse(LocalProfileOptions.publicBaiduLauncher("jiuyin_m752", provider))
        }
        for (id in listOf(null, "", "bmw_id85", "m2pro", "generic", "jiuyin_m752_other")) {
            assertFalse(LocalProfileOptions.publicBaiduLauncher(id, "baidu"))
        }
    }
}
