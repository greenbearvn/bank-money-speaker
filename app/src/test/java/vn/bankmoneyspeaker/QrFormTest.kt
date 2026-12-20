package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.qr.QrValidation
import vn.bankmoneyspeaker.qr.VietQr
import vn.bankmoneyspeaker.qr.VietQrBank
import vn.bankmoneyspeaker.ui.qr.QrForm
import vn.bankmoneyspeaker.ui.qr.groupDigits

class QrFormTest {
    private val vcb = VietQrBank("970436", "VCB", "Ngân hàng TMCP Ngoại Thương Việt Nam", "Vietcombank")
    private fun validate(f: QrForm) = VietQr.validate(f.bank?.bin, f.account, f.name, f.effectiveAmount, f.description)

    @Test fun `amount is off by default`() {
        val f = QrForm()
        assertFalse(f.withAmount); assertNull(f.effectiveAmount); assertNull(f.parsedAmount)
    }

    @Test fun `default form without amount makes static qr`() {
        val r = validate(QrForm(bank = vcb, account = "0011001234567")) as QrValidation.Ok
        assertNull(r.info.amount)
        assertEquals("11", VietQr.parseTlv(VietQr.buildPayload(r.info))["01"])
    }

    @Test fun `typed amount is ignored while toggle is off`() {
        // Kể cả ô số tiền còn giá trị sai, tắt tuỳ chọn thì không báo lỗi và không đưa vào QR.
        val r = validate(QrForm(bank = vcb, account = "0011001234567", withAmount = false, amount = "0")) as QrValidation.Ok
        assertNull(r.info.amount)
    }

    @Test fun `toggle on uses amount and validates it`() {
        val ok = validate(QrForm(bank = vcb, account = "0011001234567", withAmount = true, amount = "500000")) as QrValidation.Ok
        assertEquals(500_000L, ok.info.amount)
        val err = validate(QrForm(bank = vcb, account = "0011001234567", withAmount = true, amount = "0")) as QrValidation.Error
        assertTrue(QrValidation.Field.AMOUNT in err.errors)
    }

    @Test fun `toggle on but empty amount still allowed`() {
        val r = validate(QrForm(bank = vcb, account = "0011001234567", withAmount = true, amount = "")) as QrValidation.Ok
        assertNull(r.info.amount)
    }

    @Test fun `account digits grouped by 4 keeping leading zeros`() {
        assertEquals("0011 0012 3456 7", groupDigits("0011001234567"))
        assertEquals("0123 4567 89", groupDigits("0123456789"))
        assertEquals("000000", groupDigits("000000").replace(" ", ""))
        assertEquals("", groupDigits(""))
    }
}
