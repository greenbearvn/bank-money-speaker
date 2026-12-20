# Bank Money Speaker

Ứng dụng Android đọc to thông báo **nhận tiền** từ ứng dụng ngân hàng (và SMS Banking, nếu bật) bằng loa điện thoại.

> "Bạn vừa nhận được năm trăm nghìn đồng."

- Chạy hoàn toàn trên máy: **không backend, không API ngân hàng, không Internet** (app không khai báo quyền `INTERNET`).
- Không cần tài khoản/mật khẩu/OTP ngân hàng, không chuyển tiền, không quảng cáo.
- Kotlin · Jetpack Compose · Material 3 · MVVM + Repository · Room · DataStore · Coroutines · TextToSpeech · NotificationListenerService · BroadcastReceiver.

| | Phiên bản |
|---|---|
| minSdk / targetSdk / compileSdk | 26 / 36 / 37.2 |
| Android Gradle Plugin | 9.5.3 (Kotlin tích hợp sẵn trong AGP) |
| Gradle | 9.9.4 (wrapper) |
| Kotlin (Compose compiler) / KSP | 2.5.0 / 2.3.16 |

---

## 1. Cài đặt Android Studio

1. Tải Android Studio tại <https://developer.android.com/studio> và cài đặt.
2. Lần đầu mở, Setup Wizard sẽ hỏi vị trí **Android SDK**. Trên máy này SDK đã được cài sẵn ở `D:\AndroidSdk`
   (platform 36 + 37.2, build-tools 36, platform-tools); chọn đúng thư mục đó.
   Có thể kiểm tra lại ở *Settings › Languages & Frameworks › Android SDK*.
3. Gradle JDK: dùng JDK đi kèm Android Studio (*Settings › Build Tools › Gradle › Gradle JDK = jbr*) hoặc JDK 17/21.

## 2. Mở project

*File › Open…* → chọn thư mục `BankMoneySpeaker` → chờ **Gradle Sync** xong.
File `local.properties` chứa `sdk.dir`; nếu SDK ở nơi khác, Studio sẽ tự sửa hoặc bạn sửa tay.

## 3. Build ứng dụng

Project có 2 **build flavor** (module SMS bật/tắt khi build):

| Flavor | SMS | Dùng cho |
|---|---|---|
| `full` | Có `RECEIVE_SMS` + `SmsBroadcastReceiver` | Cài trực tiếp (APK), nội bộ cửa hàng |
| `play` | Không có quyền SMS | Phát hành Google Play |

Trong Studio: *Build Variants* → chọn `fullDebug` hoặc `playDebug` → *Build › Make Project*.

Dòng lệnh (PowerShell, trong thư mục project):

```powershell
.\gradlew.bat assembleFullDebug
```

## 4. Chạy trên điện thoại thật

1. Trên điện thoại: *Cài đặt › Thông tin điện thoại* → chạm 7 lần vào **Số hiệu bản tạo (Build number)** để bật *Tùy chọn nhà phát triển*.
2. Bật **Gỡ lỗi USB (USB debugging)**, cắm cáp, chấp nhận khóa RSA trên điện thoại.
3. Kiểm tra máy đã nhận:

```powershell
adb devices
```

4. Trong Studio chọn thiết bị → nhấn **Run ▶**. Hoặc cài APK:

```powershell
adb install -r app\build\outputs\apk\full\debug\app-full-debug.apk
```

## 5. Cấp quyền Notification Access

1. Mở app → tab **Cài đặt** → tích chọn ngân hàng bạn dùng (mặc định **chưa chọn ngân hàng nào**).
2. Nhấn **Sửa** để kiểm tra *package name* của app ngân hàng. Giá trị mặc định chỉ là **gợi ý chưa xác minh**.
   Cách tìm package name đúng: mở trang app trên Google Play, xem tham số `id=` trên URL; hoặc chạy:

```powershell
adb shell pm list packages | Select-String bank
```

3. Tab **Trang chủ** → **Cấp quyền Notification** → bật *Bank Money Speaker*.
   Trên Android 13+, nếu Android báo "cài đặt bị hạn chế" với APK cài ngoài: *Cài đặt › Ứng dụng › Bank Money Speaker › ⋮ › Cho phép cài đặt bị hạn chế*, rồi cấp quyền lại.
4. Trang chủ hiển thị "Quyền đọc thông báo: Đã cấp" và "Service đang kết nối: Có".

