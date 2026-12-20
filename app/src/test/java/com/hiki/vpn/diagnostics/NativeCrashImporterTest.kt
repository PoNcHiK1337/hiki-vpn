package com.hiki.vpn.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class NativeCrashImporterTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun returnsNullWhenNoCrashReportExists() {
        assertNull(NativeCrashImporter.findLatestCrashReport(filesDir()))
    }

    @Test
    fun prefersPendingCrashReportOverOlderArchive() {
        val filesDir = filesDir()
        val working = File(filesDir, "working").apply { mkdirs() }
        val archived = File(working, "crash_reports/report-1/go.log").apply {
            parentFile?.mkdirs()
            writeText("old panic")
            setLastModified(1_000L)
        }
        val pending = File(working, "CrashReport-HIKI VPN.log").apply {
            writeText("fresh panic: netip.ParsePrefix")
            setLastModified(2_000L)
        }
        // В архиве рядом лежит configuration.json с потенциальными секретами —
        // импортёр не должен выбирать его вместо go.log.
        File(archived.parentFile, "configuration.json").apply {
            writeText("{\"uuid\":\"secret\"}")
            setLastModified(3_000L)
        }

        val found = NativeCrashImporter.findLatestCrashReport(filesDir)

        assertNotNull(found)
        assertEquals(pending.canonicalPath, found!!.file.canonicalPath)
        assertEquals("fresh panic: netip.ParsePrefix", found.file.readText())
    }

    @Test
    fun findsLatestArchivedGoLogWhenPendingWasTruncatedBySetup() {
        val filesDir = filesDir()
        val working = File(filesDir, "working").apply { mkdirs() }
        val older = File(working, "crash_reports/1/go.log").apply {
            parentFile?.mkdirs()
            writeText("older")
            setLastModified(1_000L)
        }
        val newer = File(working, "crash_reports/2/go.log").apply {
            parentFile?.mkdirs()
            writeText("newer")
            setLastModified(5_000L)
        }
        File(working, "CrashReport-HIKI VPN.log").apply {
            writeText("")
        }

        val found = NativeCrashImporter.findLatestCrashReport(filesDir)

        assertNotNull(found)
        assertEquals(newer.canonicalPath, found!!.file.canonicalPath)
        assertEquals("newer", found.file.readText())
        assertNotNull(older)
    }

    @Test
    fun ignoresEmptyPendingReportAndUnrelatedFiles() {
        val filesDir = filesDir()
        val working = File(filesDir, "working").apply { mkdirs() }
        File(working, "CrashReport-HIKI VPN.log").apply { writeText("") }
        File(working, "notes.txt").writeText("not a crash report")

        assertNull(NativeCrashImporter.findLatestCrashReport(filesDir))
    }

    private fun filesDir(): File = temp.newFolder("app-files")
}
