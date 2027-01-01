package io.github.adkimsm.cirno.ui.page

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import io.github.adkimsm.cirno.R
import io.github.adkimsm.cirno.configs.settings.GlobalSettings
import io.github.adkimsm.cirno.configs.settings.OfflineSleepConfigPatch
import io.github.adkimsm.cirno.ui.style.material.component.MaterialSegmentedScope
import io.github.adkimsm.cirno.ui.style.material.component.MaterialSliderItem
import io.github.adkimsm.cirno.ui.style.material.component.MaterialSwitchItem
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference

private const val MAX_MINUTES = GlobalSettings.MAX_OFFLINE_SLEEP_DELAY_MINUTES
private const val SLIDER_STEPS = MAX_MINUTES - 1

@Composable
internal fun OfflineSleepSettings() {
    OfflineSleepSettingsContent(
        switchRow = { title, summary, checked, enabled, change ->
            SwitchPreference(
                title = title, summary = summary, checked = checked, enabled = enabled, onCheckedChange = change,
            )
        },
        delayRow = { title, valueText, value, enabled, change, finish ->
            Text(text = "$title | $valueText", modifier = Modifier.padding(17.dp))
            Slider(
                value = value,
                enabled = enabled,
                onValueChange = change,
                onValueChangeFinished = finish,
                valueRange = 0f..MAX_MINUTES.toFloat(),
                steps = SLIDER_STEPS,
                modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp),
            )
        },
    )
}

@Composable
internal fun MaterialSegmentedScope.MaterialOfflineSleepSettings() {
    OfflineSleepSettingsContent(
        switchRow = { title, summary, checked, enabled, change ->
            MaterialSwitchItem(
                icon = Icons.Outlined.Security,
                title = title, summary = summary, checked = checked, enabled = enabled, onCheckedChange = change,
            )
        },
        delayRow = { title, valueText, value, enabled, change, finish ->
            MaterialSliderItem(
                icon = Icons.Outlined.Timer,
                title = title,
                valueText = valueText,
                value = value,
                valueRange = 0f..MAX_MINUTES.toFloat(),
                steps = SLIDER_STEPS,
                enabled = enabled,
                onValueChange = change,
                onValueFinished = finish,
            )
        },
    )
}

@Composable
private fun OfflineSleepSettingsContent(
    switchRow: @Composable (String, String?, Boolean, Boolean, (Boolean) -> Unit) -> Unit,
    delayRow: @Composable (String, String, Float, Boolean, (Float) -> Unit, () -> Unit) -> Unit,
) {
    val settings = rememberOfflineSleepSettings()
    val editable = settings.available && !OfflineSleepUiPreferences.saving
    val saveError = stringResource(R.string.deep_sleep_save_failed)
    var minutes by remember(settings.entryDelay, OfflineSleepUiPreferences.revision) {
        mutableFloatStateOf((GlobalSettings.normalizeOfflineSleepDelay(settings.entryDelay) / 60).toFloat())
    }
    switchRow(
        stringResource(R.string.deep_sleep_title),
        stringResource(R.string.deep_sleep_summary),
        settings.enabled,
        editable,
    ) { enabled ->
        OfflineSleepUiPreferences.save(OfflineSleepConfigPatch.Field.ENABLED, saveError, enabled, { it.offlineSleepEnabled }) { config, value ->
            config.offlineSleepEnabled = value
        }
    }
    switchRow(
        stringResource(R.string.deep_sleep_disable_bluetooth),
        null,
        settings.disableBluetooth,
        editable && settings.enabled,
    ) { disabledInSleep ->
        OfflineSleepUiPreferences.save(OfflineSleepConfigPatch.Field.DISABLE_BLUETOOTH, saveError, disabledInSleep, { it.offlineSleepDisableBluetooth }) { config, value ->
            config.offlineSleepDisableBluetooth = value
        }
    }
    delayRow(
        stringResource(R.string.deep_sleep_entry_delay),
        stringResource(R.string.deep_sleep_minutes, minutes.roundToInt()),
        minutes,
        editable,
        { minutes = it.roundToInt().coerceIn(0, MAX_MINUTES).toFloat() },
    ) {
        OfflineSleepUiPreferences.save(OfflineSleepConfigPatch.Field.DELAY_SECONDS, saveError, minutes.roundToInt() * 60, { it.offlineSleepDelay }) { config, delay ->
            config.offlineSleepDelay = delay
        }
    }
}

@Composable
internal fun OfflineSleepWhitelistToggle(appName: String, packageName: String, userId: Int) {
    OfflineSleepWhitelistRow(appName, packageName, userId) { title, summary, checked, enabled, label, change ->
        SwitchPreference(
            title = title,
            summary = summary,
            checked = checked,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label },
            onCheckedChange = change,
        )
    }
}

@Composable
internal fun MaterialSegmentedScope.MaterialOfflineSleepWhitelistToggle(
    appName: String,
    packageName: String,
    userId: Int,
) {
    OfflineSleepWhitelistRow(appName, packageName, userId) { title, summary, checked, enabled, label, change ->
        MaterialSwitchItem(
            icon = Icons.Outlined.Security,
            title = title,
            summary = summary,
            checked = checked,
            enabled = enabled,
            accessibilityLabel = label,
            onCheckedChange = change,
        )
    }
}

@Composable
private fun OfflineSleepWhitelistRow(
    appName: String,
    packageName: String,
    userId: Int,
    row: @Composable (String, String?, Boolean, Boolean, String, (Boolean) -> Unit) -> Unit,
) {
    val settings = rememberOfflineSleepSettings(userId)
    val protected = packageName in settings.automaticallyExempt
    val saveError = stringResource(R.string.deep_sleep_whitelist_save_failed)
    row(
        stringResource(R.string.deep_sleep_whitelist),
        if (protected) stringResource(R.string.deep_sleep_builtin_exempt) else null,
        protected || settings.whitelist.contains(packageName, userId),
        settings.available && !protected && !OfflineSleepUiPreferences.saving,
        stringResource(R.string.deep_sleep_app_exemption_a11y, appName),
    ) { OfflineSleepUiPreferences.setExempt(packageName, userId, it, saveError) }
}
