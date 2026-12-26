# Thiết kế: Phiên bán hàng, đơn hàng QR và đối soát (theo BRD v1.0 – 19/12/2026)

Tài liệu này cụ thể hoá BRD thành thiết kế đang chạy trong app. Mọi chỗ BRD để **TBD**, nếu đã có quyết định thì ghi nguồn
(người dùng chốt ngày 19/12/2026), nếu là diễn giải của người làm thì ghi rõ **[Diễn giải]**.

## 0. Quyết định đã chốt thêm (ngoài BRD)

| Vấn đề | Quyết định | Nguồn |
|---|---|---|
| "Backend" chạy ở đâu | **Trên chính điện thoại loa** (Kotlin + Room). App vẫn **không có quyền Internet**. OWNER/STAFF dùng chung máy, đăng nhập bằng PIN. | Người dùng |
| Phương án B (giao dịch đến sau khi QR hết hạn) | Đúng mã đơn + đúng tài khoản + đúng số tiền + đơn chưa thanh toán → **vẫn PAID**, ghi cờ `late = true` ("đến muộn"). | Người dùng |
| Thời hạn QR mặc định | **Không hết hạn** (0 phút). Có thể đặt số phút trong Cài đặt bán hàng. | Người dùng |
| Quyền STAFF còn TBD | **Hạn chế tối đa**: chỉ tạo đơn, sinh QR, xem đơn của phiên đang mở. Không sửa/huỷ đơn, không xem giao dịch/ngoại lệ/nhật ký. | Người dùng |
| Quyền quản lý tài khoản ngân hàng (TBD) | Chỉ OWNER. | [Diễn giải] – chọn phương án hạn chế |
| Trạng thái phiên (TBD) | Chỉ `OPEN` → `CLOSED`, không mở lại. Có thể có nhiều phiên mở cùng lúc. | [Diễn giải] – tối thiểu |
| Huỷ đơn, hoàn tiền (TBD) | Hoàn tiền **chưa làm**. Huỷ đơn **chỉ** cho đơn còn chờ của phiên đã đóng (QR sinh thừa), xem mục 5a. | BRD mục 10; người dùng chốt 20/12/2026 |

## 1. Mô hình dữ liệu (Room, DB version 4)

```
pos_users            (id, name UNIQUE, role OWNER|STAFF, pinHash, pinSalt, active, createdAt)
pos_bank_accounts    (id, bankBin, bankCode, bankShortName, accountNumber, accountName?, active, createdAt)
pos_sessions         (id, number UNIQUE, code UNIQUE, name, status OPEN|CLOSED, openedAt, openedBy, closedAt?, closedBy?)
pos_orders           (id, number UNIQUE, seq, code UNIQUE, sessionId→pos_sessions, amount, bankAccountId→pos_bank_accounts,
                      status, note?, createdAt, updatedAt, createdBy, paidTransactionId?)
pos_order_qrs        (id, orderId→pos_orders, bankAccountId, includeAmount, amount?, reference,
                      createdAt, expiresAt?, createdBy)
pos_transactions     (id, speakerTransactionId UNIQUE→transactions, bankId, accountMasked?, amount, description?,
                      reference?, receivedAt, orderId?, status, reason, late, createdAt, updatedAt)
pos_audit_logs       (id, at, actorId?, actorName, actorRole, action, sessionId?, orderId?, transactionId?, detail)
```

```
pos_sessions 1 ─── * pos_orders 1 ─── * pos_order_qrs
                         │ 1
                         └── * pos_transactions ─── 1 transactions (lịch sử loa)
pos_bank_accounts 1 ─── * pos_orders
pos_audit_logs: ghi lại mọi thao tác nghiệp vụ (tham chiếu mềm tới session/order/transaction)
```

* **Mã phiên** = ngày mở `ddMMyy` + `S` + số thứ tự phiên trong ngày, ví dụ `201226S1` = phiên 1 ngày 20/12/26.
  Tự sinh, không nhập tên phiên (cột `name` chỉ còn cho dữ liệu cũ, phiên mới ghi bằng mã). Ngày theo giờ trên máy.
  Tối đa 999 phiên/ngày.
