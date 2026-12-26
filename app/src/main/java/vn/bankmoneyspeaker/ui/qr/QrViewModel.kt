package vn.bankmoneyspeaker.ui.qr

import kotlinx.coroutines.flow.map
import vn.bankmoneyspeaker.qr.QrText
import vn.bankmoneyspeaker.qr.QrAccounts
import vn.bankmoneyspeaker.qr.SavedQrAccount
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
    val editingId: Long? = null,
    /** Saved account picked in "Chọn tài khoản nhận" (null = none, or an account only known from the history). */
    val accountId: Long? = null
) {
    val normalizedDescription: String get() = VietQr.normalizeDescription(description)
    val parsedAmount: Long? get() = if (!withAmount) null else VietQr.parseAmount(amount)?.takeIf { it > 0 }
    /** Số tiền thực sự đưa vào kiểm tra: tắt tuỳ chọn -> bỏ qua ô số tiền. */
    val effectiveAmount: String? get() = if (withAmount) amount else null
}

/** "Thêm tài khoản" / editing a saved account. */
data class AccountDraft(
    val id: Long? = null,
    val bank: VietQrBank? = null,
    val number: String = "",
    val name: String = "",
    val makeDefault: Boolean = false,
    val errors: Map<QrValidation.Field, String> = emptyMap(),
    /** Values when the screen opened, to ask before throwing changes away. */
    val initial: Triple<String?, String, String>? = null
) {
    val dirty: Boolean get() = initial != Triple(bank?.bin, number, name) || makeDefault
}

