package vn.bankmoneyspeaker

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import vn.bankmoneyspeaker.qr.QrMatrix
import vn.bankmoneyspeaker.qr.QrValidation
import vn.bankmoneyspeaker.qr.QrValidation.Field
import vn.bankmoneyspeaker.qr.TransferInfo
import vn.bankmoneyspeaker.qr.VietQr

class VietQrTest {

    private val vcb = "970436"
    private fun ok(bin: String? = vcb, acc: String = "0011001234567", name: String? = null, amount: String? = null, desc: String? = null) =
        (VietQr.validate(bin, acc, name, amount, desc) as? QrValidation.Ok)?.info
            ?: fail("Expected Ok but got ${VietQr.validate(bin, acc, name, amount, desc)}") as Nothing
    private fun errors(bin: String? = vcb, acc: String = "0011001234567", name: String? = null, amount: String? = null, desc: String? = null) =
        (VietQr.validate(bin, acc, name, amount, desc) as QrValidation.Error).errors

    // ================================================================ CRC16-CCITT

    @Test fun `crc16 standard check value`() {
        // Giá trị kiểm tra chuẩn của CRC-16/CCITT-FALSE.
        assertEquals("29B1", VietQr.crc16("123456789"))
    }

    @Test fun `crc16 empty string is init value`() = assertEquals("FFFF", VietQr.crc16(""))

    @Test fun `crc16 always 4 uppercase hex chars`() {
        for (s in listOf("a", "0002010102", "VN", "6304", "xyz123")) {
            val c = VietQr.crc16(s)
            assertTrue(c, Regex("[0-9A-F]{4}").matches(c))
        }
    }

    // ================================================================ Payload: đối chiếu bản cài đặt độc lập (Python)

    @Test fun `static payload matches independent reference`() {
        assertEquals(
            "00020101021138570010A00000072701270006970436011300110012345670208QRIBFTTA53037045802VN6304E8DB",
            VietQr.buildPayload(TransferInfo(vcb, "0011001234567"))
        )
    }

    @Test fun `dynamic payload with amount and description matches reference`() {
        assertEquals(
            "00020101021238570010A00000072701270006970436011300110012345670208QRIBFTTA530370454065000005802VN62270823Thanh toan don hang 123630478CB",
            VietQr.buildPayload(TransferInfo(vcb, "0011001234567", amount = 500_000, description = "Thanh toan don hang 123"))
        )
    }

    @Test fun `mb bank amount only matches reference`() {
        assertEquals(
            "00020101021238540010A00000072701240006970422011001234567890208QRIBFTTA53037045405100005802VN630440A9",
            VietQr.buildPayload(TransferInfo("970422", "0123456789", amount = 10_000))
        )
    }

    // ================================================================ Payload: cấu trúc TLV

    @Test fun `every tlv length is exact and structure parses back`() {
        val p = VietQr.buildPayload(TransferInfo(vcb, "0011001234567", amount = 1_250_000, description = "Tien nha T12"))
        val top = VietQr.parseTlv(p)
        assertEquals(listOf("00", "01", "38", "53", "54", "58", "62", "63"), top.keys.toList())
        assertEquals("01", top["00"]); assertEquals("12", top["01"])
        assertEquals("704", top["53"]); assertEquals("1250000", top["54"]); assertEquals("VN", top["58"])
        val m = VietQr.parseTlv(top["38"]!!)
        assertEquals("A000000727", m["00"]); assertEquals("QRIBFTTA", m["02"])
        val ben = VietQr.parseTlv(m["01"]!!)
        assertEquals(vcb, ben["00"]); assertEquals("0011001234567", ben["01"])
        assertEquals("Tien nha T12", VietQr.parseTlv(top["62"]!!)["08"])
        assertEquals(4, top["63"]!!.length)
    }

    @Test fun `crc covers whole payload including 6304`() {
        val p = VietQr.buildPayload(TransferInfo(vcb, "0011001234567", amount = 99))
        assertTrue(p.substring(p.length - 8, p.length - 4) == "6304")
        assertEquals(VietQr.crc16(p.dropLast(4)), p.takeLast(4))
        assertTrue(VietQr.isCrcValid(p))
    }

    @Test fun `tampered payload fails crc`() {
        val p = VietQr.buildPayload(TransferInfo(vcb, "0011001234567", amount = 100_000))
        assertFalse(VietQr.isCrcValid(p.replace("5406100000", "5406900000")))
        assertFalse(VietQr.isCrcValid(p.dropLast(1) + if (p.last() == '0') '1' else '0'))
        assertFalse(VietQr.isCrcValid("abc"))
    }