* **Mã đơn** = mã phiên + `D` + số thứ tự đơn trong phiên (`seq`, đếm lại từ 1 mỗi phiên), ví dụ `201226S1D3`.
  Tối đa 99.999 đơn/phiên. Loa đọc "Đơn hàng số {seq} …".
* `number` của phiên/đơn vẫn tăng toàn hệ thống nhưng chỉ dùng nội bộ, để nhận mã QR cũ.
* Nâng cấp v3→v4: mọi phiên có sẵn được gán mã theo ngày mở (phiên mở trước được số nhỏ hơn), đơn trong phiên được
  đánh `seq` lại từ 1 theo thứ tự tạo.
* `pos_transactions.speakerTransactionId` là UNIQUE, nên một giao dịch ngân hàng chỉ vào đối soát **một lần**,
  kể cả khi nhận cả SMS lẫn thông báo app (bộ chống trùng của loa chặn trước, UNIQUE chặn lần cuối).

## 2. Mã định danh trong QR

Nội dung chuyển khoản (tag 62.08) = `BMS` + mã đơn, ví dụ `BMS201226S1D3`: chỉ gồm A-Z và 0-9, tối đa 19 ký tự (giới hạn 25).
Khi đối soát, app tìm trên **toàn bộ nội dung** thông báo/SMS (ngân hàng thường thêm tiền tố như `MBVCB.123.NGUYEN VAN A`),
không phân biệt hoa/thường, cho phép ngân hàng chèn khoảng trắng:

* Mã mới: `(?<![A-Z0-9])BMS\s?(\d{6})\s?S\s?(\d{1,3})\s?D\s?(\d{1,5})(?!\d)` → tìm đơn theo mã đơn.
* Mã cũ (QR sinh trước bản v4): `(?<![A-Z0-9])BMS\s?(\d{1,6})\s?D\s?(\d{1,9})(?!\d)` → tìm đơn theo `number` nội bộ,
  số phiên trong mã phải khớp `number` của phiên (nếu không thì `SESSION_MISMATCH`). Hai regex không bắt nhầm của nhau.

## 3. Máy trạng thái

### Đơn hàng (`pos_orders.status`)
```
PENDING ──(giao dịch đúng tiền, kể cả đến muộn)──────────────▶ PAID
PENDING ──(thừa tiền / sai tài khoản / sai phiên / đã có GD trước)▶ MANUAL_REVIEW
MANUAL_REVIEW ──(OWNER Confirm PAID)──▶ PAID
MANUAL_REVIEW ──(OWNER Reject / Link đi đơn khác, không còn GD chờ)──▶ PENDING
PENDING ──(OWNER Confirm PAID giao dịch thiếu tiền)──▶ PAID
PENDING ──(phiên đã đóng, chưa có GD, OWNER "Đã chuyển khoản")──▶ PAID   (không có paidTransactionId)
PENDING ──(phiên đã đóng, chưa có GD, OWNER "Xoá đơn (QR thừa)")──▶ CANCELLED
PAID: trạng thái cuối. Giao dịch đến sau đó KHÔNG đổi đơn (thành ngoại lệ SECOND_PAYMENT).
CANCELLED: trạng thái cuối, mọi QR bị vô hiệu. Giao dịch đến sau đó → MANUAL_REVIEW/ORDER_CANCELLED, đơn giữ CANCELLED
           (OWNER vẫn có thể Confirm PAID nếu tiền thật sự là của đơn này, hoặc Reject / Link sang đơn khác).
```

### Giao dịch đối soát (`pos_transactions.status`)
| status | Ý nghĩa | Ngoại lệ? |
|---|---|---|
| `AUTO_PAID` | Tự động xác nhận đơn | Không |
| `UNDERPAID` | Thiếu tiền, đơn vẫn PENDING | Có |
| `MANUAL_REVIEW` | Cần OWNER xử lý (thừa tiền, lần 2, sai TK, sai phiên, OWNER đã liên kết) | Có |
| `UNMATCHED` | Không tìm thấy đơn (không có mã / mã không tồn tại / nhiều mã) | Có |
| `RESOLVED_PAID` | OWNER đã Confirm PAID | Không |
| `REJECTED` | OWNER đã từ chối | Không |