/** ViewModel dùng chung cho cả menu QR (form, chọn ngân hàng, lịch sử, sổ tài khoản). */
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

    /** Sổ tài khoản, default first (null until loaded). */
    val accounts: StateFlow<List<SavedQrAccount>?> = repo.accounts.map { QrAccounts.sorted(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _historyQuery = MutableStateFlow("")
    val historyQuery: StateFlow<String> = _historyQuery.asStateFlow()
    fun setHistoryQuery(q: String) { _historyQuery.value = q }

    private val _draft = MutableStateFlow(AccountDraft())
    val draft: StateFlow<AccountDraft> = _draft.asStateFlow()

    init {
        viewModelScope.launch { _banks.value = repo.banks() }
        // Pre-select the default account (design: "Tài khoản mặc định") while the form has none.
        viewModelScope.launch {
            accounts.collect { list ->
                val f = _form.value
                if (list == null) return@collect
                val picked = f.accountId?.let { id -> list.firstOrNull { it.id == id } }
                when {
                    f.accountId != null && picked == null -> QrAccounts.default(list)?.let { selectAccount(it) } ?: _form.update { it.copy(accountId = null, bank = null, account = "", name = "") }
                    picked != null -> selectAccount(picked)
                    f.bank == null && f.account.isEmpty() -> QrAccounts.default(list)?.let { selectAccount(it) }
                }
            }
        }
    }

    fun selectAccount(a: SavedQrAccount) {
        viewModelScope.launch {
            val bank = repo.bankByBin(a.bankBin)
            _form.update {
                it.copy(accountId = a.id, bank = bank, account = a.accountNumber, name = a.accountName.orEmpty(),
                    errors = it.errors - QrValidation.Field.BANK - QrValidation.Field.ACCOUNT - QrValidation.Field.NAME)
            }
        }
    }

    // ------------------------------------------------------------ Thêm / sửa tài khoản

    fun startAddAccount() { _draft.value = AccountDraft(initial = Triple(null, "", "")) }

    fun startEditAccount(a: SavedQrAccount) {
        viewModelScope.launch {
            val bank = repo.bankByBin(a.bankBin)
            _draft.value = AccountDraft(a.id, bank, a.accountNumber, a.accountName.orEmpty(), false,
                initial = Triple(bank?.bin, a.accountNumber, a.accountName.orEmpty()))
        }
    }

    fun draftBank(b: VietQrBank) = _draft.update { it.copy(bank = b, errors = it.errors - QrValidation.Field.BANK) }
    fun draftNumber(v: String) = _draft.update { it.copy(number = v.filter { c -> c.isLetterOrDigit() }.take(VietQr.MAX_ACCOUNT_LENGTH), errors = it.errors - QrValidation.Field.ACCOUNT) }
    fun draftName(v: String) = _draft.update { it.copy(name = v.take(VietQr.MAX_NAME_LENGTH), errors = it.errors - QrValidation.Field.NAME) }
    fun draftDefault(v: Boolean) = _draft.update { it.copy(makeDefault = v) }

    /** Validates and saves the draft; a new account is also picked for the QR form. */
    fun saveDraft(onDone: () -> Unit) {
        val d = _draft.value
        when (val r = VietQr.validate(d.bank?.bin, d.number, d.name, null, null)) {
            is QrValidation.Error -> _draft.update { it.copy(errors = r.errors) }
            is QrValidation.Ok -> viewModelScope.launch {
                val bank = d.bank!!
                val id = repo.saveAccount(
                    SavedQrAccount(d.id ?: 0L, bank.bin, bank.code, bank.shortName, r.info.accountNumber, r.info.accountName,
                        createdAt = System.currentTimeMillis()),
                    makeDefault = d.makeDefault
                )
                val isNew = d.id == null
                if (isNew || _form.value.accountId == id) {
                    _form.update { it.copy(accountId = id, bank = bank, account = r.info.accountNumber, name = r.info.accountName.orEmpty(),
                        errors = it.errors - QrValidation.Field.BANK - QrValidation.Field.ACCOUNT) }
                }
                onDone()
            }
        }
    }

    fun setDefaultAccount(id: Long) = viewModelScope.launch { repo.setDefaultAccount(id) }
    fun removeAccount(id: Long) = viewModelScope.launch { repo.removeAccount(id) }
    /** "Lưu vào sổ tài khoản" from a QR made with an account that is not in the book. */
    fun saveToBook(item: QrHistoryEntity) = viewModelScope.launch {
        repo.saveAccount(SavedQrAccount(0L, item.bankBin, item.bankCode, item.bankShortName, item.accountNumber, item.accountName,
            createdAt = System.currentTimeMillis()), makeDefault = false)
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
    /** While typing in "Chỉnh sửa mã QR": cleaned but spaces kept (trimmed when saved). */
    fun setDescriptionTyping(v: String) = _form.update { it.copy(description = QrText.cleanDescriptionInput(v), errors = it.errors - QrValidation.Field.DESCRIPTION) }
    fun setDescription(v: String) = _form.update { it.copy(description = QrText.cleanDescriptionInput(v).trim(), errors = it.errors - QrValidation.Field.DESCRIPTION) }
    /** New empty form on the default account. */
    fun clearForm() {
        _form.value = QrForm()
        accounts.value?.let { QrAccounts.default(it) }?.let { selectAccount(it) }
    }

    /** Điền form từ một bản ghi cũ (tạo QR mới từ dữ liệu cũ / tài khoản yêu thích). */
    /** Sửa QR đã tạo: điền sẵn toàn bộ thông tin, lưu sẽ cập nhật đúng bản ghi đó. */
    fun startEdit(item: QrHistoryEntity) = fillFrom(item, keepAmountAndDescription = true, editingId = item.id)

    fun fillFrom(item: QrHistoryEntity, keepAmountAndDescription: Boolean = true, editingId: Long? = null) {
        viewModelScope.launch {
            val bank = repo.bankByBin(item.bankBin)
            val saved = accounts.value?.firstOrNull { it.sameAs(item.bankBin, item.accountNumber) }
            _form.value = QrForm(
                accountId = saved?.id,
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

    /** "Không thể tạo mã QR" (snackbar with "Thử lại"). */
    private val _failures = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val failures: SharedFlow<String> = _failures

    fun create() {
        val f = _form.value
        when (val r = VietQr.validate(f.bank?.bin, f.account, f.name, f.effectiveAmount, f.description)) {
            is QrValidation.Error -> _form.update { it.copy(errors = r.errors) }
            is QrValidation.Ok -> viewModelScope.launch {
                try {
                    VietQr.buildPayload(r.info) // fails early if the payload cannot be built
                    val editId = f.editingId
                    val id = if (editId != null && repo.update(editId, r.info, f.bank!!)) editId else repo.save(r.info, f.bank!!)
                    _form.update { it.copy(editingId = null) }
                    _created.tryEmit(id)
                } catch (e: Exception) {
                    _failures.tryEmit("Không thể tạo mã QR")
                }
            }
        }
    }

    /** "Cập nhật mã QR" (Chỉnh sửa mã QR): saves into the same record, then resets the create form. */
    fun saveEdit(onDone: () -> Unit) {
        val f = _form.value
        val id = f.editingId ?: return
        when (val r = VietQr.validate(f.bank?.bin, f.account, f.name, f.effectiveAmount, f.description)) {
            is QrValidation.Error -> _form.update { it.copy(errors = r.errors) }
            is QrValidation.Ok -> viewModelScope.launch {
                try {
                    VietQr.buildPayload(r.info)
                    repo.update(id, r.info, f.bank!!)
                    clearForm()
                    onDone()
                } catch (e: Exception) {
                    _failures.tryEmit("Không thể cập nhật mã QR")
                }
            }
        }
    }

    /** The edit form differs from [item] (asks "Bỏ thay đổi?" before leaving). */
    fun editDirty(item: QrHistoryEntity): Boolean {
        val f = _form.value
        if (f.editingId != item.id) return false
        return f.bank?.bin != item.bankBin || f.account != item.accountNumber ||
            f.parsedAmount != item.amount || f.withAmount != (item.amount != null) ||
            f.description.trim() != item.description.orEmpty()
    }

    /** True when the account of [item] is already in the book. */
    fun inBook(item: QrHistoryEntity) = accounts.value.orEmpty().any { it.sameAs(item.bankBin, item.accountNumber) }

    fun toggleFavorite(item: QrHistoryEntity) = viewModelScope.launch { repo.setFavorite(item, !item.favorite) }
    fun setFavorite(item: QrHistoryEntity, favorite: Boolean) = viewModelScope.launch { repo.setFavorite(item, favorite) }
    fun deleteAccount(e: AccountEntry) = viewModelScope.launch { repo.deleteAccount(e.bankBin, e.accountNumber) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
    fun deleteAll() = viewModelScope.launch { repo.deleteAll() }
}
