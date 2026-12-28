package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.protocol.Bluetrum
import io.github.ilay33.airrepsstudio.race.protocol.BluetrumControls
import io.github.ilay33.airrepsstudio.race.protocol.CloneNoiseMode
import io.github.ilay33.airrepsstudio.race.protocol.HR
import io.github.ilay33.airrepsstudio.race.protocol.HRControls
import io.github.ilay33.airrepsstudio.race.protocol.Huilian
import io.github.ilay33.airrepsstudio.race.sound.PEQBand

/**
 * Simulated Huilian / HR / Bluetrum buds for demo mode and tests: answer the read-only
 * probes, apply experimental writes to in-memory state, and answer read-backs, so the
 * whole gate -> write -> verify path can be exercised without hardware. Frames still go
 * through the family guards; anything else is refused (null = no answer).
 */
class DemoHuilianBuds {
    val values = mutableMapOf(
        0x50 to 1, 0x52 to 0, 0x55 to 1, 0x56 to 1, 0x57 to 0, 0x58 to 0, 0x59 to 1,
        0x5A to 2, 0x5B to 2, 0x5C to 3, 0x5D to 4, 0x75 to 0, 0x76 to 0, 0x77 to 0,
    )
    var bluetoothName = "AirPods Pro (Demo)"
    var eqPreset = 0
    private var handshake: Huilian.Handshake? = null

    /** Reply frame for one guarded frame, or null. */
    fun handle(frame: ByteArray): ByteArray? {
        val cmd = frame.getOrNull(1)?.toInt()?.and(0xFF) ?: return null
        fun reply(payload: ByteArray) =
            byteArrayOf(0xC0.toByte(), cmd.toByte(), payload.size.toByte()) + payload
        if (Huilian.Guard.check(frame)) {
            val payload = when (cmd) {
                0x03 -> "377H3".toByteArray()
                0x04 -> "H2S Ultra".toByteArray()
                0x05 -> "26070617166".toByteArray()
                0x08 -> byteArrayOf(3)
                0x09 -> byteArrayOf(75, 80, 40)
                0x0C -> byteArrayOf(0xA1.toByte())
                0x0D, 0x17 -> byteArrayOf(1)
                0x54 -> bluetoothName.toByteArray()
                0x90 -> byteArrayOf(3, eqPreset.toByte(), 0, 1, 170.toByte())
                0x92 -> byteArrayOf(10, 2, 2, 221.toByte())
                else -> byteArrayOf((values[cmd] ?: 0).toByte())
            }
            return reply(payload)
        }
        if (!Huilian.WriteGuard.check(frame)) return null
        return when (cmd) {
            0x01 -> reply("SL".toByteArray() + ByteArray(8))
            0x02 -> {
                // Rebuild the device side: decrypt is not needed; echo a frame the
                // verifier accepts only if built from the same plain/xor. Demo buds
                // instead store nothing and answer with the LFSR of the received block
                // reversed by the same routine the session uses is not possible, so the
                // demo path in the app bypasses the wire handshake (see AppModel).
                reply(ByteArray(45))
            }
            0x64 -> {
                bluetoothName = frame.copyOfRange(3, frame.size).toString(Charsets.UTF_8)
                reply(byteArrayOf(0))
            }
            0xA0 -> { eqPreset = frame[3].toInt() and 0xFF; reply(byteArrayOf(0)) }
            0xA3 -> reply(byteArrayOf(0))
            else -> {
                val readCmd = when (cmd) {
                    0x60 -> 0x50; 0x62 -> 0x52; 0x65 -> 0x55; 0x66 -> 0x56; 0x67 -> 0x57
                    0x68 -> 0x58; 0x69 -> 0x59; 0x6A -> 0x5A; 0x6B -> 0x5B; 0x6C -> 0x5C
                    0x6D -> 0x5D; 0x85 -> 0x75; 0x86 -> 0x76; 0x87 -> 0x77
                    else -> return null
                }
                var v = frame[3].toInt() and 0xFF
                if (cmd == 0x60 && v == 2) v = 0
                values[readCmd] = v
                reply(byteArrayOf(0))
            }
        }
    }

