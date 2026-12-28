package io.github.ilay33.airrepsstudio.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test fun comparesVersionsNumerically() {
        assertTrue(Updater.isNewer("0.7.0", current = "0.6.0"))
        assertTrue(Updater.isNewer("0.6.10", current = "0.6.9"))
        assertTrue(Updater.isNewer("1.0", current = "0.9.9"))
        assertFalse(Updater.isNewer("0.6.0", current = "0.6.0"))
        assertFalse(Updater.isNewer("0.6", current = "0.6.0"))
        assertFalse(Updater.isNewer("0.5.9", current = "0.6.0"))
        assertEquals(0, Updater.compare("0.7.0-beta", "0.7.0"))
    }

    @Test fun cleansReleaseNotesForTheDialog() {
        assertEquals("What's new\n- Faster sync",
            Updater.cleanNotes("## What's new\n- Faster **sync**\n\n\n"))
        assertNull(Updater.cleanNotes(null))
        assertNull(Updater.cleanNotes("  \n \n"))
        assertEquals(4000, Updater.cleanNotes("x".repeat(5000))?.length)
    }

    @Test fun findsTheHashForTheApk() {
        val hash = "a".repeat(64)
        val listing = "${"b".repeat(64)}  studio-0.6.0.dmg\n$hash  studio-0.6.0.apk\n${"c".repeat(64)} *studio-0.6.0.ipa\n"
        assertEquals(hash, Updater.sumFor(listing, "studio-0.6.0.apk"))
        assertEquals("c".repeat(64), Updater.sumFor(listing, "studio-0.6.0.ipa"))
        assertNull(Updater.sumFor(listing, "studio-0.7.0.apk"))
        assertNull(Updater.sumFor("short  studio-0.6.0.apk", "studio-0.6.0.apk"))
        assertNull(Updater.sumFor(listing, null))
        assertNull(Updater.sumFor("${"g".repeat(64)}  studio-0.6.0.apk", "studio-0.6.0.apk"))
    }

    @Test fun picksTheApkForThisDevice() {
        val splits = listOf(
            "AirRepsStudio-v1.0.0-armeabi-v7a.apk",
            "AirRepsStudio-v1.0.0-arm64-v8a.apk",
            "SHA256SUMS.txt",
        )
        assertEquals(
            "AirRepsStudio-v1.0.0-arm64-v8a.apk",
            Updater.pickApkName(splits, listOf("arm64-v8a", "armeabi-v7a")),
        )
        assertEquals(
            "AirRepsStudio-v1.0.0-armeabi-v7a.apk",
            Updater.pickApkName(splits, listOf("armeabi-v7a")),
        )
        assertNull(Updater.pickApkName(splits, listOf("x86_64")))
        assertEquals(
            "AirRepsStudio-v1.0.0.apk",
            Updater.pickApkName(
                listOf("other.apk", "AirRepsStudio-v1.0.0.apk"),
                listOf("arm64-v8a"),
                preferred = "AirRepsStudio-v1.0.0.apk",
            ),
        )
        assertEquals(
            "AirRepsStudio-universal.apk",
            Updater.pickApkName(listOf("AirRepsStudio-arm64-v8a.apk", "AirRepsStudio-universal.apk"), listOf("arm64-v8a")),
        )
        assertNull(Updater.pickApkName(listOf("SHA256SUMS.txt"), listOf("arm64-v8a")))
    }
}