Lý do (`reason`): `EXACT`, `UNDERPAID`, `OVERPAID`, `SECOND_PAYMENT`, `ACCOUNT_MISMATCH`, `SESSION_MISMATCH`,
`NO_REFERENCE`, `ORDER_NOT_FOUND`, `MULTIPLE_REFERENCES`, `ORDER_CANCELLED`, `LINKED_BY_OWNER`.

## 4. Quy tắc đối soát (theo thứ tự, BRD 6.1)

Chỉ đối soát giao dịch **tiền vào**, phân tích OK, **không trùng** (UNIQUE), khi đã thiết lập bán hàng (có OWNER).

1. Lưu `pos_transactions` (kể cả khi không thấy đơn, BRD 6.2).
2. Không có mã → `UNMATCHED/NO_REFERENCE`. Nhiều mã khác nhau → `UNMATCHED/MULTIPLE_REFERENCES`.
3. Mã đơn không tồn tại → `UNMATCHED/ORDER_NOT_FOUND`. **Không bao giờ ghép đơn chỉ theo số tiền.**
4. Mã cũ: số phiên trong mã khác phiên của đơn → `MANUAL_REVIEW/SESSION_MISMATCH`. Mã mới chứa sẵn mã phiên, nên cùng số đơn ở phiên khác là đơn khác (`ORDER_NOT_FOUND` nếu không có).
5. Tài khoản: ngân hàng của giao dịch phải trùng ngân hàng của tài khoản nhận; nếu thông báo có 4 số cuối thì phải
   khớp → nếu không thì `MANUAL_REVIEW/ACCOUNT_MISMATCH`. **[Diễn giải]** Thông báo không ghi số tài khoản thì chỉ
   so ngân hàng.
6. Đơn đã PAID **hoặc đã có giao dịch khác gắn vào (chưa bị từ chối)** → `MANUAL_REVIEW/SECOND_PAYMENT`.
   **[Diễn giải]** "Chuyển lần thứ hai" được hiểu chặt: mọi giao dịch thứ hai cho cùng đơn đều cần OWNER,
   kể cả khi lần đầu thiếu tiền. Đây là cách an toàn nhất với quy tắc "không cộng dồn".
7. Thiếu tiền → `UNDERPAID`, đơn giữ PENDING. Thừa tiền → `MANUAL_REVIEW/OVERPAID`.
8. Đúng tiền → `AUTO_PAID`, đơn PAID. Nếu **mọi** QR của đơn đều đã hết hạn tại thời điểm nhận → `late = true`
   (Phương án B: vẫn PAID).
9. Đơn PAID → loa đọc "Đơn {số} đã thanh toán {số tiền} đồng" thay cho câu báo thường.

Đơn chuyển sang `MANUAL_REVIEW` ở bước 4, 5, 7 (thừa tiền) nếu đang PENDING.

## 5. Thao tác OWNER với ngoại lệ (BRD 7.2), luôn ghi audit log

| Thao tác | Điều kiện | Kết quả |
|---|---|---|
| **Confirm PAID** | GD đang là ngoại lệ, đã gắn đơn, đơn **chưa** PAID | Đơn PAID (`paidTransactionId`), GD `RESOLVED_PAID`, loa đọc xác nhận |
| **Reject** | GD đang là ngoại lệ | GD `REJECTED`; đơn MANUAL_REVIEW → PENDING nếu không còn GD chờ |
| **Link** | GD đang là ngoại lệ; đơn đích chưa PAID | Gắn GD sang đơn đích, `MANUAL_REVIEW/LINKED_BY_OWNER`; đơn cũ được trả về PENDING nếu cần; đơn đích PENDING → MANUAL_REVIEW. Sau đó OWNER Confirm hoặc Reject. |

Một đơn chỉ PAID một lần: Confirm bị chặn nếu đơn đã PAID. Không Link được sang đơn đã huỷ.

