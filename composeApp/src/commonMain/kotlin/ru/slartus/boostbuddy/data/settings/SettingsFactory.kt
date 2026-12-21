package ru.slartus.boostbuddy.data.settings

import com.russhwolf.settings.ObservableSettings
import ru.slartus.boostbuddy.utils.PlatformConfiguration

internal expect class SettingsFactory(platformConfiguration: PlatformConfiguration) {
    fun createDefault(): ObservableSettings
    fun createAuth(): ObservableSettings?

    /** Watch history; kept out of backups on Android (see backup_rules / data_extraction_rules). */
    fun createHistory(): ObservableSettings
}