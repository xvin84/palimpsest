package dev.xvin.palimpsest.core

import dev.xvin.palimpsest.core.audio.Mp4TagWriteGuard
import dev.xvin.palimpsest.core.audio.Mp4TagWriteGuard.Layout.*
import dev.xvin.palimpsest.core.audio.Mp4TagWriteBlocked
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataOutputStream
import java.io.File

class Mp4TagWriteGuardTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun findsTopLevelFragmentAfterExtendedBox() {
        val file = boxes {
            header(1, "free"); writeLong(32); write(ByteArray(16))
            header(8, "moof")
        }
        assertEquals(FRAGMENTED, Mp4TagWriteGuard.inspect(file))
        val error = assertThrows(Mp4TagWriteBlocked::class.java) { Mp4TagWriteGuard.requireSafe(file) }
        assertEquals(FRAGMENTED, error.layout)
    }

    @Test fun doesNotMistakeMediaPayloadForAFragment() {
        val file = boxes {
            header(8, "moov")
            header(0, "mdat"); header(8, "moof")
        }
        assertEquals(PLAIN, Mp4TagWriteGuard.inspect(file))
        Mp4TagWriteGuard.requireSafe(file)
    }

    @Test fun rejectsInvalidOrTruncatedBoxSizes() {
        val damaged: List<DataOutputStream.() -> Unit> = listOf(
            { header(1, "free"); writeInt(0) },
            { header(1, "free"); writeLong(-1L) },
            { header(1, "free"); writeLong(Long.MAX_VALUE) },
            { header(1, "free"); writeLong(8) },
            { header(0x80000000.toInt(), "free") },
            { header(4, "moof") },
            { header(8, "uuid") },
            { write(0) },
        )
        for (box in damaged) {
            val file = boxes { header(8, "moov"); header(8, "mdat"); box() }
            assertEquals(UNVERIFIED, Mp4TagWriteGuard.inspect(file))
            val error = assertThrows(Mp4TagWriteBlocked::class.java) { Mp4TagWriteGuard.requireSafe(file) }
            assertEquals(UNVERIFIED, error.layout)
        }
    }

    @Test fun absentFileIsUnverifiedButOtherTagWritersAreNotRestricted() {
        val file = File(folder.root, "missing.MP4")
        assertEquals(UNVERIFIED, Mp4TagWriteGuard.inspect(file))
        assertThrows(Mp4TagWriteBlocked::class.java) { Mp4TagWriteGuard.requireSafe(file) }
        Mp4TagWriteGuard.requireSafe(File(folder.root, "other.flac"))
    }

    private fun boxes(write: DataOutputStream.() -> Unit): File = File(folder.root, "test.M4A").apply {
        DataOutputStream(outputStream()).use(write)
    }

    private fun DataOutputStream.header(size: Int, type: String) {
        writeInt(size)
        writeBytes(type)
    }
}