    @Test fun `no amount gives static qr without tag 54`() {
        val top = VietQr.parseTlv(VietQr.buildPayload(TransferInfo(vcb, "0011001234567")))
        assertEquals("11", top["01"]); assertNull(top["54"]); assertNull(top["62"])
    }

    @Test fun `amount gives dynamic qr`() {
        assertEquals("12", VietQr.parseTlv(VietQr.buildPayload(TransferInfo(vcb, "0011001234567", amount = 1)))["01"])
    }

    @Test fun `leading zeros of account are kept in payload`() {
        val p = VietQr.buildPayload(ok(acc = "0001234567"))
        assertTrue(p.contains("01100001234567"))
    }

    @Test fun `account name is never put into payload`() {
        val p = VietQr.buildPayload(ok(name = "NGUYEN VAN A", amount = "1000"))
        assertFalse(p.contains("NGUYEN"))
        assertNull(VietQr.parseTlv(p)["59"])
    }

    @Test fun `max length fields still produce valid two digit lengths`() {
        val p = VietQr.buildPayload(TransferInfo(vcb, "1".repeat(19), amount = VietQr.MAX_AMOUNT, description = "A".repeat(25)))
        val top = VietQr.parseTlv(p)
        assertEquals("9999999999999", top["54"])
        assertEquals("A".repeat(25), VietQr.parseTlv(top["62"]!!)["08"])
        assertTrue(VietQr.isCrcValid(p))
    }

    @Test fun `tlv rejects non ascii and bad lengths`() {
        assertThrows { VietQr.tlv("08", "Thanh toán") }
        assertThrows { VietQr.tlv("08", "") }
        assertThrows { VietQr.tlv("08", "x".repeat(100)) }
        assertThrows { VietQr.tlv("8", "x") }
        assertThrows { VietQr.parseTlv("0005abc") }
        assertThrows { VietQr.parseTlv("00") }
    }

    // ================================================================ Validate

    @Test fun `bank is required and bin must be 6 digits`() {
        assertEquals(setOf(Field.BANK), errors(bin = null).keys)
        assertEquals(setOf(Field.BANK), errors(bin = "").keys)
        assertEquals(setOf(Field.BANK), errors(bin = "97043").keys)
        assertEquals(setOf(Field.BANK), errors(bin = "97043A").keys)
    }

    @Test fun `account required, length and characters`() {
        assertTrue(Field.ACCOUNT in errors(acc = ""))
        assertTrue(Field.ACCOUNT in errors(acc = "   "))
        assertTrue(Field.ACCOUNT in errors(acc = "12345"))           // < 6
        assertTrue(Field.ACCOUNT in errors(acc = "1".repeat(20)))    // > 19
        assertTrue(Field.ACCOUNT in errors(acc = "0011@2345"))
        assertTrue(Field.ACCOUNT in errors(acc = "số001234"))
    }

    @Test fun `account is normalized but leading zeros kept`() {
        assertEquals("0011001234567", ok(acc = " 0011 0012-345.67 ").accountNumber)
        assertEquals("000000", ok(acc = "000000").accountNumber)
        assertEquals("VCB123456", ok(acc = "vcb123456").accountNumber)
    }

    @Test fun `amount parsing`() {
        assertNull(VietQr.parseAmount(null)); assertNull(VietQr.parseAmount("  "))
        assertEquals(500_000L, VietQr.parseAmount("500000"))
        assertEquals(500_000L, VietQr.parseAmount("500.000"))
        assertEquals(500_000L, VietQr.parseAmount("500,000"))
        assertEquals(500_000L, VietQr.parseAmount("500 000"))
        assertEquals(-1L, VietQr.parseAmount("12a"))
        assertEquals(-1L, VietQr.parseAmount("-500"))
        assertEquals(-1L, VietQr.parseAmount("1.5e3"))
        assertEquals(-1L, VietQr.parseAmount("1".repeat(14)))
    }

    @Test fun `amount validation`() {
        assertNull(ok(amount = "").amount)
        assertNull(ok(amount = null).amount)
        assertEquals(10_000L, ok(amount = "10.000").amount)
        assertEquals(VietQr.MAX_AMOUNT, ok(amount = "9999999999999").amount)
        assertTrue(Field.AMOUNT in errors(amount = "0"))
        assertTrue(Field.AMOUNT in errors(amount = "000"))
        assertTrue(Field.AMOUNT in errors(amount = "-1"))
        assertTrue(Field.AMOUNT in errors(amount = "abc"))
        assertTrue(Field.AMOUNT in errors(amount = "10000000000000"))
    }

