package vn.bankmoneyspeaker

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.bankmoneyspeaker.data.db.QrHistoryEntity
import vn.bankmoneyspeaker.qr.AccountUsage
import vn.bankmoneyspeaker.qr.QrAccounts
import vn.bankmoneyspeaker.qr.QrText
import vn.bankmoneyspeaker.qr.SavedQrAccount

class QrAccountsTest {
    private val zone = ZoneOffset.ofHours(7)
    private fun at(d: Int, h: Int = 10) = LocalDate.of(2026, 12, d).atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
    private fun acc(id: Long, bin: String, no: String, def: Boolean = false, created: Long = id) =
        SavedQrAccount(id, bin, "C$bin", "Bank$bin", no, "Nguyen Minh An", def, created)
    private fun qr(id: Long, bin: String, no: String, created: Long, amount: Long? = null, desc: String? = null, fav: Boolean = false) =
        QrHistoryEntity(id, bin, "VCB", "Vietcombank", no, "NGUYEN MINH AN", amount, desc, created, fav)

    @Test fun firstAccountIsDefaultAndDefaultMoves() {
        var l = QrAccounts.upsert(emptyList(), acc(1, "970436", "1045196017"), makeDefault = false)
        assertTrue(l.single().isDefault)
        l = QrAccounts.upsert(l, acc(2, "970422", "0399118821"), makeDefault = false)
        assertEquals(1L, QrAccounts.default(l)!!.id)
        l = QrAccounts.upsert(l, acc(3, "970407", "1903442904"), makeDefault = true)
        assertEquals(listOf(3L), l.filter { it.isDefault }.map { it.id })
        l = QrAccounts.setDefault(l, 2)
        assertEquals(listOf(2L), l.filter { it.isDefault }.map { it.id })
        assertEquals(2L, QrAccounts.sorted(l).first().id)
    }

    @Test fun sameBankAndNumberUpdatesInsteadOfDuplicating() {
        var l = listOf(acc(1, "970436", "1045196017", def = true))
        l = QrAccounts.upsert(l, acc(9, "970436", "1045196017").copy(accountName = "CUA HANG"), makeDefault = false)
        assertEquals(1, l.size)
        assertEquals(1L, l.single().id)
        assertEquals("CUA HANG", l.single().accountName)
        assertTrue(l.single().isDefault)
    }

    @Test fun removingDefaultPromotesNewest() {
        val l = listOf(acc(1, "970436", "1", def = true, created = 1), acc(2, "970422", "2", created = 5), acc(3, "970407", "3", created = 3))
        val r = QrAccounts.remove(l, 1)
        assertEquals(listOf(2L), r.filter { it.isDefault }.map { it.id })
        assertTrue(QrAccounts.remove(listOf(acc(1, "970436", "1", def = true)), 1).isEmpty())
    }

    @Test fun seedFromHistory() {
        val h = listOf(qr(1, "970436", "1045196017", at(20)), qr(2, "970422", "0399118821", at(19), fav = true), qr(3, "970436", "1045196017", at(18)))
        val s = QrAccounts.seedFrom(h)
        assertEquals(2, s.size)
        assertEquals("0399118821", QrAccounts.default(s)!!.accountNumber) // favourite first
        assertEquals(1, s.count { it.isDefault })
    }

    @Test fun usageAndSearch() {
        val a = acc(1, "970436", "1045196017")
        val h = listOf(qr(1, "970436", "1045196017", at(20)), qr(2, "970436", "1045196017", at(18)), qr(3, "970422", "1", at(20)))
        val u = QrAccounts.usage(a, h)
        assertEquals(AccountUsage(2, at(20)), u)
        assertEquals("Nguyen Minh An · Đã tạo 2 mã · Dùng gần nhất hôm nay", QrAccounts.usageLine(a, u, LocalDate.of(2026, 12, 20), zone))
        assertEquals("Nguyen Minh An · Đã tạo 2 mã · Dùng gần nhất hôm qua", QrAccounts.usageLine(a, u, LocalDate.of(2026, 12, 21), zone))
        assertEquals("Chưa tạo mã nào", QrAccounts.usageLine(a.copy(accountName = null), AccountUsage(0, null)))
        assertEquals(1, QrAccounts.search(listOf(a, acc(2, "970422", "0399118821").copy(accountName = "Lê Thị C")), "le thi").size)
        assertEquals(1, QrAccounts.search(listOf(a), "1045 196").size)
        assertEquals("1045 196 017", QrAccounts.groupNumber("1045196017"))
        assertEquals("•••• 6017", QrAccounts.masked("1045196017"))
    }

    @Test fun descriptionInput() {
        assertEquals("Thanh toan don hang", QrText.cleanDescriptionInput("Thanh toán đơn hàng"))
        assertEquals("Dat coc ban 4", QrText.cleanDescriptionInput("Đặt cọc #bàn 4"))
        assertEquals(25, QrText.cleanDescriptionInput("a".repeat(40)).length)
        assertEquals("", QrText.cleanDescriptionInput("   "))
    }

    @Test fun amountInput() {
        assertEquals("150.000", QrText.formatAmountInput("150000"))
        assertEquals("1.500.000", QrText.formatAmountInput("0001500000"))
        assertEquals("", QrText.formatAmountInput("0"))
        assertEquals("", QrText.formatAmountInput(""))
    }

    @Test fun historyGroupsAndSearch() {
        val h = listOf(qr(1, "970436", "1045196017", at(20, 14), 150_000, "Thanh toan don hang"),
            qr(2, "970422", "0399118821", at(20, 11), null, "Tien hang"),
            qr(3, "970407", "1903442904", at(19, 19), 320_000, "Dat coc ban 4"))
        val g = QrText.groupHistory(h, "", zone)
        assertEquals(listOf(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 19)), g.map { it.first })
        assertEquals(listOf(1L, 2L), g.first().second.map { it.id })
        assertEquals(listOf(3L), QrText.groupHistory(h, "dat coc", zone).flatMap { it.second }.map { it.id })
        assertEquals(listOf(1L), QrText.groupHistory(h, "150000", zone).flatMap { it.second }.map { it.id })
        assertEquals(listOf(2L), QrText.groupHistory(h, "8821", zone).flatMap { it.second }.map { it.id })
        assertEquals("Hôm nay 20/12/2026", QrText.dayHeader(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20)))
        assertEquals("Hôm qua 19/12/2026", QrText.dayHeader(LocalDate.of(2026, 12, 19), LocalDate.of(2026, 12, 20)))
        assertEquals("Thứ 2 14/12/2026", QrText.dayHeader(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20)))
    }
}
