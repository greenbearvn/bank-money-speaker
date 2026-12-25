package vn.bankmoneyspeaker.domain

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.bankmoneyspeaker.core.DuplicateStatus
import vn.bankmoneyspeaker.core.ParseStatus
import vn.bankmoneyspeaker.core.SpeechStatus
import vn.bankmoneyspeaker.core.TransactionSource
import vn.bankmoneyspeaker.core.TransactionType
import vn.bankmoneyspeaker.data.AppSettings
import vn.bankmoneyspeaker.data.InsertOutcome
import vn.bankmoneyspeaker.data.PosRepository
import vn.bankmoneyspeaker.pos.PosSpeech
import vn.bankmoneyspeaker.data.SettingsRepository
import vn.bankmoneyspeaker.data.TransactionRepository
import vn.bankmoneyspeaker.data.db.TransactionEntity
import vn.bankmoneyspeaker.dedup.DedupDecision
import vn.bankmoneyspeaker.dedup.DedupRecord
import vn.bankmoneyspeaker.dedup.DuplicateDetector
import vn.bankmoneyspeaker.parser.ParseResult
import vn.bankmoneyspeaker.speech.SpeechTextBuilder
import vn.bankmoneyspeaker.speech.TextToSpeechManager
import vn.bankmoneyspeaker.util.AppLog
import java.security.MessageDigest

/** Một thông báo/SMS đầu vào (đã lọc sơ bộ). Nội dung thô chỉ tồn tại trong bộ nhớ khi xử lý. */
data class IncomingMessage(
    val source: TransactionSource,
    /** packageName (NOTIFICATION) hoặc sender (SMS). */
    val origin: String,
    val title: String?,
    val text: String,
    val receivedAt: Long,
    val notificationKey: String? = null,
    /** Thời điểm ngân hàng tạo thông báo (Notification.when / postTime). */
    val postedAt: Long? = null,
    /** Dữ liệu giả lập (chỉ bản debug) -> gắn nhãn "[Giả lập]" trong lịch sử. */
    val simulated: Boolean = false
)

sealed interface ProcessOutcome {
    data class Ignored(val reason: String) : ProcessOutcome
    data class Saved(val entity: TransactionEntity, val parse: ParseResult, val decision: DedupDecision, val spoken: Boolean) : ProcessOutcome
}

/**
 * Luồng xử lý chung cho Notification và SMS:
 * lọc ngân hàng -> phân tích -> chống trùng -> lưu Room -> phát giọng nói.
 */
