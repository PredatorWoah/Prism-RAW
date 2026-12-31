package com.rawr.camera.settings.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * A look in the user's list. [builtIn] looks ship with the app: they cannot be edited, renamed or deleted, only
 * duplicated and hidden. [enabled] = shown in the viewfinder; hidden looks stay in the list.
 */
data class SavedLook(
    val id: String,
    val name: String,
    val look: LookSettings,
    val enabled: Boolean = true
) {
    val builtIn: Boolean get() = id in BuiltInLooks.ids
}

/** Built-in looks every install ships with. Their settings come from code, so an app update can improve them. */
object BuiltInLooks {
    const val NTRL_ID = "builtin:ntrl"
    const val AGX_RAWR_ID = "builtin:agx_rawr"
    const val MONO_ID = "builtin:mono"
    const val PORTRA_400_ID = "builtin:portra_400"
    const val GOLD_200_ID = "builtin:gold_200"
    const val CLASSIC_CHROME_ID = "builtin:classic_chrome"
    const val PRO_400H_ID = "builtin:pro_400h"
    const val EKTAR_100_ID = "builtin:ektar_100"
    const val VELVIA_50_ID = "builtin:velvia_50"
    const val LEICA_CLASSIC_ID = "builtin:leica_classic"
    const val GOLDEN_HOUR_ID = "builtin:golden_hour"
    const val CINE_800T_ID = "builtin:cine_800t"
    const val KODACHROME_64_ID = "builtin:kodachrome_64"
    const val TRIX_400_ID = "builtin:trix_400"
    const val ACROS_100_ID = "builtin:acros_100"
    const val TOKYO_NEON_ID = "builtin:tokyo_neon"
    const val TEAL_ORANGE_ID = "builtin:anamorphic"
    const val NORDIC_MATTE_ID = "builtin:nordic_matte"

    val Ntrl = SavedLook(NTRL_ID, "PRISM NTRL", LookSettings())
    val AgxRawr = SavedLook(
        AGX_RAWR_ID, "AgX PRISM", LookSettings(tonemap = LookTonemap.AgX, agx = AgxLookData.Rawr)
    )
    val Mono = SavedLook(
        MONO_ID,
        "PRISM MONO",
        LookSettings(
            tonemap = LookTonemap.AgX,
            agx = AgxLookData.Rawr,
            chroma = -100f,
            saturation = -100f
        )
    )

