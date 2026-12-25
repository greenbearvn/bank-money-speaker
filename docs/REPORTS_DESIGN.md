# Báo cáo › Tổng quan (báo cáo dòng tiền tháng)

Menu **Bán hàng › Báo cáo**, mục đầu tiên **Tổng quan**. Chỉ chủ cửa hàng (quyền `VIEW_REPORTS`, nhân viên không có). Số liệu tính trên máy từ lịch sử giao dịch và phân loại Thu chi (docs/CASHFLOW_DESIGN.md).

## 1. Phân tích nghiệp vụ

| Câu hỏi của chủ cửa hàng | Chỉ số trên màn hình |
|---|---|
| Tháng này vào bao nhiêu tiền? | **Tổng tiền vào** = tổng giao dịch tiền vào trong tháng |
| Tháng này chi ra bao nhiêu? | **Tổng tiền ra** = tổng giao dịch tiền ra trong tháng |
| Lời hay lỗ về tiền mặt? | **Dòng tiền ròng** = vào − ra. Dương: xanh, dấu +. Âm: đỏ, dấu − |
| Tiền ra đi đâu? | **Cơ cấu tiền ra**: biểu đồ tròn + danh sách số tiền, % theo nhóm |
| Số liệu có đáng tin chưa? | **N giao dịch chưa phân loại · tổng tiền**: bấm vào mở Thu chi để phân loại |

Quy tắc số liệu:

* Cùng quy tắc đếm với Lịch sử và Thu chi: bỏ giao dịch **trùng** và giao dịch **chưa đọc rõ số tiền**. Giao dịch giả lập (bản debug) vẫn được tính để thử.
* Tháng theo giờ trên điện thoại (00:00 ngày 1 đến 23:59:59 ngày cuối tháng). Không chọn được tháng tương lai.
* Nhóm tiền ra, thứ tự cố định để màu không đổi giữa các tháng: Nhập hàng, Chi phí kinh doanh, Chi tiêu cá nhân, Chuyển giữa tài khoản, Chưa phân loại. Nhóm bằng 0 không hiện.
* Chuyển giữa tài khoản vẫn nằm trong tổng tiền vào/ra (đúng với số tiền trên tài khoản ngân hàng) và có một phần riêng trong biểu đồ để không bị lẫn vào chi phí.
* % làm tròn để hiển thị; biểu đồ vẽ theo số tiền thật.
* Màu chấm trong danh sách trùng với màu lát cắt biểu đồ (ảnh mẫu bị lệch màu giữa hai phần, đã sửa).

## 2. Phân quyền

* Thẻ **Báo cáo** chỉ hiện với chủ cửa hàng.
* Mở thẳng đường dẫn khi không phải chủ cửa hàng → màn "Chỉ chủ cửa hàng".
* `Rbac`: `VIEW_REPORTS` không thuộc quyền nhân viên (test `PosReconcilerTest`, `CashFlowReportTest`).

## 4. Dòng tiền theo thời gian

Mục đích: thấy ngay lúc nào thu nhiều, chi nhiều, kỳ nào dòng tiền âm.

| Kỳ | Mỗi cột là | Nhãn |
|---|---|---|
| Ngày | 1 giờ (24 cột) | 0h … 23h |
| Tuần (T2 → CN) | 1 ngày | T2 … CN |
| Tháng | 1 ngày | 1 … 31 |
| Quý | 1 tháng | T10, T11, T12 |
| Năm | 1 tháng | T1 … T12 |
| Tuỳ chọn | ≤ 1 ngày: giờ · ≤ 31 ngày: ngày · ≤ 120 ngày: tuần · dài hơn: tháng | dd/MM hoặc T6/26 khi qua năm |

