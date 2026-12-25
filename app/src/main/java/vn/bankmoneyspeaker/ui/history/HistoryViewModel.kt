package vn.bankmoneyspeaker.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.data.db.TransactionEntity
import vn.bankmoneyspeaker.parser.BankCatalog
import vn.bankmoneyspeaker.parser.BankConfig
import vn.bankmoneyspeaker.speech.SpeechTextBuilder

data class HistoryUiState(
    val filter: HistoryFilter = HistoryFilter(),
    /** Transactions matching [filter], newest first. */
    val items: List<TransactionEntity> = emptyList(),
    /** [items] by local day, newest day first. */
    val days: List<DayGroup> = emptyList(),
    val overview: Overview = Overview(0, 0, 0),
    /** Banks offered by the bank filter: watched banks + banks found in the history. */
    val banks: List<BankConfig> = emptyList(),
    val speakerOn: Boolean = true,
    val loaded: Boolean = false
) {
    fun bankName(id: String): String = banks.firstOrNull { it.id == id }?.displayName ?: BankCatalog.displayName(id)
}

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as BankMoneySpeakerApp).container
    private val zone: ZoneId get() = ZoneId.systemDefault()
    val filter = MutableStateFlow(HistoryFilter())

    private val inRange = filter.flatMapLatest { f ->
        val r = f.range(LocalDate.now(zone), zone)
        container.transactionRepository.observe(r.first, r.last, null)
    }

    /** Everything, for the search screen and for the bank list. */
    val all: StateFlow<List<TransactionEntity>> = container.transactionRepository.observe(0L, Long.MAX_VALUE, null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val state: StateFlow<HistoryUiState> = combine(inRange, container.settingsRepository.settings, filter, all) { list, settings, f, everything ->
        val shown = HistoryFilters.apply(list, f)
        val usedIds = everything.map { it.bankId }.toSet()
        val banks = (settings.selectedBanks + settings.banks.filter { it.id in usedIds }).distinctBy { it.id }
        HistoryUiState(
            filter = f, items = shown, days = HistoryGrouping.byDay(shown, zone), overview = HistoryText.overview(shown),
            banks = banks, speakerOn = settings.speakerEnabled, loaded = true
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun setFilter(f: HistoryFilter) { filter.value = f }
    fun setQuick(q: QuickFilter) { filter.value = filter.value.withQuick(q) }
    fun setDate(p: DatePreset, from: LocalDate? = null, to: LocalDate? = null) {
        filter.value = filter.value.copy(date = p, customFrom = from, customTo = to)
    }
    fun setBank(id: String?) { filter.value = filter.value.copy(bankId = id) }

    /** "Phát lại thông báo": reads the transaction again with the current voice settings. */
    fun replay(t: TransactionEntity) {
        val s = container.settingsSnapshot.value ?: return
        val bank = s.banks.firstOrNull { it.id == t.bankId }?.spokenName ?: BankCatalog.displayName(t.bankId)
        container.tts.setSpeechRate(s.speechRate)
        container.tts.setVolume(s.volume)
        container.tts.preview(SpeechTextBuilder.build(t.amount, t.type, bank, t.description, s.speechOptions.copy(readBankName = true)))
    }
}