## 6. Cấu hình TextToSpeech tiếng Việt

1. Cài **Google Speech Services** (Dịch vụ lời nói của Google) từ Play Store nếu máy chưa có.
2. *Cài đặt › Hệ thống › Ngôn ngữ › Chuyển văn bản thành giọng nói* → chọn engine Google → *Cài đặt dữ liệu giọng nói* → tải **Tiếng Việt**.
3. Trong app: Trang chủ hiển thị "Giọng đọc tiếng Việt: Sẵn sàng". Nếu báo thiếu dữ liệu, nhấn **Cài giọng tiếng Việt** rồi **Kiểm tra lại**.
4. Chỉnh **tốc độ đọc**, **âm lượng**, **mẫu câu** trong tab Cài đặt. Âm thanh phát qua luồng *Media* (âm lượng nhạc).

Mẫu câu hỗ trợ biến `{amount}` (số tiền bằng chữ), `{bank}`, `{description}`.
Số tiền được chuyển thành chữ bằng `MoneyToVietnameseWords` (không phụ thuộc engine TTS đọc số).

## 7. Kiểm thử giao dịch

- Tab **Kiểm thử**: dán nội dung (hoặc chọn **Mẫu**), chọn ngân hàng/nguồn → **Test**. Hiển thị số tiền, loại giao dịch, số dư, tài khoản (đã che), mã GD, kết quả chống trùng và phát thử giọng nói.
  Chế độ này **không ghi vào lịch sử** giao dịch.
- Kiểm thử thật bằng thông báo giả lập qua adb (cần tích chọn một ngân hàng có package `com.android.shell` trong cấu hình để test, sau đó xóa đi):

```powershell
adb shell cmd notification post -S bigtext -t "Bien dong so du" test1 "TK 0011xxx123 +500.000 VND. SD 2.000.000 VND. ND: Thanh toan don hang 123"
```

- Unit test:

```powershell
.\gradlew.bat testFullDebugUnitTest
```

Kết quả (70 test, tất cả đạt): parse số tiền, CREDIT/DEBIT, không nhầm số dư/số TK/mã GD, OTP, ngân hàng không được chọn, chống trùng Notification, chống trùng SMS–Notification, cùng số tiền khác mã GD, số thành chữ, nội dung rỗng/sai định dạng.

## 8. Kiểm tra log bằng Logcat

Android Studio › **Logcat** → lọc `tag:BankMoneySpeaker`, hoặc:

```powershell
adb logcat -s BankMoneySpeaker
```

- Bản **debug** có log `[debug-only]` (trạng thái phân tích, số tiền) để gỡ lỗi.
- Bản **release** không ghi dữ liệu tài chính: `AppLog.sensitive/d` chỉ chạy khi `BuildConfig.DEBUG`, và ProGuard xóa `Log.d/v/i`. Chỉ còn log cảnh báo/lỗi kỹ thuật không chứa số tiền/nội dung.

## 9. Build APK

```powershell
.\gradlew.bat assembleFullRelease
```

APK: `app\build\outputs\apk\full\release\app-full-release.apk` (đã bật R8/minify, ~2 MB).
Bản release hiện **ký bằng debug key** để cài thử. Khi phát hành thật: *Build › Generate Signed App Bundle/APK*, tạo keystore riêng và sửa `signingConfig` trong `app/build.gradle.kts`. Google Play dùng `bundlePlayRelease` (AAB, flavor `play`).

## 10. Giới hạn của quyền SMS và chạy nền

**SMS**
- Google Play chỉ cho phép `RECEIVE_SMS`/`READ_SMS` với ứng dụng SMS mặc định hoặc một số trường hợp ngoại lệ được duyệt. Vì vậy bản `play` **không có** quyền SMS; chỉ bản `full` (cài APK trực tiếp) có.
- App chỉ dùng `RECEIVE_SMS` (SMS mới đến), **không** dùng `READ_SMS`, không đọc lịch sử tin nhắn.
- SMS chỉ được xử lý nếu sender khớp danh sách của ngân hàng đã chọn; SMS chứa mã OTP/mã xác thực bị bỏ qua, không lưu, không đọc.
- Không dùng Accessibility Service hay cách nào khác để vượt giới hạn quyền.
- Nếu không cấp quyền SMS, app vẫn chạy bình thường với chế độ Notification.

