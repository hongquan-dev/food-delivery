# AGENTS.md

Hướng dẫn cho AI agent (Codex, Cursor, Copilot, Gemini...) làm việc trên repo này. Nội dung đầy đủ không chép ở đây:

1. **[CLAUDE.md](CLAUDE.md)**: quy tắc bắt buộc: test đi kèm mọi thay đổi (và mức độ test), quy ước comment, cập nhật
   tài liệu kiến trúc. Áp dụng cho mọi agent, không riêng Claude.
2. **[ARCHITECTURE.md](ARCHITECTURE.md)**: bản đồ cấu trúc: module, phụ thuộc, vai trò từng class, luồng chạy, hợp đồng
   không được phá, việc thường gặp sửa ở đâu. Đọc trước khi sửa code.
3. **[README.md](README.md)** và README của từng module: cách service dùng thư viện (cấu hình, ví dụ).

Lệnh: `mvn test` (hoặc `mvn test -pl <module>`), `mvn install` để cài vào `~/.m2` cho backend dùng.
