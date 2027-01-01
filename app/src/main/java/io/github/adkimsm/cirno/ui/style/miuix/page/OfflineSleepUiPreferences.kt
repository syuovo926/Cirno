package io.github.adkimsm.cirno.ui.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.adkimsm.cirno.GlobalVars
import io.github.adkimsm.cirno.configs.settings.GlobalSettings
import io.github.adkimsm.cirno.configs.settings.OfflineSleepConfigPatch
import io.github.adkimsm.cirno.configs.settings.OfflineSleepWhitelist
import io.github.adkimsm.cirno.services.OfflineSleepRoles
import io.github.adkimsm.cirno.ui.core.utils.AppListRepository
import io.github.adkimsm.cirno.ui.core.utils.RootConfigRepository
import io.github.adkimsm.cirno.ui.core.utils.RootConfigSaveScope

internal data class OfflineSleepUiSettings(
    val available: Boolean,
    val enabled: Boolean,
    val entryDelay: Int,
    val disableBluetooth: Boolean,
    val whitelist: OfflineSleepWhitelist,
    val automaticallyExempt: Set<String>,
)

@Composable
internal fun rememberOfflineSleepSettings(userId: Int? = null): OfflineSleepUiSettings {
    val revision by AppListRepository.configRevision.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val settings = GlobalVars.globalSettings
    val automaticallyExempt = remember(context, revision, userId) {
        if (userId == null) emptySet() else OfflineSleepRoles.knownProtectedPackages(context, userId)
    }
    return remember(settings, revision, OfflineSleepUiPreferences.revision, automaticallyExempt) {
        val value = settings ?: GlobalSettings()
        OfflineSleepUiSettings(
            available = RootConfigRepository.isLoaded(),
            enabled = value.offlineSleepEnabled,
            entryDelay = value.offlineSleepDelay,
            disableBluetooth = value.offlineSleepDisableBluetooth,
            whitelist = OfflineSleepWhitelist.parse(value.offlineSleepWhitelist),
            automaticallyExempt = automaticallyExempt,
        )
    }
}

/** Commit only the edited disk key, then publish it to the UI. */
internal object OfflineSleepUiPreferences {
    var saving by mutableStateOf(false)
        private set
    var revision by mutableIntStateOf(0)
        private set

    fun <T : Any> save(
        field: OfflineSleepConfigPatch.Field,
        errorText: String,
        value: T,
        read: (GlobalSettings) -> T,
        write: (GlobalSettings, T) -> Unit,
    ) {
        val settings = GlobalVars.globalSettings ?: return
        if (saving || !RootConfigRepository.isLoaded() || read(settings) == value) return

        saving = true
        RootConfigSaveScope.saveOfflineSleepSettingAndThen(
            field = field,
            value = value,
            defaultError = errorText,
            onSuccess = {
                if (GlobalVars.globalSettings === settings) write(settings, value)
                revision++
                saving = false
            },
            onFailed = {
                revision++
                saving = false
            },
        )
    }

    fun setExempt(packageName: String, userId: Int, exempt: Boolean, errorText: String) {
        val value = OfflineSleepWhitelist.setExempt(GlobalVars.globalSettings?.offlineSleepWhitelist, packageName, userId, exempt)
        save(OfflineSleepConfigPatch.Field.WHITELIST, errorText, value, { it.offlineSleepWhitelist }) { settings, entries ->
            settings.offlineSleepWhitelist = entries
        }
    }
}
