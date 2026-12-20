package vn.bankmoneyspeaker

import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import vn.bankmoneyspeaker.cashflow.Allocation
import vn.bankmoneyspeaker.cashflow.CashCategory
import vn.bankmoneyspeaker.cashflow.CashFlowClassifier
import vn.bankmoneyspeaker.cashflow.CashFlowError
import vn.bankmoneyspeaker.cashflow.CashFlowSummaries
import vn.bankmoneyspeaker.cashflow.ClassifiedTx
import vn.bankmoneyspeaker.cashflow.ClassifyContext
import vn.bankmoneyspeaker.cashflow.ClassifyMethod
import vn.bankmoneyspeaker.cashflow.HistoryEntry
import vn.bankmoneyspeaker.cashflow.KeywordRule
import vn.bankmoneyspeaker.cashflow.MonthRange
import vn.bankmoneyspeaker.cashflow.OpenPurchase
import vn.bankmoneyspeaker.cashflow.PurchaseCodes
import vn.bankmoneyspeaker.cashflow.PurchaseLedger
import vn.bankmoneyspeaker.cashflow.PurchaseStatus
import vn.bankmoneyspeaker.cashflow.SupplierAccountRef
import vn.bankmoneyspeaker.cashflow.SupplierRef
import vn.bankmoneyspeaker.cashflow.TxInput
import vn.bankmoneyspeaker.cashflow.maskAccount
import vn.bankmoneyspeaker.core.TransactionType

class CashFlowClassifierTest {

    private val beef = SupplierRef(1, "Đầu mối thịt bò", listOf(SupplierAccountRef("0123456789", "NGUYEN VAN A")))
    private val veg = SupplierRef(2, "Đầu mối rau củ", listOf(SupplierAccountRef("5678123499", "Trần Thị Bích")))
    private val ctx = ClassifyContext(suppliers = listOf(beef, veg))

    private fun out(desc: String?, amount: Long = 5_000_000) = TxInput(TransactionType.DEBIT, amount, desc)

    @Test fun registered_account_in_description_wins() {
        val s = CashFlowClassifier.classify(out("CK toi 0123 456 789 thanh toan"), ctx)
        assertEquals(CashCategory.SUPPLIER_PAYMENT, s.category)
        assertEquals(1L, s.supplierId)
        assertEquals(ClassifyMethod.ACCOUNT, s.method)
    }

    @Test fun account_must_match_whole_number() {
        val s = CashFlowClassifier.classify(out("Ma GD 90123456789000"), ctx)
        assertEquals(CashCategory.UNCLASSIFIED, s.category)
    }

    @Test fun account_holder_name_when_no_number() {
        val s = CashFlowClassifier.classify(out("Chuyen tien toi TRAN THI BICH"), ctx)
        assertEquals(2L, s.supplierId)
        assertEquals(ClassifyMethod.ACCOUNT_NAME, s.method)
    }

    @Test fun ambiguous_name_is_not_used() {
        val twin = SupplierRef(3, "Khác", listOf(SupplierAccountRef("9999999999", "Nguyen Van A")))
        val s = CashFlowClassifier.classify(out("nguyen van a"), ClassifyContext(suppliers = listOf(beef, twin)))
        assertNull(s.supplierId)
    }

    @Test fun inactive_supplier_is_ignored() {
        val s = CashFlowClassifier.classify(out("0123456789"), ClassifyContext(suppliers = listOf(beef.copy(active = false))))
        assertEquals(CashCategory.UNCLASSIFIED, s.category)
    }

    @Test fun purchase_codes_pay_orders_in_order() {
        val p1 = OpenPurchase(10, "PNH000125", 1, remaining = 4_000_000, createdAt = 1)
        val p2 = OpenPurchase(11, "PNH000126", 1, remaining = 3_000_000, createdAt = 2)
        val s = CashFlowClassifier.classify(out("TT PNH000126 va pnh 125"), ClassifyContext(openPurchases = listOf(p1, p2)))
        assertEquals(CashCategory.DEBT_PAYMENT, s.category)
        assertEquals(ClassifyMethod.PURCHASE_CODE, s.method)
        assertEquals(1L, s.supplierId)
        assertEquals(listOf(Allocation(11, 3_000_000), Allocation(10, 2_000_000)), s.allocations)
    }

