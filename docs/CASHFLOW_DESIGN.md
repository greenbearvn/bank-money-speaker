# Thu chi: phân loại dòng tiền, nhà cung cấp, đơn nhập hàng

Tài liệu nghiệp vụ và thiết kế cho menu **Bán hàng › Thu chi** (chỉ chủ cửa hàng). Mọi dữ liệu nằm trên máy, app vẫn không có quyền Internet.

## 1. Phân tích vấn đề

| Vấn đề | Hệ quả | Cách xử lý |
|---|---|---|
| Nội dung chuyển khoản do người dùng gõ tuỳ ý ("ck", "tien", "a oi") | Không thể phân loại chỉ bằng nội dung | Nhiều lớp nhận diện có thứ tự ưu tiên, cuối cùng là người dùng chọn |
| Thông báo **tiền ra** của đa số ngân hàng không có STK người nhận, chỉ có số tiền và nội dung | Quy tắc "STK đã đăng ký" chỉ chạy được khi STK hoặc tên người nhận xuất hiện trong nội dung (nhiều ngân hàng ghi "chuyen tien toi NGUYEN VAN A 0123456789") | Dò STK (bỏ dấu cách, chấm) và tên chủ tài khoản trong nội dung; không thấy thì chuyển xuống lớp sau |
| App không lưu nguyên văn thông báo (bảo mật) | Chỉ còn phần nội dung (ND) đã tách | Phân loại dựa trên nội dung + loại GD + số tiền |
| Tự động có thể sai | Báo cáo sai, công nợ sai | Phân loại tự động luôn ghi rõ "Tự động: <lý do>", người dùng sửa được; lựa chọn của người dùng **không bao giờ** bị tự động ghi đè |
| Chi tiêu cá nhân là thông tin nhạy cảm | Nhân viên không được xem | Chỉ tài khoản chủ cửa hàng (PIN) mở được Thu chi; mọi thao tác ghi nhật ký |
| Một lần chuyển khoản trả nhiều đơn nhập, một đơn trả nhiều lần | Không gắn được 1-1 | Bảng phân bổ `purchase_payments` (nhiều-nhiều, mỗi dòng một số tiền) |
| Giao dịch trùng / chưa rõ số tiền | Cộng sai tổng | Không đưa vào Thu chi (giống tổng theo ngày ở Lịch sử) |

## 2. Danh mục giao dịch (cố định trong code, `CashCategory`)

| Nhóm | Loại | Chiều |
|---|---|---|
| Doanh thu | Bán hàng | Tiền vào |
| Nhập hàng | Thanh toán đầu mối · Đặt cọc nhập hàng · Thanh toán công nợ | Tiền ra |
| Chi phí kinh doanh | Tiền thuê mặt bằng · Điện, nước · Lương nhân viên · Vận chuyển · Chi phí khác | Tiền ra |
| Chi tiêu cá nhân | Mua sắm cá nhân · Chuyển tiền người thân | Tiền ra |
| Khác | Thu khác (vào) · Chuyển giữa tài khoản (vào/ra) · Chưa phân loại | |

## 3. Quy tắc tự phân loại (`CashFlowClassifier`), theo thứ tự ưu tiên

1. **STK người nhận đã đăng ký** (tiền ra): STK của nhà cung cấp xuất hiện trong nội dung → *Thanh toán đầu mối* + NCC. Nếu không có STK, thử **tên chủ tài khoản** (ít nhất 2 từ, chỉ khi khớp đúng một NCC).
2. **Mã đơn nhập** `PNH000125` trong nội dung → *Thanh toán công nợ* + NCC của đơn, và **tự phân bổ** tiền vào các đơn đó (theo thứ tự trong nội dung, không vượt số còn nợ). Chỉ tự phân bổ ở lần phân loại đầu tiên.
3. **Từ khoá**: quy tắc người dùng tự tạo (từ dài khớp trước), rồi từ khoá có sẵn ("dat coc", "cong no", "tien hang", "thue nha", "tien dien", "tra luong"...).
4. **Lịch sử**: giao dịch trước đó có cùng nội dung (bỏ số) đã được người dùng phân loại → dùng lại.
5. Tiền vào không khớp gì → *Bán hàng* (mặc định của cửa hàng). Tiền ra không khớp gì → **Chưa phân loại**, chờ người dùng.

