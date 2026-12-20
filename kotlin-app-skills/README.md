# Kotlin App Skills — Bộ skill phát triển app Kotlin (BA → Code → Test)

Bộ skill giúp AI agent làm việc như **1 BA + 1 Developer + 1 QA** cho dự án Kotlin/Android.
Bạn chỉ cần prompt bình thường, ví dụ:

- "Làm màn hình đăng nhập bằng email/mật khẩu"
- "Thêm chức năng tìm kiếm ghi chú"
- "App bị crash khi xoay màn hình ở màn hình chi tiết"
- "Viết app theo dõi chi tiêu cá nhân"
- "Viết unit test cho CartViewModel"

Agent sẽ tự: đọc dự án → phân tích yêu cầu (user story + tiêu chí nghiệm thu) → lập kế hoạch → code → viết & chạy test → báo cáo.

## Nội dung

| Skill | Vai trò |
|---|---|
| `kotlin-dev-agent/` | **Điều phối chính** - quy trình 5 pha, tự kích hoạt 3 skill còn lại |
| `kotlin-requirements-analysis/` | BA: user story, acceptance criteria, giả định, câu hỏi tối thiểu |
| `kotlin-android-coding/` | Dev: kiến trúc MVVM/UDF, Compose, Coroutines, Hilt, Room, bảo mật, pitfalls |
| `kotlin-testing/` | QA: ma trận test, unit/integration/UI test, chạy test, phân tích lỗi |

## Cài đặt

### Claude.ai / Claude Desktop
Settings → Capabilities → Skills → Upload. Zip **từng thư mục skill** (mỗi skill một file zip, `SKILL.md` nằm ngay trong thư mục) rồi upload lần lượt cả 4.

### Claude Code
Chép 4 thư mục skill vào:
- Cá nhân (dùng mọi dự án): `~/.claude/skills/`
- Riêng một dự án: `<project>/.claude/skills/`

```bash
cp -r kotlin-dev-agent kotlin-requirements-analysis kotlin-android-coding kotlin-testing ~/.claude/skills/
```
Các skill tham chiếu nhau bằng đường dẫn tương đối `../`, nên **hãy để 4 thư mục cùng cấp**.

## Mẹo dùng
- Nhắc "theo kiến trúc hiện có của dự án" nếu bạn muốn agent không đổi pattern.
- Với app/tính năng lớn, agent sẽ đưa phân tích + kế hoạch và hỏi xác nhận một lần trước khi code.
- Muốn bỏ qua hỏi đáp: thêm "cứ tự quyết định, đừng hỏi".
- Muốn cấu hình riêng (package, minSdk, thư viện bắt buộc, quy ước đặt tên): sửa mục *Default stack* trong `kotlin-android-coding/SKILL.md`.
- Agent chỉ báo "test pass" khi thực sự chạy được Gradle; nếu môi trường thiếu JDK/SDK, nó sẽ đưa lệnh để bạn tự chạy.
