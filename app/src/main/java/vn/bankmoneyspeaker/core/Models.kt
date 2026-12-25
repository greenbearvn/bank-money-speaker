package vn.bankmoneyspeaker.core

/** Loại giao dịch. */
enum class TransactionType { CREDIT, DEBIT, UNKNOWN }

/** Nguồn nhận dữ liệu giao dịch. */
enum class TransactionSource { NOTIFICATION, SMS }

/** Kết quả phân tích nội dung. */
enum class ParseStatus {
    /** Nhận diện rõ ràng số tiền + loại giao dịch. */
    OK,
    /** Có dấu hiệu giao dịch nhưng không rõ ràng -> lưu lại, không phát âm thanh. */
    NEEDS_REVIEW,
    /** Tin nhắn/ thông báo OTP, mã xác thực -> bỏ qua hoàn toàn, không lưu. */
    IGNORED_OTP,
    /** Không phải giao dịch (quảng cáo, thông báo số dư...) -> bỏ qua, không lưu. */
    NOT_TRANSACTION
}

/** Trạng thái phát âm thanh của một giao dịch. */
enum class SpeechStatus {
    PENDING,
    SPOKEN,
    FAILED,
    SKIPPED_SPEAKER_OFF,
    SKIPPED_DEBIT,
    SKIPPED_DUPLICATE,
    SKIPPED_SUSPECTED,
    SKIPPED_NEEDS_REVIEW,
    /** Không còn dùng (thông báo cũ giờ bị bỏ hẳn, không lưu); giữ lại để đọc được dữ liệu cũ. */
    SKIPPED_STALE,
    /** Trong khoảng giờ im lặng -> lưu nhưng không đọc. */
    SKIPPED_QUIET,
    /** Tắt "Thông báo tiền vào" trong Cài đặt -> lưu nhưng không đọc. */
    SKIPPED_CREDIT_OFF
}

/** Trạng thái chống trùng. */
enum class DuplicateStatus {
    UNIQUE,
    /** Chắc chắn trùng (cùng mã giao dịch, hoặc cùng thông báo được cập nhật lại...). */
    DUPLICATE,
    /** Nghi trùng: giống nhau nhưng không đủ thông tin để khẳng định. */
    SUSPECTED
}
