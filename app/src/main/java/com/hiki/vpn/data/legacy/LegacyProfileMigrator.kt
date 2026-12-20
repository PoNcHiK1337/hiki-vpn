package com.hiki.vpn.data.legacy

import android.util.Log
import com.hiki.vpn.domain.repository.ServerRepository

/**
 * Совместимая миграция прототипа этапа 0:
 * filesDir/test_profile.json -> шифрованный профиль в Room.
 *
 * Правила безопасности:
 *  - миграция выполняется только если файл существует, заполнен и база серверов пуста;
 *  - исходный файл не удаляется, а переименовывается в test_profile.json.legacy-backup;
 *  - при любой ошибке файл остаётся на месте, данные не теряются.
 */
class LegacyProfileMigrator(
    private val profileStore: ProfileStore,
    private val serverRepository: ServerRepository,
) {

    suspend fun migrateIfNeeded(): Boolean {
        if (!profileStore.exists()) return false
        if (!serverRepository.isEmpty()) return false

        val legacy = profileStore.load()
        if (legacy == null) {
            Log.w(TAG, "Устаревший профиль не разобран — файл оставлен без изменений")
            return false
        }
        if (!legacy.isFilled) {
            Log.i(TAG, "Устаревший профиль не заполнен — миграция пропущена")
            return false
        }

        val profile = LegacyProfileMapper.toServerProfile(legacy)
        if (profile == null) {
            Log.i(TAG, "Устаревший профиль неполный — миграция пропущена")
            return false
        }

        val newId = serverRepository.save(profile)
        serverRepository.setActive(newId)

        val source = profileStore.profileFile
        val backup = profileStore.backupFile
        if (backup.exists()) backup.delete()
        if (source.renameTo(backup)) {
            Log.i(TAG, "Профиль этапа 0 перенесён в Room (id=$newId), резервная копия: ${backup.name}")
        } else {
            Log.w(TAG, "Профиль перенесён в Room (id=$newId), но переименовать исходный файл не удалось")
        }
        return true
    }

    companion object {
        private const val TAG = "HikiLegacyMigration"
    }
}
