package com.moryjin.vaelith.desktop.storage

import com.moryjin.vaelith.desktop.platform.DesktopPlatform
import com.moryjin.vaelith.desktop.win32.SecretProtector
import com.moryjin.vaelith.desktop.win32.WindowsDpapiBridge
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class VaultKeyManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val osKeyFileName = DesktopPlatform.defaultOsKeyFileName()

    private class FakeSecretProtector(
        private val mask: Byte = 0x5A,
    ) : SecretProtector {
        override fun protect(plain: ByteArray): ByteArray =
            byteArrayOf(0x7F, 0x11) + ByteArray(plain.size) { i -> (plain[i].toInt() xor mask.toInt()).toByte() }

        override fun unprotect(blob: ByteArray): ByteArray {
            require(blob.size >= 2 && blob[0] == 0x7F.toByte() && blob[1] == 0x11.toByte()) {
                "Invalid fake DPAPI header"
            }
            return ByteArray(blob.size - 2) { i -> (blob[i + 2].toInt() xor mask.toInt()).toByte() }
        }
    }

    private class FailingSecretProtector : SecretProtector {
        override fun protect(plain: ByteArray): ByteArray {
            throw IllegalStateException("DPAPI protect unavailable on foreign machine")
        }

        override fun unprotect(blob: ByteArray): ByteArray {
            throw IllegalStateException("DPAPI unprotect unavailable on foreign machine")
        }
    }

    @Test
    fun standardModeAutoCreatesDpapiWrappedDekAndReopens() {
        val vaultDir = tempFolder.newFolder("standard-fake-dpapi").toPath()
        val protector = FakeSecretProtector()
        val manager = VaultKeyManager(vaultDir = vaultDir, mode = VaultStorageMode.STANDARD, dpapi = protector)

        val initialState = manager.inspectState()
        assertEquals(VaultStorageMode.STANDARD, initialState.mode)
        assertFalse(initialState.initialized)
        assertFalse(initialState.pinRequired)
        assertFalse(initialState.keyFileExists)

        val firstUnlock = manager.unlockOrInitialize()
        assertTrue("Expected Success on first standard unlock, got $firstUnlock", firstUnlock is UnlockResult.Success)
        firstUnlock as UnlockResult.Success
        assertEquals(64, firstUnlock.dbKeyHex.length)
        assertTrue("dbKeyHex must be lowercase hex", firstUnlock.dbKeyHex.matches(Regex("^[0-9a-f]{64}$")))
        assertEquals(32, firstUnlock.secretNoteKey.size)
        assertTrue(Files.exists(vaultDir.resolve(osKeyFileName)))
        assertFalse(Files.exists(vaultDir.resolve("vault.key.pin")))

        val initializedState = manager.inspectState()
        assertTrue(initializedState.initialized)
        assertFalse(initializedState.pinRequired)
        assertTrue(initializedState.keyFileExists)

        val reopenedManager = VaultKeyManager(vaultDir = vaultDir, mode = VaultStorageMode.STANDARD, dpapi = protector)
        val secondUnlock = reopenedManager.unlockOrInitialize()
        assertTrue("Expected Success on reopen, got $secondUnlock", secondUnlock is UnlockResult.Success)
        secondUnlock as UnlockResult.Success
        assertEquals(firstUnlock.dbKeyHex, secondUnlock.dbKeyHex)
        assertArrayEquals(firstUnlock.secretNoteKey, secondUnlock.secretNoteKey)

        // Real Windows DPAPI round-trip verification when running on Windows
        val osName = System.getProperty("os.name").orEmpty().lowercase()
        if (osName.contains("win")) {
            val realDir = tempFolder.newFolder("standard-real-dpapi").toPath()
            val realBridge = WindowsDpapiBridge()
            val payload = "VAELITH-DPAPI-ROUNDTRIP-2026".toByteArray(Charsets.UTF_8)
            val protectedBlob = realBridge.protect(payload)
            assertFalse(protectedBlob.contentEquals(payload))
            assertArrayEquals(payload, realBridge.unprotect(protectedBlob))

            val realManager = VaultKeyManager(vaultDir = realDir, mode = VaultStorageMode.STANDARD, dpapi = realBridge)
            val realFirst = realManager.unlockOrInitialize() as UnlockResult.Success
            val realSecond = VaultKeyManager(vaultDir = realDir, mode = VaultStorageMode.STANDARD, dpapi = realBridge)
                .unlockOrInitialize() as UnlockResult.Success
            assertEquals(realFirst.dbKeyHex, realSecond.dbKeyHex)
            assertArrayEquals(realFirst.secretNoteKey, realSecond.secretNoteKey)
        }
    }

    @Test
    fun enablingPinRewrapsDekWithPbkdf2AndRejectsWrongPinWithoutModifyingFiles() {
        val vaultDir = tempFolder.newFolder("standard-pin").toPath()
        val protector = FakeSecretProtector()
        val manager = VaultKeyManager(vaultDir = vaultDir, mode = VaultStorageMode.STANDARD, dpapi = protector)

        val initial = manager.unlockOrInitialize() as UnlockResult.Success

        // Place sentinel vaelith.db file to prove it is never touched or truncated
        val dbFile = vaultDir.resolve("vaelith.db")
        val dbSentinelBytes = "SQLCIPHER-SENTINEL-DO-NOT-TOUCH-VAELITH-DB".toByteArray(Charsets.UTF_8)
        Files.write(dbFile, dbSentinelBytes)

        // Short PIN (< 6 chars) must be rejected without modifying existing OS keyfile
        val dpapiBeforeShortPin = Files.readAllBytes(vaultDir.resolve(osKeyFileName))
        val shortPinResult = manager.enableOrChangePin(currentPin = null, newPin = "12345")
        assertEquals(UnlockResult.InvalidPin, shortPinResult)
        assertArrayEquals(dpapiBeforeShortPin, Files.readAllBytes(vaultDir.resolve(osKeyFileName)))
        assertArrayEquals(dbSentinelBytes, Files.readAllBytes(dbFile))

        // Enable valid 6-digit PIN
        val enabled = manager.enableOrChangePin(currentPin = null, newPin = "246810")
        assertTrue("Expected Success enabling PIN, got $enabled", enabled is UnlockResult.Success)
        enabled as UnlockResult.Success
        assertEquals(initial.dbKeyHex, enabled.dbKeyHex)
        assertArrayEquals(initial.secretNoteKey, enabled.secretNoteKey)

        val pinKeyFile = vaultDir.resolve("vault.key.pin")
        assertTrue("vault.key.pin must exist", Files.exists(pinKeyFile))
        assertFalse("$osKeyFileName must be removed once PIN is enabled", Files.exists(vaultDir.resolve(osKeyFileName)))

        val pinEnvelopeText = Files.readString(pinKeyFile, Charsets.UTF_8)
        assertTrue(
            "Expected PBKDF2 600_000 AAD envelope header, got: $pinEnvelopeText",
            pinEnvelopeText.startsWith("VAELITH-KEY-V1:STANDARD:600000:"),
        )

        val pinState = manager.inspectState()
        assertTrue(pinState.initialized)
        assertTrue(pinState.pinRequired)
        assertTrue(pinState.keyFileExists)

        val pinFileBytesSnapshot = Files.readAllBytes(pinKeyFile)

        // Opening without PIN must request PIN and leave files untouched
        assertEquals(UnlockResult.PinRequired, manager.unlockOrInitialize(pin = null))
        assertArrayEquals(dbSentinelBytes, Files.readAllBytes(dbFile))
        assertArrayEquals(pinFileBytesSnapshot, Files.readAllBytes(pinKeyFile))

        // Wrong PIN must return InvalidPin and NEVER modify vaelith.db or vault.key.pin
        val wrongPinResult = manager.unlockOrInitialize(pin = "999999")
        assertEquals(UnlockResult.InvalidPin, wrongPinResult)
        assertArrayEquals(dbSentinelBytes, Files.readAllBytes(dbFile))
        assertArrayEquals(pinFileBytesSnapshot, Files.readAllBytes(pinKeyFile))

        // Correct PIN unlocks identical DEK and secretNoteKey
        val unlocked = manager.unlockOrInitialize(pin = "246810")
        assertTrue("Expected Success with correct PIN, got $unlocked", unlocked is UnlockResult.Success)
        unlocked as UnlockResult.Success
        assertEquals(initial.dbKeyHex, unlocked.dbKeyHex)
        assertArrayEquals(initial.secretNoteKey, unlocked.secretNoteKey)
    }

    @Test
    fun corruptedPortableKeyFileReturnsCorruptedKeyFileAndPreservesDbFile() {
        val vaultDir = tempFolder.newFolder("corrupted-portable").toPath()
        val dbFile = vaultDir.resolve("vaelith.db")
        val dbSentinelBytes = "ENCRYPTED-VAELITH-DB-MUST-SURVIVE-CORRUPT-KEY".toByteArray(Charsets.UTF_8)
        Files.write(dbFile, dbSentinelBytes)

        val portableKeyFile = vaultDir.resolve("vault.key.portable")
        val garbageBytes = "NOT-A-VALID-KEY-ENVELOPE-###-CORRUPTED".toByteArray(Charsets.UTF_8)
        Files.write(portableKeyFile, garbageBytes)

        val manager = VaultKeyManager(
            vaultDir = vaultDir,
            mode = VaultStorageMode.PORTABLE,
            dpapi = FailingSecretProtector(),
        )

        val result = manager.unlockOrInitialize(pin = "246810")
        assertTrue("Expected CorruptedKeyFile, got $result", result is UnlockResult.CorruptedKeyFile)
        assertArrayEquals(dbSentinelBytes, Files.readAllBytes(dbFile))
        assertArrayEquals(garbageBytes, Files.readAllBytes(portableKeyFile))

        // Also ensure null PIN on corrupted file still reports CorruptedKeyFile and preserves files
        val resultNullPin = manager.unlockOrInitialize(pin = null)
        assertTrue("Expected CorruptedKeyFile on null PIN with corrupt file, got $resultNullPin", resultNullPin is UnlockResult.CorruptedKeyFile)
        assertArrayEquals(dbSentinelBytes, Files.readAllBytes(dbFile))
        assertArrayEquals(garbageBytes, Files.readAllBytes(portableKeyFile))
    }

    @Test
    fun portableExportRewrapsSameDekSoAnotherMachineWithoutDpapiUnlocksWithPin() {
        val standardDir = tempFolder.newFolder("source-standard").toPath()
        val portableDir = tempFolder.newFolder("exported-portable").toPath()

        val standardManager = VaultKeyManager(
            vaultDir = standardDir,
            mode = VaultStorageMode.STANDARD,
            dpapi = FakeSecretProtector(),
        )
        val original = standardManager.unlockOrInitialize() as UnlockResult.Success

        standardManager.exportPortableKeyBundle(
            targetDir = portableDir,
            currentDbKeyHex = original.dbKeyHex,
            currentSecretKey = original.secretNoteKey,
            portablePin = "654321",
        )

        val portableKeyFile = portableDir.resolve("vault.key.portable")
        assertTrue(Files.exists(portableKeyFile))
        assertTrue(
            Files.readString(portableKeyFile, Charsets.UTF_8)
                .startsWith("VAELITH-KEY-V1:PORTABLE:600000:"),
        )

        // Simulate opening portable directory on another Windows PC where DPAPI cannot decrypt anything
        val foreignPcManager = VaultKeyManager(
            vaultDir = portableDir,
            mode = VaultStorageMode.PORTABLE,
            dpapi = FailingSecretProtector(),
        )

        val state = foreignPcManager.inspectState()
        assertEquals(VaultStorageMode.PORTABLE, state.mode)
        assertTrue(state.initialized)
        assertTrue(state.pinRequired)
        assertTrue(state.keyFileExists)

        assertEquals(UnlockResult.PinRequired, foreignPcManager.unlockOrInitialize(pin = null))
        assertEquals(UnlockResult.InvalidPin, foreignPcManager.unlockOrInitialize(pin = "000000"))

        val unlockedOnForeignPc = foreignPcManager.unlockOrInitialize(pin = "654321")
        assertTrue("Expected Success on foreign PC, got $unlockedOnForeignPc", unlockedOnForeignPc is UnlockResult.Success)
        unlockedOnForeignPc as UnlockResult.Success
        assertEquals(original.dbKeyHex, unlockedOnForeignPc.dbKeyHex)
        assertArrayEquals(original.secretNoteKey, unlockedOnForeignPc.secretNoteKey)
    }

    @Test
    fun unicodeArabicVaultPathWorksCleanly() {
        val parent = tempFolder.newFolder("unicode-root").toPath()
        val arabicVaultDir = parent.resolve("خزنة فاليث — موري")
        val protector = FakeSecretProtector()

        val manager = VaultKeyManager(vaultDir = arabicVaultDir, mode = VaultStorageMode.STANDARD, dpapi = protector)
        val initial = manager.unlockOrInitialize() as UnlockResult.Success
        assertTrue(Files.exists(arabicVaultDir.resolve(osKeyFileName)))

        val pinEnabled = manager.enableOrChangePin(currentPin = null, newPin = "842691") as UnlockResult.Success
        assertEquals(initial.dbKeyHex, pinEnabled.dbKeyHex)
        assertArrayEquals(initial.secretNoteKey, pinEnabled.secretNoteKey)
        assertTrue(Files.exists(arabicVaultDir.resolve("vault.key.pin")))
        assertFalse(Files.exists(arabicVaultDir.resolve(osKeyFileName)))

        val reopened = VaultKeyManager(vaultDir = arabicVaultDir, mode = VaultStorageMode.STANDARD, dpapi = protector)
            .unlockOrInitialize(pin = "842691") as UnlockResult.Success
        assertEquals(initial.dbKeyHex, reopened.dbKeyHex)
        assertArrayEquals(initial.secretNoteKey, reopened.secretNoteKey)
    }

    @Test
    fun portableModeUninitializedRequiresPinAndRefusesDroppingPin() {
        val portableDir = tempFolder.newFolder("portable-pin-policy").toPath()
        val manager = VaultKeyManager(
            vaultDir = portableDir,
            mode = VaultStorageMode.PORTABLE,
            dpapi = FailingSecretProtector(),
        )

        val uninitState = manager.inspectState()
        assertFalse(uninitState.initialized)
        assertTrue(uninitState.pinRequired)
        assertFalse(uninitState.keyFileExists)

        // Portable mode without PIN must NOT silently trap data under DPAPI
        assertEquals(UnlockResult.PinRequired, manager.unlockOrInitialize(pin = null))
        assertFalse(Files.exists(portableDir.resolve("vault.key.dpapi")))
        assertFalse(Files.exists(portableDir.resolve("vault.key.portable")))

        val created = manager.unlockOrInitialize(pin = "778899") as UnlockResult.Success
        assertTrue(Files.exists(portableDir.resolve("vault.key.portable")))

        // Refuses to drop PIN in Portable Mode
        assertEquals(UnlockResult.PinRequired, manager.disablePin(currentPin = "778899"))
        assertTrue(Files.exists(portableDir.resolve("vault.key.portable")))
        assertFalse(Files.exists(portableDir.resolve("vault.key.dpapi")))

        // Can still unlock with original PIN and same DEK
        val reopened = manager.unlockOrInitialize(pin = "778899") as UnlockResult.Success
        assertEquals(created.dbKeyHex, reopened.dbKeyHex)
        assertArrayEquals(created.secretNoteKey, reopened.secretNoteKey)
    }

    @Test
    fun standardModeChangePinAndDisablePinPreserveSameDek() {
        val vaultDir = tempFolder.newFolder("standard-lifecycle").toPath()
        val protector = FakeSecretProtector()
        val manager = VaultKeyManager(vaultDir = vaultDir, mode = VaultStorageMode.STANDARD, dpapi = protector)

        val initial = manager.unlockOrInitialize() as UnlockResult.Success
        manager.enableOrChangePin(currentPin = null, newPin = "112233") as UnlockResult.Success

        // Wrong current PIN on changePin fails without modifying vault.key.pin
        val beforeChange = Files.readAllBytes(vaultDir.resolve("vault.key.pin"))
        assertEquals(UnlockResult.InvalidPin, manager.enableOrChangePin(currentPin = "000000", newPin = "445566"))
        assertArrayEquals(beforeChange, Files.readAllBytes(vaultDir.resolve("vault.key.pin")))

        // Correct current PIN changes PIN and preserves DEK
        val changed = manager.enableOrChangePin(currentPin = "112233", newPin = "445566") as UnlockResult.Success
        assertEquals(initial.dbKeyHex, changed.dbKeyHex)
        assertArrayEquals(initial.secretNoteKey, changed.secretNoteKey)
        assertEquals(UnlockResult.InvalidPin, manager.unlockOrInitialize(pin = "112233"))

        // Wrong PIN on disablePin fails without modifying files
        val beforeDisable = Files.readAllBytes(vaultDir.resolve("vault.key.pin"))
        assertEquals(UnlockResult.InvalidPin, manager.disablePin(currentPin = "112233"))
        assertArrayEquals(beforeDisable, Files.readAllBytes(vaultDir.resolve("vault.key.pin")))

        // Correct PIN disables PIN, restores OS keyfile, removes PIN keyfile, preserves DEK
        val disabled = manager.disablePin(currentPin = "445566") as UnlockResult.Success
        assertEquals(initial.dbKeyHex, disabled.dbKeyHex)
        assertArrayEquals(initial.secretNoteKey, disabled.secretNoteKey)
        assertTrue(Files.exists(vaultDir.resolve(osKeyFileName)))
        assertFalse(Files.exists(vaultDir.resolve("vault.key.pin")))

        val reopenedDpapi = manager.unlockOrInitialize() as UnlockResult.Success
        assertEquals(initial.dbKeyHex, reopenedDpapi.dbKeyHex)
        assertArrayEquals(initial.secretNoteKey, reopenedDpapi.secretNoteKey)
    }

    @Test
    fun corruptedDpapiAndCrossModeSwappedKeyFileAreRejectedWithoutModifyingDb() {
        // 1) Corrupted OS keyfile
        val dpapiDir = tempFolder.newFolder("corrupted-dpapi").toPath()
        val dpapiDb = dpapiDir.resolve("vaelith.db")
        val sentinel = "VAELITH-DB-SENTINEL".toByteArray(Charsets.UTF_8)
        Files.write(dpapiDb, sentinel)
        val dpapiKey = dpapiDir.resolve(osKeyFileName)
        val badDpapiBytes = "VDP1-BROKEN-BLOB".toByteArray(Charsets.UTF_8)
        Files.write(dpapiKey, badDpapiBytes)

        val dpapiManager = VaultKeyManager(dpapiDir, VaultStorageMode.STANDARD, FailingSecretProtector())
        val dpapiRes = dpapiManager.unlockOrInitialize()
        assertTrue("Expected CorruptedKeyFile for broken DPAPI blob, got $dpapiRes", dpapiRes is UnlockResult.CorruptedKeyFile)
        assertArrayEquals(sentinel, Files.readAllBytes(dpapiDb))
        assertArrayEquals(badDpapiBytes, Files.readAllBytes(dpapiKey))

        // 2) Cross-mode AAD binding: copying STANDARD vault.key.pin to vault.key.portable must fail
        val srcDir = tempFolder.newFolder("cross-mode-src").toPath()
        val srcManager = VaultKeyManager(srcDir, VaultStorageMode.STANDARD, FakeSecretProtector())
        srcManager.unlockOrInitialize(pin = "135791") as UnlockResult.Success
        val pinEnvelope = Files.readString(srcDir.resolve("vault.key.pin"), Charsets.UTF_8)

        val swappedDir = tempFolder.newFolder("cross-mode-dst").toPath()
        val swappedDb = swappedDir.resolve("vaelith.db")
        Files.write(swappedDb, sentinel)
        Files.writeString(swappedDir.resolve("vault.key.portable"), pinEnvelope, Charsets.UTF_8)

        val portableManager = VaultKeyManager(swappedDir, VaultStorageMode.PORTABLE, FailingSecretProtector())
        val swapRes = portableManager.unlockOrInitialize(pin = "135791")
        assertTrue("Expected CorruptedKeyFile on cross-mode keyfile swap, got $swapRes", swapRes is UnlockResult.CorruptedKeyFile)
        assertArrayEquals(sentinel, Files.readAllBytes(swappedDb))
    }

    @Test
    fun openingPortableVaultInStandardModeReturnsModeMismatchWithoutModifyingFiles() {
        val vaultDir = tempFolder.newFolder("portable-opened-as-standard").toPath()
        val portableManager = VaultKeyManager(vaultDir, VaultStorageMode.PORTABLE, FailingSecretProtector())
        portableManager.unlockOrInitialize(pin = "654321") as UnlockResult.Success

        val dbFile = vaultDir.resolve("vaelith.db")
        val dbSentinel = "PORTABLE-DB-SENTINEL-MUST-NOT-REINIT".toByteArray(Charsets.UTF_8)
        Files.write(dbFile, dbSentinel)
        val portableKeyFile = vaultDir.resolve("vault.key.portable")
        val portableKeySnapshot = Files.readAllBytes(portableKeyFile)

        val standardManager = VaultKeyManager(vaultDir, VaultStorageMode.STANDARD, FakeSecretProtector())
        val state = standardManager.inspectState()
        assertEquals(VaultStorageMode.STANDARD, state.mode)
        assertTrue(state.initialized)
        assertTrue(state.pinRequired)
        assertTrue(state.keyFileExists)

        val unlockNull = standardManager.unlockOrInitialize(pin = null)
        assertTrue("Expected CorruptedKeyFile on mode mismatch, got $unlockNull", unlockNull is UnlockResult.CorruptedKeyFile)
        assertTrue((unlockNull as UnlockResult.CorruptedKeyFile).reason.contains("Mode mismatch"))
        assertTrue(unlockNull.reason.contains("vault.key.portable"))

        val unlockWithPin = standardManager.unlockOrInitialize(pin = "654321")
        assertTrue("Expected CorruptedKeyFile on mode mismatch with PIN, got $unlockWithPin", unlockWithPin is UnlockResult.CorruptedKeyFile)

        val changePinRes = standardManager.enableOrChangePin(currentPin = "654321", newPin = "987654")
        assertTrue("Expected CorruptedKeyFile on enableOrChangePin mode mismatch, got $changePinRes", changePinRes is UnlockResult.CorruptedKeyFile)

        val disablePinRes = standardManager.disablePin(currentPin = "654321")
        assertTrue("Expected CorruptedKeyFile on disablePin mode mismatch, got $disablePinRes", disablePinRes is UnlockResult.CorruptedKeyFile)

        assertArrayEquals(dbSentinel, Files.readAllBytes(dbFile))
        assertArrayEquals(portableKeySnapshot, Files.readAllBytes(portableKeyFile))
        assertFalse(Files.exists(vaultDir.resolve("vault.key.dpapi")))
        assertFalse(Files.exists(vaultDir.resolve("vault.key.pin")))
    }

    @Test
    fun openingPinStandardVaultInPortableModeReturnsModeMismatchWithoutModifyingFiles() {
        val vaultDir = tempFolder.newFolder("standard-pin-opened-as-portable").toPath()
        val standardManager = VaultKeyManager(vaultDir, VaultStorageMode.STANDARD, FakeSecretProtector())
        standardManager.unlockOrInitialize(pin = "246810") as UnlockResult.Success

        val dbFile = vaultDir.resolve("vaelith.db")
        val dbSentinel = "STANDARD-PIN-DB-SENTINEL-MUST-NOT-REINIT".toByteArray(Charsets.UTF_8)
        Files.write(dbFile, dbSentinel)
        val pinKeyFile = vaultDir.resolve("vault.key.pin")
        val pinKeySnapshot = Files.readAllBytes(pinKeyFile)

        val portableManager = VaultKeyManager(vaultDir, VaultStorageMode.PORTABLE, FailingSecretProtector())
        val state = portableManager.inspectState()
        assertEquals(VaultStorageMode.PORTABLE, state.mode)
        assertTrue(state.initialized)
        assertTrue(state.pinRequired)
        assertTrue(state.keyFileExists)

        val unlockNull = portableManager.unlockOrInitialize(pin = null)
        assertTrue("Expected CorruptedKeyFile on mode mismatch, got $unlockNull", unlockNull is UnlockResult.CorruptedKeyFile)
        assertTrue((unlockNull as UnlockResult.CorruptedKeyFile).reason.contains("Mode mismatch"))
        assertTrue(unlockNull.reason.contains("vault.key.pin"))

        val unlockWithPin = portableManager.unlockOrInitialize(pin = "246810")
        assertTrue("Expected CorruptedKeyFile on mode mismatch with PIN, got $unlockWithPin", unlockWithPin is UnlockResult.CorruptedKeyFile)

        val changePinRes = portableManager.enableOrChangePin(currentPin = "246810", newPin = "987654")
        assertTrue("Expected CorruptedKeyFile on enableOrChangePin mode mismatch, got $changePinRes", changePinRes is UnlockResult.CorruptedKeyFile)

        val disablePinRes = portableManager.disablePin(currentPin = "246810", allowTemporaryDpapiFallback = true)
        assertTrue("Expected CorruptedKeyFile on disablePin mode mismatch, got $disablePinRes", disablePinRes is UnlockResult.CorruptedKeyFile)

        assertArrayEquals(dbSentinel, Files.readAllBytes(dbFile))
        assertArrayEquals(pinKeySnapshot, Files.readAllBytes(pinKeyFile))
        assertFalse(Files.exists(vaultDir.resolve("vault.key.portable")))
        assertFalse(Files.exists(vaultDir.resolve("vault.key.dpapi")))
    }

    @Test
    fun successfulPinUnlockSelfHealsStaleResidualDpapiKeyFile() {
        // 1) Standard Mode: stale OS keyfile lingering beside vault.key.pin
        val stdDir = tempFolder.newFolder("stale-dpapi-standard").toPath()
        val protector = FakeSecretProtector()
        val stdManager = VaultKeyManager(stdDir, VaultStorageMode.STANDARD, protector)
        val initial = stdManager.unlockOrInitialize() as UnlockResult.Success
        val staleDpapiBytes = Files.readAllBytes(stdDir.resolve(osKeyFileName))
        stdManager.enableOrChangePin(currentPin = null, newPin = "314159") as UnlockResult.Success

        // Simulate crash/failed deletion leaving OS keyfile behind
        val stdStaleDpapi = stdDir.resolve(osKeyFileName)
        Files.write(stdStaleDpapi, staleDpapiBytes)
        assertTrue(Files.exists(stdStaleDpapi))

        // Failed PIN unlock must NOT delete residual files
        assertEquals(UnlockResult.InvalidPin, stdManager.unlockOrInitialize(pin = "000000"))
        assertTrue(Files.exists(stdStaleDpapi))

        // Successful PIN unlock self-heals by removing stale OS keyfile
        val unlockedStd = stdManager.unlockOrInitialize(pin = "314159") as UnlockResult.Success
        assertEquals(initial.dbKeyHex, unlockedStd.dbKeyHex)
        assertArrayEquals(initial.secretNoteKey, unlockedStd.secretNoteKey)
        assertFalse("Stale $osKeyFileName should be self-healed on successful PIN unlock", Files.exists(stdStaleDpapi))
        assertTrue(Files.exists(stdDir.resolve("vault.key.pin")))

        // 2) Portable Mode: stale OS keyfile lingering beside vault.key.portable
        val portDir = tempFolder.newFolder("stale-dpapi-portable").toPath()
        val portManager = VaultKeyManager(portDir, VaultStorageMode.PORTABLE, FailingSecretProtector())
        val portInitial = portManager.unlockOrInitialize(pin = "271828") as UnlockResult.Success
        val portStaleDpapi = portDir.resolve(osKeyFileName)
        Files.write(portStaleDpapi, staleDpapiBytes)
        assertTrue(Files.exists(portStaleDpapi))

        assertEquals(UnlockResult.InvalidPin, portManager.unlockOrInitialize(pin = "999999"))
        assertTrue(Files.exists(portStaleDpapi))

        val unlockedPort = portManager.unlockOrInitialize(pin = "271828") as UnlockResult.Success
        assertEquals(portInitial.dbKeyHex, unlockedPort.dbKeyHex)
        assertArrayEquals(portInitial.secretNoteKey, unlockedPort.secretNoteKey)
        assertFalse("Stale $osKeyFileName should be self-healed on successful portable PIN unlock", Files.exists(portStaleDpapi))
        assertTrue(Files.exists(portDir.resolve("vault.key.portable")))
    }
}
