package vn.bankmoneyspeaker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.domain.SimulatedTransaction
import vn.bankmoneyspeaker.parser.BankCatalog
import vn.bankmoneyspeaker.parser.BankConfig
import vn.bankmoneyspeaker.parser.TransactionParser

class SimulatedTransactionTest {
    private val parser = TransactionParser()
    private val at = 1_766_200_000_000L

    @Test fun credit_text_parses_back_to_the_same_amount_and_content() {
        val r = parser.parse(SimulatedTransaction.text(TransactionType.CREDIT, 1_500_000, "BMS201226S1D3", at, "SIM1"))
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(TransactionType.CREDIT, r.type)
        assertEquals(1_500_000L, r.amount)
        assertEquals("BMS201226S1D3", r.description)
    }

    @Test fun debit_text_parses() {
        val r = parser.parse(SimulatedTransaction.text(TransactionType.DEBIT, 5_000_000, "Thanh toan tien hang", at, "SIM2"))
        assertEquals(ParseStatus.OK, r.status)
        assertEquals(TransactionType.DEBIT, r.type)
        assertEquals(5_000_000L, r.amount)
    }

    @Test fun every_message_has_its_own_reference() {
        val bank = BankCatalog.defaults.first()
        val a = SimulatedTransaction.message(bank, TransactionType.CREDIT, 1000, null, at)!!
        val b = SimulatedTransaction.message(bank, TransactionType.CREDIT, 1000, null, at + 1)!!
        assertNotEquals(a.notificationKey, b.notificationKey)
        assertEquals(bank.packageNames.first(), a.origin)
        assertEquals(true, a.simulated)
    }

    @Test fun bank_without_app_package_cannot_be_simulated() {
        assertNull(SimulatedTransaction.message(BankConfig("x", "X"), TransactionType.CREDIT, 1000, null, at))
    }
}
