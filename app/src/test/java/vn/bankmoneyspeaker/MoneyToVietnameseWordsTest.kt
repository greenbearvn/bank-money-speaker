package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.speech.MoneyToVietnameseWords
import vn.bankmoneyspeaker.speech.SpeechTextBuilder

class MoneyToVietnameseWordsTest {

    private fun w(n: Long) = MoneyToVietnameseWords.convert(n)

    @Test fun `spec examples`() {
        assertEquals("năm trăm nghìn", w(500_000))
        assertEquals("một triệu năm trăm nghìn", w(1_500_000))
        assertEquals("mười triệu", w(10_000_000))
    }

    @Test fun `small numbers`() {
        assertEquals("không", w(0))
        assertEquals("một", w(1))
        assertEquals("mười", w(10))
        assertEquals("mười một", w(11))
        assertEquals("mười lăm", w(15))
        assertEquals("hai mươi", w(20))
        assertEquals("hai mươi mốt", w(21))
        assertEquals("hai mươi tư", w(24))
        assertEquals("hai mươi lăm", w(25))
        assertEquals("một trăm", w(100))
        assertEquals("một trăm linh năm", w(105))
        assertEquals("một trăm mười", w(110))
        assertEquals("chín trăm chín mươi chín", w(999))
    }

    @Test fun `thousands and millions with zero groups`() {
        assertEquals("một nghìn", w(1_000))
        assertEquals("mười nghìn", w(10_000))
        assertEquals("hai mươi nghìn", w(20_000))
        assertEquals("một nghìn không trăm linh năm", w(1_005))
        assertEquals("một triệu không trăm linh năm nghìn", w(1_005_000))
        assertEquals("một triệu không trăm năm mươi nghìn", w(1_050_000))
        assertEquals("hai triệu", w(2_000_000))
        assertEquals("một triệu không trăm linh một", w(1_000_001))
        assertEquals("ba trăm năm mươi nghìn", w(350_000))
    }

    @Test fun `billions`() {
        assertEquals("một tỷ", w(1_000_000_000))
        assertEquals("một tỷ năm trăm triệu", w(1_500_000_000))
        assertEquals("một tỷ không trăm linh năm nghìn", w(1_000_005_000))
        assertEquals("một nghìn tỷ", w(1_000_000_000_000))
        assertEquals("mười hai tỷ ba trăm bốn mươi lăm triệu sáu trăm bảy mươi tám nghìn chín trăm", w(12_345_678_900))
    }

    @Test fun `speech sentence from template`() {
        val o = SpeechTextBuilder.Options()
        assertEquals("Bạn vừa nhận được năm trăm nghìn đồng", SpeechTextBuilder.build(500_000, TransactionType.CREDIT, "MB", null, o))
        assertEquals(
            "Bạn vừa nhận được một triệu năm trăm nghìn đồng",
            SpeechTextBuilder.build(1_500_000, TransactionType.CREDIT, "MB", null, o)
        )
    }

    @Test fun `speech with bank and description`() {
        val o = SpeechTextBuilder.Options(readBankName = true, readDescription = true)
        assertEquals(
            "MB Bank. Bạn vừa nhận được mười triệu đồng. Nội dung: Thanh toan don hang 123",
            SpeechTextBuilder.build(10_000_000, TransactionType.CREDIT, "MB Bank", "Thanh toan don hang 123", o)
        )
    }

    @Test fun `custom template placeholders`() {
        val o = SpeechTextBuilder.Options(creditTemplate = "{bank} báo có {amount} đồng", readBankName = true)
        assertEquals("ACB báo có năm mươi nghìn đồng", SpeechTextBuilder.build(50_000, TransactionType.CREDIT, "ACB", null, o))
    }
}
