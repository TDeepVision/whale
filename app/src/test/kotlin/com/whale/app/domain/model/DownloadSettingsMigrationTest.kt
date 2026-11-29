package com.whale.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DownloadSettingsMigrationTest {

    @Test
    fun `custom folder moves to video and audio folders`() {
        val old = DownloadSettings(useCustomFolder = true, customFolderUri = "content://tree/1")

        val migrated = old.migrateFolders()

        assertEquals("content://tree/1", migrated.videoFolderUri)
        assertEquals("content://tree/1", migrated.audioFolderUri)
        assertFalse(migrated.useCustomFolder)
    }

    @Test
    fun `migrated settings are unchanged`() {
        val current = DownloadSettings(
            videoFolderUri = "content://tree/2",
            audioFolderUri = "content://tree/3",
        )

        assertEquals(current, current.migrateFolders())
    }
}