    // Everyday (8) — razor-sharp GPU Tonemap + ColorBalanceRGB + ColorEqualizer (~12 ms, full sensor detail)
    val Portra400 = SavedLook(
        PORTRA_400_ID,
        "Portra 400",
        LookSettings(
            tonemap = LookTonemap.Sigmoid,
            sigmoidContrast = 1.38f,
            sigmoidSkew = -0.10f,
            vibrance = 8f,
            localToneOn = true,
            localToneTarget = LocalToneLevel.Medium.target,
            params = mapOf(
                LookControl.CbHighlightsHue to 34f,
                LookControl.CbHighlightsChroma to 3.5f,
                LookControl.CbShadowsLuminance to 3f,
                LookControl.EqHueOrange to 4f,
                LookControl.EqSatYellow to -6f
            )
        )
    )
    val Gold200 = SavedLook(
        GOLD_200_ID,
        "Kodak Gold",
        LookSettings(
            tonemap = LookTonemap.Sigmoid,
            sigmoidContrast = 1.48f,
            vibrance = 10f,
            localToneOn = true,
            localToneTarget = LocalToneLevel.Medium.target,
            params = mapOf(
                LookControl.CbGlobalHue to 40f,
                LookControl.CbGlobalChroma to 0.35f,
                LookControl.CbHighlightsHue to 44f,
                LookControl.CbHighlightsChroma to 3.5f,
                LookControl.EqSatYellow to 10f,
                LookControl.EqSatOrange to 8f
            )
        )
    )
    val ClassicChrome = SavedLook(
        CLASSIC_CHROME_ID,
        "Classic Chrome",
        LookSettings(
            tonemap = LookTonemap.Sigmoid,
            sigmoidContrast = 1.52f,
            sigmoidSkew = -0.18f,
            saturation = -14f,
            params = mapOf(
                LookControl.CbContrast to 14f,
                LookControl.CbShadowsLuminance to -6f,
                LookControl.EqSatGreen to -20f,
                LookControl.EqSatBlue to -16f,
                LookControl.EqSatRed to 8f
            )
        )
    )
    val Pro400H = SavedLook(
        PRO_400H_ID,
        "Fuji 400H",
        LookSettings(
            tonemap = LookTonemap.Sigmoid,
            sigmoidContrast = 1.32f,
            sigmoidSkew = -0.14f,
            localToneOn = true,
            localToneTarget = LocalToneLevel.Medium.target,
            params = mapOf(
                LookControl.CbShadowsHue to 180f,
                LookControl.CbShadowsChroma to 3.5f,
                LookControl.CbShadowsLuminance to 4f,
                LookControl.EqHueGreen to 8f,
                LookControl.EqSatGreen to -8f,
                LookControl.EqBrightGreen to 4f
            )
        )
    )
    val Ektar100 = SavedLook(
        EKTAR_100_ID,
        "Ektar 100",
        LookSettings(
            tonemap = LookTonemap.AgX,
            agx = AgxLookData.Rawr,
            vibrance = 14f,
            saturation = 5f,
            localToneOn = true,
            localToneTarget = LocalToneLevel.Medium.target,
            params = mapOf(
                LookControl.CbContrast to 12f,
                LookControl.EqSatRed to 12f,
                LookControl.EqSatBlue to 10f,
                LookControl.CbShadowsLuminance to -4f
            )
        )
    )
    val Velvia50 = SavedLook(
        VELVIA_50_ID,
        "Velvia Vivid",
        LookSettings(
            tonemap = LookTonemap.AgX,
            agx = AgxLookData.Rawr,
            vibrance = 18f,
            saturation = 8f,
            localToneOn = true,
            localToneTarget = LocalToneLevel.Medium.target,
            params = mapOf(
                LookControl.CbContrast to 16f,
                LookControl.EqSatGreen to 14f,
                LookControl.EqSatBlue to 12f,
                LookControl.EqSatMagenta to 6f
            )
        )
    )
    val LeicaClassic = SavedLook(
        LEICA_CLASSIC_ID,
        "Leica Classic",
        LookSettings(
            tonemap = LookTonemap.AgX,
            agx = AgxLookData.Rawr,
            brilliance = 4f,
            params = mapOf(
                LookControl.CbContrast to 12f,
                LookControl.CbShadowsLuminance to -5f,
                LookControl.CbHighlightsHue to 36f,
                LookControl.CbHighlightsChroma to 2.5f
            )
        )
    )
    val GoldenHour = SavedLook(
        GOLDEN_HOUR_ID,
        "Golden Hour",
        LookSettings(
            tonemap = LookTonemap.Sigmoid,
            sigmoidContrast = 1.42f,
            vibrance = 10f,
            params = mapOf(
                LookControl.CbHighlightsHue to 38f,
                LookControl.CbHighlightsChroma to 5.0f,
                LookControl.CbShadowsLuminance to 4f
            )
        )
    )

