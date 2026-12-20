package com.teamtokito.tokito

import com.teamtokito.tokito.backup.BackupManager.isForeignBackup
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupConflictTest {
    @Test
    fun onlyAnotherPhonesBackupBlocksUpload() {
        assertFalse("no backup on the server", isForeignBackup(null, null, 0L))
        assertFalse("this phone's own backup", isForeignBackup("a", "a", 5L))
        assertFalse("restored here, never uploaded", isForeignBackup("a", "a", 0L))
        assertFalse("backed up before the hash was recorded", isForeignBackup("a", null, 5L))
        assertTrue("new phone, existing backup", isForeignBackup("a", null, 0L))
        assertTrue("another phone uploaded since", isForeignBackup("b", "a", 5L))
    }
}
