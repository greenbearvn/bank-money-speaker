package vn.bankmoneyspeaker.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.bankmoneyspeaker.R
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.speech.TextToSpeechManager
import vn.bankmoneyspeaker.ui.common.Format
import vn.bankmoneyspeaker.ui.common.SectionCard
import vn.bankmoneyspeaker.ui.common.StatusRow
import vn.bankmoneyspeaker.ui.common.SwitchRow
import vn.bankmoneyspeaker.ui.common.SystemSettings
import vn.bankmoneyspeaker.ui.theme.CreditColor
import vn.bankmoneyspeaker.ui.theme.DebitColor

@Composable
fun HomeScreen(vm: HomeViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ----- Trạng thái
        SectionCard(stringResource(R.string.home_status_title)) {
            SwitchRow(
                label = stringResource(R.string.home_speaker),
                checked = state.settings.speakerEnabled,
                supporting = stringResource(if (state.settings.speakerEnabled) R.string.home_speaker_on else R.string.home_speaker_off),
                onChange = vm::setSpeakerEnabled
            )
            StatusRow(
                stringResource(R.string.home_notification_permission),
                stringResource(if (state.permissions.notificationAccess) R.string.status_granted else R.string.status_not_granted),
                state.permissions.notificationAccess
            )
            StatusRow(
                stringResource(R.string.home_listener_connected),
                stringResource(if (state.listenerConnected) R.string.status_yes else R.string.status_no),
                state.listenerConnected
            )
            if (state.smsBuiltIn) {
                StatusRow(
                    stringResource(R.string.home_sms_permission),
                    stringResource(if (state.permissions.sms) R.string.status_granted else R.string.status_not_granted),
                    if (state.settings.smsSourceEnabled) state.permissions.sms else null
                )
            } else {
                StatusRow(stringResource(R.string.home_sms_permission), stringResource(R.string.home_sms_not_built), null)
            }
            StatusRow(
                stringResource(R.string.home_tts),
                Format.tts(state.ttsStatus),
                when (state.ttsStatus) {
                    TextToSpeechManager.Status.READY -> true
                    TextToSpeechManager.Status.INITIALIZING, TextToSpeechManager.Status.NOT_INITIALIZED -> null
                    else -> false
                }
            )
            StatusRow("Đang phát qua", state.output.label, if (state.output.isBluetooth) true else null)
            StatusRow(
                stringResource(R.string.home_battery),
                stringResource(if (state.permissions.ignoringBatteryOptimization) R.string.status_yes else R.string.status_no),
                if (state.permissions.ignoringBatteryOptimization) true else null
            )

            if (!state.permissions.notificationAccess) {
                Text(
                    stringResource(R.string.home_restricted_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (state.ttsStatus == TextToSpeechManager.Status.NO_ENGINE ||
                state.ttsStatus == TextToSpeechManager.Status.ERROR
            ) {
                Text(
                    stringResource(R.string.home_tts_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = vm::testSpeak) { Text(stringResource(R.string.home_test_sound)) }
                if (!state.permissions.notificationAccess) {
                    FilledTonalButton(onClick = { SystemSettings.openNotificationAccess(context) }) {
                        Text(stringResource(R.string.home_grant_notification))
                    }
                }
                if (state.ttsStatus == TextToSpeechManager.Status.LANGUAGE_MISSING_DATA ||
                    state.ttsStatus == TextToSpeechManager.Status.LANGUAGE_NOT_SUPPORTED
                ) {
                    FilledTonalButton(onClick = { TextToSpeechManager.openInstallVoiceData(context) }) {
                        Text(stringResource(R.string.home_install_voice))
                    }
                    OutlinedButton(onClick = vm::recheckTts) { Text(stringResource(R.string.home_recheck)) }
                }
                if (state.ttsStatus == TextToSpeechManager.Status.NO_ENGINE ||
                    state.ttsStatus == TextToSpeechManager.Status.ERROR
                ) {
                    FilledTonalButton(onClick = { TextToSpeechManager.openTtsSettings(context) }) {
                        Text(stringResource(R.string.settings_tts_settings))
                    }
                    OutlinedButton(onClick = vm::recheckTts) { Text(stringResource(R.string.home_recheck)) }
                }
                OutlinedButton(onClick = { SystemSettings.openAppDetails(context) }) {
                    Text(stringResource(R.string.home_open_app_settings))
                }
            }
        }

        // ----- Hôm nay
        SectionCard(stringResource(R.string.home_today_total)) {
            Text(
                Format.money(state.todayTotal),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = CreditColor
            )
            StatusRow(stringResource(R.string.home_today_count), state.todayCount.toString(), null)
        }

        // ----- Giao dịch gần nhất
        SectionCard(stringResource(R.string.home_latest)) {
            val latest = state.latest
            if (latest == null) {
                Text(stringResource(R.string.home_no_transaction), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val bankName = state.settings.banks.firstOrNull { it.id == latest.bankId }?.displayName ?: latest.bankId
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(bankName, fontWeight = FontWeight.Medium)
                    Text(
                        Format.signedMoney(latest.amount, latest.type),
                        fontWeight = FontWeight.Bold,
                        color = if (latest.type == TransactionType.DEBIT) DebitColor else CreditColor
                    )
                }
                Text(Format.dateTime(latest.receivedAt), style = MaterialTheme.typography.bodySmall)
                latest.description?.let { Text("ND: $it", style = MaterialTheme.typography.bodyMedium) }
                Text(Format.speech(latest.speech), style = MaterialTheme.typography.bodySmall)
            }
        }

        // ----- Ngân hàng
        SectionCard(stringResource(R.string.home_banks)) {
            val banks = state.settings.selectedBanks
            if (banks.isEmpty()) {
                Text(stringResource(R.string.home_no_bank), color = MaterialTheme.colorScheme.error)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    banks.forEach { b -> AssistChip(onClick = {}, label = { Text(b.displayName) }) }
                }
            }
        }

        // ----- Hoạt động nền
        SectionCard(stringResource(R.string.home_background_title)) {
            Text(stringResource(R.string.home_background_help), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { SystemSettings.openBatteryOptimization(context) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.home_battery_settings))
            }
        }
    }
}
