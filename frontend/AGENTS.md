# AGENTS.md

Hướng dẫn cho AI agent (Codex, Cursor, Copilot, Gemini...) làm việc trên frontend này. Nội dung đầy đủ không chép ở
đây:

1. **[CLAUDE.md](CLAUDE.md)**: quy tắc bắt buộc: giao diện theo `docs/design/ui-guide.md`, lệnh kiểm tra trước khi báo
   xong, cập nhật tài liệu kiến trúc. Áp dụng cho mọi agent, không riêng Claude.
2. **[ARCHITECTURE.md](ARCHITECTURE.md)**: bản đồ cấu trúc: lớp và phụ thuộc, vai trò từng file, luồng chạy (phiên,
   request, phân quyền, mock), hợp đồng với backend không được phá, việc thường gặp sửa ở đâu. Đọc trước khi sửa code.
3. **[README.md](README.md)**: cách chạy, lệnh, tài khoản thử; **[docs/design/ui-guide.md](docs/design/ui-guide.md)**:
   quy ước giao diện.

Backend ở thư mục `../backend` (có [ARCHITECTURE.md](../backend/ARCHITECTURE.md) riêng); frontend chỉ gọi qua gateway.

Lệnh: `npm run dev`, `npm run typecheck && npm run lint && npx prettier --check "src/**/*.{ts,tsx,css}" && npm run build`.