Khi người dùng phân loại tay, có thể bật **"Ghi nhớ cho lần sau"** với một từ khoá (gợi ý sẵn từ nội dung) → tạo quy tắc lớp 3.
Sau khi thêm/sửa NCC, quy tắc hay đơn nhập, app chạy lại tự phân loại cho các giao dịch **chưa được người dùng chọn**.

## 3b. Gợi ý theo người nhận / người chuyển (chỉ gợi ý, không tự xác nhận)

* Tên người ở đầu bên kia được tách từ nội dung chuyển khoản (`Counterparty`): sau "tới / đến / cho / từ / người nhận", hoặc một cụm chữ IN HOA 2–5 từ ("NGUYEN VAN A"). Mã dính số (BMS…, FT…) và từ thường gặp (chuyen, tien, ck…) bị bỏ.
* Lịch sử = các giao dịch **người dùng đã tự phân loại** với cùng tên (`CounterpartySuggester`):
  * ≥ 2 giao dịch và ≥ 80% cùng một loại → gợi ý mạnh: "12 giao dịch trước đều là nhập hàng".
  * Lẫn lộn → gợi ý yếu: "3/5 giao dịch trước là mua sắm cá nhân · chưa chắc chắn".
  * Chưa có → "Cần xác nhận".
* Mọi gợi ý đều cần người dùng bấm **Xác nhận** (áp cho tất cả giao dịch đang chờ của người đó, có Hoàn tác) hoặc chọn loại khác. Hộp thoại phân loại chọn sẵn loại được gợi ý, vẫn phải bấm Lưu.
* Dữ liệu mẫu (bản debug): tab Kiểm thử › "Tạo dữ liệu mẫu: gợi ý thu chi", hoặc `adb shell am broadcast -n vn.bankmoneyspeaker/.sms.DebugSmsSimulatorReceiver -a vn.bankmoneyspeaker.DEBUG_SMS --ez cashflow_demo true`. Xoá bằng "Xoá tất cả giao dịch giả lập".

## 4. Nhà cung cấp

Tên, số điện thoại, nhóm hàng, hạn mức công nợ, ghi chú, danh sách tài khoản nhận tiền (ngân hàng, STK, tên chủ TK). Hiển thị STK dạng `1234****`.
Mỗi NCC có: tổng nhập (tổng các đơn nhập), đã chuyển (tiền ra đã gắn NCC), còn nợ (tổng còn lại của đơn nhập). Còn nợ vượt hạn mức → cảnh báo đỏ, cảnh báo cả khi tạo đơn nhập mới.

## 5. Đơn nhập hàng và công nợ

* Mã tự sinh `PNH000001`, `PNH000002`... Ghi mã này vào nội dung chuyển khoản thì app tự trừ nợ.
* Trạng thái tính từ số đã trả: Chưa thanh toán → Còn công nợ → Đã thanh toán; Đã huỷ (chỉ huỷ được khi chưa có thanh toán).
* Thanh toán: từ một giao dịch tiền ra (chỉ dùng phần chưa phân bổ của giao dịch) hoặc tiền mặt. Không cho trả vượt số còn nợ.
* Khi phân loại một giao dịch vào NCC có đơn đang nợ, có thể chọn "Trừ vào công nợ": tiền được phân bổ cho các đơn cũ nhất trước.
* Xoá lịch sử giao dịch không làm mất thanh toán: dòng thanh toán giữ số tiền, chỉ mất liên kết tới giao dịch.

## 6. Dữ liệu (Room v5)

`suppliers`, `supplier_accounts`, `cash_classifications` (1 dòng / giao dịch, xoá theo giao dịch), `cash_rules`, `purchase_orders`, `purchase_payments`.

## 7. Giới hạn đã biết

* Độ chính xác của lớp 1 phụ thuộc ngân hàng có ghi STK / tên người nhận trong thông báo hay không.
* Không có thông báo hệ thống khi có giao dịch chưa phân loại (tránh xin thêm quyền); số giao dịch chờ phân loại hiện trên màn Bán hàng của chủ cửa hàng.
* Tiền mặt chỉ ghi được dưới dạng thanh toán đơn nhập, chưa có sổ thu chi tiền mặt riêng.