    @Test fun `description normalization removes diacritics and special chars`() {
        assertEquals("Thanh toan tien dien thang 12", VietQr.normalizeDescription("Thanh toán tiền điện tháng 12"))
        assertEquals("Dang Van A", VietQr.normalizeDescription("Đặng Văn A"))
        assertEquals("Chuyen tien nha", VietQr.normalizeDescription("  Chuyển   tiền\nnhà!!! "))
        assertEquals("Don hang 123 ABC", VietQr.normalizeDescription("Đơn hàng #123 - ABC"))
        assertEquals("Ung ho", VietQr.normalizeDescription("Ủng hộ 😀"))
        assertEquals("", VietQr.normalizeDescription("!!!"))
        assertEquals("", VietQr.normalizeDescription(null))
    }

    @Test fun `description in NFD form is normalized the same`() {
        val nfd = java.text.Normalizer.normalize("Tiền nhà", java.text.Normalizer.Form.NFD)
        assertEquals("Tien nha", VietQr.normalizeDescription(nfd))
    }

    @Test fun `description length limit applies after normalization`() {
        assertEquals("A".repeat(25), ok(desc = "A".repeat(25)).description)
        assertTrue(Field.DESCRIPTION in errors(desc = "A".repeat(26)))
        // 25 ký tự có dấu -> vẫn 25 ký tự sau khi bỏ dấu -> hợp lệ.
        assertEquals("Thanh toan hoa don thang1", ok(desc = "Thanh toán hoá đơn tháng1").description)
        // Ký tự đặc biệt bị bỏ nên không tính vào độ dài.
        assertEquals("A".repeat(25), ok(desc = "!!" + "A".repeat(25) + "!!").description)
    }

    @Test fun `empty description and name become null`() {
        val i = ok(name = "   ", desc = "  !! ")
        assertNull(i.accountName); assertNull(i.description)
        assertNull(VietQr.parseTlv(VietQr.buildPayload(i))["62"])
    }

    @Test fun `name is trimmed and length limited`() {
        assertEquals("Nguyen Van A", ok(name = "  Nguyen   Van A ").accountName)
        assertTrue(Field.NAME in errors(name = "x".repeat(51)))
    }

    @Test fun `several errors are reported together`() {
        assertEquals(setOf(Field.BANK, Field.ACCOUNT, Field.AMOUNT, Field.DESCRIPTION),
            errors(bin = null, acc = "", amount = "0", desc = "x".repeat(30)).keys)
    }

    // ================================================================ ZXing: QR sinh ra quét lại được

    @Test fun `generated qr decodes back to exact payload`() {
        for (info in listOf(
            TransferInfo(vcb, "0011001234567"),
            TransferInfo("970422", "0123456789", amount = 10_000),
            TransferInfo("970418", "1".repeat(19), amount = VietQr.MAX_AMOUNT, description = "A".repeat(25))
        )) {
            val payload = VietQr.buildPayload(info)
            assertEquals(payload, decode(QrMatrix.encode(payload), scale = 4))
        }
    }

    @Test fun `qr has full quiet zone of 4 white modules`() {
        val m = QrMatrix.encode(VietQr.buildPayload(TransferInfo(vcb, "0011001234567", amount = 500_000)))
        val q = QrMatrix.QUIET_ZONE_MODULES
        for (i in 0 until m.width) for (k in 0 until q) {
            assertFalse(m.get(i, k)); assertFalse(m.get(i, m.height - 1 - k))
            assertFalse(m.get(k, i)); assertFalse(m.get(m.width - 1 - k, i))
        }
        // Ngay trong quiet zone là finder pattern (module đen) ở 3 góc -> không bị cắt góc.
        assertTrue(m.get(q, q)); assertTrue(m.get(m.width - 1 - q, q)); assertTrue(m.get(q, m.height - 1 - q))
        assertEquals(m.width, m.height)
    }

    // ---------------------------------------------------------------- helpers

    private fun assertThrows(block: () -> Unit) {
        try { block(); fail("Expected exception") } catch (_: IllegalArgumentException) {}
    }

    private fun decode(m: BitMatrix, scale: Int): String {
        val w = m.width * scale; val h = m.height * scale
        val lum = ByteArray(w * h) { i -> if (m.get((i % w) / scale, (i / w) / scale)) 0 else 0xFF.toByte() }
        val src = object : LuminanceSource(w, h) {
            override fun getRow(y: Int, row: ByteArray?): ByteArray =
                (row?.takeIf { it.size >= w } ?: ByteArray(w)).also { System.arraycopy(lum, y * w, it, 0, w) }
            override fun getMatrix(): ByteArray = lum
        }
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(src)), mapOf(DecodeHintType.PURE_BARCODE to true)).text
    }
}
