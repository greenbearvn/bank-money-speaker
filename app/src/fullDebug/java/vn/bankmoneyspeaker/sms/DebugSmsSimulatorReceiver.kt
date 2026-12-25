package vn.bankmoneyspeaker.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.launch
import vn.bankmoneyspeaker.BankMoneySpeakerApp
import vn.bankmoneyspeaker.domain.ProcessOutcome
import vn.bankmoneyspeaker.domain.TransactionProcessor

/**
 * CHỈ CÓ TRONG BẢN fullDebug: giả lập SMS ngân hàng để kiểm thử toàn bộ luồng
 * (lọc sender -> ghép SMS nhiều phần -> phân tích -> chống trùng -> lưu -> đọc) trên máy thật,
 * khi chưa đăng ký SMS Banking. Giao dịch giả lập được gắn nhãn "[Giả lập]" trong lịch sử.
 *
 * Gửi từ máy tính:
 *   adb shell am broadcast -n vn.bankmoneyspeaker/.sms.DebugSmsSimulatorReceiver \
 *       -a vn.bankmoneyspeaker.DEBUG_SMS --es sender Vietcombank --es body "'SD TK ... +500,000VND ...'"
 * SMS nhiều phần: thay --es body bằng --esa parts "'phan 1','phan 2'" (--esa tách theo dấu phẩy -> viết số tiền bằng dấu chấm).
 * Xoá toàn bộ giao dịch giả lập: --ez clear true
 * Dữ liệu mẫu "Gợi ý phân loại" thu chi: --ez cashflow_demo true
 *
 * Bản release và flavor play KHÔNG có receiver này.
 */
class DebugSmsSimulatorReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val container = (context.applicationContext as BankMoneySpeakerApp).container
        if (intent.getBooleanExtra("clear", false)) {
            val pending = goAsync()
            container.appScope.launch {
                try {
                    val n = container.database.transactionDao().deleteByNotePrefix(TransactionProcessor.SIMULATED_LABEL)
                    container.cashFlowRepository.deleteDemoSuppliers()
                    Log.i(TAG, "Đã xoá $n giao dịch giả lập")
                } finally { pending.finish() }
            }
            return
        }
        if (intent.getBooleanExtra("personal_demo", false)) {
            val pending = goAsync()
            container.appScope.launch {
                try {
                    Log.i(TAG, "Đã tạo ${container.cashFlowRepository.seedPersonalDemo()} giao dịch chi tiêu cá nhân mẫu")
                } catch (e: Exception) {
                    Log.w(TAG, "Tạo dữ liệu mẫu lỗi: ${e.message}")
                } finally { pending.finish() }
            }
            return
        }
        if (intent.getBooleanExtra("expense_demo", false)) {
            val pending = goAsync()
            container.appScope.launch {
                try {
                    Log.i(TAG, "Đã tạo ${container.cashFlowRepository.seedExpenseDemo()} giao dịch chi phí mẫu")
                } catch (e: Exception) {
                    Log.w(TAG, "Tạo dữ liệu mẫu lỗi: ${e.message}")
                } finally { pending.finish() }
            }
            return
        }
        if (intent.getBooleanExtra("supplier_demo", false)) {
            val pending = goAsync()
            container.appScope.launch {
                try {
                    Log.i(TAG, "Đã tạo ${container.cashFlowRepository.seedSupplierDemo()} giao dịch nhập hàng mẫu")
                } catch (e: Exception) {
                    Log.w(TAG, "Tạo dữ liệu mẫu lỗi: ${e.message}")
                } finally { pending.finish() }
            }
            return
        }
        if (intent.getBooleanExtra("cashflow_demo", false)) {
            val pending = goAsync()
            container.appScope.launch {
                try {
                    val n = container.cashFlowRepository.seedSuggestionDemo()
                    Log.i(TAG, "Đã tạo $n giao dịch mẫu thu chi")
                } catch (e: Exception) {
                    Log.w(TAG, "Tạo dữ liệu mẫu lỗi: ${e.message}")
                } finally { pending.finish() }
            }
            return
        }
        val sender = intent.getStringExtra("sender").orEmpty()
        val parts = intent.getStringArrayExtra("parts")?.toList()
            ?: listOfNotNull(intent.getStringExtra("body"))
        if (sender.isBlank() || parts.isEmpty()) {
            Log.w(TAG, "Thiếu extra 'sender' hoặc 'body'/'parts'")
            return
        }

        val pending = goAsync()
        container.appScope.launch {
            try {
                val filtered = SmsAssembler.filterMonitored(
                    SmsAssembler.assemble(parts.map { SmsPart(sender, it) }),
                    container.settingsRepository.current()
                )
                if (filtered.isEmpty()) {
                    Log.i(TAG, "Bỏ qua: sender '$sender' không thuộc ngân hàng được chọn hoặc nguồn SMS đang tắt")
                    return@launch
                }
                for (sms in filtered) {
                    val result = container.processor.process(
                        SmsAssembler.toIncoming(sms, System.currentTimeMillis(), simulated = true)
                    )
                    Log.i(TAG, describe(result))
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Giả lập SMS lỗi", t)
            } finally {
                pending.finish()
            }
        }
    }

    private fun describe(r: ProcessOutcome): String = when (r) {
        is ProcessOutcome.Ignored -> "Kết quả: bỏ qua (${r.reason})"
        is ProcessOutcome.Saved ->
            "Kết quả: lưu id=${r.entity.id} ${r.parse.type} ${r.parse.amount} " +
                "trùng=${r.decision.status} (${r.decision.reason}) đọc=${r.spoken}"
    }

    companion object {
        const val ACTION = "vn.bankmoneyspeaker.DEBUG_SMS"
        private const val TAG = "BankMoneySpeaker.SmsSim"
    }
}
