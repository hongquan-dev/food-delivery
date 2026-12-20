# Food Delivery

Hệ thống đặt và giao đồ ăn, gồm ba phần trong cùng một thư mục:

| Thư mục | Nội dung | Công nghệ | Tài liệu |
|---|---|---|---|
| [`libs/`](libs) | 4 thư viện Maven dùng chung cho các service (`food-delivery-libs`) | Java 21, Spring | [libs/README.md](libs/README.md) |
| [`backend/`](backend) | Các microservice và API Gateway (`food-delivery-backend`) | Java 21, Spring Boot 4, PostgreSQL, gRPC, Kafka | [backend/README.md](backend/README.md) |
| [`frontend/`](frontend) | Web đặt đồ ăn "Ăn Gì" | Vite, React 19, TypeScript, Tailwind | [frontend/README.md](frontend/README.md) |

Hướng dẫn chạy từng bước (cài đặt, hai cách chạy, đưa code mới vào Docker, lệnh Docker, lỗi thường gặp):
**[HowToStart.md](HowToStart.md)**.

Hai cách chạy, chung một database và một Kafka:

```
Cả hệ thống trong Docker (docker compose up -d --build):
  trình duyệt ──► nginx :8000 ──(/api)──► gateway ──► auth, restaurant, order ──► postgres, kafka
                  (cổng duy nhất mở ra máy, chỉ 127.0.0.1)        (chỉ trong mạng Docker)
                                          notification (chưa có route ở gateway) ──► postgres, kafka

Code trên máy (chỉ hạ tầng trong Docker: postgres, db-init, kafka, docker-compose.dev.yml):
  frontend :5173 ──(/api, Vite proxy)──► gateway :8080 ──► auth :8081, restaurant :8082, order :8083
                                                            ├──► postgres 127.0.0.1:5432 (container)
                                                            └──► kafka    127.0.0.1:9094 (container)
                                         notification :8086 (chưa có route ở gateway) ──► postgres, kafka

libs ──(mvn install)──► ~/.m2 ──► common-lib của backend (trong Docker: build từ source cùng backend)
```

## Yêu cầu

- Docker (Docker Desktop trên Windows/macOS)
- Để code trên máy: Java 21; Maven 3.9.6 trở lên hoặc `./mvnw` có sẵn (tự tải Maven 3.9.16); Node ≥ 22.22 cho
  frontend (xem `frontend/.nvmrc`)

## Cấu hình một lần: `.env`

Bí mật (mật khẩu database, khoá ký token) chỉ nằm trong `.env` ở thư mục này, mỗi máy một file, **không commit**.
Cả hai cách chạy đều đọc file này.

```bash
cp -n .env.example .env
```

