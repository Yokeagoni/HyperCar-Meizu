package io.github.hypercar.carui

/** Local presentation preferences only; never used for transport or authentication. */
internal object LocalProfileOptions {
    private const val JIUYIN = "jiuyin_m752"

    fun phonePlaybackOnly(selectedProfileId: String?, hasExternalSink: Boolean): Boolean =
        selectedProfileId == JIUYIN && !hasExternalSink

    fun publicBaiduLauncher(selectedProfileId: String?, providerId: String?): Boolean =
        selectedProfileId == JIUYIN && providerId == "baidu"
}