    fun settings(): Huilian.Settings = Huilian.parseSettings(
        Huilian.allProbeReads.associate { (cmd, _) ->
            val r = handle(Huilian.readFrame(cmd))
            cmd to r?.copyOfRange(3, r.size)
        })
}

class DemoHrBuds {
    val values = mutableMapOf(
        "CA" to "Pro 2 HR (Demo)", "CC" to "80,75,40", "CD" to "1", "CE" to "1",
        "CF" to "80", "CG" to "50", "CH" to "1", "CI" to "5,5,7", "CJ" to "50,50",
        "CK" to "0", "CL" to "0", "CO" to "1", "VAD" to "0", "HEAD" to "0",
        "YES" to "1", "NO" to "0",
    )

    /** Answer text for one guarded AT line, or null. */
    fun handle(frame: ByteArray): String? {
        val cmd = frame.toString(Charsets.US_ASCII).trim()
        if (HR.Guard.check(frame)) {
            if (cmd == "AT+CB") return "CB=03E,1\r\nVER=1.4.2\r\nOK\r\n"
            val key = cmd.removePrefix("AT+")
            return values[key]?.let { "$key=$it\r\n" }
        }
        if (!HRControls.WriteGuard.check(frame)) return null
        val body = cmd.removePrefix("AT+")
        val key = body.substringBefore('=')
        val value = body.substringAfter('=')
        values[key] = value
        return "$key=$value\r\n"
    }

    fun answer(): Map<String, String> =
        HR.parse(HRControls.probeReads.mapNotNull { handle(HRControls.readFrame(it)) }.joinToString(""))
}

class DemoBluetrumBuds {
    var noiseMode: CloneNoiseMode = CloneNoiseMode.ANC
    var aec = Bluetrum.Aec(8, 20, 8, 0, 0, 0)
    var eqBands: List<PEQBand> = emptyList()

    private fun eqCapsReply(): ByteArray {
        val body = byteArrayOf(0x45, 0x51, 0x31, 0x2A, 6, 0, 12, 4, 5, 1)
        return BluetrumControls.appendCrc16(body)
    }
    private fun drcReply(): ByteArray {
        val body = byteArrayOf(0x44, 0x52, 0x30, 0x2A, 6, 0, 4, 0, 0, 1)
        return BluetrumControls.appendCrc16(body)
    }

    /** Reply bytes for one guarded frame, or null. */
    fun handle(frame: ByteArray): ByteArray? {
        if (Bluetrum.Guard.check(frame)) {
            return when (frame.toString(Charsets.US_ASCII)) {
                "EQ?#" -> eqCapsReply()
                "ANC?" -> "ANC*".toByteArray()
                "DR?#" -> drcReply()
                "aec?" -> byteArrayOf(0x61, 0x65, 0x63,
                    aec.micAnalogGain.toByte(), aec.micDigitalGain.toByte(), aec.micPostGain.toByte(),
                    (aec.noiseThreshold and 0xFF).toByte(), ((aec.noiseThreshold shr 8) and 0xFF).toByte(),
                    aec.echoLevel.toByte(), aec.farOffset.toByte(), 0)
                else -> null
            }
        }
        if (!BluetrumControls.WriteGuard.check(frame)) return null
        return when {
            frame.size == 16 -> {
                noiseMode = when (frame[6].toInt() and 0xFF) {
                    0x01 -> CloneNoiseMode.ANC
                    0x21 -> CloneNoiseMode.TRANSPARENCY
                    else -> CloneNoiseMode.OFF
                }
                byteArrayOf(0x59, 0, 0, (-0x59).toByte())
            }
            frame.size >= 26 -> byteArrayOf(0x41, 0, 0, (-0x41).toByte())
            else -> {
                Bluetrum.parseAec(frame + byteArrayOf(0))?.let { aec = it }
                "aec ok".toByteArray()
            }
        }
    }

    fun settings(): BluetrumControls.Settings = BluetrumControls.parseSettings(
        handle("EQ?#".toByteArray()), handle("ANC?".toByteArray()),
        handle("DR?#".toByteArray()), handle("aec?".toByteArray()))
}
