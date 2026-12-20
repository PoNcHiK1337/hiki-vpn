package com.hiki.vpn.diagnostics

import java.io.File

/**
 * Поиск последнего отчёта о нативном сбое libbox.
 *
 * libbox пишет panic/SIGABRT в files/working/CrashReport-HIKI VPN.log,
 * а при следующем запуске переносит его в files/working/crash_reports/.../go.log.
 * Файл configuration.json рядом с отчётом не читаем: в нём могут быть секреты.
 */
internal object NativeCrashImporter {

    data class FoundCrash(
        val file: File,
        val modifiedAt: Long,
        val size: Long,
    )

    fun findLatestCrashReport(filesDir: File): FoundCrash? {
        val workingDir = File(filesDir, "working")
        val candidates = ArrayList<File>()

        val pending = File(workingDir, "CrashReport-HIKI VPN.log")
        if (pending.isFile && pending.length() > 0) {
            candidates.add(pending)
        }

        val archivedDir = File(workingDir, "crash_reports")
        if (archivedDir.isDirectory) {
            archivedDir.walkTopDown()
                .filter { it.isFile && it.name == "go.log" && it.length() > 0 }
                .forEach { candidates.add(it) }
        }

        val latest = candidates.maxByOrNull { it.lastModified() } ?: return null
        return FoundCrash(
            file = latest,
            modifiedAt = latest.lastModified(),
            size = latest.length(),
        )
    }
}