**Chạy nền**
- `NotificationListenerService` do hệ thống bind và giữ sống; app không dùng foreground service hay vòng lặp polling. Khi service bị ngắt, app gọi `requestRebind()`.
- Nhiều hãng (Xiaomi/MIUI-HyperOS, OPPO/ColorOS, Vivo, Samsung…) có chế độ tiết kiệm pin mạnh, có thể ngắt service. Hãy đặt **Pin › Không hạn chế**, bật **Tự khởi động**, khóa app trong đa nhiệm. Tham khảo <https://dontkillmyapp.com>.
- Nếu người dùng **Buộc dừng (Force stop)** app, Android ngắt Notification Access và chặn receiver SMS cho tới khi mở lại app.
- Ở chế độ Không làm phiền hoặc âm lượng Media = 0, có thể không nghe thấy tiếng.
- Thông báo chỉ là tín hiệu tham khảo: **không tự động xác nhận thanh toán** chỉ dựa vào thông báo/SMS; luôn đối chiếu trong app ngân hàng.

---

## Kiến trúc

```
app/src/main/java/vn/bankmoneyspeaker/
├─ BankMoneySpeakerApp.kt        Application + AppContainer (DI thủ công)
├─ core/Models.kt                TransactionType, TransactionSource, SpeechStatus, DuplicateStatus, ParseStatus
├─ parser/
│  ├─ TransactionParser.kt       Phân tích số tiền, loại GD, số dư, TK (che), mã GD, thời gian, nội dung
│  ├─ BankParser.kt              Interface BankParser, DefaultBankParser, BankParserRegistry
│  ├─ BankConfig.kt              Cấu hình ngân hàng (package, SMS sender, từ khóa, regex) + danh sách gợi ý
│  └─ ParseResult.kt
├─ dedup/DuplicateDetector.kt    Chống trùng (mã GD, notification key, số dư, nội dung, thời gian, nguồn)
├─ speech/
│  ├─ MoneyToVietnameseWords.kt  Số -> chữ tiếng Việt
│  ├─ SpeechTextBuilder.kt       Mẫu câu đọc
│  └─ TextToSpeechManager.kt     TTS vi-VN, hàng đợi QUEUE_ADD, tốc độ, âm lượng, tự giải phóng
├─ data/
│  ├─ db/ TransactionEntity, TransactionDao, AppDatabase   (Room)
│  ├─ TransactionRepository.kt   Kiểm tra trùng + ghi trong 1 transaction, Mutex, UNIQUE index
│  └─ SettingsRepository.kt      DataStore Preferences
├─ domain/
│  ├─ TransactionProcessor.kt    Lọc -> parse -> chống trùng -> lưu -> đọc
│  └─ BankFilter.kt              Chỉ ngân hàng được chọn / nguồn đang bật
├─ service/BankNotificationListenerService.kt
├─ sms/SmsFeature.kt             Cờ tính năng SMS
└─ ui/  MainActivity, theme, common, home, history, settings, test  (Compose + ViewModel)
app/src/full/                    SmsBroadcastReceiver + manifest quyền SMS (chỉ flavor full)
app/src/test/                    Unit test
```

### Luồng xử lý

1. `BankNotificationListenerService.onNotificationPosted` → bỏ qua ngay nếu package không thuộc ngân hàng đã chọn (không đọc nội dung), bỏ qua `FLAG_GROUP_SUMMARY`; lấy `title`, `text`, `bigText`/`textLines`.
2. `TransactionProcessor` → `BankFilter` → `BankParser.parse` → OTP / không phải giao dịch: bỏ qua, không lưu.
3. `TransactionRepository.insertWithDedup` (Mutex + Room transaction + UNIQUE `uniqueTxKey`) → `DuplicateDetector`.
4. Lưu `TransactionEntity` (chỉ dữ liệu đã phân tích, không lưu nguyên văn thông báo).
5. Nếu CREDIT, không trùng, loa bật → `TextToSpeechManager.speak(QUEUE_ADD)` → cập nhật `speechStatus`.

### Chống trùng

