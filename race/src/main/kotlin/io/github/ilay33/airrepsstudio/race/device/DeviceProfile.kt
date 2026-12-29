package io.github.ilay33.airrepsstudio.race.device

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.longOrNull
import java.util.UUID

/**
 * One pair of earbuds the app has been connected to: its own EQs, Personal Tuning and factory tunings live under its
 * id (the app keeps them), and what it can do is remembered, so its profile can be opened and edited offline.
 * Mirror of `DeviceProfile` in RaceKit. On Android the link id is the earbuds' Bluetooth address (`bt:…`).
 */
data class DeviceProfile(
    val id: String = UUID.randomUUID().toString().uppercase(),
    /** Shown in the profile menu; the Bluetooth name until the user renames it. */
    val name: String,
    val nameIsAuto: Boolean = true,
    /** Link identifiers this pair was seen with: one per transport and device, kept local. */
    val linkIDs: List<String> = emptyList(),
    /** What the earbuds called themselves last time (Bluetooth name). */
    val bluetoothName: String? = null,
    /** Chip name and firmware as read (NVKEY `0x1002` / `0xFC06`). */
    val chip: String? = null,
    val firmware: String? = null,
    /** Factory presets the buds have (null = all five). */
    val presetCount: Int? = null,
    val hasSlots: Boolean = false,
    /** The model the earbuds gave away themselves (`CloneModels.detect`), for their controls offline. */
    val detectedModel: String? = null,
    /** Milliseconds since 1970. */
    val lastSeen: Long? = null,
    /** Name to put back after an update reset it; kept until restored/kept. */
    val pendingNameRestore: String? = null,
    /** Name already put back: never ask again for it (Studio 2.1.2). */
    val restoredName: String? = null,
    /** FOTA company from AE info `0x1C09` (e.g. `S505_cc ultra`, `Airoha_L`); borrowed-version gate. */
    val fotaCompany: String? = null,
) {
    /** Made from the data of an app version without profiles, not yet tied to earbuds. */
    val isUnclaimed: Boolean get() = linkIDs.isEmpty()

    fun toJson(): JsonObject = JsonObject(buildMap {
        put("id", JsonPrimitive(id))
        put("name", JsonPrimitive(name))
        put("nameIsAuto", JsonPrimitive(nameIsAuto))
        put("linkIDs", JsonArray(linkIDs.map(::JsonPrimitive)))
        bluetoothName?.let { put("bluetoothName", JsonPrimitive(it)) }
        chip?.let { put("chip", JsonPrimitive(it)) }
        firmware?.let { put("firmware", JsonPrimitive(it)) }
        presetCount?.let { put("presetCount", JsonPrimitive(it)) }
        put("hasSlots", JsonPrimitive(hasSlots))
        detectedModel?.let { put("detectedModel", JsonPrimitive(it)) }
        lastSeen?.let { put("lastSeen", JsonPrimitive(it)) }
        pendingNameRestore?.let { put("pendingNameRestore", JsonPrimitive(it)) }
        restoredName?.let { put("restoredName", JsonPrimitive(it)) }
        fotaCompany?.let { put("fotaCompany", JsonPrimitive(it)) }
    })

    companion object {
        /** Tolerant of older or partial entries; null when id or name is missing. */
        fun fromJson(e: JsonElement): DeviceProfile? {
            val o = e as? JsonObject ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            return DeviceProfile(
                id = s("id") ?: return null,
                name = s("name") ?: return null,
                nameIsAuto = (o["nameIsAuto"] as? JsonPrimitive)?.booleanOrNull ?: false,
                linkIDs = (o["linkIDs"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList(),
                bluetoothName = s("bluetoothName"),
                chip = s("chip"),
                firmware = s("firmware"),
                presetCount = (o["presetCount"] as? JsonPrimitive)?.intOrNull,
                hasSlots = (o["hasSlots"] as? JsonPrimitive)?.booleanOrNull ?: false,
                detectedModel = s("detectedModel"),
                lastSeen = (o["lastSeen"] as? JsonPrimitive)?.longOrNull,
                pendingNameRestore = s("pendingNameRestore"),
                restoredName = s("restoredName"),
                fotaCompany = s("fotaCompany"),
            )
        }

        fun listToJson(list: List<DeviceProfile>): String = JsonArray(list.map { it.toJson() }).toString()

        fun listFromJson(text: String?): List<DeviceProfile> =
            runCatching { kotlinx.serialization.json.Json.parseToJsonElement(text ?: return emptyList()).jsonArray }
                .getOrNull()?.mapNotNull(::fromJson) ?: emptyList()
    }
}

/** Which profile connected earbuds belong to. Mirror of `ProfileMatch` in RaceKit, same fixture. */
sealed interface ProfileMatch {
    /** Seen before with this link: that profile. */
    data class Known(val id: String) : ProfileMatch
    /** The profile made from older data that no earbuds have claimed yet, and these earbuds have its chip. */
    data class Adopt(val id: String) : ProfileMatch
    /** Same chip and Bluetooth name over a kind of link the profile never used: asked once, never merged silently. */
    data class Ask(val id: String) : ProfileMatch
    /** New earbuds: a profile of their own. */
    data object New : ProfileMatch

    companion object {
        /** The kind of a link id ("ble", "bt"): ids of one kind identify one physical pair on this device. */
        fun kind(linkID: String): String = linkID.substringBefore(':')

        fun find(linkID: String, name: String, chip: String?, profiles: List<DeviceProfile>): ProfileMatch {
            profiles.firstOrNull { linkID in it.linkIDs }?.let { return Known(it.id) }
            // Older data goes to the earbuds it was made with: same chip, or any when it never saw one.
            profiles.firstOrNull { it.isUnclaimed && (it.chip == null || it.chip == chip) }?.let { return Adopt(it.id) }
            // A profile that already knows an id of this kind belongs to other earbuds (an identical second pair).
            val kind = kind(linkID)
            if (chip != null) {
                profiles.firstOrNull { p ->
                    p.chip == chip && p.bluetoothName == name && p.linkIDs.none { kind(it) == kind }
                }?.let { return Ask(it.id) }
            }
            return New
        }

        /**
         * Profiles new earbuds may be assigned to ("Already Added", e.g. after the phone forgot them), best first.
         * Only the same chip, and the same model when both are known: a Max profile never goes onto in-ears. A
         * profile whose chip was never read fits only earbuds whose chip cannot be read either.
         */
        fun candidates(
            name: String, chip: String?, model: String?, profiles: List<DeviceProfile>,
            models: Map<String, String> = emptyMap(),
        ): List<DeviceProfile> {
            val fitting = profiles.filter { p ->
                p.chip == chip && !(model != null && models[p.id] != null && models[p.id] != model)
            }
            fun score(p: DeviceProfile) = (if (p.bluetoothName == name) 2 else 0) + (if (model != null && models[p.id] == model) 1 else 0)
            return fitting.sortedByDescending(::score)  // stable: equal scores keep the order
        }
    }
}

/**
 * Name after an update (Studio 2.1.2): if putting the name back was cut
 * short, the pair is still recognised afterwards, and a name already put
 * back is never asked about again.
 */
object NameRestore {
    private val factory = setOf("airpods", "airpods pro", "airpods max", "airpods pro 2", "airpods pro 3")
    fun isFactoryName(name: String?): Boolean =
        name == null || name.trim().lowercase() in factory

    /** Profile updated for a (re)connection reporting [current] name. */
    fun onSeen(profile: DeviceProfile, current: String): DeviceProfile {
        val pending = profile.pendingNameRestore
        return when {
            // Restore reached the earbuds before completion was recorded:
            // recognised, finished, no re-ask.
            pending != null && current == pending ->
                profile.copy(bluetoothName = current, pendingNameRestore = null, restoredName = current)
            // Already put back once: never ask again.
            profile.restoredName != null && current == profile.restoredName ->
                profile.copy(bluetoothName = current, pendingNameRestore = null)
            // Update reset the name: keep the old one pending, recognition
            // (link id) is untouched, do not overwrite with the factory name.
            pending == null && isFactoryName(current) &&
                !profile.bluetoothName.isNullOrBlank() && !isFactoryName(profile.bluetoothName) &&
                profile.bluetoothName != profile.restoredName ->
                profile.copy(pendingNameRestore = profile.bluetoothName)
            pending != null -> profile // still waiting to restore; keep pending
            else -> profile.copy(bluetoothName = current)
        }
    }

    /** Owner put [name] back (or renamed): finished, never re-ask. */
    fun finished(profile: DeviceProfile, name: String): DeviceProfile =
        profile.copy(bluetoothName = name, pendingNameRestore = null, restoredName = name)

    /** Owner kept the new name: stop offering the old one. */
    fun kept(profile: DeviceProfile, current: String): DeviceProfile =
        profile.copy(bluetoothName = current, pendingNameRestore = null)
}
