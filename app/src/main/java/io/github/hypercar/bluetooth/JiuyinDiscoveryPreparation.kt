package io.github.hypercar.bluetooth

import java.util.Locale

/** Only the explicit, manually selected Jiuyin target can request the existing
 * bounded discoverability lease before bonding. No socket or pairing is authorized. */
internal object JiuyinDiscoveryPreparation {
    private val address = Regex("(?:[0-9A-F]{2}:){5}[0-9A-F]{2}")
    fun ready(primaryRegistered: Boolean, discoveryMarkerRegistered: Boolean, phoneMarkerRegistered: Boolean): Boolean =
        primaryRegistered && discoveryMarkerRegistered && phoneMarkerRegistered

    fun key(manual: Boolean, target: String?, ready: Boolean, allowed: Boolean): String? {
        if (!manual || !ready || !allowed) return null
        val mac = target?.trim()?.uppercase(Locale.ROOT) ?: return null
        return if (address.matches(mac)) "bt:jiuyin:$mac" else null
    }
}
