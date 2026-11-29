package com.whale.app.data.storage

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderPathsTest {

    @Test
    fun `primary volume maps to emulated storage`() {
        assertEquals(
            "/storage/emulated/0/Download/Whale",
            documentIdToPath("primary:Download/Whale"),
        )
    }

    @Test
    fun `secondary volume maps to its mount point`() {
        assertEquals("/storage/1A2B-3C4D/Movies", documentIdToPath("1A2B-3C4D:Movies"))
    }

    @Test
    fun `primary root keeps its trailing slash`() {
        assertEquals("/storage/emulated/0/", documentIdToPath("primary:"))
    }
}