| Tình huống | Kết quả |
|---|---|
| Cùng mã giao dịch ngân hàng | DUPLICATE |
| Khác mã giao dịch (dù cùng số tiền) | UNIQUE |
| Cùng thông báo post lại (cùng key + nội dung) | Bỏ qua, không lưu |
| Cùng notification key được cập nhật | DUPLICATE |
| Cùng số tiền + cùng số dư sau GD | DUPLICATE |
| Số dư sau GD khác nhau | UNIQUE |
| SMS và Notification cùng số tiền + cùng nội dung | DUPLICATE |
| Ngân hàng đẩy lại thông báo cũ (cùng nội dung / giờ GD / số dư, trong 48h) | DUPLICATE |
| Thông báo hoặc giờ giao dịch cũ hơn 10 phút | Bỏ hẳn: không lưu, không đọc |
| Chỉ trùng số tiền, không đủ thông tin | SUSPECTED (lưu, mặc định không đọc; bật "Đọc cả giao dịch nghi trùng" nếu muốn) |

Cửa sổ thời gian so trùng mặc định 3 phút, chỉnh được trong Cài đặt.

### Thêm ngân hàng mới

- Không cần code: Cài đặt › **Thêm ngân hàng** → nhập package name, SMS sender, từ khóa, regex số tiền.
- Định dạng đặc biệt: tạo lớp implement `BankParser` (hoặc kế thừa `DefaultBankParser`) và đăng ký trong `BankParserRegistry.customFactories`.

## Thứ tự triển khai (các phase)

| Phase | Nội dung | File chính |
|---|---|---|
| 1 | Giao diện + TextToSpeech | `ui/*`, `speech/*` |
| 2 | NotificationListenerService | `service/*`, `AndroidManifest.xml` |
| 3 | TransactionParser | `parser/*` + `TransactionParserTest` |
| 4 | Room + chống trùng | `data/*`, `dedup/*` + `DuplicateDetectorTest` |
| 5 | Module SMS (flavor `full`) | `app/src/full/*`, `sms/SmsFeature.kt` |
| 6 | Chạy nền + kiểm thử | `requestRebind`, hướng dẫn pin, màn hình Kiểm thử, unit test |

Toàn bộ các phase đã có trong project; `assembleFullDebug`, `assemblePlayDebug`, `assembleFullRelease` và unit test đều build/chạy thành công.

## Phụ lục: Giả lập SMS Banking (chỉ bản fullDebug)

Dùng khi chưa có SMS Banking thật. Bộ giả lập đi qua đúng luồng thật (lọc brandname → ghép nhiều phần → phân tích → chống trùng → lưu → đọc); giao dịch được gắn nhãn `[Giả lập]`. Bản release và flavor `play` không có receiver này.

Điều kiện: bật "Nhận từ SMS Banking" trong Cài đặt và chọn ngân hàng.

```
adb shell "am broadcast -n vn.bankmoneyspeaker/.sms.DebugSmsSimulatorReceiver -a vn.bankmoneyspeaker.DEBUG_SMS --es sender Vietcombank --es body 'SD TK 0011001234567 +50,000VND luc 19-12-2026 13:05:10. SD 1,050,000VND. Ref MBVCB.123.TEST'"
# SMS nhiều phần (--esa tách theo dấu phẩy, nên viết số bằng dấu chấm):
adb shell "am broadcast ... --es sender Vietcombank --esa parts 'SD TK 0011001234567 +1.300.000VND luc 19-12-2026 13:05:10. ','SD 3.550.000VND. Ref MBVCB.777.TEST'"
# Xoá toàn bộ giao dịch giả lập:
adb shell "am broadcast ... --ez clear true"
# Kết quả:
adb logcat -s BankMoneySpeaker.SmsSim
```

Lưu ý: giờ giao dịch trong SMS giả lập phải là giờ hiện tại, quá 10 phút sẽ bị bỏ như thông báo cũ.

## Phụ lục: Menu "Tạo QR" (VietQR offline)