    // Niche / Cinema / Monochrome (7)
    val Cine800T = SavedLook(
        CINE_800T_ID,
        "Cine 800T",
        LookSettings(
            tonemap = LookTonemap.Filmic,
            filmicContrast = 1.10f,
            localToneOn = true,
            localToneTarget = LocalToneLevel.Medium.target,
            params = mapOf(
                LookControl.CbShadowsHue to 205f,
                LookControl.CbShadowsChroma to 5.0f,
                LookControl.CbHighlightsHue to 28f,
                LookControl.CbHighlightsChroma to 4.0f,
                LookControl.EqSatCyan to 12f,
                LookControl.EqSatRed to 8f
            )
        )
    )
    val Kodachrome64 = SavedLook(
        KODACHROME_64_ID,
        "Kodachrome 64",
        LookSettings(
            tonemap = LookTonemap.Filmic,
            filmicContrast = 1.14f,
            localToneOn = true,
            localToneTarget = LocalToneLevel.Medium.target,
            params = mapOf(
                LookControl.CbContrast to 14f,
                LookControl.CbShadowsHue to 220f,
                LookControl.CbShadowsChroma to 3.0f,
                LookControl.EqSatRed to 14f,
                LookControl.EqHueRed to -4f,
                LookControl.EqSatBlue to -8f,
                LookControl.EqBrightBlue to -6f
            )
        )
    )
    val TriX400 = SavedLook(
        TRIX_400_ID,
        "Tri-X Noir",
        LookSettings(
            tonemap = LookTonemap.AgX,
            agx = AgxLookData.Rawr,
            chroma = -100f,
            saturation = -100f,
            params = mapOf(
                LookControl.CbContrast to 28f,
                LookControl.CbShadowsLuminance to -12f
            )
        )
    )
    val Acros100 = SavedLook(
        ACROS_100_ID,
        "Acros 100",
        LookSettings(
            tonemap = LookTonemap.Filmic,
            chroma = -100f,
            saturation = -100f,
            filmicContrast = 1.12f,
            params = mapOf(
                LookControl.CbHighlightsLuminance to 6f
            )
        )
    )
    val TokyoNeon = SavedLook(
        TOKYO_NEON_ID,
        "Tokyo Neon",
        LookSettings(
            tonemap = LookTonemap.Sigmoid,
            sigmoidContrast = 1.52f,
            params = mapOf(
                LookControl.CbShadowsHue to 215f,
                LookControl.CbShadowsChroma to 5.0f,
                LookControl.EqSatCyan to 16f,
                LookControl.EqSatMagenta to 14f,
                LookControl.EqSatOrange to 10f
            )
        )
    )
    val TealOrange = SavedLook(
        TEAL_ORANGE_ID,
        "Teal & Orange",
        LookSettings(
            tonemap = LookTonemap.Filmic,
            filmicContrast = 1.08f,
            params = mapOf(
                LookControl.CbShadowsHue to 195f,
                LookControl.CbShadowsChroma to 4.8f,
                LookControl.CbHighlightsHue to 32f,
                LookControl.CbHighlightsChroma to 4.5f
            )
        )
    )
    val NordicMatte = SavedLook(
        NORDIC_MATTE_ID,
        "Nordic Matte",
        LookSettings(
            tonemap = LookTonemap.Sigmoid,
            sigmoidContrast = 1.18f,
            saturation = -14f,
            params = mapOf(
                LookControl.CbShadowsLuminance to 6f,
                LookControl.CbShadowsHue to 215f,
                LookControl.CbShadowsChroma to 1.8f
            )
        )
    )

    val all: List<SavedLook> = listOf(
        Ntrl, AgxRawr, Mono,
        Portra400, Gold200, ClassicChrome, Pro400H, Ektar100, Velvia50, LeicaClassic, GoldenHour,
        Cine800T, Kodachrome64, TriX400, Acros100, TokyoNeon, TealOrange, NordicMatte
    )
    val ids: Set<String> = all.map { it.id }.toSet()

    fun byId(id: String): SavedLook? = all.firstOrNull { it.id == id }
}

/**
 * The user's looks in list order (the viewfinder shows the enabled ones in this order). Always holds both built-in
 * looks and at least one enabled look. Every operation returns a new library; a rule that would be broken (editing a
 * built-in, hiding the last enabled look) leaves the library unchanged.
 */
data class LookLibrary(val looks: List<SavedLook> = BuiltInLooks.all) {
    init {
        require(BuiltInLooks.ids.all { id -> looks.any { it.id == id } }) { "built-in looks missing" }
        require(looks.any { it.enabled }) { "no enabled look" }
        require(looks.map { it.id }.distinct().size == looks.size) { "duplicate look ids" }
    }

    val enabled: List<SavedLook> get() = looks.filter { it.enabled }

    fun byId(id: String?): SavedLook? = looks.firstOrNull { it.id == id }

    /** The look in use: [activeId] while it exists and is shown, else the first enabled look. */
    fun resolve(activeId: String?): SavedLook = enabled.firstOrNull { it.id == activeId } ?: enabled.first()

    /** [name] made unique among the looks: "Soft evening" -> "Soft evening 2" -> "Soft evening 3". */
    fun uniqueName(name: String): String = uniqueAmong(name, looks)

