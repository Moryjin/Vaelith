package com.moryjin.vaelith.desktop.platform

import com.moryjin.vaelith.desktop.storage.UnlockResult
import com.moryjin.vaelith.desktop.storage.VaultKeyManager
import com.moryjin.vaelith.desktop.storage.VaultStorageMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import javax.crypto.AEADBadTagException

class LinuxSecretProtectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeKeyringBackend(
        var serviceAvailable: Boolean = true,
        var throwOnStore: Boolean = false,
        var throwOnLookup: Boolean = false,
    ) : LinuxKeyringBackend {
        val entries = mutableMapOf<String, String>()

        override fun isServiceAvailable(): Boolean = serviceAvailable

        override fun lookupMasterKeyHex(vaultId: String): String? {
            if (throwOnLookup) throw KeyringUnavailableException("Keyring locked")
            return entries[vaultId]
        }

        override fun storeMasterKeyHex(vaultId: String, keyHex: String) {
            if (throwOnStore) throw KeyringUnavailableException("User cancelled keyring unlock")
            entries[vaultId] = keyHex
        }
    }

    @Test
    fun vls1_roundTripUsesSecretServiceAndRejectsTamperedCiphertext() {
        val vaultDir = tempFolder.newFolder("vls1-vault").toPath()
        val configDir = tempFolder.newFolder("vls1-cfg").toPath()
        val fake = FakeKeyringBackend(serviceAvailable = true)
        val protector = LinuxSecretProtector(
            vaultDir = vaultDir,
            configDir = configDir,
            keyringBackend = fake,
            machineIdProvider = { "machine-a" },
            userNameProvider = { "mori" },
        )

        val secret = "VAELITH-SUPER-SECRET-PAYLOAD-64BYTES".toByteArray(Charsets.UTF_8)
        val wrapped = protector.protect(secret)
        assertEquals("VLS1", String(wrapped, 0, 4, Charsets.US_ASCII))
        assertEquals(1, fake.entries.size)
        assertArrayEquals(secret, protector.unprotect(wrapped))

        // Tamper ciphertext -> MUST throw AEADBadTagException
        val tampered = wrapped.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
        try {
            protector.unprotect(tampered)
            fail("Tampered VLS1 blob must fail authentication")
        } catch (_: AEADBadTagException) {
            // Expected
        }
    }

    @Test
    fun vls1_lockedKeyringThrowsKeyringUnavailableWithoutDowngradingToVlf1() {
        val vaultDir = tempFolder.newFolder("vls1-locked-vault").toPath()
        val configDir = tempFolder.newFolder("vls1-locked-cfg").toPath()
        val fake = FakeKeyringBackend(serviceAvailable = true, throwOnStore = true)
        val protector = LinuxSecretProtector(
            vaultDir = vaultDir,
            configDir = configDir,
            keyringBackend = fake,
        )

        try {
            protector.protect("secret-payload".toByteArray())
            fail("Active but locked Secret Service must fail closed without downgrading to VLF1")
        } catch (_: KeyringUnavailableException) {
            // Expected
        }
        val anyLocalKey = Files.list(configDir).use { stream -> stream.count() }
        assertEquals("Must NOT create VLF1 local keyfile when Secret Service is active but locked", 0L, anyLocalKey)

        // Now store successfully, then lock keyring and verify unprotect throws KeyringUnavailableException
        fake.throwOnStore = false
        val blob = protector.protect("secret-payload".toByteArray())
        fake.throwOnLookup = true
        try {
            protector.unprotect(blob)
            fail("Locked keyring during unprotect must throw KeyringUnavailableException")
        } catch (_: KeyringUnavailableException) {
            // Expected
        }
    }

    @Test
    fun vlf1_fallbackRoundTripWhenNoSecretServiceDaemonAndBindsToMachineId() {
        val vaultDir = tempFolder.newFolder("vlf1-vault").toPath()
        val configDir = tempFolder.newFolder("vlf1-cfg").toPath()
        val fake = FakeKeyringBackend(serviceAvailable = false)
        val protectorA = LinuxSecretProtector(
            vaultDir = vaultDir,
            configDir = configDir,
            keyringBackend = fake,
            machineIdProvider = { "machine-1111" },
            userNameProvider = { "mori" },
        )

        val plain = "LOCAL-VLF1-SECRET-PAYLOAD".toByteArray(Charsets.UTF_8)
        val wrapped = protectorA.protect(plain)
        assertEquals("VLF1", String(wrapped, 0, 4, Charsets.US_ASCII))
        assertEquals(LinuxKeyProtectionBackend.LOCAL_KEYFILE_0600, protectorA.inspectActiveBackend())
        assertArrayEquals(plain, protectorA.unprotect(wrapped))

        // Different machine-id MUST reject decryption
        val protectorOtherMachine = LinuxSecretProtector(
            vaultDir = vaultDir,
            configDir = configDir,
            keyringBackend = fake,
            machineIdProvider = { "machine-9999" },
            userNameProvider = { "mori" },
        )
        try {
            protectorOtherMachine.unprotect(wrapped)
            fail("VLF1 blob copied to another machine-id must fail decryption")
        } catch (_: AEADBadTagException) {
            // Expected
        }
    }

    @Test
    fun vaultKeyManager_onLinuxUsesVaultKeyLinuxAndPreservesPinAndLockedKeyringFailClosed() {
        val vaultDir = tempFolder.newFolder("linux-vkm").toPath()
        val configDir = tempFolder.newFolder("linux-vkm-cfg").toPath()
        val fake = FakeKeyringBackend(serviceAvailable = true)
        val protector = LinuxSecretProtector(vaultDir = vaultDir, configDir = configDir, keyringBackend = fake)
        val km = VaultKeyManager(
            vaultDir = vaultDir,
            mode = VaultStorageMode.STANDARD,
            dpapi = protector,
            osKeyFileName = "vault.key.linux",
        )

        val init = km.unlockOrInitialize()
        assertTrue(init is UnlockResult.Success)
        assertTrue("Linux standard vault must use vault.key.linux", Files.isRegularFile(vaultDir.resolve("vault.key.linux")))
        assertFalse("Linux vault must NOT create vault.key.dpapi", Files.isRegularFile(vaultDir.resolve("vault.key.dpapi")))

        // Simulate locked keyring on next unlock -> MUST return recoverable KeyringUnavailable (NOT CorruptedKeyFile!)
        fake.throwOnLookup = true
        val lockedRes = km.unlockOrInitialize()
        assertTrue("Locked keyring must return KeyringUnavailable, got $lockedRes", lockedRes is UnlockResult.KeyringUnavailable)
        assertTrue("vault.key.linux must stay intact", Files.isRegularFile(vaultDir.resolve("vault.key.linux")))

        // Unlock keyring again -> succeeds with identical keys
        fake.throwOnLookup = false
        val unlockedAgain = km.unlockOrInitialize()
        assertEquals(init, unlockedAgain)

        // Enable PIN -> vault.key.pin created and vault.key.linux removed
        val pinRes = km.enableOrChangePin(currentPin = null, newPin = "654321")
        assertTrue(pinRes is UnlockResult.Success)
        assertTrue(Files.isRegularFile(vaultDir.resolve(VaultKeyManager.PIN_KEY_FILE)))
        assertFalse(Files.isRegularFile(vaultDir.resolve("vault.key.linux")))

        // Try disablePin while keyring is locked (both lookup and store fail) -> MUST fail closed with KeyringUnavailable AND preserve vault.key.pin!
        fake.throwOnLookup = true
        fake.throwOnStore = true
        val disableLocked = km.disablePin("654321")
        assertTrue("disablePin with locked keyring must return KeyringUnavailable, got $disableLocked", disableLocked is UnlockResult.KeyringUnavailable)
        assertTrue("vault.key.pin MUST remain intact on failed disablePin", Files.isRegularFile(vaultDir.resolve(VaultKeyManager.PIN_KEY_FILE)))
    }
}
