package com.hiki.vpn.data

import android.content.Context
import java.io.File

class ProfileStore(private val context: Context) {

    val profileFile: File get() = File(context.filesDir, FILE_NAME)

    fun exists(): Boolean = profileFile.exists()

    fun load(): TestProfile? {
        if (!profileFile.exists()) return null
        return runCatching { TestProfile.fromJson(profileFile.readText()) }.getOrNull()
    }

    fun loadOrTemplate(): TestProfile =
        load() ?: TestProfile.TEMPLATE.also { save(it) }

    fun save(profile: TestProfile) {
        profileFile.parentFile?.mkdirs()
        profileFile.writeText(profile.toJson())
    }

    fun saveRaw(json: String): Result<Unit> = runCatching {
        TestProfile.fromJson(json) // validate
        profileFile.writeText(json)
    }

    fun rawText(): String = if (profileFile.exists()) profileFile.readText() else TestProfile.TEMPLATE.toJson()

    companion object {
        const val FILE_NAME = "test_profile.json"
    }
}
