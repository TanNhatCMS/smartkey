package vn.io.tannhatcms.smartkey

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import vn.io.tannhatcms.smartkey.update.AppUpdater
import java.io.File
import java.util.UUID

/** No real APK download, settings navigation, BLE operation, or installer launch. */
@RunWith(AndroidJUnit4::class)
class AppUpdaterTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val digest = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Test
    fun artifactSizeAndDigestMustMatch() {
        val file = File.createTempFile("ota-test-", ".part", context.cacheDir)
        try {
            file.writeText("abc")
            assertTrue(AppUpdater.verifyFile(file, 3, digest))
            assertFalse(AppUpdater.verifyFile(file, 2, digest))
            assertFalse(AppUpdater.verifyFile(file, 3, "sha256:" + "0".repeat(64)))
            assertFalse(AppUpdater.verifyFile(file, 3, ""))
            file.writeText("abd")
            assertFalse(AppUpdater.verifyFile(file, 3, digest))
        } finally {
            file.delete()
        }
    }

    @Test
    fun updateIdentityRequiresSamePackageAndCurrentSignerAndNewerVersion() {
        val installed = AppUpdater.ApkIdentity("example.test", "3.1.5", 315L, setOf("test-signer"))
        val candidate = installed.copy(versionName = "3.1.6", versionCode = 316L)
        assertTrue(AppUpdater.isValidUpdate(candidate, installed, "3.1.6"))
        assertFalse(AppUpdater.isValidUpdate(candidate.copy(packageName = "other.test"), installed, "3.1.6"))
        assertFalse(AppUpdater.isValidUpdate(candidate.copy(versionName = "3.1.7"), installed, "3.1.6"))
        assertFalse(AppUpdater.isValidUpdate(candidate.copy(versionCode = 315L), installed, "3.1.6"))
        assertFalse(AppUpdater.isValidUpdate(candidate.copy(signers = setOf("other-test-signer")), installed, "3.1.6"))
        assertFalse(AppUpdater.isValidUpdate(candidate.copy(signers = emptySet()), installed, "3.1.6"))
        assertFalse(AppUpdater.isValidUpdate(candidate.copy(versionName = "3.1.4"), installed, "3.1.4"))
    }

    @Test
    fun settingsReturnConsumesExactlyOneVersionSpecificPendingArtifact() {
        val prefs = context.getSharedPreferences("ota-test-" + UUID.randomUUID(), Context.MODE_PRIVATE)
        val dir = File(context.cacheDir, "ota-test")
        val firstName = "smartkey-3.1.6-" + UUID.randomUUID() + ".apk"
        val secondName = "smartkey-3.1.7-" + UUID.randomUUID() + ".apk"
        val first = AppUpdater.PendingUpdate("3.1.6", firstName, 3, digest)
        val second = AppUpdater.PendingUpdate("3.1.7", secondName, 3, digest)
        try {
            assertTrue(AppUpdater.storePending(prefs, first))
            assertTrue(AppUpdater.storePending(prefs, second))
            assertEquals(second, AppUpdater.takePending(prefs))
            assertNull(AppUpdater.takePending(prefs))
            assertNotNull(first.file(dir))
            assertEquals(File(dir, secondName), second.file(dir))
            assertFalse(first.file(dir) == second.file(dir))
            assertNull(second.copy(fileName = firstName).file(dir))
            assertNull(second.copy(fileName = "../other.apk").file(dir))
            assertNull(second.copy(digest = "").file(dir))
        } finally {
            prefs.edit().clear().commit()
        }
    }

    @Test
    fun versionComparisonRejectsMalformedAndNonStableTags() {
        assertTrue(AppUpdater.isNewer("v3.2.0", "3.1.15"))
        assertFalse(AppUpdater.isNewer("3.2.0", "3.2.0"))
        assertFalse(AppUpdater.isNewer("3.1.9", "3.2.0"))
        assertFalse(AppUpdater.isNewer("3.2.1-beta", "3.2.0"))
        assertFalse(AppUpdater.isNewer("999999999999999999999999999.0", "3.2.0"))
    }
}