Điền `POSTGRES_PASSWORD` (tự chọn) và cặp khoá RSA sinh bằng lệnh dưới. Giá trị viết liền, không dấu nháy, không
khoảng trắng, không `$` hay `#`, vì file được đọc cả bởi Docker Compose lẫn Spring (dạng `.properties`).

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem
openssl pkey -in private.pem -pubout -out public.pem
grep -v -- '-----' private.pem | tr -d '\n'; echo    # -> AUTH_JWT_PRIVATE_KEY
grep -v -- '-----' public.pem | tr -d '\n'; echo     # -> AUTH_JWT_PUBLIC_KEY
rm private.pem public.pem
```

Đổi `POSTGRES_PASSWORD` sau lần chạy đầu không đổi mật khẩu của database đã có: phải xoá dữ liệu (`docker compose
down -v`) rồi chạy lại.

### Ba lớp cấu hình của backend

Lớp sau ghi đè lớp trước. Quy tắc khi thêm property: mục "File cấu hình" của [backend/CLAUDE.md](backend/CLAUDE.md).

| Lớp | Ở đâu | Commit | Nội dung |
|---|---|---|---|
| 1. Trong image | `backend/fd-*/src/main/resources/application.properties` (đóng trong jar) | Có | Mọi property, giá trị cho chạy trên máy; bí mật chỉ ghi `${...}` |
| 2. Ngoài image | [`docker/config/<service>.properties`](docker/config), mount thành `/app/config/application.properties` | Có | Chỉ khi chạy trong Docker: địa chỉ nghe, tên container của DB và service khác, origin của nginx |
| 3. Ngoài cùng | `.env` | **Không** | Bí mật; compose truyền vào container thành biến môi trường, service chạy trên máy đọc qua `spring.config.import` |

## Chạy cả hệ thống trong Docker

```bash
docker compose up -d --build     # build image và chạy; lần đầu vài phút
docker compose ps                # chờ các service báo (healthy)
```

Mở **http://localhost:8000**. Chỉ nginx (container `fd-frontend`) mở cổng, và chỉ trên `127.0.0.1`, nên máy khác
trong mạng không vào được; database, Kafka, gateway và các service không có cổng nào trên máy. nginx phục vụ bản build của
frontend và chuyển `/api/**` sang gateway ([`frontend/nginx.conf`](frontend/nginx.conf)).

- Image backend ([`backend/Dockerfile`](backend/Dockerfile)) build `libs` và backend từ source trong một lần Maven
  (không chạy test), nên luôn dùng code `libs` mới nhất mà không cần `mvn install`. Image frontend:
  [`frontend/Dockerfile`](frontend/Dockerfile).
- Sửa code thì chạy lại `docker compose up -d --build`. Sửa `libs` hay `backend` thì cả bốn image backend được build
  lại (chung một lần Maven); chỉ sửa `frontend` thì chỉ image frontend.
- Đổi cổng của nginx: `FRONTEND_PORT` trong `.env`.

## Code trên máy

Sửa tới đâu chạy tới đó: frontend tự tải lại (Vite), backend restart service vừa sửa. Chỉ hạ tầng chạy trong Docker
(PostgreSQL, `db-init`, Kafka); [`docker-compose.dev.yml`](docker-compose.dev.yml) mở cổng `5432` (database) và
`9094` (Kafka), chỉ trên `127.0.0.1`.

1. **Hạ tầng** (`db-init` tạo database còn thiếu rồi tắt, phải ghi tên trong lệnh):

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d postgres db-init kafka
   ```

2. **Backend**, mỗi service một terminal (hoặc run configuration chung trong `backend/.run/` của IntelliJ). Service tự
   đọc bí mật từ `.env`:

   ```bash
   ./mvnw spring-boot:run -pl backend/fd-auth-service         # 8081
   ./mvnw spring-boot:run -pl backend/fd-restaurant-service   # 8082
   ./mvnw spring-boot:run -pl backend/fd-order-service        # 8083
   ./mvnw spring-boot:run -pl backend/fd-notification-service # 8086
   ./mvnw spring-boot:run -pl backend/fd-gateway-service      # 8080
   ```

3. **Frontend**:

   ```bash
   cd frontend
   npm install
   npm run dev      # mở http://localhost:5173 (không dùng 127.0.0.1)
   ```

   Không có backend thì bật mock: đặt `VITE_USE_MOCK=true` trong `frontend/.env.local`.

Client chỉ gọi qua gateway `8080`; port của các service khác là nội bộ. Bảng port và health check đầy đủ ở mục
"Service Ports" trong [backend/README.md](backend/README.md).

Hai cách chạy dùng chung database, Kafka và không trùng cổng, nhưng trước khi chạy backend trên máy phải dừng các
container backend (`docker compose stop auth restaurant order notification gateway frontend`): cùng lúc chỉ được có
một notification-service, hai cái sẽ chia nhau sự kiện. Chạy `docker compose up -d` (không có file dev) thì postgres
và kafka được tạo lại và đóng cổng `5432`, `9094`.

Cổng `5432` trên máy phải trống: nếu máy đã cài PostgreSQL chạy như service (Windows: `postgresql-x64-<version>`), dừng
service đó và đặt Startup type là Manual.

## Lệnh Docker thường dùng

```bash
docker compose ps                         # trạng thái, cổng
docker compose ps -a                      # kể cả container đã tắt: fd-db-init phải là Exited (0)
docker compose logs -f auth               # log một service (postgres, db-init, kafka, auth, restaurant, order, notification, gateway, frontend)
docker compose stop                       # dừng tất cả, giữ dữ liệu
docker compose down -v                    # xoá container và dữ liệu (database, Kafka); lần chạy sau tạo lại database trống
docker exec -it fd-postgres psql -U postgres -d FD_auth_db   # mở psql
docker exec fd-kafka kafka-topics.sh --bootstrap-server localhost:9092 --list   # liệt kê topic
```

Mỗi lần `up`, container chạy một lần `db-init` tạo database nào còn thiếu trong
[`docker/postgres/create-databases.sql`](docker/postgres/create-databases.sql) (`FD_auth_db`, `FD_order_db`,
`FD_restaurant_db`, `FD_notification_db`) rồi tắt; các service có database chờ nó xong mới khởi động. Bảng do Flyway
của từng service tạo khi khởi động. Service phát sự kiện khởi động được khi Kafka tắt: sự kiện chờ trong bảng outbox
của nó tới khi Kafka chạy. Lệnh Kafka khác (đọc message, xem lag): mục 5 của [HowToStart.md](HowToStart.md).

## Build libs và backend

`pom.xml` ở thư mục này gom `libs` và `backend`. Maven build `libs` trước rồi tới backend, nên backend luôn dùng code
lib mới nhất:

```bash
./mvnw clean install                 # build và chạy test toàn bộ libs và backend
./mvnw clean install -DskipTests     # bỏ qua test cho nhanh
```

Vẫn build riêng từng phần được: `cd libs && mvn install`, `cd backend && ./mvnw clean install`. Khi build riêng
backend, lib được lấy từ `~/.m2`, nên sửa `libs` thì phải `mvn install` lại `libs` trước.

## Mở bằng IntelliJ

Quy tắc của đội: mở **`backend/`** hoặc **`libs/`** làm project riêng, **không** mở thư mục gốc `food-delivery`.

- Cấu hình IntelliJ dùng chung nằm trong `backend/.idea` và `libs/.idea` (JDK, encoding, VCS). File cá nhân và file do
  Maven import sinh ra không được commit (xem `.gitignore` ở gốc).
- Run configuration dùng chung nằm trong `backend/.run/`. Tạo run configuration mới muốn chia sẻ thì tick
  **Store as project file** để nó được lưu vào đó.
- Mở `backend` thì libs không nằm trong project: backend dùng bản libs đã cài trong `~/.m2`. Sửa libs xong phải
  `mvn install` lại (trong `libs`, hoặc `./mvnw clean install` ở thư mục gốc) rồi **Reload Maven** ở project backend.
- `pom.xml` ở gốc chỉ dùng cho dòng lệnh, không dùng để mở project.

## Tài liệu kiến trúc

- [backend/ARCHITECTURE.md](backend/ARCHITECTURE.md): module, port, luồng gateway và đăng nhập, database.
- [libs/ARCHITECTURE.md](libs/ARCHITECTURE.md): cấu trúc bên trong các thư viện dùng chung.
- [frontend/ARCHITECTURE.md](frontend/ARCHITECTURE.md): lớp, vai trò từng file, luồng phiên và request, hợp đồng với
  backend.
- [frontend/docs/design/ui-guide.md](frontend/docs/design/ui-guide.md): quy ước giao diện.