    /** A new look at the bottom of the list; its name is made unique. */
    fun add(name: String, look: LookSettings, id: String = newId()): LookLibrary =
        copy(looks = looks + SavedLook(id, uniqueName(name), look))

    /** A copy of [id] right after it ("PRISM NTRL copy"). */
    fun duplicate(id: String, newId: String = newId()): LookLibrary {
        val from = byId(id) ?: return this
        val index = looks.indexOf(from)
        val copy = SavedLook(newId, uniqueName("${from.name} copy"), from.look)
        return copy(looks = looks.take(index + 1) + copy + looks.drop(index + 1))
    }

    /** Renames a user look; a name another look already has gets a number. A blank name changes nothing. */
    fun rename(id: String, name: String): LookLibrary = edit(id) { target ->
        if (name.isBlank()) target else target.copy(name = uniqueAmong(name, looks.filter { it.id != id }))
    }

    /** Writes [look] into the user look [id] (built-in looks cannot be edited). */
    fun save(id: String, look: LookSettings): LookLibrary = edit(id) { it.copy(look = look) }

    fun delete(id: String): LookLibrary {
        val target = byId(id) ?: return this
        if (target.builtIn) return this
        val rest = looks - target
        return if (rest.any { it.enabled }) copy(looks = rest) else this
    }

    /** Show or hide in the viewfinder; the last enabled look cannot be hidden. */
    fun setEnabled(id: String, enabled: Boolean): LookLibrary {
        val target = byId(id) ?: return this
        if (target.enabled == enabled) return this
        val next = looks.map { if (it.id == id) it.copy(enabled = enabled) else it }
        return if (next.any { it.enabled }) copy(looks = next) else this
    }

    /** Moves the look at [from] to position [to] (drag to reorder). */
    fun move(from: Int, to: Int): LookLibrary {
        if (from !in looks.indices || to !in looks.indices || from == to) return this
        val list = looks.toMutableList()
        list.add(to, list.removeAt(from))
        return copy(looks = list)
    }

    private fun uniqueAmong(name: String, others: List<SavedLook>): String {
        val base = name.trim().ifEmpty { "Look" }
        val taken = others.map { it.name.lowercase() }.toSet()
        if (base.lowercase() !in taken) return base
        return generateSequence(2) { it + 1 }.map { "$base $it" }.first { it.lowercase() !in taken }
    }

    private fun edit(id: String, change: (SavedLook) -> SavedLook): LookLibrary {
        val target = byId(id) ?: return this
        if (target.builtIn) return this
        val edited = change(target)
        return if (edited == target) this else copy(looks = looks.map { if (it.id == id) edited else it })
    }

    fun toJson(): JSONArray = JSONArray().apply {
        looks.forEach { saved ->
            put(JSONObject().put("id", saved.id).put("enabled", saved.enabled).apply {
                // Built-in settings come from code; only the user's own looks store them.
                if (!saved.builtIn) put("name", saved.name).put("look", saved.look.toJson())
            })
        }
    }

    companion object {
        fun newId(): String = "look:" + UUID.randomUUID().toString().take(8)

        /** Damaged entries are dropped; a missing built-in comes back (enabled) at the end. */
        fun fromJson(array: JSONArray?): LookLibrary {
            if (array == null) return LookLibrary()
            val read = (0 until array.length()).mapNotNull { i ->
                val j = array.optJSONObject(i) ?: return@mapNotNull null
                val id = j.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val enabled = j.optBoolean("enabled", true)
                BuiltInLooks.byId(id)?.copy(enabled = enabled) ?: run {
                    val name = j.optString("name").trim().ifEmpty { return@mapNotNull null }
                    val look = j.optJSONObject("look")?.let(LookSettings::fromJson) ?: return@mapNotNull null
                    SavedLook(id, name, look, enabled)
                }
            }.distinctBy { it.id }
            val withBuiltIns = read.toMutableList()
            for (b in BuiltInLooks.all) {
                if (withBuiltIns.none { it.id == b.id }) {
                    val agxIdx = withBuiltIns.indexOfFirst { it.id == BuiltInLooks.AGX_RAWR_ID }
                    if (b.id == BuiltInLooks.MONO_ID && agxIdx >= 0) {
                        withBuiltIns.add(agxIdx + 1, b)
                    } else {
                        withBuiltIns.add(b)
                    }
                }
            }
            return LookLibrary(if (withBuiltIns.any { it.enabled }) withBuiltIns else withBuiltIns.map { it.copy(enabled = true) })
        }
    }
}

