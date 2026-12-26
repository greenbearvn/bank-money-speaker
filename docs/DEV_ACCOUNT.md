# Tài khoản admin tạm (chỉ bản debug)

Bản **debug** tự tạo sẵn một tài khoản để đăng nhập thử khi máy chưa có tài khoản nào với số này:

| | |
|---|---|
| Số điện thoại | `0900000001` |
| Mật khẩu | `LoaAdmin2026` |

* Khai báo ở `app/build.gradle.kts` (`buildConfigField DEV_ACCOUNT_*` của `buildTypes.debug`). Bản **release** để trống nên không có tài khoản này.
* Đổi mật khẩu bằng "Quên mật khẩu" trên máy thì giá trị trong bảng trên không còn đúng nữa cho máy đó.
* Xoá dòng `buildConfigField` khi không cần tài khoản tạm.
