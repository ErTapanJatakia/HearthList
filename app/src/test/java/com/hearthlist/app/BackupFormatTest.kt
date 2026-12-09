package com.hearthlist.app
import org.junit.Assert.assertEquals
import org.junit.Test
class BackupFormatTest {
 @Test fun backupFormatContractIsStable() { assertEquals("hearthlist-backup", BackupContract.FORMAT); assertEquals(1, BackupContract.VERSION) }
}
