package vn.bankmoneyspeaker.ui.qr

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.data.db.QrHistoryEntity
import vn.bankmoneyspeaker.qr.AccountBook
import vn.bankmoneyspeaker.qr.AccountEntry
import vn.bankmoneyspeaker.qr.QrValidation
import vn.bankmoneyspeaker.qr.VietQr
import vn.bankmoneyspeaker.qr.VietQrBank
import vn.bankmoneyspeaker.qr.VietQrBanks

data class QrForm(
    val bank: VietQrBank? = null,
    val account: String = "",
    val name: String = "",
    /** Mặc định KHÔNG nhập số tiền (QR tĩnh, người chuyển tự nhập). */
    val withAmount: Boolean = false,
    val amount: String = "",
    val description: String = "",
    val errors: Map<QrValidation.Field, String> = emptyMap(),
    /** Đang sửa QR có id này (null = tạo mới). */
    val editingId: Long? = null
) {
    val normalizedDescription: String get() = VietQr.normalizeDescription(description)
    val parsedAmount: Long? get() = if (!withAmount) null else VietQr.parseAmount(amount)?.takeIf { it > 0 }
    /** Số tiền thực sự đưa vào kiểm tra: tắt tuỳ chọn -> bỏ qua ô số tiền. */
    val effectiveAmount: String? get() = if (withAmount) amount else null
}

/** ViewModel dùng chung cho cả menu QR (form, chọn ngân hàng, lịch sử, yêu thích). */
class QrViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = (application as BankMoneySpeakerApp).container.qrRepository

    private val _form = MutableStateFlow(QrForm())
    val form: StateFlow<QrForm> = _form.asStateFlow()

    private val _banks = MutableStateFlow<List<VietQrBank>>(emptyList())
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    val filteredBanks: StateFlow<List<VietQrBank>> = combine(_banks, _query) { b, q -> VietQrBanks.search(b, q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<QrHistoryEntity>> =
        repo.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _bookQuery = MutableStateFlow("")
    val bookQuery: StateFlow<String> = _bookQuery.asStateFlow()
    fun setBookQuery(q: String) { _bookQuery.value = q }

    /** Sổ tài khoản (tự gom từ lịch sử), có tìm kiếm. */
    val accountBook: StateFlow<List<AccountEntry>> = combine(repo.history, _bookQuery) { h, q -> AccountBook.search(AccountBook.build(h), q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Tạo QR thành công -> id bản ghi lịch sử để mở màn chi tiết. */
    private val _created = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val created: SharedFlow<Long> = _created

    init {
        viewModelScope.launch { _banks.value = repo.banks() }
    }

    fun observe(id: Long) = repo.observe(id)

    fun setQuery(q: String) { _query.value = q }
    fun selectBank(b: VietQrBank) = _form.update { it.copy(bank = b, errors = it.errors - QrValidation.Field.BANK) }
    fun setAccount(v: String) = _form.update { it.copy(account = v, errors = it.errors - QrValidation.Field.ACCOUNT) }
    fun setName(v: String) = _form.update { it.copy(name = v, errors = it.errors - QrValidation.Field.NAME) }
    fun setWithAmount(v: Boolean) = _form.update { it.copy(withAmount = v, errors = it.errors - QrValidation.Field.AMOUNT) }
    fun setAmount(v: String) = _form.update {
        it.copy(amount = v.filter { c -> c.isDigit() }.take(13), errors = it.errors - QrValidation.Field.AMOUNT)
    }
    fun setDescription(v: String) = _form.update { it.copy(description = v, errors = it.errors - QrValidation.Field.DESCRIPTION) }
    fun clearForm() { _form.value = QrForm() }

    /** Điền form từ một bản ghi cũ (tạo QR mới từ dữ liệu cũ / tài khoản yêu thích). */
    /** Sửa QR đã tạo: điền sẵn toàn bộ thông tin, lưu sẽ cập nhật đúng bản ghi đó. */
    fun startEdit(item: QrHistoryEntity) = fillFrom(item, keepAmountAndDescription = true, editingId = item.id)

    fun fillFrom(item: QrHistoryEntity, keepAmountAndDescription: Boolean = true, editingId: Long? = null) {
        viewModelScope.launch {
            val bank = repo.bankByBin(item.bankBin)
            _form.value = QrForm(
                bank = bank,
                account = item.accountNumber,
                name = item.accountName.orEmpty(),
                withAmount = keepAmountAndDescription && item.amount != null,
                amount = if (keepAmountAndDescription) item.amount?.toString().orEmpty() else "",
                description = if (keepAmountAndDescription) item.description.orEmpty() else "",
                editingId = editingId
            )
        }
    }

    fun create() {
        val f = _form.value
        when (val r = VietQr.validate(f.bank?.bin, f.account, f.name, f.effectiveAmount, f.description)) {
            is QrValidation.Error -> _form.update { it.copy(errors = r.errors) }
            is QrValidation.Ok -> viewModelScope.launch {
                val editId = f.editingId
                val id = if (editId != null && repo.update(editId, r.info, f.bank!!)) editId else repo.save(r.info, f.bank!!)
                _form.update { it.copy(editingId = null) }
                _created.tryEmit(id)
            }
        }
    }

    fun toggleFavorite(item: QrHistoryEntity) = viewModelScope.launch { repo.setFavorite(item, !item.favorite) }
    fun setFavorite(item: QrHistoryEntity, favorite: Boolean) = viewModelScope.launch { repo.setFavorite(item, favorite) }
    fun deleteAccount(e: AccountEntry) = viewModelScope.launch { repo.deleteAccount(e.bankBin, e.accountNumber) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
    fun deleteAll() = viewModelScope.launch { repo.deleteAll() }
}
