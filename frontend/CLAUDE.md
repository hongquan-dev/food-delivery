# Ăn Gì (food-delivery-web)

Frontend đặt đồ ăn: Vite 8 + React 19 + TypeScript 6, Tailwind 4 + shadcn/ui, Node ≥ 22.22. Cấu trúc thư mục và cách chạy
xem `README.md`.

## Tài liệu kiến trúc: đọc trước, cập nhật cùng code

[ARCHITECTURE.md](ARCHITECTURE.md) là bản đồ cấu trúc của frontend: lớp và phụ thuộc, vai trò từng file, luồng chạy
(phiên, request, phân quyền, mock), hợp đồng với backend, việc thường gặp sửa ở đâu.

- **Đọc trước** khi bắt đầu một việc chưa rõ nằm ở đâu, hoặc trước khi đổi cấu trúc. Không cần đọc lại cho một sửa
  nhỏ trong file đã biết.
- **Cập nhật trong cùng commit** khi: thêm / xoá / đổi tên / di chuyển file hay thư mục trong `src/`; đổi vai trò của
  một file; thêm route, feature, biến môi trường; đổi luồng chạy hay một hợp đồng ở mục 6.
- Viết như bản đồ: mỗi file một dòng, không chép code hay chi tiết đã có trong comment/README.
- [AGENTS.md](AGENTS.md) chỉ trỏ tới file này và `ARCHITECTURE.md` cho các agent khác; không chép nội dung vào đó.

## Giao diện: bắt buộc

Mọi việc tạo hoặc sửa giao diện (trang, component, màu, chữ, bố cục, chữ trên UI) phải:

1. **Đọc `docs/design/ui-guide.md` trước khi viết mã** và theo đúng token màu, font, thang chữ, bo góc,
   mẫu giao diện, giọng văn ghi trong đó.
2. Dùng skill `frontend-design` (có sẵn trong `.claude/skills/`) cho quy trình và nguyên tắc thiết kế:
   lên kế hoạch, tự soát, tránh kiểu template, chất lượng tối thiểu.
   **Khi skill và `ui-guide.md` mâu thuẫn, `ui-guide.md` thắng.** Không tự chọn bảng màu, font hay phong cách
   mới cho từng trang; "bản sắc riêng" của dự án đã được chốt trong `ui-guide.md`.
3. Dùng lại component trong `src/components/ui/` và `src/components/common/` trước khi viết mới.
   Không dùng hex hoặc màu Tailwind thô trong component.
4. Muốn thay đổi quy ước (thêm màu, đổi font, mẫu mới dùng lại được): hỏi người dùng trước, rồi cập nhật
   `ui-guide.md` và token trong cùng một thay đổi.

## Kiểm tra trước khi báo xong

```bash
npm run typecheck && npm run lint && npx prettier --check "src/**/*.{ts,tsx,css}" && npm run build
```

Dev gọi backend thật mặc định (`VITE_USE_MOCK=false`, proxy tới fd-gateway-service :8080, gateway chuyển sang
fd-auth-service :8081). Bật mock bằng `VITE_USE_MOCK=true` trong `.env.local`, tài khoản thử `demo` / `matkhau123`.