    @Test fun account_with_code_of_same_supplier_allocates() {
        val p1 = OpenPurchase(10, "PNH000125", 1, remaining = 10_000_000, createdAt = 1)
        val s = CashFlowClassifier.classify(out("0123456789 PNH000125"), ctx.copy(openPurchases = listOf(p1)))
        assertEquals(CashCategory.DEBT_PAYMENT, s.category)
        assertEquals(listOf(Allocation(10, 5_000_000)), s.allocations)
    }

    @Test fun codes_of_two_suppliers_are_not_guessed() {
        val p1 = OpenPurchase(10, "PNH000001", 1, 1_000, 1)
        val p2 = OpenPurchase(11, "PNH000002", 2, 1_000, 1)
        val s = CashFlowClassifier.classify(out("PNH000001 PNH000002"), ClassifyContext(openPurchases = listOf(p1, p2)))
        assertTrue(s.allocations.isEmpty())
        assertEquals(CashCategory.UNCLASSIFIED, s.category)
    }

    @Test fun user_rule_beats_built_in_and_longest_rule_first() {
        val rules = listOf(
            KeywordRule("tien hang", CashCategory.PERSONAL_SHOPPING, null),
            KeywordRule("tien hang thit", CashCategory.SUPPLIER_PAYMENT, 1)
        )
        val s = CashFlowClassifier.classify(out("Tiền hàng thịt tuần 3"), ClassifyContext(rules = rules))
        assertEquals(CashCategory.SUPPLIER_PAYMENT, s.category)
        assertEquals(1L, s.supplierId)
        assertEquals(ClassifyMethod.KEYWORD, s.method)
    }

    @Test fun built_in_keywords() {
        assertEquals(CashCategory.SUPPLIER_PAYMENT, CashFlowClassifier.classify(out("Thanh toan tien hang"), ctx).category)
        assertEquals(CashCategory.PURCHASE_DEPOSIT, CashFlowClassifier.classify(out("dat coc tien hang"), ctx).category)
        assertEquals(CashCategory.RENT, CashFlowClassifier.classify(out("Tiền nhà tháng 12"), ctx).category)
        assertEquals(CashCategory.UTILITIES, CashFlowClassifier.classify(out("TT tien dien EVN"), ctx).category)
        assertEquals(CashCategory.PAYROLL, CashFlowClassifier.classify(out("tra luong NV Lan"), ctx).category)
    }

    @Test fun keyword_needs_word_boundary() {
        // "evn" inside another word must not match.
        assertEquals(CashCategory.UNCLASSIFIED, CashFlowClassifier.classify(out("sevnet"), ctx).category)
    }

    @Test fun history_reuses_previous_manual_choice() {
        val h = listOf(HistoryEntry(CashFlowClassifier.signature("Me oi con gui 123"), CashCategory.FAMILY_TRANSFER, null))
        val s = CashFlowClassifier.classify(out("Me oi con gui 456"), ClassifyContext(history = h))
        assertEquals(CashCategory.FAMILY_TRANSFER, s.category)
        assertEquals(ClassifyMethod.HISTORY, s.method)
    }

    @Test fun unknown_out_is_unclassified_and_in_defaults_to_sales() {
        assertEquals(CashCategory.UNCLASSIFIED, CashFlowClassifier.classify(out("ck"), ctx).category)
        val inn = CashFlowClassifier.classify(TxInput(TransactionType.CREDIT, 100_000, "tien hang"), ctx)
        assertEquals(CashCategory.SALES, inn.category)
        assertEquals(ClassifyMethod.DEFAULT, inn.method)
    }

    @Test fun out_rules_never_apply_to_money_in() {
        val rules = listOf(KeywordRule("ck", CashCategory.PERSONAL_SHOPPING, null))
        val s = CashFlowClassifier.classify(TxInput(TransactionType.CREDIT, 1, "ck"), ClassifyContext(rules = rules))
        assertEquals(CashCategory.SALES, s.category)
    }

    @Test fun suggest_keyword() {
        assertEquals("chuyen tien me", CashFlowClassifier.suggestKeyword("Chuyển tiền mẹ 20/12 FT123"))
    }

    @Test fun choices_follow_direction() {
        assertFalse(CashCategory.SALES in CashCategory.choicesFor(TransactionType.DEBIT))
        assertTrue(CashCategory.INTERNAL_TRANSFER in CashCategory.choicesFor(TransactionType.CREDIT))
        assertFalse(CashCategory.UNCLASSIFIED in CashCategory.choicesFor(TransactionType.DEBIT))
    }
}

