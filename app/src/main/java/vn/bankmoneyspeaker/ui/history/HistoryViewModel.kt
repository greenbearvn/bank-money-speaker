package vn.bankmoneyspeaker.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.data.db.TransactionEntity
import vn.bankmoneyspeaker.parser.BankConfig
import vn.bankmoneyspeaker.ui.common.DayRange

data class HistoryUiState(
    val items: List<TransactionEntity> = emptyList(),
    /** [items] gom theo ngày (giờ địa phương), ngày mới nhất trước. */
    val days: List<DayGroup> = emptyList(),
    val banks: List<BankConfig> = emptyList(),
    /** Ngày lọc (đầu ngày, giờ địa phương) hoặc null = tất cả. */
    val dayStart: Long? = null,
    val bankId: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as BankMoneySpeakerApp).container
    private val dayFilter = MutableStateFlow<Long?>(null)
    private val bankFilter = MutableStateFlow<String?>(null)

    private val items = combine(dayFilter, bankFilter) { d, b -> d to b }
        .flatMapLatest { (day, bank) ->
            val from = day ?: 0L
            val to = day?.let { DayRange.endOfDay(it) } ?: Long.MAX_VALUE
            container.transactionRepository.observe(from, to, bank)
        }

    val state: StateFlow<HistoryUiState> = combine(
        items, container.settingsRepository.settings, dayFilter, bankFilter
    ) { list, settings, day, bank ->
        HistoryUiState(
            items = list, days = HistoryGrouping.byDay(list, java.time.ZoneId.systemDefault()),
            banks = settings.banks, dayStart = day, bankId = bank
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    /** [utcMillis] từ DatePicker (00:00 UTC của ngày được chọn). */
    fun setDayFromPicker(utcMillis: Long?) {
        dayFilter.value = utcMillis?.let { utc ->
            val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
            java.util.Calendar.getInstance().apply {
                clear()
                set(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH))
            }.timeInMillis
        }
    }

    fun setBank(bankId: String?) { bankFilter.value = bankId }

    fun clearFilters() {
        dayFilter.value = null
        bankFilter.value = null
    }
}
