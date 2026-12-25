package vn.bankmoneyspeaker.ui.test

import vn.bankmoneyspeaker.BuildConfig
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.domain.ProcessOutcome
import vn.bankmoneyspeaker.domain.SimulatedTransaction
import vn.bankmoneyspeaker.ui.common.Format

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.dedup.DedupDecision
import vn.bankmoneyspeaker.dedup.DedupRecord
import vn.bankmoneyspeaker.parser.BankCatalog
import vn.bankmoneyspeaker.parser.BankParserRegistry
import vn.bankmoneyspeaker.parser.ParseResult
import vn.bankmoneyspeaker.speech.MoneyToVietnameseWords
import vn.bankmoneyspeaker.speech.SpeechTextBuilder

data class TestUiState(
    val title: String = "",
    val text: String = "+500.000 VND\nND: Thanh toan don hang 123",
    val bankId: String? = null,
    val source: TransactionSource = TransactionSource.NOTIFICATION,
    val result: ParseResult? = null,
    val amountWords: String? = null,
    val dedup: DedupDecision? = null,
    val speechText: String? = null,
    /** Result of the last "Giả lập giao dịch". */
    val simMessage: String? = null
)

/**
 * Màn hình kiểm thử: phân tích + đánh giá trùng (chỉ ĐỌC dữ liệu lịch sử) + phát thử.
 * KHÔNG ghi vào database -> không được ghi nhận là giao dịch thật.
 */
class TestViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as BankMoneySpeakerApp).container

    private val _state = MutableStateFlow(TestUiState())
    val state: StateFlow<TestUiState> = _state.asStateFlow()

    val settings: StateFlow<AppSettings?> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setTitle(v: String) = _state.update { it.copy(title = v) }
    fun setText(v: String) = _state.update { it.copy(text = v) }
    fun setBank(id: String) = _state.update { it.copy(bankId = id) }
    fun setSource(v: TransactionSource) = _state.update { it.copy(source = v) }

    /** Debug only: sends a fake bank notification through the real pipeline, so it lands in History. */
    fun simulate(type: TransactionType, amount: Long, description: String?) {
        viewModelScope.launch {
            val s = container.settingsRepository.current()
            val bank = s.banks.firstOrNull { it.id == _state.value.bankId } ?: s.selectedBanks.firstOrNull() ?: s.banks.firstOrNull()
            val msg = bank?.let { SimulatedTransaction.message(it, type, amount, description, System.currentTimeMillis()) }
            val text = when {
                !BuildConfig.DEBUG -> "Chỉ có ở bản debug"
                msg == null -> "Ngân hàng này không có app để giả lập thông báo"
                else -> when (val out = container.processor.process(msg)) {
                    is ProcessOutcome.Saved -> "Đã ghi vào Lịch sử: ${Format.signedMoney(out.entity.amount, out.entity.type)} · ${bank.displayName}" +
                        (if (out.decision.status != vn.bankmoneyspeaker.core.DuplicateStatus.UNIQUE) " (${Format.duplicate(out.decision.status)})" else "") +
                        (if (!out.spoken) " · không đọc loa (${Format.speech(out.entity.speech)})" else "")
                    is ProcessOutcome.Ignored -> "Không ghi: ${out.reason}"
                }
            }
            _state.update { it.copy(simMessage = text) }
        }
    }

    fun seedSuggestionDemo() {
        viewModelScope.launch {
            val text = runCatching { container.cashFlowRepository.seedSuggestionDemo() }
                .fold({ "Đã tạo $it giao dịch mẫu (5 đang chờ phân loại). Vào Bán hàng › Thu chi để xem \"Gợi ý phân loại\"." },
                    { "Lỗi: ${it.message}" })
            _state.update { it.copy(simMessage = text) }
        }
    }

    fun seedExpenseDemo() {
        viewModelScope.launch {
            val text = runCatching { container.cashFlowRepository.seedExpenseDemo() }
                .fold({ "Đã tạo $it giao dịch chi phí mẫu. Xem ở Bán hàng › Báo cáo › Chi phí kinh doanh." }, { "Lỗi: ${it.message}" })
            _state.update { it.copy(simMessage = text) }
        }
    }

    fun seedPersonalDemo() {
        viewModelScope.launch {
            val text = runCatching { container.cashFlowRepository.seedPersonalDemo() }
                .fold({ "Đã tạo $it giao dịch chi tiêu cá nhân mẫu. Xem ở Bán hàng › Báo cáo › Chi tiêu cá nhân." }, { "Lỗi: ${it.message}" })
            _state.update { it.copy(simMessage = text) }
        }
    }

    fun seedSupplierDemo() {
        viewModelScope.launch {
            val text = runCatching { container.cashFlowRepository.seedSupplierDemo() }
                .fold({ "Đã tạo 7 nhà cung cấp mẫu và $it giao dịch nhập hàng. Xem ở Bán hàng › Báo cáo › Nhập hàng theo nhà cung cấp." },
                    { "Lỗi: ${it.message}" })
            _state.update { it.copy(simMessage = text) }
        }
    }

    fun deleteSimulated() {
        viewModelScope.launch {
            val n = container.transactionRepository.deleteSimulated()
            val s = container.cashFlowRepository.deleteDemoSuppliers()
            _state.update { it.copy(simMessage = "Đã xoá $n giao dịch giả lập" + if (s > 0) " và $s nhà cung cấp mẫu" else "") }
        }
    }

    fun runTest() {
        viewModelScope.launch {
            val s = container.settingsRepository.current()
            val st = _state.value
            val bank = s.banks.firstOrNull { it.id == st.bankId }
                ?: s.selectedBanks.firstOrNull()
                ?: s.banks.firstOrNull()
                ?: BankCatalog.defaults.first()

            val parser = BankParserRegistry.create(bank)
            val result = parser.parse(st.title.ifBlank { null }, st.text, st.source)

            val amount = result.amount
            val decision = if (amount != null && amount > 0) {
                container.transactionRepository.evaluateOnly(
                    DedupRecord(
                        bankId = bank.id,
                        source = st.source,
                        transactionId = result.transactionId,
                        accountMasked = result.accountMasked,
                        amount = amount,
                        type = result.type,
                        description = result.description,
                        balance = result.balance,
                        receivedAt = System.currentTimeMillis(),
                        transactionTime = result.transactionTime
                    ),
                    s.duplicateWindowMillis
                )
            } else null

            val speech = if (result.isSpeakable && amount != null) {
                SpeechTextBuilder.build(amount, result.type, bank.spokenName, result.description, s.speechOptions)
            } else null

            _state.update {
                it.copy(
                    bankId = bank.id,
                    result = result,
                    amountWords = amount?.let(MoneyToVietnameseWords::convert),
                    dedup = decision,
                    speechText = speech
                )
            }
            if (speech != null) {
                container.tts.setSpeechRate(s.speechRate)
                container.tts.setVolume(s.volume)
                container.tts.preview(speech)
            }
        }
    }

    companion object {
        val SAMPLES = listOf(
            "+500.000 VND\nND: Thanh toan don hang 123",
            "TK 0011xxx123 +1,500,000VND luc 19-12-2026 10:30:00. SD 2,000,000VND. Ref FT24353123456. ND: Nguyen Van A chuyen tien",
            "Ghi có 500.000 VND vào TK ****6789. Số dư: 12.000.000 VND. ND: tra tien hang",
            "Nhận được 10.000.000 đồng từ NGUYEN VAN B",
            "So tien: +500000 VND\nSo du: 2,000,000 VND\nND: Thanh toan don hang 123",
            "TK 1234567890 -200,000 VND. SD: 1,800,000 VND. ND: chuyen tien dien",
            "Ma OTP cua ban la 123456. Khong chia se ma nay cho bat ky ai.",
            "So du: 2,000,000 VND"
        )
    }
}
