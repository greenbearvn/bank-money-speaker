package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.data.db.QrHistoryEntity
import vn.bankmoneyspeaker.qr.AccountBook
import vn.bankmoneyspeaker.ui.qr.displayCaption

class AccountBookTest {
    private var nextId = 1L
    private fun h(bin: String, acc: String, at: Long, name: String? = null, fav: Boolean = false, bank: String = "Vietcombank") =
        QrHistoryEntity(nextId++, bin, "VCB", bank, acc, name, null, null, at, fav)

    @Test fun `one entry per bank and account`() {
        val book = AccountBook.build(listOf(
            h("970436", "0011001234567", 100), h("970436", "0011001234567", 200), h("970422", "0011001234567", 150, bank = "MBBank")
        ))
        assertEquals(2, book.size)
        assertEquals(2, book.first { it.bankBin == "970436" }.uses)
    }

    @Test fun `same account number at different banks stays separate`() {
        val book = AccountBook.build(listOf(h("970436", "123456", 1), h("970422", "123456", 2)))
        assertEquals(setOf("970436", "970422"), book.map { it.bankBin }.toSet())
    }

    @Test fun `keeps latest non empty name`() {
        val book = AccountBook.build(listOf(
            h("970436", "0011001234567", 100, name = "NGUYEN VAN A"),
            h("970436", "0011001234567", 300, name = null),
            h("970436", "0011001234567", 200, name = "NGUYEN VAN B")
        ))
        assertEquals("NGUYEN VAN B", book.single().latest.accountName)
        assertEquals(300L, book.single().latest.createdAt)
    }

    @Test fun `favorites first then most recent`() {
        val book = AccountBook.build(listOf(
            h("970436", "111111", 500), h("970436", "222222", 100, fav = true), h("970436", "333333", 900)
        ))
        assertEquals(listOf("222222", "333333", "111111"), book.map { it.accountNumber })
        assertTrue(book.first().favorite); assertFalse(book.last().favorite)
    }

    @Test fun `favorite if any record of account is starred`() {
        val book = AccountBook.build(listOf(h("970436", "111111", 1, fav = true), h("970436", "111111", 2, fav = false)))
        assertTrue(book.single().favorite)
    }

    @Test fun `search by account with spaces, bank and name without accents`() {
        val book = AccountBook.build(listOf(
            h("970436", "0011001234567", 1, name = "Nguyễn Văn An"), h("970422", "0123456789", 2, bank = "MBBank")
        ))
        assertEquals("0011001234567", AccountBook.search(book, "0011 0012").single().accountNumber)
        assertEquals("0123456789", AccountBook.search(book, "mbbank").single().accountNumber)
        assertEquals("0011001234567", AccountBook.search(book, "nguyen van").single().accountNumber)
        assertEquals(2, AccountBook.search(book, " ").size)
        assertTrue(AccountBook.search(book, "zzz").isEmpty())
    }

    @Test fun `empty history gives empty book`() = assertTrue(AccountBook.build(emptyList()).isEmpty())

    @Test fun `display caption is one compact line`() {
        assertEquals("Vietcombank  ·  0011 0012 3456 7  ·  NGUYEN VAN A  ·  500.000 đ",
            displayCaption("Vietcombank", "0011001234567", "Nguyen Van A", "500.000 đ"))
        assertEquals("Vietcombank  ·  0011 0012 3456 7", displayCaption("Vietcombank", "0011001234567", null, null))
    }
}