/** The library look in use, or null before the library has been set up for this install. */
fun SettingsValues.activeSavedLook(): SavedLook? = lookLibrary.byId(activeLookId)

/** The look in use differs from the saved look it came from (a temporary tweak: Save, Save as new or Revert). */
fun SettingsValues.isLookModified(): Boolean {
    val saved = activeSavedLook() ?: return false
    return lookEngineEnabled && effectiveLook() != saved.look
}

/** Writes the tweak into the user's own look it came from (a built-in cannot be saved over). */
fun SettingsValues.savingActiveLook(): SettingsValues =
    activeSavedLook()?.takeUnless { it.builtIn }?.let { copy(lookLibrary = lookLibrary.save(it.id, effectiveLook())) } ?: this

/** Drops the tweak: the look in use is its saved version again. */
fun SettingsValues.revertingLook(): SettingsValues = activeLookId?.let(::selectingLook) ?: this

/** Saves the look in use as a new look of its own and selects it. */
fun SettingsValues.savingLookAsNew(name: String): SettingsValues {
    val look = effectiveLook()
    val id = LookLibrary.newId()
    return copy(lookLibrary = lookLibrary.add(name, look, id), look = look, activeLookId = id)
}

/**
 * Sets the library up for this install once the look engine is in use: the look the user has today lands on the
 * built-in look it equals, else becomes a look of their own ("My Sigmoid") and is selected, so the picture does not
 * change. Settings of an install that never used the look engine are left alone until it is switched on.
 */
fun SettingsValues.withLookLibraryReady(): SettingsValues {
    if (!lookEngineEnabled && look == null) return this
    if (activeSavedLook() != null) return this
    val current = effectiveLook()
    BuiltInLooks.all.firstOrNull { it.look == current }?.let { return copy(look = current, activeLookId = it.id) }
    val id = LookLibrary.newId()
    return copy(
        look = current, lookLibrary = lookLibrary.add(if (current.filmOn) "My film" else "My ${current.tonemap.label}", current, id), activeLookId = id
    )
}

/** Makes [id] the look in use: its settings replace any tweak. */
fun SettingsValues.selectingLook(id: String): SettingsValues {
    val saved = lookLibrary.byId(id) ?: return this
    return copy(look = saved.look, activeLookId = saved.id)
}

/** [newLibrary] with the look in use kept if it is still shown, else the first shown look in use. */
fun SettingsValues.withLookLibrary(newLibrary: LookLibrary): SettingsValues {
    val next = copy(lookLibrary = newLibrary)
    val stillShown = newLibrary.enabled.any { it.id == activeLookId }
    return if (stillShown) next else next.selectingLook(newLibrary.resolve(activeLookId).id)
}

/**
 * A picture the looks are judged on while they are built in Rextone (a DNG the user picked, up to about 12.5 MP). One
 * list serves every look. [id] names the copy the app keeps for it, so the list stays on this phone: it is not part of a
 * shared look file or a backup. An empty list means the built-in chart.
 */
data class LookReference(val id: String, val name: String) {
    companion object {
        const val MAX = 6

        fun tidy(list: List<LookReference>): List<LookReference> =
            list.filter { it.id.isNotBlank() }.distinctBy { it.id }.take(MAX)
    }
}

fun List<LookReference>.toJson(): JSONArray = JSONArray().also { out ->
    forEach { out.put(JSONObject().put("id", it.id).put("name", it.name)) }
}

fun rextoneReferencesFromJson(array: JSONArray?): List<LookReference> {
    if (array == null) return emptyList()
    return LookReference.tidy((0 until array.length()).mapNotNull { i ->
        val o = array.optJSONObject(i) ?: return@mapNotNull null
        LookReference(o.optString("id"), o.optString("name"))
    })
}
