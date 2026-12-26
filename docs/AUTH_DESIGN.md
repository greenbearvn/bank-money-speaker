# Tài khoản (Đăng nhập / Đăng ký / Quên mật khẩu)

Theo thiết kế "Loa Báo Tiền — Đăng nhập, Đăng ký tài khoản, Xác thực số điện thoại, Quên mật khẩu, Đặt lại mật khẩu, Đăng ký thành công".

## Nguyên tắc

* App **không có quyền Internet**, nên tài khoản lưu **ngay trên máy** (DataStore `accounts`): họ tên, số điện thoại chuẩn hoá `+84…`, mật khẩu **băm PBKDF2-HMAC-SHA256** (120.000 vòng, salt 16 byte ngẫu nhiên). Không lưu mật khẩu dạng chữ.
* Chưa đăng nhập: chỉ hiện các màn tài khoản. **Loa vẫn báo tiền ở nền** (dịch vụ đọc thông báo không phụ thuộc đăng nhập).
* "Ghi nhớ đăng nhập": bật → lần sau mở app vào thẳng; tắt → chỉ đăng nhập trong lần mở này.
* Đăng xuất: Cài đặt › Tài khoản.

## Quy tắc

| | |
|---|---|
| Số điện thoại | Di động Việt Nam: 9 số sau +84, đầu 3/5/7/8/9; nhận "0912…", "+84 912…", "84912…" |
| Mật khẩu | Ít nhất 8 ký tự; xác nhận phải khớp |
| Đăng ký | Họ tên, số chưa có tài khoản, đồng ý điều khoản → xác thực OTP → tạo tài khoản, đăng nhập, màn "Đăng ký thành công" |
| OTP | 6 số, hết hạn 5 phút, gửi lại sau 45 giây, sai tối đa 5 lần (phải gửi lại mã mới) |
| Đăng nhập sai | Sai 5 lần liên tiếp với cùng số → khoá 60 giây |
| Quên mật khẩu | Số đã có tài khoản → OTP → mật khẩu mới → "Đổi mật khẩu thành công" → Đăng nhập |

## Thiết lập loa báo tiền (tài khoản mới)

* Mỗi tài khoản có cờ `setupDone`. Đăng nhập / đăng ký xong mà chưa thiết lập → màn **"Thiết lập loa báo tiền"** 3 bước:
  1. **Cho phép nhận thông báo**: hộp giải thích → Đồng ý → mở cài đặt quyền của máy; quay lại app thì tự kiểm tra quyền thật.
  2. **Chọn ngân hàng**: danh sách app ngân hàng / ví đã cài (app tự theo dõi) → Xác nhận.
  3. **Thử âm thanh**: đọc thử một câu báo tiền với giọng, tốc độ, âm lượng đang cài.
* Huy hiệu "Bước n/3" theo bước đầu tiên chưa xong. "Tiếp tục" làm bước đang chờ; xong cả 3 → vào Trang chủ và không hiện lại.
* "Thiết lập sau" (và "Vào trang chủ" ở màn Chào mừng): bỏ qua lần này; mở app lần sau màn thiết lập hiện lại cho tới khi xong.

## Chưa làm được khi chưa có máy chủ

* **Gửi OTP qua SMS**: cần máy chủ + nhà cung cấp SMS (và quyền Internet). Tạm thời mã hiện ngay trên màn xác thực, ghi rõ "Chưa có máy chủ gửi SMS".
* **Tiếp tục với Google**: cần Internet + máy chủ xác thực; bấm vào app giải thích chưa hỗ trợ.
* Tài khoản chỉ ở trên một máy (không đồng bộ giữa các máy).

## Tài khoản admin tạm

Chỉ bản debug, xem `docs/DEV_ACCOUNT.md`.
