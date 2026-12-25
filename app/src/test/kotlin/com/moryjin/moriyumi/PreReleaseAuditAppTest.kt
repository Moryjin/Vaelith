package com.moryjin.moriyumi

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreReleaseAuditAppTest {

    @Test
    fun intentInputValidatorBlocksMultiUserPrefixFileProviderBypass() {
        val ownPkg = "com.moryjin.moriyumi"
        assertFalse(
            "Must reject multi-user prefix 0@ targeting own FileProvider",
            IntentInputValidator.isSafeMediaSourceUri(
                "content://0@$ownPkg.fileprovider/exports/backup.json",
                ownPkg,
            ),
        )
        assertFalse(
            "Must reject port-suffixed authority targeting own package",
            IntentInputValidator.isSafeMediaSourceUri(
                "content://$ownPkg.fileprovider:80/exports/backup.json",
                ownPkg,
            ),
        )
        assertTrue(
            "Legitimate external document provider URI must remain allowed",
            IntentInputValidator.isSafeMediaSourceUri(
                "content://com.android.providers.downloads.documents/document/42",
                ownPkg,
            ),
        )
    }

    @Test
    fun backupImportLimitAccommodatesLargeEncryptedEnvelopes() {
        assertTrue(
            "MAX_BACKUP_IMPORT_BYTES must be >= 65 MB to align with MYV4/MYV3 limits",
            IntentInputValidator.MAX_BACKUP_IMPORT_BYTES >= 65L * 1024L * 1024L,
        )
    }
}