* Mặc định: tuần hiện tại. ‹ › lùi/tiến một kỳ (khoảng tuỳ chọn lùi đúng bằng độ dài của nó); không tiến vào tương lai. Tuỳ chọn tối đa 3 năm.
* Cột trống vẫn hiện để thấy ngày không có giao dịch.
* Đơn vị trục tự chọn: triệu đồng khi cột cao nhất ≥ 1 triệu, không thì nghìn đồng; 4 vạch "tròn" (0, 15, 30, 45).
* Chạm vào cột: xem tiền vào, tiền ra, ròng và số giao dịch của kỳ đó. Nhiều cột thì kéo ngang.
* Điểm cần chú ý: thu nhiều nhất, chi nhiều nhất, danh sách kỳ dòng tiền âm (nhãn cột màu đỏ, chấm đỏ dưới cột).
* Màu: tiền vào xanh dương như ảnh mẫu; tiền ra màu đỏ cam (ảnh mẫu dùng xanh lá) để khớp quy ước cả app: đỏ = tiền ra.
* Cùng quy tắc đếm với Tổng quan.

## 5. Nhập hàng theo nhà cung cấp

Mục đích: biết tiền nhập hàng đi về đâu, nhà cung cấp nào chiếm nhiều nhất, còn nợ ai bao nhiêu.

**Nguồn số liệu:** giao dịch **tiền ra** đã phân loại vào nhóm **Nhập hàng** (Thanh toán đầu mối, Đặt cọc nhập hàng, Thanh toán công nợ), cùng quy tắc đếm như các báo cáo khác. Thanh toán tiền mặt ở đơn nhập hàng không tính, vì báo cáo này là tiền đã chuyển khoản.

**Màn xếp hạng** (mặc định: tháng hiện tại; chọn được Ngày/Tuần/Tháng/Quý/Năm/Tuỳ chọn):
* Top 5 nhà cung cấp theo tổng tiền, thanh ngang tỉ lệ với nhà cung cấp lớn nhất.
* Phần còn lại gộp thành "Nhà cung cấp khác (N)", bấm "Xem tất cả" để mở đủ danh sách.
* Giao dịch nhập hàng chưa gán nhà cung cấp: dòng riêng "Chưa gán nhà cung cấp", bấm vào mở Thu chi để gán.
* Tổng tiền nhập hàng = tổng tất cả dòng.
* Cùng số tiền thì xếp theo tên để thứ tự không nhảy.

**Màn chi tiết một nhà cung cấp** (cùng kỳ với màn xếp hạng, ‹ › đổi kỳ):
* Tổng tiền đã chuyển, số lần chuyển, trung bình mỗi lần (làm tròn đến đồng).
* Lần thanh toán gần nhất: tính trên **toàn bộ lịch sử** (không chỉ trong kỳ), có ngày và số tiền.
* So sánh với kỳ trước cùng độ dài: tăng/giảm bao nhiêu tiền và %. Kỳ trước bằng 0 thì ghi "Kỳ trước chưa nhập", không tính %.
* Công nợ còn lại từ Đơn nhập hàng: còn nợ, số đơn đang nợ, cảnh báo vượt hạn mức. Không có đơn thì ghi "Chưa có đơn nhập hàng".
* Danh sách giao dịch trong kỳ, mới nhất trước.

Chỉ chủ cửa hàng xem được (`VIEW_REPORTS`).

## 6. Chi phí kinh doanh

Mục đích: biết tiền vận hành cửa hàng (không phải tiền hàng, không phải tiền cá nhân) đi vào khoản nào, và xem lại từng giao dịch.

**Nguồn số liệu:** giao dịch **tiền ra** đã phân loại vào nhóm **Chi phí kinh doanh**, cùng quy tắc đếm như các báo cáo khác.

**Bảng khoản chi** (mặc định tháng hiện tại; chọn được Ngày/Tuần/Tháng/Quý/Năm/Tuỳ chọn):

| Khoản chi | Loại trong Thu chi |
|---|---|
| Thuê mặt bằng | Tiền thuê mặt bằng |
| Lương nhân viên | Lương nhân viên |
| Điện, nước | Điện, nước |
| Vận chuyển | Vận chuyển |
| Chi phí khác | Chi phí khác |

* Thứ tự cố định như bảng trên để tháng nào nhìn cũng giống nhau; khoản bằng 0 vẫn hiện (biết là tháng đó chưa trả, ví dụ chưa trả tiền nhà).
* Mỗi dòng: số tiền, số giao dịch, % trên tổng chi phí.
* Dòng **Tổng** và so sánh tổng với kỳ trước cùng độ dài (tăng/giảm, %).
* Nhắc: "N giao dịch tiền ra chưa phân loại (X đ)" trong kỳ: có thể còn chi phí chưa được tính, bấm để mở Thu chi.

