# Rà soát chất lượng (26/12/2026)

Test: `RobustnessAuditTest`, `ParserRobustnessTest`, `SpeechAndQrAuditTest`.

## Room

| Hạng mục | Kết luận |
|---|---|
| SELECT * không giới hạn | Bảng tăng theo thời gian đều có LIMIT hoặc lọc theo khoảng thời gian. Đã thêm LIMIT: phiên bán hàng (300), lịch sử QR (500), giao dịch chưa phân loại (2000), giao dịch nhập hàng (5000). Bảng nhỏ do người dùng tạo (nhà cung cấp, quy tắc, tài khoản) để nguyên. |
| Thiếu index | Thiếu `transactions(receivedAt)`: Lịch sử, Thu chi, mọi báo cáo lọc theo thời gian không kèm ngân hàng → quét cả bảng + sắp xếp tạm. Đã thêm (DB v6). |
| Query trên Main Thread | Không: mọi DAO là `suspend`/`Flow`, không có `allowMainThreadQueries`. |
| Ghi lặp không cần thiết | Không: phân loại lại chỉ ghi khi kết quả đổi; thông báo bị đẩy lại nhận ra bằng `notificationKey + contentHash`. |
| Transaction thiếu nguyên tử | `createNextOpenOrder` tạo đơn và QR ở 2 transaction riêng → đã gộp thành 1 (xem Concurrency). Các thao tác khác đã nằm trong `withTransaction`. |
| Migration | Có đủ 1→2→…→6, SQL lấy đúng từ schema export và có test so khớp. |
| Destructive migration | Không dùng `fallbackToDestructiveMigration`: thiếu migration thì app báo lỗi chứ không xoá dữ liệu (có test chặn). |

## Concurrency

| Hạng mục | Kết luận |
|---|---|
| Race condition | Thông báo (hàng đợi), SMS, giả lập, tab Kiểm thử trước đây có thể xử lý song song → đã thêm `processLock`: mỗi lần một tin, qua chống trùng → đối soát đơn → phân loại. |
| Coroutine không giới hạn / Thread mỗi giao dịch | Không tạo Thread. Thông báo đi qua một consumer duy nhất. |
| Trùng notification | Chặn 3 lớp: `notificationKey + contentHash` (đẩy lại), `uniqueTxKey` UNIQUE (mã giao dịch), `DuplicateDetector` (cùng tiền, cùng thời điểm). |
| Thanh toán một đơn nhiều lần | `pos_transactions.speakerTransactionId` UNIQUE + `reconcileLock` + kiểm tra trong transaction. Tạo đơn kế tiếp sau thanh toán giờ idempotent (gọi 2 lần trả cùng một đơn). |
| Cập nhật trạng thái không nguyên tử | Đọc-kiểm tra-ghi trạng thái đơn đều trong `withTransaction` (SQLite tuần tự hoá transaction ghi). |
| GlobalScope | Không dùng. |
| Channel không backpressure | Hàng đợi thông báo từ UNLIMITED → giới hạn 256; vượt thì chờ gửi (không bỏ tin tiền). |

## Pin

| Vị trí | Cần thiết? | Xử lý |
|---|---|---|
| `while(true)` đồng hồ hết hạn QR (màn đơn hàng) | Một phần | Chỉ chạy tới lúc QR hết hạn và khi màn hình đang hiện (`rememberClockUntil`). |
| `while(true)` giao diện tự đổi theo giờ | Một phần | Chỉ chạy khi app đang hiện (`repeatOnLifecycle(STARTED)`). |
| `Handler.postDelayed` giải phóng TTS sau 2 phút | Có (tiết kiệm RAM/pin) | Giữ nguyên, callback được gỡ khi dùng lại. |
| `delay` banner "Đã thanh toán", nút thử | Có (UI, một lần) | Giữ nguyên. |
| Timer, TimerTask, scheduleAtFixedRate, WakeLock, AlarmManager, ForegroundService, PeriodicWorkRequest, polling API | Không có | — |

Nhận thông báo/SMS hoàn toàn theo sự kiện của hệ thống (NotificationListenerService, BroadcastReceiver).

## Memory leak

| Hạng mục | Kết luận |
|---|---|
| Singleton giữ Activity/Fragment/View | Không: AppContainer, TTS, AudioOutputMonitor chỉ giữ `applicationContext`; `ListenerStatus` chỉ giữ Boolean. |
| CoroutineScope không cancel | Scope duy nhất ngoài ViewModel là `appScope` (sống cùng process, đúng chủ). Service không còn scope riêng. |
| Flow collector | Trong ViewModel (`viewModelScope`), Composable (`LaunchedEffect`/`collectAsState`) hoặc `appScope` cho cài đặt toàn app. |
| BroadcastReceiver / Listener | SMS receiver khai báo trong manifest; AudioDeviceCallback đăng ký một lần cho cả app. |
| TextToSpeech | Một engine; `shutdown` khi rảnh 2 phút. |
| Cursor / Stream | Room tự đóng cursor; file ảnh QR dùng `use {}`; bitmap lưu/chia sẻ được `recycle()`. |
| Handler callback | TTS gỡ `idleRelease` mỗi khi dùng lại; màn hiển thị cho khách trả lại cờ màn hình trong `onDispose`. |
