package com.hiki.vpn.data.legacy

import android.content.Context
import java.io.File

/**
 * Доступ к устаревшему файлу filesDir/test_profile.json (этап 0).
 * Используется только для миграции в Room; после миграции создаётся резервная копия.
 */
class ProfileStore(private val context: Context) {

    val profileFile: File get() = File(context.filesDir, FILE_NAME)

    val backupFile: File get() = File(context.filesDir, "$FILE_NAME.legacy-backup")

    fun exists(): Boolean = profileFile.exists()

    fun load(): TestProfile? {
        if (!profileFile.exists()) return null
        return runCatching { TestProfile.fromJson(profileFile.readText()) }.getOrNull()
    }

    companion object {
        const val FILE_NAME = "test_profile.json"
    }
}
