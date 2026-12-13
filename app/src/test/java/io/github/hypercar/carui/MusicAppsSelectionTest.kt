package io.github.hypercar.carui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class MusicAppsSelectionTest {
    private val huawei = "com.huawei.music"
    private val qq = "com.tencent.qqmusic"

    @Test fun soleInstalledPlayerIsShownBeforeMediaSessionStarts() {
        assertEquals(huawei, MusicApps.idlePlayer(listOf(huawei), null, "uninstalled.player"))
    }

    @Test fun selectedPlayerWinsOverDefaultAndUninstalledSelectionFallsBack() {
        assertEquals(huawei, MusicApps.idlePlayer(listOf(huawei, qq), huawei, qq))
        assertEquals(qq, MusicApps.idlePlayer(listOf(huawei, qq), "uninstalled.player", qq))
    }

    @Test fun customPlayersAreAppendedWithoutDuplicatesOrChangingBuiltInClassification() {
        val custom = "example.player"
        val builtIn = MusicApps.playerPackages(emptySet())
        assertEquals(builtIn + custom, MusicApps.playerPackages(setOf(qq, custom)))
        assertTrue(MusicApps.isSelectablePlayer(custom, setOf(custom)))
        assertFalse(MusicApps.isSelectablePlayer(custom, emptySet()))
        assertFalse(MusicApps.isKnownPlayer(custom))
        assertTrue(MusicApps.isKnownPlayer(qq))
        assertEquals(custom, MusicApps.idlePlayer(listOf(qq, custom), custom, qq))
    }

    @Test fun customCandidatesExcludeExistingPlayersMapsAndShortVideo() {
        val own = "io.github.hypercar"
        assertTrue(MusicApps.isCustomCandidate("example.player", own))
        for (pkg in listOf("", own, qq, "com.autonavi.minimap", "com.baidu.BaiduMap",
            "com.google.android.apps.maps", "com.ss.android.ugc.aweme", "com.miui.carlink")) {
            assertFalse(MusicApps.isCustomCandidate(pkg, own))
        }
    }

    @Test fun unspecifiedMultiplePlayersRequireAChoice() {
        assertNull(MusicApps.idlePlayer(listOf(huawei, qq), null, ""))
        assertNull(MusicApps.idlePlayer(emptyList(), huawei, huawei))
    }
}
