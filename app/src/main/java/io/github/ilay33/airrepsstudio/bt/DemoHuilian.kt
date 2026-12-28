package io.github.ilay33.airrepsstudio.bt

import io.github.ilay33.airrepsstudio.race.device.DemoHuilianBuds
import io.github.ilay33.airrepsstudio.race.protocol.Huilian
import io.github.ilay33.airrepsstudio.race.device.UnknownDevice
import kotlinx.coroutines.delay

/**
 * Debug only (`--ez demoHuilian true`): simulated Huilian earbuds for the report on unknown earbuds, to check the
 * "Huilian earbuds detected" path, the extended read test and the experimental controls without hardware.
 * No Bluetooth involved. Frames still go through [Huilian.Guard] and [Huilian.ReplyReader].
 */
object DemoHuilian {
    const val ADDRESS = "demo-huilian"

    val device: UnknownDevice = UnknownDevice.fromAndroid(
        name = "H3Pro Max3 (Demo)", connected = true, deviceClass = 0x240404, type = 3,
        uuids = listOf("110B", "111E", "1101", Huilian.AAP_UUID),
    )

    private val buds = DemoHuilianBuds()

    suspend fun probe(): List<SppLink.ProbeAnswer> = Huilian.allProbeReads.map { (cmd, label) ->
        val frame = Huilian.readFrame(cmd)
        check(Huilian.Guard.check(frame))
        delay(60)
        val raw = buds.handle(frame)?.plus(byteArrayOf(0x00))
        SppLink.ProbeAnswer(cmd, label, raw, raw?.let { Huilian.ReplyReader().feed(it, cmd) })
    }
}