**Drill-down:** bấm một khoản chi → danh sách giao dịch ngân hàng của khoản đó trong kỳ (mới nhất trước): số tiền, thời gian, ngân hàng, nội dung. Bấm giao dịch → chi tiết giao dịch như ở Thu chi, có nút **Đổi loại** nếu xếp nhầm; báo cáo tự cập nhật.

Chỉ chủ cửa hàng xem được (`VIEW_REPORTS`).

## 7. Chi tiêu cá nhân

Tách riêng khỏi chi phí kinh doanh: **không** tính vào chi phí vận hành cửa hàng (Chi phí kinh doanh, mục 6), chỉ hiện ở báo cáo này và trong "Chi tiêu cá nhân" của Tổng quan.

| Khoản chi | Loại trong Thu chi |
|---|---|
| Mua sắm | Mua sắm cá nhân |
| Ăn uống | Ăn uống (loại mới) |
| Gia đình | Chuyển tiền người thân |
| Khác | Chi cá nhân khác (loại mới) |

* Hai loại mới chỉ là thêm lựa chọn khi phân loại (nhóm Chi tiêu cá nhân), không cần đổi database. Vuốt phải vẫn xếp vào "Mua sắm cá nhân".
* Không có từ khoá tự nhận cho chi tiêu cá nhân: người dùng tự chọn, tránh xếp nhầm tiền cửa hàng thành tiền nhà.
* Cùng cách hiển thị với Chi phí kinh doanh: chọn kỳ, khoản bằng 0 vẫn hiện, tổng, so sánh kỳ trước, nhắc giao dịch chưa phân loại, drill-down xuống giao dịch ngân hàng và đổi loại.
* Hai báo cáo dùng chung một khung (`CategoryTableReport`), mỗi báo cáo giữ kỳ riêng.

## 8. Giao dịch chưa phân loại

Hàng đợi việc cần làm, không theo kỳ: mọi giao dịch đang "Chưa phân loại" (tiền ra chưa có loại, và giao dịch bị đặt lại "Chưa phân loại"), cùng quy tắc đếm với các báo cáo khác. Số trên menu Báo cáo, thẻ Thu chi và màn này là một.

**Thẻ "Cần xử lý"** (nền đỏ nhạt): số giao dịch, tổng tiền (đỏ), tách tiền ra / tiền vào, giao dịch cũ nhất chờ bao lâu, câu "Phân loại để báo cáo dòng tiền chính xác hơn". Hết việc → thẻ xanh "Đã phân loại hết".

**5 cách xử lý:**

| Cách | Trên màn hình |
|---|---|
| Phân loại từng giao dịch | Chạm thẻ (hoặc chip "Phân loại") → hộp phân loại như Thu chi; có gợi ý theo người nhận thì chọn sẵn |
| Phân loại hàng loạt | Nhấn giữ hoặc "Chọn tất cả" → thanh dưới: Nhập hàng / Chi phí kinh doanh / Chi tiêu cá nhân / Bán hàng / Chuyển nội bộ; có Hoàn tác |
| Áp dụng quy tắc tự động | Nút "Áp dụng quy tắc tự động": chạy lại tài khoản nhà cung cấp, mã đơn PNH, từ khoá, quy tắc đã ghi nhớ, lịch sử; báo số giao dịch đã được xếp. Gợi ý theo người nhận có nút "Áp dụng" từng giao dịch (vẫn là người dùng xác nhận) |
| Liên kết nhà cung cấp | Chip "Nhập hàng · NCC" (tiền ra) → hộp phân loại mở sẵn Nhập hàng để chọn nhà cung cấp, trừ công nợ |
| Loại trừ chuyển nội bộ | Chip "Nội bộ" → xếp "Chuyển giữa tài khoản": không còn tính là chi phí hay doanh thu |

