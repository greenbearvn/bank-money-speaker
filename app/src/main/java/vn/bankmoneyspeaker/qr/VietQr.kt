package vn.bankmoneyspeaker.qr

import vn.bankmoneyspeaker.util.VietnameseText

/** Dữ liệu chuyển khoản do người dùng nhập. Tên chủ tài khoản chỉ để hiển thị, KHÔNG đưa vào QR. */
data class TransferInfo(
    val bankBin: String,
    val accountNumber: String,
    val accountName: String? = null,
    val amount: Long? = null,
    val description: String? = null
)

sealed class QrValidation {
    data class Ok(val info: TransferInfo) : QrValidation()
    data class Error(val errors: Map<Field, String>) : QrValidation()

    enum class Field { BANK, ACCOUNT, NAME, AMOUNT, DESCRIPTION }
}

/**
 * Sinh payload VietQR (chuẩn EMVCo MPM + NAPAS) hoàn toàn offline.
 *
 *  00 Payload Format Indicator = "01"
 *  01 Point of Initiation: "11" (tĩnh, không có số tiền -> người chuyển tự nhập) / "12" (động, có số tiền)
 *  38 Merchant Account Information (NAPAS):
 *       00 GUID = "A000000727"
 *       01 Beneficiary Organization: 00 = BIN, 01 = số tài khoản
 *       02 Service Code = "QRIBFTTA" (chuyển nhanh 24/7 đến tài khoản)
 *  53 Tiền tệ = "704" (VND)
 *  54 Số tiền (nếu có)
 *  58 Quốc gia = "VN"
 *  62 Additional Data: 08 = nội dung chuyển khoản (nếu có)
 *  63 CRC16-CCITT (poly 0x1021, init 0xFFFF) tính trên toàn chuỗi gồm cả "6304".
 */
object VietQr {
    const val NAPAS_GUID = "A000000727"
    const val SERVICE_TO_ACCOUNT = "QRIBFTTA"
    const val MAX_ACCOUNT_LENGTH = 19
    const val MIN_ACCOUNT_LENGTH = 6
    /** EMVCo 62.08 (Purpose of Transaction) tối đa 25 ký tự; nhiều app ngân hàng cũng giới hạn ~25. */
    const val MAX_DESCRIPTION_LENGTH = 25
    /** EMVCo 54 tối đa 13 ký tự. */
    const val MAX_AMOUNT = 9_999_999_999_999L
    const val MAX_NAME_LENGTH = 50

    // ---------------------------------------------------------------- Chuẩn hoá / validate

    /** Bỏ khoảng trắng, dấu gạch, dấu chấm người dùng gõ vào; giữ nguyên số 0 đầu. */
    fun normalizeAccount(raw: String): String = raw.filterNot { it.isWhitespace() || it == '-' || it == '.' }.uppercase()

    /**
     * Chuẩn hoá nội dung theo thói quen VietQR: bỏ dấu tiếng Việt (Đ -> D), chỉ giữ A-Z a-z 0-9 và khoảng trắng,
     * gộp khoảng trắng. Ký tự đặc biệt có thể làm app ngân hàng từ chối hoặc hiển thị lỗi.
     */
    fun normalizeDescription(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val noAccent = VietnameseText.removeDiacritics(raw)
        return noAccent.map { if (it.isLetterOrDigit() && it.code < 128) it else ' ' }
            .joinToString("")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /** Nhận "500000", "500.000", "500,000", "500 000". Trả null nếu rỗng; -1 nếu sai định dạng. */
    fun parseAmount(raw: String?): Long? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return null
        val digits = s.replace(".", "").replace(",", "").replace(" ", "")
        if (digits.isEmpty() || !digits.all { it.isDigit() }) return -1
        if (digits.length > 13) return -1
        return digits.toLong()
    }

