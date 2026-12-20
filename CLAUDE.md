# food-delivery

Ba dự án trong một thư mục: `libs/` (thư viện Maven dùng chung), `backend/` (microservice Spring Boot + gateway),
`frontend/` (React + Vite). Tổng quan và cách chạy xem [README.md](README.md).

## Quy tắc của từng phần nằm trong thư mục của phần đó

Trước khi sửa code ở phần nào, đọc và theo `CLAUDE.md` của phần đó:

- [libs/CLAUDE.md](libs/CLAUDE.md): quy ước code, test, comment của thư viện; `ARCHITECTURE.md` phải khớp code.
- [backend/CLAUDE.md](backend/CLAUDE.md): luồng xử lý một API, gRPC, test; `ARCHITECTURE.md` phải khớp code.
- [frontend/CLAUDE.md](frontend/CLAUDE.md): giao diện bắt buộc theo `docs/design/ui-guide.md`, lệnh kiểm tra.

File này chỉ ghi những gì liên quan tới nhiều phần cùng lúc; không chép lại quy tắc của từng phần vào đây.

Thư mục [docs/](docs) ở gốc chứa kế hoạch và checklist của những việc chạm nhiều phần cùng lúc (vd.
`docs/admin-notification-checklist.md`). Tài liệu chỉ của một phần nằm trong `docs/` của phần đó (vd. `backend/docs/`).

## Build

- `pom.xml` ở gốc chỉ gom hai module `libs` và `backend` (aggregator, không phải parent). Không thêm dependency hay
  cấu hình build vào đây; cấu hình thuộc về pom của `libs` hoặc `backend`.
- Lệnh ở gốc: `./mvnw clean install` (build và test libs rồi backend), `./mvnw test -pl backend/<module>`,
  `./mvnw spring-boot:run -pl backend/<module>`.
- Frontend không nằm trong Maven: `cd frontend` rồi dùng `npm`.
- IntelliJ luôn được mở riêng ở `backend/` hoặc `libs/`, không mở ở gốc. Cấu hình IDE dùng chung đặt trong
  `backend/.idea`, `libs/.idea`, run configuration trong `backend/.run/`; không tạo `.idea` hay `.run` ở gốc.

## Thay đổi chạm nhiều phần

- **Sửa `libs`:** backend lấy lib qua `~/.m2` (version `food-delivery-libs.version` trong `backend/pom.xml`). Sau khi
  sửa, build từ gốc (`./mvnw clean install`) để chắc backend vẫn build và pass test. Lib không được publish lên
  repository nào; nguồn duy nhất là thư mục `libs`.
- **Đổi API của backend mà frontend đang gọi** (path, body, mã lỗi, cookie): cập nhật phía frontend trong cùng việc.
  Type của frontend sinh bằng Orval từ OpenAPI của service đang chạy (`npm run api:gen`, xem `frontend/orval.config.ts`).
- Đường dẫn giữa các phần viết tương đối theo cấu trúc này (`../libs`, `../backend`, `../frontend`).
- **Docker** (`docker-compose.yml`, `docker-compose.dev.yml`, `docker/`, `backend/Dockerfile`, `frontend/Dockerfile`,
  `frontend/nginx.conf`; cách chạy: mục "Docker" trong README): chỉ nginx được publish (trên `127.0.0.1`), không thêm
  `ports` cho service khác vào `docker-compose.yml`, kể cả postgres và Kafka; cổng cho service chạy trên máy (postgres
  `5432`, Kafka `9094`) chỉ mở trong `docker-compose.dev.yml`, trên `127.0.0.1`. Proxy `/api` của `frontend/nginx.conf`
  phải làm đúng như proxy của `frontend/vite.config.ts` (bỏ tiền tố, đổi path cookie): sửa một bên thì sửa
  bên kia. Cấu hình backend theo ba lớp (mục "File cấu hình" của `backend/CLAUDE.md`); bí mật chỉ nằm trong `.env`,
  mẫu ở `.env.example`.
- **Database của service mới:** thêm tên vào `docker/postgres/create-databases.sql` (container `db-init` tạo ở mỗi
  lần `up`), không tạo tay. Flyway chỉ tạo bảng bên trong một database đã có.
- **Hai cách chạy** (`HowToStart.md`): toàn bộ trong Docker, hoặc chỉ hạ tầng (postgres, Kafka) trong Docker còn
  backend và frontend chạy trên máy. Mọi thay đổi Docker, cấu hình hay service mới phải chạy được cả hai cách:
  property có địa chỉ ghi giá trị chạy trên máy ở lớp 1 và giá trị Docker ở lớp 2; cập nhật `HowToStart.md` và
  `README.md` trong cùng việc.

## Kiểm tra trước khi báo xong

- Sửa `libs` hoặc `backend`: `./mvnw clean install` ở gốc, tất cả phải pass.
- Sửa `frontend`: lệnh kiểm tra trong [frontend/CLAUDE.md](frontend/CLAUDE.md).
- Sửa Docker, cấu hình backend hay proxy: `docker compose up -d --build`, chờ `docker compose ps` báo (healthy), rồi
  thử qua `http://localhost:8000` (trang, đăng nhập, `/api/auth/me`, `/api/auth/refresh`).
