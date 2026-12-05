package dev.xvin.palimpsest.data.library

import dev.xvin.palimpsest.core.audio.Mp4TagWriteBlocked
import dev.xvin.palimpsest.core.audio.Mp4TagWriteGuard.Layout.FRAGMENTED
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataOutputStream

class TagIOFragmentTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun explicitEditReportsFragmentBeforeInvokingTagWriter() {
        val file = folder.newFile("fragment.m4a")
        DataOutputStream(file.outputStream()).use { it.writeInt(8); it.writeBytes("moof") }
        val original = file.readBytes()
        val failure = assertThrows(Mp4TagWriteBlocked::class.java) { TagIO.write(file, TagEdit(title = "New title")) }
        assertEquals(FRAGMENTED, failure.layout)
        assertArrayEquals(original, file.readBytes())
    }
}