    fun validate(
        bankBin: String?,
        accountRaw: String,
        nameRaw: String?,
        amountRaw: String?,
        descriptionRaw: String?
    ): QrValidation {
        val errors = linkedMapOf<QrValidation.Field, String>()
        val bin = bankBin?.trim().orEmpty()
        if (bin.isEmpty()) errors[QrValidation.Field.BANK] = "Chưa chọn ngân hàng"
        else if (!Regex("\\d{6}").matches(bin)) errors[QrValidation.Field.BANK] = "Mã BIN ngân hàng không hợp lệ"

        val account = normalizeAccount(accountRaw)
        when {
            account.isEmpty() -> errors[QrValidation.Field.ACCOUNT] = "Vui lòng nhập số tài khoản"
            !account.all { it in '0'..'9' || it in 'A'..'Z' } ->
                errors[QrValidation.Field.ACCOUNT] = "Số tài khoản chỉ gồm chữ số (và chữ cái không dấu)"
            account.length < MIN_ACCOUNT_LENGTH || account.length > MAX_ACCOUNT_LENGTH ->
                errors[QrValidation.Field.ACCOUNT] = "Số tài khoản phải dài $MIN_ACCOUNT_LENGTH–$MAX_ACCOUNT_LENGTH ký tự"
        }

        val name = nameRaw?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
        if (name.length > MAX_NAME_LENGTH) errors[QrValidation.Field.NAME] = "Tên tối đa $MAX_NAME_LENGTH ký tự"

        val amount = parseAmount(amountRaw)
        when {
            amount == null -> Unit
            amount == -1L -> errors[QrValidation.Field.AMOUNT] = "Số tiền chỉ gồm chữ số, tối đa 13 chữ số"
            amount <= 0L -> errors[QrValidation.Field.AMOUNT] = "Số tiền phải lớn hơn 0"
            amount > MAX_AMOUNT -> errors[QrValidation.Field.AMOUNT] = "Số tiền quá lớn"
        }

        val desc = normalizeDescription(descriptionRaw)
        if (desc.length > MAX_DESCRIPTION_LENGTH) {
            errors[QrValidation.Field.DESCRIPTION] = "Nội dung tối đa $MAX_DESCRIPTION_LENGTH ký tự (sau khi bỏ dấu)"
        }

        if (errors.isNotEmpty()) return QrValidation.Error(errors)
        return QrValidation.Ok(
            TransferInfo(
                bankBin = bin,
                accountNumber = account,
                accountName = name.ifEmpty { null },
                amount = amount,
                description = desc.ifEmpty { null }
            )
        )
    }

    // ---------------------------------------------------------------- Payload

    fun tlv(tag: String, value: String): String {
        require(tag.length == 2 && tag.all { it.isDigit() }) { "Tag phải là 2 chữ số" }
        require(value.length in 1..99) { "Giá trị tag $tag dài ${value.length} (1..99)" }
        // EMVCo đếm độ dài theo ký tự; payload VietQR chỉ dùng ASCII nên ký tự == byte.
        require(value.all { it.code in 0x20..0x7E }) { "Tag $tag chứa ký tự ngoài ASCII" }
        return tag + value.length.toString().padStart(2, '0') + value
    }

    fun buildPayload(info: TransferInfo): String {
        val beneficiary = tlv("00", info.bankBin) + tlv("01", info.accountNumber)
        val merchant = tlv("00", NAPAS_GUID) + tlv("01", beneficiary) + tlv("02", SERVICE_TO_ACCOUNT)
        val sb = StringBuilder()
            .append(tlv("00", "01"))
            .append(tlv("01", if (info.amount != null) "12" else "11"))
            .append(tlv("38", merchant))
            .append(tlv("53", "704"))
        info.amount?.let { sb.append(tlv("54", it.toString())) }
        sb.append(tlv("58", "VN"))
        info.description?.takeIf { it.isNotEmpty() }?.let { sb.append(tlv("62", tlv("08", it))) }
        sb.append("6304")
        return sb.append(crc16(sb.toString())).toString()
    }

    /** CRC-16/CCITT-FALSE: poly 0x1021, init 0xFFFF, không đảo bit, không XOR cuối. 4 ký tự hex in hoa. */
    fun crc16(data: String): String {
        var crc = 0xFFFF
        for (b in data.toByteArray(Charsets.UTF_8)) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1
                crc = crc and 0xFFFF
            }
        }
        return crc.toString(16).uppercase().padStart(4, '0')
    }

    // ---------------------------------------------------------------- Đọc lại (kiểm tra / hiển thị)

    /** Tách chuỗi TLV một cấp. Ném IllegalArgumentException nếu độ dài sai. */
    fun parseTlv(data: String): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        var i = 0
        while (i < data.length) {
            require(i + 4 <= data.length) { "TLV cụt ở vị trí $i" }
            val tag = data.substring(i, i + 2)
            val len = data.substring(i + 2, i + 4).toIntOrNull() ?: throw IllegalArgumentException("Độ dài sai ở $i")
            require(i + 4 + len <= data.length) { "Giá trị tag $tag vượt quá chuỗi" }
            out[tag] = data.substring(i + 4, i + 4 + len)
            i += 4 + len
        }
        return out
    }

    /** CRC ở cuối payload có khớp nội dung không. */
    fun isCrcValid(payload: String): Boolean {
        if (payload.length < 8 || payload.substring(payload.length - 8, payload.length - 4) != "6304") return false
        val body = payload.substring(0, payload.length - 4)
        return crc16(body) == payload.takeLast(4).uppercase()
    }
}
