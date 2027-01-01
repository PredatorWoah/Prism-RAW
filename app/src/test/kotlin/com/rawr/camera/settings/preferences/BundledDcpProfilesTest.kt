package com.rawr.camera.settings.preferences

import android.content.Context
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.rawr.camera.model.toViewfinderQuickState
import com.rawr.camera.settings.model.*
import java.io.File
import kotlin.test.*
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BundledDcpProfilesTest {
    @get:Rule val temporary = TemporaryFolder()
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val settings = SettingsCatalog.initialState().values
    private val base = LensProfileCodec.decode(File("src/main/cpp/camera/profiles/vivo_x300_ultra.json").readText())!!
    private val defaults = BundledDcpProfiles.defaults(BundledDcpProfiles.DEVICE, base)

    @Test fun cameraMappingCoversModesAndCropsButOnlyOnX300Ultra() {
        assertEquals(base, BundledDcpProfiles.defaults("vivo_x300_pro", base))
        assertEquals(15, BundledDcpProfiles.entries.size)
        assertEquals(15, BundledDcpProfiles.entries.map { it.profile.file }.distinct().size)
        defaults.forEachIndexed { index, lens ->
            val expected = BundledDcpProfiles.entries.filter { it.cameraId == lens.camera.id }.map { it.profile }
            assertEquals(expected, lens.image.availableDcps, lens.name)
            assertEquals(base[index], lens.image { copy(dcpProfiles = emptyList()) })
            assertNull(lens.image.dcp)
        }
        val quick = settings.toViewfinderQuickState(defaults)
        assertEquals(defaults.map { it.image.availableDcps }, quick.dcps.map { it.profiles })
    }

    @Test fun installerValidatesOriginalHashesAndRepairsMissingOrDamagedCopies() {
        var inspected = 0
        val store = DcpFileStore(temporary.root, { inspected++; arrayOf("", "Name", "") }) { null }
        fun bytes(asset: String) = app.assets.open("${BundledDcpProfiles.ASSET_DIR}/$asset").use { it.readBytes() }
        BundledDcpProfiles.install(store, defaults, ::bytes)
        assertEquals(15, inspected)
        BundledDcpProfiles.entries.forEach { entry ->
            assertEquals(entry.profile.file, DcpFileStore.fileName(bytes(entry.asset)))
            assertContentEquals(bytes(entry.asset), File(store.dir, entry.profile.file).readBytes())
        }
        BundledDcpProfiles.install(store, defaults) { error("Intact profiles should not be extracted again") }
        val first = BundledDcpProfiles.entries.first().profile.file
        File(store.dir, first).writeText("corrupted")
        File(store.dir, BundledDcpProfiles.entries.last().profile.file).delete()
        BundledDcpProfiles.install(store, defaults, ::bytes)
        assertEquals(17, inspected)
        store.dir.listFiles()!!.forEach { it.setLastModified(1) }
        store.sync(defaults)
        assertEquals(15, store.dir.listFiles()!!.size)
    }

    @Test fun upgradePreservesCustomRoutesImportsAndSelectionsAndDoesNotReaddRemovals() {
        val repository = SettingsPreferencesRepository(app, settings)
        val custom = LensDcp("f".repeat(32) + ".dcp", "Personal")
        val lens = base.first { it.camera.id == "3" }.copy(name = "Mine", enabled = false)
            .image { copy(dcp = custom, mirror = LensMirror.Horizontal) }
        val physical = LensProfile("Other", "3", "physical")
        val before = settings.copy(lensProfiles = listOf(lens, physical), locationTagging = true)
        val prefs = repository.encodeForBackup(before).toMutablePreferences()
        repository.seedBundledDcps(prefs, defaults)
        val after = repository.decodeBackup(prefs)!!
        val upgraded = after.lensProfiles!!.first()
        assertEquals(lens, upgraded.image { copy(dcpProfiles = emptyList()) })
        assertEquals(6, upgraded.image.availableDcps.size)
        assertEquals(physical, after.lensProfiles!![1])
        assertEquals(before.copy(lensProfiles = after.lensProfiles), after)
        assertEquals(custom, upgraded.image.dcp)
        val removed = upgraded.image { removeDcp(BundledDcpProfiles.entries.first { it.cameraId == "3" }.profile.file) }
        val key = stringPreferencesKey("lens_profiles")
        prefs[key] = LensProfileCodec.encode(listOf(removed, physical))
        repository.seedBundledDcps(prefs, defaults)
        assertEquals(listOf(removed, physical), repository.decodeBackup(prefs)!!.lensProfiles)
        assertEquals(1, prefs[intPreferencesKey("bundled_dcp_version")])
    }

    @Test fun untouchedDefaultsStayImplicitAndUnrelatedDevicesDoNotSeed() {
        val repository = SettingsPreferencesRepository(app, settings)
        val prefs = repository.encodeForBackup(settings).toMutablePreferences()
        repository.seedBundledDcps(prefs, base)
        assertNull(prefs[intPreferencesKey("bundled_dcp_version")])
        repository.seedBundledDcps(prefs, defaults)
        assertNull(repository.decodeBackup(prefs)!!.lensProfiles)
        assertEquals(1, prefs[intPreferencesKey("bundled_dcp_version")])
    }
    @Test fun backupOfImplicitDeviceDefaultsIncludesAllFifteenOriginalFiles() {
        val dir = File(app.filesDir, DcpFileStore.DIR)
        val files = DcpFileStore(dir, { arrayOf("", "Profile", "") }) { null }
        BundledDcpProfiles.install(files, defaults) { asset ->
            app.assets.open("${BundledDcpProfiles.ASSET_DIR}/$asset").use { it.readBytes() }
        }
        val archive = temporary.newFile("backup.zip")
        val backup = SettingsBackupStore(app, settings) { defaults }
        archive.outputStream().use { backup.export(settings, setOf(BackupSection.LensProfiles), it) }
        val contents = backup.read(android.net.Uri.fromFile(archive))
        assertEquals(defaults, contents.values.lensProfiles)
        assertEquals(15, contents.dcpFiles.listFiles()!!.size)
        BundledDcpProfiles.entries.forEach { entry ->
            assertContentEquals(File(dir, entry.profile.file).readBytes(), File(contents.dcpFiles, entry.profile.file).readBytes())
        }
    }

    @Test fun knownMaZeFilesUseAuthorSuffixForImportsAndOlderBackupLabels() {
        val entry = BundledDcpProfiles.entries.first()
        val store = DcpFileStore(temporary.root, { arrayOf("", "MaZe · 5600 Sun", "") }) { null }
        val bytes = app.assets.open("${BundledDcpProfiles.ASSET_DIR}/${entry.asset}").use { it.readBytes() }
        val imported = store.add(bytes)
        assertEquals(entry.profile, imported)
        assertTrue(imported.name.endsWith(" · MaZe"))
        val old = entry.profile.copy(name = "MaZe · 5600 Sun")
        val lens = LensProfile("14", "4").image { copy(dcp = old, dcpProfiles = listOf(old)) }
        val decoded = LensProfileCodec.decodeBackup(LensProfileCodec.encode(listOf(lens))).single()
        assertEquals(entry.profile, decoded.image.dcp)
        assertEquals(listOf(entry.profile), decoded.image.availableDcps)
    }

    @Test fun seedHighResLensesRecoversMissingPhotoStreamsOnceAndPreservesCustomLists() {
        val v2514Defaults = LensProfileCodec.decode(File("src/main/cpp/camera/profiles/vivo_x300_pro_v2514.json").readText())!!
        val repository = SettingsPreferencesRepository(app, settings)
        val staleThree = v2514Defaults.filter { it.streams.photo == null }
        val customWithPhoto = staleThree.first { it.camera.id == "2" }
            .copy(name = "Custom50")
            .streams { copy(photo = v2514Defaults.first { it.name == "H1x" }.streams.photo) }
        val savedList = staleThree.map { if (it.camera.id == "2") customWithPhoto else it }

        // Direct merge appends only missing cameras without photo streams (camera 3 -> H3.5x), skips camera 2.
        val merged = mergeMissingBuiltInHighResLenses(savedList, v2514Defaults)
        assertEquals(listOf("UW", "Custom50", "3.5x", "H3.5x"), merged.map { it.name })

        // Repository seed runs once on saved 3-lens list, leaves null untouched, and does not re-add removals.
        val nullPrefs = repository.encodeForBackup(settings).toMutablePreferences()
        repository.seedHighResLenses(nullPrefs, v2514Defaults)
        assertNull(repository.decodeBackup(nullPrefs)!!.lensProfiles)
        assertEquals(1, nullPrefs[intPreferencesKey("high_res_lens_seed_version")])

        val stalePrefs = repository.encodeForBackup(settings.copy(lensProfiles = staleThree)).toMutablePreferences()
        repository.seedHighResLenses(stalePrefs, v2514Defaults)
        val recovered = repository.decodeBackup(stalePrefs)!!.lensProfiles!!
        assertEquals(listOf("UW", "1x", "3.5x", "H1x", "H3.5x"), recovered.map { it.name })
        assertEquals(1, stalePrefs[intPreferencesKey("high_res_lens_seed_version")])

        // Simulate user intentionally removing H1x afterward; second run must not re-add it.
        stalePrefs[stringPreferencesKey("lens_profiles")] = LensProfileCodec.encode(recovered.filterNot { it.name == "H1x" })
        repository.seedHighResLenses(stalePrefs, v2514Defaults)
        assertEquals(listOf("UW", "1x", "3.5x", "H3.5x"), repository.decodeBackup(stalePrefs)!!.lensProfiles!!.map { it.name })
    }

    @Test fun onePlusNord5ProfileDecodesWithExpectedPhotoSessionCompanion() {
        val raw = File("src/main/cpp/camera/profiles/oneplus_nord_5.json").readText()
        assertTrue(raw.contains("\"id\": \"oneplus_nord_5\""))
        assertTrue(raw.contains("\"models\": [") && raw.contains("\"CPH2707\""))
        assertTrue(raw.contains("\"verifiedModels\": ["))
        val lenses = LensProfileCodec.decode(raw)!!
        assertEquals(listOf("0.6x", "1x", "H1x", "SELF", "HSELF"), lenses.map { it.name })
        for (id in listOf("H1x", "HSELF")) {
            val lens = lenses.first { it.name == id }
            assertEquals(8192, lens.streams.photo?.choice?.width)
            assertEquals(6144, lens.streams.photo?.choice?.height)
            assertEquals("0x100000", lens.streams.photo?.bufferUsage)
            assertTrue(lens.session.separatePhotoSession)
            assertEquals(com.rawr.camera.settings.model.CompanionMode.Fixed, lens.streams.companion.mode)
            assertEquals(640, lens.streams.companion.size.width)
            assertEquals(480, lens.streams.companion.size.height)
            assertEquals("yuv", lens.streams.companion.format)
            assertTrue(lens.streams.companion.targeted)
        }
    }

    @Test fun onePlus12ProfileDecodesWithIszAndHighResPhotoSessions() {
        val raw = File("src/main/cpp/camera/profiles/oneplus_12.json").readText()
        assertTrue(raw.contains("\"id\": \"oneplus_12\""))
        assertTrue(raw.contains("\"models\": [") && raw.contains("\"CPH2573\""))
        assertTrue(raw.contains("\"verifiedModels\": ["))
        val lenses = LensProfileCodec.decode(raw)!!
        assertEquals(listOf("0.6x", "1x", "H1x", "2x ISZ", "3x", "6x ISZ", "SELF", "HSELF32"), lenses.map { it.name })

        val h1x = lenses.first { it.name == "H1x" }
        assertEquals(8192, h1x.streams.photo?.choice?.width)
        assertEquals(6144, h1x.streams.photo?.choice?.height)
        assertEquals("0x100000", h1x.streams.photo?.bufferUsage)
        assertTrue(h1x.session.separatePhotoSession)
        assertEquals(com.rawr.camera.settings.model.CompanionMode.Fixed, h1x.streams.companion.mode)
        assertEquals(640, h1x.streams.companion.size.width)
        assertEquals(480, h1x.streams.companion.size.height)
        assertEquals("yuv", h1x.streams.companion.format)
        assertTrue(h1x.streams.companion.targeted)

        val hself32 = lenses.first { it.name == "HSELF32" }
        assertEquals(6560, hself32.streams.photo?.choice?.width)
        assertEquals(4928, hself32.streams.photo?.choice?.height)
        assertEquals("0x100000", hself32.streams.photo?.bufferUsage)
        assertTrue(hself32.session.separatePhotoSession)
        assertEquals(com.rawr.camera.settings.model.LensMirror.Vertical, hself32.image.mirror)
        assertEquals(com.rawr.camera.settings.model.CompanionMode.Fixed, hself32.streams.companion.mode)
        assertEquals(640, hself32.streams.companion.size.width)
        assertEquals(480, hself32.streams.companion.size.height)
        assertEquals("yuv", hself32.streams.companion.format)
        assertTrue(hself32.streams.companion.targeted)

        val isz2 = lenses.first { it.name == "2x ISZ" }
        assertEquals("0", isz2.camera.id)
        val isz2Key = isz2.vendorKeys.single()
        assertEquals("org.codeaurora.qcamera3.sensor_meta_data.current_mode", isz2Key.tag)
        assertEquals(listOf(19.0), isz2Key.values)

        val tele3 = lenses.first { it.name == "3x" }
        assertEquals("4", tele3.camera.id)
        assertEquals(4624, tele3.streams.raw.choice.width)
        assertEquals(3472, tele3.streams.raw.choice.height)

        val isz6 = lenses.first { it.name == "6x ISZ" }
        assertEquals("5", isz6.camera.id)
        assertEquals("4", isz6.camera.physical)
        assertEquals(4608, isz6.streams.raw.choice.width)
        assertEquals(3456, isz6.streams.raw.choice.height)
        val isz6Key = isz6.vendorKeys.single()
        assertEquals("com.oplus.engineercamera.agingtest.mode.select", isz6Key.tag)
        assertEquals(listOf(20.0), isz6Key.values)
    }

    @Test fun onePlus13RProfileDecodesWithJavaCameraApiFor2x() {
        val raw = File("src/main/cpp/camera/profiles/oneplus_13r.json").readText()
        assertTrue(raw.contains("\"id\": \"oneplus_13r\""))
        assertTrue(raw.contains("\"models\": [") && raw.contains("\"CPH2691\""))
        assertTrue(raw.contains("\"verifiedModels\": ["))
        val lenses = LensProfileCodec.decode(raw)!!
        assertEquals(listOf("0.6x", "1x", "2x", "SELF"), lenses.map { it.name })

        val tele2 = lenses.first { it.name == "2x" }
        assertEquals("4", tele2.camera.id)
        assertEquals(4096, tele2.streams.raw.choice.width)
        assertEquals(3072, tele2.streams.raw.choice.height)
        assertEquals("java", tele2.session.cameraApi)

        val self = lenses.first { it.name == "SELF" }
        assertEquals("1", self.camera.id)
        assertEquals(com.rawr.camera.settings.model.LensMirror.Vertical, self.image.mirror)
    }

}
