# Hướng dẫn chạy dự án

Tài liệu này hướng dẫn từng bước ba việc:

1. [Chạy toàn bộ hệ thống bằng Docker](#2-cách-1-chạy-toàn-bộ-bằng-docker): dùng để chạy thử, demo, kiểm tra trước
   khi đẩy code.
2. [Chỉ database chạy trong Docker, backend và frontend chạy tay](#3-cách-2-code-trên-máy-chỉ-database-trong-docker):
   dùng khi code, sửa tới đâu chạy tới đó.
3. [Đưa code vừa sửa vào Docker](#4-đưa-code-mới-vào-docker): sau khi code và test xong ở cách 2, build image mới và
   chạy lại toàn bộ bằng Docker.

Mục 1 chỉ làm **một lần** trên mỗi máy. Bảng lệnh Docker ở [mục 5](#5-các-lệnh-docker-thường-dùng), lỗi thường gặp
ở [mục 6](#6-lỗi-thường-gặp).

> Mọi lệnh viết cho **Git Bash** và chạy ở **thư mục gốc** `food-delivery`, trừ khi ghi khác. Dùng PowerShell thì
> thay `./mvnw` bằng `.\mvnw.cmd`.

---

## 0. Hai cách chạy khác nhau ở đâu

| | Cách 1: Toàn bộ Docker | Cách 2: Code trên máy |
|---|---|---|
| Chạy trong Docker | postgres, auth, restaurant, order, gateway, frontend (nginx) | Chỉ postgres |
| Chạy trên máy | Không gì cả | 4 service backend (IntelliJ hoặc `./mvnw`), frontend (`npm run dev`) |
| Mở app ở | **http://localhost:8000** | **http://localhost:5173** |
| Cổng mở trên máy | Chỉ `8000` | `5432` (database), `8080`–`8083` (backend), `5173` (frontend) |
| Sửa code | Phải build lại image (mục 4) | Frontend tự tải lại; backend restart service vừa sửa |
| Database | Container `fd-postgres` | Cùng container `fd-postgres`, **chung dữ liệu** với cách 1 |

Cả hai cách chỉ cho **chính máy này** truy cập (mọi cổng gắn với `127.0.0.1`), máy khác trong mạng không vào được.

---

## 1. Chuẩn bị (một lần trên mỗi máy)

### 1.1. Cài đặt

| Công cụ | Cần cho | Kiểm tra |
|---|---|---|
| Docker Desktop (đang chạy) | Cả hai cách | `docker version`, `docker compose version` |
| Java 21 | Cách 2 | `java -version` |
| Node ≥ 22.22 | Cách 2 | `node -v` |
| openssl | Sinh khoá JWT ở bước 1.2 (có sẵn trong Git Bash) | `openssl version` |

Maven không cần cài: dự án dùng `./mvnw`, lần đầu tự tải Maven 3.9.16. Cách 1 không cần Java hay Node trên máy, vì
mọi thứ được build bên trong Docker.

### 1.2. Tạo file `.env`

`.env` ở thư mục gốc chứa **bí mật** (mật khẩu database, khoá ký token). Mỗi máy một file, **không bao giờ commit**
(đã có trong `.gitignore`). Cả hai cách chạy đều đọc file này.

**Bước 1:** tạo từ file mẫu.

```bash
cp -n .env.example .env
```

**Bước 2:** sinh cặp khoá RSA. Lệnh in ra hai dòng Base64 dài:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem
openssl pkey -in private.pem -pubout -out public.pem
grep -v -- '-----' private.pem | tr -d '\n'; echo    # dòng 1 -> AUTH_JWT_PRIVATE_KEY
grep -v -- '-----' public.pem | tr -d '\n'; echo     # dòng 2 -> AUTH_JWT_PUBLIC_KEY
rm private.pem public.pem
```

**Bước 3:** mở `.env` và điền:

```properties
POSTGRES_USER=postgres
POSTGRES_PASSWORD=matkhau_tu_chon
AUTH_JWT_PRIVATE_KEY=MIIEvQIBADANBg...      (dòng 1 ở bước 2, dán liền một dòng)
AUTH_JWT_PUBLIC_KEY=MIIBIjANBgkqhk...       (dòng 2 ở bước 2, dán liền một dòng)
FRONTEND_PORT=8000
```

Quy tắc viết giá trị (file được đọc cả bởi Docker Compose lẫn Spring):

- Không dấu nháy, không khoảng trắng, không có ký tự `$` hay `#`.
- Mỗi khoá nằm trọn trên **một dòng**.

> **Đổi `POSTGRES_PASSWORD` sau khi đã chạy lần đầu** thì database cũ **không** đổi mật khẩu theo, và service sẽ báo
> lỗi đăng nhập DB. Phải xoá dữ liệu rồi chạy lại: `docker compose down -v` (mất hết dữ liệu).

### 1.3. Giải phóng cổng 5432 (chỉ cần cho cách 2)

Nếu máy đã cài PostgreSQL chạy như dịch vụ Windows (`postgresql-x64-<version>`), nó chiếm cổng 5432. Mở PowerShell
**Run as Administrator** rồi chạy:

```powershell
Stop-Service postgresql-x64-18
Set-Service postgresql-x64-18 -StartupType Manual
```

Đổi `18` theo phiên bản trên máy. Kiểm tra cổng đã trống: `netstat -ano | findstr :5432` không in ra dòng `LISTENING`.

---

## 2. Cách 1: Chạy toàn bộ bằng Docker

### 2.1. Khởi động

```bash
docker compose up -d --build
```

- `--build`: build image từ code hiện tại. Lần đầu mất vài phút (tải image gốc, thư viện Maven và npm), các lần sau
  nhanh hơn nhờ cache.
- `-d`: chạy nền, trả lại terminal ngay.

### 2.2. Chờ sẵn sàng

```bash
docker compose ps
```

Lặp lại tới khi cột `STATUS` đều là `(healthy)`, thường mất 30–60 giây:

```
NAME            STATUS                    PORTS
fd-auth         Up 40 seconds (healthy)
fd-frontend     Up 45 seconds             127.0.0.1:8000->80/tcp
fd-gateway      Up 45 seconds (healthy)
fd-order        Up 40 seconds (healthy)
fd-postgres     Up 46 seconds (healthy)   5432/tcp
fd-restaurant   Up 40 seconds (healthy)
```

Chỉ `fd-frontend` có cổng ra máy (`127.0.0.1:8000`). `5432/tcp` của postgres là cổng nội bộ, máy bạn không gọi được.

### 2.3. Mở app

Mở **http://localhost:8000**. Phải dùng `localhost`, **không** dùng `127.0.0.1`: backend chỉ nhận đăng nhập từ origin
`http://localhost:8000`.

Kiểm tra nhanh bằng dòng lệnh:

```bash
curl http://localhost:8000/api/gateway/health
# API Gateway Service is running independently on port 8080!
```

### 2.4. Dừng

```bash
docker compose stop        # dừng tất cả, giữ container và dữ liệu; chạy lại bằng docker compose start
docker compose down        # xoá container, GIỮ dữ liệu database
docker compose down -v     # xoá container VÀ dữ liệu database (tạo lại 3 database trống ở lần chạy sau)
```

### 2.5. Bên trong hoạt động thế nào

```
Trình duyệt ──► fd-frontend (nginx) :8000
                 ├─ /         → file React đã build
                 └─ /api/**   → bỏ /api → fd-gateway :8080 ──► fd-auth :8081      ┐
                                                           ├─► fd-restaurant :8082 ├─► fd-postgres :5432
                                                           └─► fd-order :8083      ┘
                               (mọi thứ bên phải nginx chỉ nằm trong mạng Docker)
```

- Lần chạy đầu (volume còn trống), postgres tự tạo `FD_auth_db`, `FD_order_db`, `FD_restaurant_db`. Bảng do Flyway của
  từng service tạo khi service khởi động.
- Image backend ([backend/Dockerfile](backend/Dockerfile)) build `libs` và 4 service từ source trong **một** lần Maven,
  không chạy test. Image chỉ chứa JRE và file jar.
- Image frontend ([frontend/Dockerfile](frontend/Dockerfile)) chạy `npm run build`, rồi nginx phục vụ kết quả theo
  [frontend/nginx.conf](frontend/nginx.conf).

---

## 3. Cách 2: Code trên máy, chỉ database trong Docker

Thứ tự: database → build libs (lần đầu, hoặc khi `libs` thay đổi) → backend → frontend.

### 3.1. Chạy database

```bash
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d postgres
```

File [docker-compose.dev.yml](docker-compose.dev.yml) mở cổng `5432` của container, chỉ trên `127.0.0.1`. Kiểm tra:

```bash
docker compose ps postgres
# fd-postgres   Up ... (healthy)   127.0.0.1:5432->5432/tcp
```

Phải thấy `127.0.0.1:5432->5432/tcp`. Nếu chỉ thấy `5432/tcp`, nghĩa là bạn đã chạy thiếu `-f docker-compose.dev.yml`.

Nếu cách 1 đang chạy, lệnh trên chỉ tạo lại container postgres (thêm cổng). Dữ liệu và các container khác giữ nguyên.

### 3.2. Build `libs` (lần đầu, và mỗi khi `libs` thay đổi)

Backend chạy trên máy lấy `libs` từ `~/.m2`, nên phải cài vào đó trước:

```bash
./mvnw clean install -DskipTests     # build libs và backend, không chạy test
```

Bỏ `-DskipTests` để chạy cả test (xem mục 4.1).

### 3.3. Chạy backend

Mỗi service một terminal, ở thư mục gốc:

```bash
./mvnw spring-boot:run -pl backend/fd-auth-service         # 8081
./mvnw spring-boot:run -pl backend/fd-restaurant-service   # 8082
./mvnw spring-boot:run -pl backend/fd-order-service        # 8083
./mvnw spring-boot:run -pl backend/fd-gateway-service      # 8080
```

Thứ tự không bắt buộc. Service tự đọc mật khẩu DB và khoá JWT từ `.env` ở thư mục gốc, không cần cấu hình thêm.

**Dùng IntelliJ:** mở thư mục `backend/` (không mở thư mục gốc), rồi chạy các run configuration có sẵn
`AuthApplication`, `RestaurantApplication`, `OrderApplication`, `GatewayApplication`. Sửa `libs` thì chạy lại bước 3.2,
rồi **Reload Maven** trong IntelliJ.

Kiểm tra:

```bash
curl http://localhost:8080/gateway/health
curl http://localhost:8081/auth/.well-known/jwks.json
curl http://localhost:8082/restaurant/health
curl http://localhost:8083/order/health
```

Sửa code backend: dừng service vừa sửa (`Ctrl+C`, hoặc Stop trong IntelliJ) rồi chạy lại.

### 3.4. Chạy frontend

```bash
cd frontend
npm install        # lần đầu, và khi package.json thay đổi
npm run dev
```

Mở **http://localhost:5173** (không dùng `127.0.0.1`). Vite chuyển `/api/**` sang gateway `localhost:8080`. Sửa code
frontend thì trình duyệt tự tải lại.

Không cần backend: tạo `frontend/.env.local` có dòng `VITE_USE_MOCK=true`, app dùng dữ liệu giả.

### 3.5. Dừng

- Backend và frontend: `Ctrl+C` ở từng terminal (hoặc Stop trong IntelliJ).
- Database: `docker compose stop postgres` (giữ dữ liệu).

---

## 4. Đưa code mới vào Docker

Tình huống: bạn đã sửa code ở cách 2, chạy thử và test đều ổn, giờ muốn chạy chính code đó bằng toàn bộ Docker.

> Image được build từ **file trên đĩa**, không phải từ git. Code chưa commit vẫn được đưa vào image. Không cần
> commit hay push trước.

### 4.1. Kiểm tra code trước khi build

Image **không chạy test**, nên test trước:

```bash
./mvnw clean install                 # sửa libs hoặc backend: test toàn bộ, tất cả phải pass

cd frontend                          # sửa frontend
npm run typecheck && npm run lint && npm run build
cd ..
```

### 4.2. Kiểm tra cấu hình nếu bạn thêm property hoặc bí mật

Bỏ qua bước này nếu bạn chỉ sửa code Java hoặc React.

| Bạn đã thêm... | Phải làm thêm |
|---|---|
| Property mới, giá trị giống nhau ở mọi nơi | Không làm gì: `application.properties` nằm trong image |
| Property có giá trị **khác** khi chạy trong Docker (tên host, địa chỉ, URL) | Ghi giá trị cho Docker vào `docker/config/<service>.properties` |
| Bí mật mới (`${TÊN_BIẾN}` trong `application.properties`) | Thêm `TÊN_BIẾN=...` vào `.env` **và** `.env.example`, rồi truyền biến cho service trong `environment:` của `docker-compose.yml` |
| Migration Flyway mới | Không làm gì: Flyway tự chạy khi container khởi động |

Quy tắc chi tiết: mục "File cấu hình" trong [backend/CLAUDE.md](backend/CLAUDE.md).

### 4.3. Dừng các tiến trình đang chạy trên máy

Dừng backend và frontend của cách 2 (`Ctrl+C`, hoặc Stop trong IntelliJ). Bước tiếp theo sẽ đóng cổng 5432, nên
backend chạy trên máy sẽ mất kết nối DB nếu còn chạy.

### 4.4. Build image mới và chạy

```bash
docker compose up -d --build
```

Lệnh này làm ba việc:

1. **Build lại image có code thay đổi.**
   - Sửa `libs` hoặc `backend`: build lại cả 4 image backend (chung một lần Maven, khoảng 1–3 phút).
   - Chỉ sửa `frontend`: chỉ build lại image frontend.
2. **Tạo lại container** dùng image mới. Container không đổi thì giữ nguyên.
3. **Tạo lại postgres không có cổng 5432**, vì lệnh không có `-f docker-compose.dev.yml`. Dữ liệu vẫn giữ nguyên.

Chỉ build lại một service (vd. chỉ sửa auth):

```bash
docker compose up -d --build auth
```

Lệnh này vẫn chạy Maven cho cả 4 service, nhưng chỉ tạo lại container `fd-auth`.

### 4.5. Kiểm tra

1. `docker compose ps`: chờ tất cả `(healthy)` như mục 2.2.
2. Mở **http://localhost:8000** và thử chức năng vừa sửa.
3. Nếu container không lên `(healthy)`, xem log: `docker compose logs --tail 100 <service>`.

### 4.6. Quay lại code tiếp

Làm lại mục 3: `docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d postgres`, rồi chạy backend và
frontend trên máy.

Các container backend trong Docker có thể để chạy song song. Chúng không chiếm cổng trên máy và dùng chung database.
Hoặc dừng chúng cho nhẹ máy:

```bash
docker compose stop auth restaurant order gateway frontend
```

---

## 5. Các lệnh Docker thường dùng

Tên service dùng trong lệnh: `postgres`, `auth`, `restaurant`, `order`, `gateway`, `frontend`.

### Chạy và dừng

| Lệnh | Tác dụng |
|---|---|
| `docker compose up -d --build` | Build image từ code hiện tại và chạy toàn bộ (cách 1) |
| `docker compose up -d` | Chạy toàn bộ bằng image đã có, không build lại |
| `docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d postgres` | Chỉ chạy database, mở cổng 5432 (cách 2) |
| `docker compose up -d --build <service>` | Build lại và chạy lại một service |
| `docker compose restart <service>` | Khởi động lại một service, không build lại |
| `docker compose stop` | Dừng tất cả, giữ container và dữ liệu |
| `docker compose start` | Chạy lại các container đã `stop` |
| `docker compose down` | Xoá container, giữ dữ liệu |
| `docker compose down -v` | Xoá container **và dữ liệu database** |

### Theo dõi

| Lệnh | Tác dụng |
|---|---|
| `docker compose ps` | Trạng thái, health, cổng của từng container |
| `docker compose logs -f <service>` | Xem log liên tục (`Ctrl+C` để thoát, container vẫn chạy) |
| `docker compose logs --tail 100 <service>` | 100 dòng log cuối |
| `docker stats` | CPU, RAM từng container |

### Database

| Lệnh | Tác dụng |
|---|---|
| `docker exec -it fd-postgres psql -U postgres -d FD_auth_db` | Mở psql vào database của auth (`\q` để thoát) |
| `docker exec fd-postgres psql -U postgres -c '\l'` | Liệt kê các database |
| `docker exec -it fd-postgres psql -U postgres -d FD_auth_db -c 'select username, role from users'` | Chạy một câu SQL |

Lệnh có `-it` (mở psql để gõ) mà Git Bash báo `the input device is not a TTY`: thêm `winpty` ở đầu lệnh, hoặc chạy
trong PowerShell.

Không sửa cấu trúc bảng bằng tay. Mọi thay đổi cấu trúc đi qua migration Flyway (`backend/CLAUDE.md`).

### Build và dọn dẹp

| Lệnh | Tác dụng |
|---|---|
| `docker compose build` | Chỉ build image, không chạy |
| `docker compose build --no-cache` | Build lại từ đầu, bỏ cache (khi nghi cache gây lỗi) |
| `docker image prune` | Xoá image cũ không còn dùng, giải phóng ổ đĩa |
| `docker builder prune` | Xoá cache build (lần build sau sẽ tải lại thư viện Maven, npm) |

---

## 6. Lỗi thường gặp

| Hiện tượng | Nguyên nhân | Cách xử lý |
|---|---|---|
| `Set POSTGRES_PASSWORD in .env` khi chạy `docker compose` | Chưa có `.env` hoặc thiếu giá trị | Làm mục 1.2 |
| `Bind for 127.0.0.1:5432 failed: port is already allocated` | Cổng 5432 đang bị PostgreSQL cài trên máy chiếm | Làm mục 1.3 |
| `Bind for 127.0.0.1:8000 failed` | Cổng 8000 đang bị chương trình khác chiếm | Đổi `FRONTEND_PORT` trong `.env` (vd. `8001`), chạy lại `docker compose up -d`, mở cổng mới |
| Service báo `password authentication failed` | Đã đổi `POSTGRES_PASSWORD` sau lần chạy đầu | `docker compose down -v` rồi chạy lại (mất dữ liệu) |
| Service chạy trên máy báo `Connection refused` tới `localhost:5432` | Postgres đang chạy không có cổng (thiếu file dev) | Chạy lại lệnh ở mục 3.1 |
| Đăng nhập trả `403` | Mở app bằng `127.0.0.1` thay vì `localhost` | Mở `http://localhost:8000` (hoặc `:5173` ở cách 2) |
| Container mãi không `(healthy)` hoặc liên tục khởi động lại | Lỗi khi service khởi động | `docker compose logs --tail 100 <service>`, tìm dòng `APPLICATION FAILED` hoặc `Caused by` |
| Trang `http://localhost:8000` báo `502 Bad Gateway` | Gateway chưa sẵn sàng hoặc bị dừng | Chờ `docker compose ps` báo gateway `(healthy)`; vẫn lỗi thì xem log `gateway` |
| Image không có code mới | Chạy `docker compose up -d` mà thiếu `--build` | Chạy `docker compose up -d --build` |
| `./mvnw clean install` báo `Unresolved compilation problems` | VS Code hoặc IntelliJ đang compile cùng lúc vào thư mục `target/` | Đóng IDE (hoặc tắt auto build) rồi build lại |
