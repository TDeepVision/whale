package com.whale.app.data.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ClearTempFilesTest {

    @Test
    fun `active task files survive while the others are deleted`() {
        val root = Files.createTempDirectory("whale-clear").toFile()
        try {
            val staging = File(root, "staging").apply { mkdirs() }
            val tmp = File(root, "tmp").apply { mkdirs() }
            val rustDl = File(root, "rust_dl").apply { mkdirs() }
            val info = File(root, "info-json").apply { mkdirs() }
            val ytdlp = File(root, "ytdlp").apply { mkdirs() }

            File(staging, "active").mkdirs()
            File(staging, "active/part").writeText("x")
            File(staging, "done").mkdirs()
            File(staging, "done/one").writeText("x")
            File(staging, "done/two").writeText("x")

            File(tmp, "active").mkdirs()
            File(tmp, "active/part").writeText("x")
            File(tmp, "done").mkdirs()
            File(tmp, "done/part").writeText("x")

            File(rustDl, "active").mkdirs()
            File(rustDl, "active/part").writeText("x")
            File(rustDl, "done").mkdirs()
            File(rustDl, "done/part").writeText("x")

            File(info, "active.json").writeText("x")
            File(info, "done.json").writeText("x")

            File(ytdlp, "active.frag").writeText("x")
            File(ytdlp, "done.frag").writeText("x")
            File(ytdlp, "other").writeText("x")

            val count = deleteExcept(listOf(staging, tmp, rustDl, info, ytdlp), setOf("active"))

            assertTrue(File(staging, "active/part").exists())
            assertTrue(File(tmp, "active/part").exists())
            assertTrue(File(rustDl, "active/part").exists())
            assertTrue(File(info, "active.json").exists())
            assertTrue(File(ytdlp, "active.frag").exists())
            assertFalse(File(staging, "done").exists())
            assertFalse(File(tmp, "done").exists())
            assertFalse(File(rustDl, "done").exists())
            assertFalse(File(info, "done.json").exists())
            assertFalse(File(ytdlp, "done.frag").exists())
            assertFalse(File(ytdlp, "other").exists())
            assertEquals(7, count)
        } finally {
            root.deleteRecursively()
        }
    }
}