class TransactionProcessor(
    private val settingsRepository: SettingsRepository,
    private val transactionRepository: TransactionRepository,
    private val tts: TextToSpeechManager,
    private val scope: CoroutineScope,
    /** Đối soát đơn hàng (docs/POS_DESIGN.md); null = không dùng. */
    private val pos: PosRepository? = null,
    /** Thu chi (docs/CASHFLOW_DESIGN.md); null = không dùng. */
    private val cashFlow: vn.bankmoneyspeaker.data.CashFlowRepository? = null,
    /** Short vibration for money in during quiet hours (Cài đặt › Giờ im lặng › Rung nhẹ). */
    private val quietAlert: (() -> Unit)? = null
) {

    /**
     * Inbox for NotificationListenerService: messages are handled one by one, in arrival order, on [scope]
     * (the application scope). The service keeps no coroutine of its own, so a system unbind / onDestroy
     * never cancels a transaction that is half saved or half spoken.
     */
    private val inbox = Channel<IncomingMessage>(INBOX_CAPACITY)
    private val consuming = AtomicBoolean(false)

    /**
     * One message at a time across every entry point (notification inbox, SMS receiver, debug simulator, Test tab):
     * dedup, POS reconciliation and cash-flow classification never interleave for two messages.
     */
    private val processLock = Mutex()

    /** Event-driven entry point: returns immediately; never blocks the caller's (main) thread. */
    fun submit(msg: IncomingMessage) {
        if (consuming.compareAndSet(false, true)) {
            scope.launch {
                for (m in inbox) {
                    runCatching { process(m) }.onFailure { AppLog.e("Process message failed", it) }
                }
            }
        }
        // Bounded inbox (backpressure): a burst beyond the buffer waits in a suspended send instead of being
        // dropped (a money notification must never be lost) or growing memory without limit.
        if (!inbox.trySend(msg).isSuccess) scope.launch { inbox.send(msg) }
    }

    suspend fun process(msg: IncomingMessage): ProcessOutcome = processLock.withLock { processLocked(msg) }

    private suspend fun processLocked(msg: IncomingMessage): ProcessOutcome {
        val settings = settingsRepository.current()
        val bankParser = BankFilter.findBankParser(settings, msg.source, msg.origin)
            ?: return ProcessOutcome.Ignored("Không thuộc ngân hàng được chọn / nguồn đang tắt")
        val bank = bankParser.bank

        val parse = bankParser.parse(msg.title, msg.text, msg.source)
        // Thông báo cũ (ngân hàng gửi trễ / đẩy lại): bỏ hẳn, không lưu lịch sử, không ghi log nội dung.
        if (isStale(msg, parse)) return ProcessOutcome.Ignored("Thông báo cũ")
        AppLog.sensitive("parse ${bank.id} ${msg.source}: status=${parse.status} type=${parse.type} amount=${parse.amount}")

        when (parse.status) {
            ParseStatus.IGNORED_OTP -> return ProcessOutcome.Ignored("OTP")
            ParseStatus.NOT_TRANSACTION -> return ProcessOutcome.Ignored(parse.reason ?: "Không phải giao dịch")
            else -> Unit
        }

        val candidate = DedupRecord(
            bankId = bank.id,
            source = msg.source,
            transactionId = parse.transactionId,
            accountMasked = parse.accountMasked,
            amount = parse.amount ?: 0L,
            type = parse.type,
            description = parse.description,
            balance = parse.balance,
            receivedAt = msg.receivedAt,
            transactionTime = parse.transactionTime,
            notificationKey = msg.notificationKey,
            contentHash = contentHash(msg.title, msg.text)
        )

        val outcome = transactionRepository.insertWithDedup(candidate, settings.duplicateWindowMillis) { decision ->
            TransactionEntity(
                bankId = bank.id,
                transactionId = parse.transactionId,
                accountMasked = parse.accountMasked,
                amount = parse.amount ?: 0L,
                transactionType = parse.type.name,
                description = parse.description,
                source = msg.source.name,
                receivedAt = msg.receivedAt,
                transactionTime = parse.transactionTime,
                deduplicationKey = DuplicateDetector.buildKey(candidate),
                speechStatus = decideSpeech(parse, decision, settings, msg.receivedAt).name,
                duplicateStatus = decision.status.name,
                parseStatus = parse.status.name,
                balanceAfter = parse.balance,
                notificationKey = msg.notificationKey,
                contentHash = candidate.contentHash,
                uniqueTxKey = DuplicateDetector.strongKey(candidate),
                duplicateOfId = decision.matchedId,
                note = listOfNotNull(
                    SIMULATED_LABEL.takeIf { msg.simulated },
                    parse.reason ?: decision.reason.takeIf { decision.status != DuplicateStatus.UNIQUE }
                ).joinToString(" ").ifEmpty { null }
            )
        }

        return when (outcome) {
            InsertOutcome.Replay -> ProcessOutcome.Ignored("Thông báo đã xử lý trước đó")
            is InsertOutcome.Inserted -> {
                val entity = outcome.entity
                // Đối soát: chỉ giao dịch tiền vào, phân tích OK, không trùng (mỗi GD ngân hàng đúng một lần).
                val posRepo = pos
                val paid = if (posRepo != null && entity.duplicate == DuplicateStatus.UNIQUE && entity.type == TransactionType.CREDIT &&
                    parse.status == ParseStatus.OK && entity.amount > 0
                ) {
                    runCatching {
                        posRepo.onIncomingCredit(entity.id, bank.id, entity.accountMasked, entity.amount, entity.description,
                            entity.receivedAt, listOfNotNull(msg.title, msg.text).joinToString("\n"))
                    }.onFailure { AppLog.e("Đối soát đơn lỗi", it) }.getOrNull()
                } else null
                val shouldSpeak = entity.speech == SpeechStatus.PENDING
                if (entity.speech == SpeechStatus.SKIPPED_QUIET && entity.type == TransactionType.CREDIT && settings.quietVibrate) {
                    runCatching { quietAlert?.invoke() }
                }
                if (shouldSpeak) speakTransaction(entity, bank.spokenName, settings, paid?.let { PosSpeech.paidText(it.orderSeq, it.amount) })
                // Phân loại thu chi sau khi đã đọc: lỗi ở đây không được ảnh hưởng loa.
                if (cashFlow != null && entity.duplicate != DuplicateStatus.DUPLICATE && parse.status == ParseStatus.OK &&
                    entity.type != TransactionType.UNKNOWN && entity.amount > 0
                ) runCatching { cashFlow?.classifyNew(entity.id) }.onFailure { AppLog.e("Phân loại thu chi lỗi", it) }
                ProcessOutcome.Saved(entity, parse, outcome.decision, shouldSpeak)
            }
        }
    }

    private fun decideSpeech(parse: ParseResult, decision: DedupDecision, s: AppSettings, now: Long): SpeechStatus = when {
        !parse.isSpeakable -> SpeechStatus.SKIPPED_NEEDS_REVIEW
        decision.status == DuplicateStatus.DUPLICATE -> SpeechStatus.SKIPPED_DUPLICATE
        decision.status == DuplicateStatus.SUSPECTED && !s.speakSuspectedDuplicates -> SpeechStatus.SKIPPED_SUSPECTED
        !s.speakerEnabled -> SpeechStatus.SKIPPED_SPEAKER_OFF
        parse.type == TransactionType.DEBIT && !s.announceDebit -> SpeechStatus.SKIPPED_DEBIT
        parse.type == TransactionType.CREDIT && !s.announceCredit -> SpeechStatus.SKIPPED_CREDIT_OFF
        parse.type != TransactionType.CREDIT && parse.type != TransactionType.DEBIT -> SpeechStatus.SKIPPED_NEEDS_REVIEW
        s.quietEnabled && QuietHours.isQuietAt(now, s.quietStart, s.quietEnd, s.quietDays) -> SpeechStatus.SKIPPED_QUIET
        else -> SpeechStatus.PENDING
    }

    private fun speakTransaction(entity: TransactionEntity, bankName: String, settings: AppSettings, overrideText: String? = null) {
        val text = overrideText ?: SpeechTextBuilder.build(entity.amount, entity.type, bankName, entity.description, settings.speechOptions)
        tts.setSpeechRate(settings.speechRate)
        tts.setVolume(settings.volume)
        tts.speak(text, utteranceId = "tx-${entity.id}") { ok ->
            scope.launch {
                transactionRepository.updateSpeechStatus(entity.id, if (ok) SpeechStatus.SPOKEN else SpeechStatus.FAILED)
            }
        }
    }

    companion object {
        const val SIMULATED_LABEL = "[Giả lập]"

        /** Banks send a handful of notifications per minute; 256 covers a large burst after the phone wakes up. */
        const val INBOX_CAPACITY = 256

        /** Thông báo/giao dịch cũ hơn mức này (so với lúc nhận) bị bỏ qua hoàn toàn: không lưu, không đọc. */
        const val STALE_MS = 10 * 60 * 1000L

        /**
         * Thông báo cũ: ngân hàng tạo thông báo từ lâu (app ngân hàng bị hệ thống ép ngủ rồi đẩy dồn),
         * hoặc thời gian giao dịch ghi trong nội dung đã quá [STALE_MS].
         */
        fun isStale(msg: IncomingMessage, parse: ParseResult): Boolean {
            val now = msg.receivedAt
            val posted = msg.postedAt
            if (posted != null && posted > 0 && now - posted > STALE_MS) return true
            val tx = parse.transactionTime
            return tx != null && now - tx > STALE_MS
        }

        /** Hash một chiều của nội dung thô: chỉ dùng để nhận ra thông báo bị post lại. */
        fun contentHash(title: String?, text: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            val bytes = md.digest(("${title.orEmpty()}\u0000$text").toByteArray(Charsets.UTF_8))
            return bytes.take(12).joinToString("") { "%02x".format(it) }
        }
    }
}
