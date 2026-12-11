package app.timbang.backup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupLocationTest {
    @Test fun aNewFolderGetsATimbangSubfolder() = assertTrue(useTimbangSubfolder("My Drive", hasBackupFile = false))

    @Test fun aFolderNamedTimbangIsUsedAsItIs() {
        assertFalse(useTimbangSubfolder("Timbang", hasBackupFile = false))
        assertFalse(useTimbangSubfolder("timbang", hasBackupFile = false))
    }

    /** Folders picked in 0.1.x already hold the file at the top: keep writing there. */
    @Test fun aFolderWithABackupAlreadyIsUsedAsItIs() = assertFalse(useTimbangSubfolder("Health", hasBackupFile = true))
}
