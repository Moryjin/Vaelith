package com.moryjin.moriyumi.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreReleaseAuditSecurityTest {

    @Test
    fun myv4CompressedBackupRoundTripsAndShrinksLargePayload() {
        val largeJson = buildString {
            append("""{"version":7,"notes":[""")
            repeat(800) { idx ->
                if (idx > 0) append(',')
                append("""{"id":"n$idx","title":"Chapter $idx","content":"مرحباً بك في فاليث — اختبار النسخة الاحتياطية المضغوطة MYV4 للخزنات الكبيرة."}""")
            }
            append("]}")
        }
        val encrypted = MoriyumiSecurityEngine.encryptBackupV4(largeJson, "strong-pass-2026")
        assertTrue("Expected MYV4 prefix", encrypted.startsWith("MYV4:"))
        assertTrue(
            "MYV4 GZIP+Base64 envelope (${encrypted.length}) must be far smaller than 2x raw hex (${largeJson.length * 2})",
            encrypted.length < largeJson.length / 4,
        )

        val decrypted = MoriyumiSecurityEngine.decryptAesGcmHex(encrypted, "strong-pass-2026")
        assertEquals(largeJson, decrypted.getOrThrow())

        // Wrong passphrase must fail closed
        assertTrue(MoriyumiSecurityEngine.decryptAesGcmHex(encrypted, "wrong-pass").isFailure)

        // Tampered AAD iteration count must fail GCM authentication
        val parts = encrypted.split(":")
        val tampered = listOf(parts[0], "100000", parts[2], parts[3], parts[4]).joinToString(":")
        assertTrue(MoriyumiSecurityEngine.decryptAesGcmHex(tampered, "strong-pass-2026").isFailure)
    }

    @Test
    fun strictHexDecoderRejectsSignedAndMalformedInputs() {
        val validIv = "00112233445566778899aabb"
        val validCt = "00112233445566778899aabbccddeeff00112233"
        assertTrue(MoriyumiSecurityEngine.decryptAesGcmHex("MYV3:600000:-100112233445566778899aabbccddeeff:$validIv:$validCt", "pass").isFailure)
        assertTrue(MoriyumiSecurityEngine.decryptAesGcmHex("MYV3:600000:+a00112233445566778899aabbccddeeff:$validIv:$validCt", "pass").isFailure)
        assertTrue(MoriyumiSecurityEngine.decryptAesGcmHex("MYV3:600000:abc:$validIv:$validCt", "pass").isFailure)
        assertTrue(MoriyumiSecurityEngine.decryptAesGcmHex("MYV3:600000:zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz:$validIv:$validCt", "pass").isFailure)
    }

    @Test
    fun lockoutRemainingMsHandlesBootCountWithoutGhostLockoutOrClockSkip() {
        // Case 1: Legitimate user waited 2 hours, then rebooted (bootCount changed 5 -> 6).
        // Wall clock already passed lockoutUntilWallMs, so elapsedRealtime from old boot MUST NOT cause ghost lockout!
        val wallLockedUntil = 1_000_000L
        val elapsedLockedUntil = 930_000L // was locked at uptime 30s + 15m
        val afterTwoHoursWall = wallLockedUntil + 7_200_000L
        val newBootUptime = 45_000L // 45s after reboot!
        val remLegit = MoriyumiSecurityEngine.computeEffectiveLockoutRemainingMs(
            failedAttempts = 9,
            lockoutUntilWallMs = wallLockedUntil,
            lockoutUntilElapsedMs = elapsedLockedUntil,
            nowWallMs = afterTwoHoursWall,
            nowElapsedMs = newBootUptime,
            storedBootCount = 5,
            currentBootCount = 6,
        )
        assertEquals(0L, remLegit)

        // Case 2: Same boot (bootCount 5 == 5) — monotonic clock enforces full remaining penalty even if wall clock jumped forward
        val remSameBoot = MoriyumiSecurityEngine.computeEffectiveLockoutRemainingMs(
            failedAttempts = 9,
            lockoutUntilWallMs = wallLockedUntil,
            lockoutUntilElapsedMs = elapsedLockedUntil,
            nowWallMs = afterTwoHoursWall,
            nowElapsedMs = 60_000L,
            storedBootCount = 5,
            currentBootCount = 5,
        )
        assertEquals(870_000L, remSameBoot)
    }
}