class PurchaseLedgerTest {

    @Test fun codes() {
        assertEquals("PNH000001", PurchaseCodes.next(emptyList()))
        assertEquals("PNH000126", PurchaseCodes.next(listOf("PNH000125", "PNH000003")))
        assertEquals(listOf("PNH000125"), PurchaseCodes.find("tt pnh000125 pnh 125"))
        assertTrue(PurchaseCodes.find("apnh000125").isEmpty())
    }

    @Test fun status_and_percent() {
        assertEquals(PurchaseStatus.UNPAID, PurchaseLedger.status(10, 0, false))
        assertEquals(PurchaseStatus.PARTIAL, PurchaseLedger.status(10_000_000, 6_000_000, false))
        assertEquals(PurchaseStatus.PAID, PurchaseLedger.status(10, 10, false))
        assertEquals(PurchaseStatus.CANCELLED, PurchaseLedger.status(10, 0, true))
        assertEquals(60, PurchaseLedger.percent(10_000_000, 6_000_000))
        assertEquals(4_000_000, PurchaseLedger.remaining(10_000_000, 6_000_000))
    }

    @Test fun one_transfer_pays_many_orders_oldest_first() {
        val orders = listOf(OpenPurchase(1, "PNH000001", 1, 2_000_000, 1), OpenPurchase(2, "PNH000002", 1, 5_000_000, 2))
        assertEquals(listOf(Allocation(1, 2_000_000), Allocation(2, 1_000_000)), PurchaseLedger.autoAllocate(3_000_000, orders))
        assertEquals(listOf(Allocation(1, 2_000_000), Allocation(2, 5_000_000)), PurchaseLedger.autoAllocate(9_000_000, orders))
    }

    private fun expectError(block: () -> Unit) = try { block(); fail("expected error") } catch (_: CashFlowError) {}

    @Test fun payment_rules() {
        PurchaseLedger.validatePayment(4_000_000, 4_000_000, false, 5_000_000)
        expectError { PurchaseLedger.validatePayment(0, 10, false, null) }
        expectError { PurchaseLedger.validatePayment(11, 10, false, null) }
        expectError { PurchaseLedger.validatePayment(5, 10, false, 4) }
        expectError { PurchaseLedger.validatePayment(5, 10, true, null) }
        expectError { PurchaseLedger.validatePayment(5, 0, false, null) }
    }

    @Test fun debt_limit() {
        assertTrue(PurchaseLedger.overLimit(5, 4))
        assertFalse(PurchaseLedger.overLimit(5, null))
        assertFalse(PurchaseLedger.overLimit(4, 4))
    }
}

class CashFlowSummaryTest {
    @Test fun month_totals_like_the_example() {
        fun d(id: Long, amount: Long, c: CashCategory) = ClassifiedTx(id, TransactionType.DEBIT, amount, c, null, 0)
        val items = listOf(
            d(1, 60_000_000, CashCategory.SUPPLIER_PAYMENT), d(2, 10_000_000, CashCategory.RENT),
            d(3, 10_000_000, CashCategory.PERSONAL_SHOPPING), d(4, 5_000_000, CashCategory.UNCLASSIFIED),
            ClassifiedTx(5, TransactionType.CREDIT, 90_000_000, CashCategory.SALES, null, 0)
        )
        val s = CashFlowSummaries.of(items)
        assertEquals(85_000_000, s.totalOut)
        assertEquals(90_000_000, s.totalIn)
        assertEquals(listOf(60_000_000L, 10_000_000L, 10_000_000L, 0L, 5_000_000L), s.outRows.map { it.amount })
        assertEquals(1, s.unclassifiedCount)
    }

    @Test fun month_range_and_mask() {
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        val r = MonthRange.of(YearMonth.of(2026, 12), zone)
        assertEquals(YearMonth.of(2026, 12), MonthRange.monthOf(r.first, zone))
        assertEquals(YearMonth.of(2026, 12), MonthRange.monthOf(r.last, zone))
        assertEquals(YearMonth.of(2027, 1), MonthRange.monthOf(r.last + 1, zone))
        assertEquals("1234******", maskAccount("1234567890"))
    }
}