## 5a. Đơn còn chờ thanh toán khi phiên đã đóng (QR sinh thừa)

Sau mỗi đơn PAID, app tự tạo đơn không định số tiền + QR cho khách tiếp theo, nên khi đóng phiên thường còn lại
đơn PENDING có QR mà không ai quét. Ở màn hình phiên đã đóng (và màn hình đơn), OWNER thấy hai nút cho mỗi đơn đó:

| Nút | Điều kiện | Kết quả |
|---|---|---|
| **Đã chuyển khoản** | Phiên CLOSED, đơn PENDING, **không có GD nào gắn vào** (trừ REJECTED) | Đơn PAID, số tiền = số tiền đơn, hoặc số OWNER nhập nếu đơn không định số tiền; QR bị đóng. Audit `CONFIRM_LEFTOVER_PAID`. Loa không đọc. |
| **Xoá đơn (QR thừa)** | Như trên | Đơn CANCELLED (xoá mềm, vẫn giữ trong DB và nhật ký), QR bị đóng, không sinh QR mới được. Audit `CANCEL_LEFTOVER_ORDER`. |

Đơn đã có giao dịch (ví dụ thiếu tiền) hoặc đang MANUAL_REVIEW thì không hiện hai nút này, phải xử lý ở *Giao dịch cần xử lý*.
"Đã chuyển khoản" không có giao dịch loa đi kèm, nên nếu sau đó giao dịch thật về thì sẽ thành `SECOND_PAYMENT` cho OWNER xem.

## 6. Phân quyền (RBAC)

| Quyền | OWNER | STAFF |
|---|---|---|
| Mở / đóng phiên | ✔ | ✘ |
| Xem phiên đã đóng | ✔ | ✘ |
| Tạo đơn (phiên đang mở) | ✔ | ✔ |
| Sinh QR | ✔ | ✔ (đơn chưa PAID, phiên đang mở) |
| Xem đơn của phiên đang mở | ✔ | ✔ (trạng thái + QR, không thấy giao dịch) |
| Xem giao dịch, ngoại lệ | ✔ | ✘ |
| Confirm / Reject / Link | ✔ | ✘ |
| Tài khoản ngân hàng, nhân viên, nhật ký, cài đặt bán hàng | ✔ | ✘ |

* **Đăng nhập (12/2026): đã bỏ PIN.** Đang chuyển sang phân quyền theo tài khoản đăng nhập app (docs/AUTH_DESIGN.md).
  Tạm thời: đã đăng nhập app là vào thẳng Bán hàng với vai trò **OWNER**: dùng OWNER đang có, chưa có thì tạo theo tên
  tài khoản. Không còn màn nhập PIN, đổi PIN, đặt PIN nhân viên; thêm nhân viên chỉ cần tên và vai trò (mã PIN ngẫu nhiên,
  không ai biết, chỉ để giữ cấu trúc dữ liệu). Đăng xuất ở "Tài khoản của tôi" thoát cả Bán hàng lẫn tài khoản app; loa vẫn báo tiền.
* (Cũ, chưa dùng) PIN 4–8 số, lưu dạng PBKDF2-SHA256 + salt riêng từng người. Sai 5 lần → khoá 30 giây.
* Phải luôn còn ít nhất một OWNER đang hoạt động.

## 7. Nhật ký thao tác (audit)

Ghi: thiết lập OWNER, đăng nhập/đăng xuất, thêm/khoá nhân viên, đổi PIN, thêm/sửa tài khoản ngân hàng, mở/đóng phiên,
tạo đơn, sinh QR, đối soát tự động (kết quả), Confirm/Reject/Link. Mỗi dòng có người thực hiện, vai trò, thời gian,
phiên/đơn/giao dịch liên quan và chi tiết. Nhật ký chỉ thêm, không có chức năng sửa/xoá trong app.

## 8. Ngoài phạm vi bản này (BRD TBD)

Huỷ đơn của phiên đang mở, sửa đơn, hoàn tiền, mở lại phiên, đồng bộ nhiều máy, báo cáo doanh thu.