- **Sinh hoàn toàn trên máy**: không HTTP request; app vẫn không có quyền INTERNET.
- **Danh sách ngân hàng**: `app/src/main/assets/banks.json`, 49 ngân hàng/ví có `transferSupported=1`, BIN đối chiếu từ nguồn chính thức `https://api.vietqr.io/v2/banks` ngày 19/12/2026. Không có logo thương hiệu, app hiển thị chữ viết tắt. Muốn cập nhật thì sửa file JSON, test `VietQrBanksTest` sẽ kiểm tra BIN 6 số, không trùng, đúng BIN các ngân hàng chính.
- **Payload** (`qr/VietQr.kt`): EMVCo + NAPAS, gồm `00`=01, `01`=11 (không số tiền, người chuyển tự nhập) hoặc 12 (có số tiền), `38` (GUID A000000727, BIN, STK, QRIBFTTA), `53`=704, `54` số tiền, `58`=VN, `62.08` nội dung, `63` CRC-16/CCITT-FALSE.
- **Chuẩn hoá**: STK bỏ khoảng trắng / gạch / chấm, giữ số 0 đầu, 6–19 ký tự. Nội dung bỏ dấu, bỏ ký tự đặc biệt, tối đa 25 ký tự. Số tiền nguyên dương, tối đa 13 chữ số. Tên chủ TK chỉ hiển thị, **không** đưa vào QR và **không** được xác minh.
- **Ảnh QR**: ZXing, mức sửa lỗi M, quiet zone 4 module, nền trắng, phóng bội số nguyên để sắc nét, không chèn logo.
- **Lưu ảnh**: Android 10+ dùng MediaStore (`Pictures/BankMoneySpeaker`), không cần quyền. Android 8–9 dùng `WRITE_EXTERNAL_STORAGE` với `maxSdkVersion=28`.
- **Chia sẻ**: FileProvider (chỉ thư mục `cache/qr`) + Android Sharesheet.
- **Lịch sử**: bảng Room `qr_history` (DB v2, migration 1→2 giữ nguyên lịch sử giao dịch), lưu dữ liệu đầu vào, không lưu Bitmap. Có yêu thích theo (BIN, STK).
- **Test**: `VietQrTest` (CRC, đối chiếu payload với bản cài đặt Python độc lập, TLV, validate, chuẩn hoá, quét lại QR bằng ZXing, quiet zone), `VietQrBanksTest`.

## Phụ lục: Bán hàng theo phiên + đối soát QR (BRD v1.0)

Menu **Bán hàng**. Thiết kế chi tiết, máy trạng thái, quy tắc đối soát và phân quyền: [docs/POS_DESIGN.md](docs/POS_DESIGN.md).

1. Lần đầu: tạo **chủ cửa hàng** (tên + PIN 4–8 số). PIN lưu dạng PBKDF2 + salt.
2. Chủ cửa hàng thêm **tài khoản nhận tiền** (chỉ ngân hàng loa đọc được thông báo), thêm **nhân viên**.
3. Mở **phiên** (mã tự sinh theo ngày, ví dụ `201226S1` = phiên 1 ngày 20/12/26) → **Tạo đơn** (số tiền + tài khoản).
   Đơn đánh số lại từ 1 trong mỗi phiên: `201226S1D1`, `201226S1D2`, … QR có nội dung `BMS201226S1D2`.
   QR cũ dạng `BMS12D345` vẫn được đối soát.
4. Khách chuyển khoản → loa nhận thông báo → đối soát tự động → đúng tiền: đơn **Đã thanh toán**, loa đọc
   "Đơn hàng số … đã thanh toán …". Thiếu / thừa / lần hai / sai tài khoản / không có mã → **Giao dịch cần xử lý**.
5. Chủ cửa hàng: **Xác nhận đã thanh toán**, **Từ chối**, **Liên kết với đơn khác**. Mọi thao tác vào **Nhật ký**.
6. Đóng phiên mà còn đơn có QR chờ thanh toán (thường là QR tự sinh cho khách tiếp theo): chủ cửa hàng chọn
   **Đã chuyển khoản** (đã thấy tiền trong app ngân hàng) hoặc **Xoá đơn (QR thừa)** ngay trên màn hình phiên.

Mọi dữ liệu nằm trên máy (Room), không cần Internet. Test: `PosReconcilerTest`.

## Phụ lục: Thu chi, nhà cung cấp, đơn nhập hàng

Menu **Bán hàng › Thu chi** (chỉ chủ cửa hàng). Thiết kế và quy tắc: [docs/CASHFLOW_DESIGN.md](docs/CASHFLOW_DESIGN.md).

1. Đăng nhập Bán hàng bằng PIN chủ cửa hàng, bấm thẻ **Thu chi**.
2. **Nhà cung cấp**: thêm đầu mối kèm STK và tên chủ tài khoản nhận tiền, hạn mức công nợ.
3. **Đơn nhập hàng**: tạo đơn (mã tự sinh `PNH000001`), ghi mã vào nội dung chuyển khoản để app tự trừ nợ, hoặc thêm thanh toán tay (từ giao dịch / tiền mặt).
4. Giao dịch tiền ra chưa nhận diện được nằm ở bộ lọc **Chưa phân loại**: bấm để chọn loại, có thể bật "Ghi nhớ cho lần sau".