* Lọc Tất cả / Tiền ra / Tiền vào (kèm số lượng), danh sách theo ngày mới nhất trước.
* Mọi thao tác ghi Nhật ký (`CF_CLASSIFY`, `CF_QUICK_CLASSIFY`, `CF_APPLY_RULES`).
* "N giao dịch chưa phân loại" ở Tổng quan, Chi phí kinh doanh, Chi tiêu cá nhân đều mở màn này.

## 9. Dòng tiền kinh doanh thực tế

Báo cáo quan trọng nhất với chủ cửa hàng: cửa hàng thực sự làm ra bao nhiêu tiền, tách khỏi tiền nhà và tiền vay.

**Công thức:** Dòng tiền kinh doanh ròng = Thu từ bán hàng − Thanh toán nhập hàng − Chi phí kinh doanh.

| Dòng | Lấy từ |
|---|---|
| Thu từ bán hàng | Tiền vào loại Bán hàng (nhóm Doanh thu) |
| Thanh toán nhập hàng | Tiền ra nhóm Nhập hàng |
| Chi phí kinh doanh | Tiền ra nhóm Chi phí kinh doanh |
| Chi tiêu cá nhân (không tính) | Nhóm Chi tiêu cá nhân |
| Chưa phân loại (không tính) | Vào − ra của giao dịch chưa phân loại |
| Thu khác, Tiền vay, Chuyển giữa tài khoản (không tính) | Chỉ hiện khi có giao dịch |
| Dòng tiền ròng toàn bộ | Tổng vào − tổng ra trong kỳ |

* **Loại mới:** "Nhận tiền vay" (tiền vào) và "Trả gốc vay" (tiền ra), nhóm Khác. Tiền vay theo dõi riêng, không làm đẹp/xấu dòng tiền kinh doanh. Tổng quan có thêm phần "Trả gốc vay" trong cơ cấu tiền ra.
* Mỗi dòng là số có dấu (vào − ra). Các dòng cộng lại luôn bằng dòng tiền ròng toàn bộ (test `every_line_adds_up_to_total_net`).
* So sánh dòng tiền kinh doanh ròng với kỳ trước bằng số tiền ("tốt hơn / kém hơn"), không dùng % vì số có thể âm.
* Bấm dòng để xem chi tiết: Thu bán hàng → Dòng tiền theo thời gian; Nhập hàng → theo nhà cung cấp; Chi phí → Chi phí kinh doanh; Cá nhân → Chi tiêu cá nhân; Chưa phân loại → Giao dịch chưa phân loại.
* Nhắc: dòng tiền không phải lợi nhuận, hàng nhập chưa bán là hàng tồn kho.
* Nằm ngay sau Tổng quan trong menu Báo cáo, nền xanh nhạt để dễ thấy.

## 10. So sánh kỳ

* Kỳ này (Ngày/Tuần/Tháng/Quý/Năm/Tuỳ chọn) so với **kỳ trước** hoặc **cùng kỳ năm trước** (tuần: tuần chứa cùng ngày năm trước; tuỳ chọn: cùng ngày năm trước).
* Chỉ tiêu (cùng cách tính với Dòng tiền kinh doanh, mục 9): Doanh thu, Tiền nhập hàng, Chi phí kinh doanh, Chi tiêu cá nhân, Dòng tiền kinh doanh, Tỷ lệ chi phí kinh doanh / doanh thu.
* Biểu đồ cột đôi (kỳ so sánh xanh dương, kỳ này xanh lá như ảnh mẫu); dòng tiền âm vẽ xuống dưới vạch 0.
* Thay đổi: % khi kỳ so sánh > 0; kỳ so sánh = 0 hoặc âm thì ghi số tiền (% không có nghĩa). Tỷ lệ chi phí: thay đổi bằng điểm %.
* Màu theo lợi ích của cửa hàng: doanh thu, dòng tiền tăng = xanh; nhập hàng, chi phí, chi tiêu cá nhân tăng = đỏ; tỷ lệ chi phí giảm = xanh.
* "Tăng trưởng dòng tiền kinh doanh" dưới biểu đồ (+25% như ảnh mẫu).

## 3. Mở rộng sau

Menu Báo cáo để sẵn chỗ cho các báo cáo khác (so sánh theo tháng, công nợ nhà cung cấp, doanh thu theo phiên bán hàng).
