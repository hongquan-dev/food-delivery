# Hướng dẫn chạy dự án

Tài liệu này hướng dẫn từng bước ba việc:

1. [Chạy toàn bộ hệ thống bằng Docker](#2-cách-1-chạy-toàn-bộ-bằng-docker): dùng để chạy thử, demo, kiểm tra trước
   khi đẩy code.
2. [Chỉ hạ tầng (database, Kafka) chạy trong Docker, backend và frontend chạy tay](#3-cách-2-code-trên-máy-chỉ-hạ-tầng-trong-docker):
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
| Chạy trong Docker | postgres, db-init, kafka, auth, restaurant, order, notification, gateway, frontend (nginx) | Chỉ hạ tầng: postgres, db-init, kafka |
| Chạy trên máy | Không gì cả | 5 service backend (IntelliJ hoặc `./mvnw`), frontend (`npm run dev`) |
| Mở app ở | **http://localhost:8000** | **http://localhost:5173** |
| Cổng mở trên máy | Chỉ `8000` | `5432` (database), `9094` (Kafka), `8080`–`8083`, `8086` (backend), `5173` (frontend) |
| Sửa code | Phải build lại image (mục 4) | Frontend tự tải lại; backend restart service vừa sửa |
| Database, Kafka | Container `fd-postgres`, `fd-kafka` | Cùng hai container đó, **chung dữ liệu** với cách 1 |

`db-init` là container chạy một lần rồi tắt: mỗi lần `docker compose up`, nó tạo database nào còn thiếu
([docker/postgres/create-databases.sql](docker/postgres/create-databases.sql)), rồi các service mới khởi động. Nhờ vậy
máy đã có dữ liệu cũ vẫn tự có database mới khi kéo code về, không phải tạo tay.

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
NAME              STATUS                    PORTS
fd-auth           Up 40 seconds (healthy)
fd-frontend       Up 45 seconds             127.0.0.1:8000->80/tcp
fd-gateway        Up 45 seconds (healthy)
fd-kafka          Up 50 seconds (healthy)   9092/tcp
fd-notification   Up 35 seconds (healthy)
fd-order          Up 40 seconds (healthy)
fd-postgres       Up 52 seconds (healthy)   5432/tcp
fd-restaurant     Up 40 seconds (healthy)
```

Chỉ `fd-frontend` có cổng ra máy (`127.0.0.1:8000`). `5432/tcp` của postgres và `9092/tcp` của Kafka là cổng nội bộ,
máy bạn không gọi được.

`fd-db-init` không có trong danh sách vì nó đã chạy xong và tắt. Xem nó bằng `docker compose ps -a`: phải là
`Exited (0)`. Số khác 0 nghĩa là tạo database lỗi, các service có database sẽ không khởi động; xem
`docker compose logs db-init`.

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
docker compose down -v     # xoá container VÀ dữ liệu (database, Kafka); lần chạy sau db-init tạo lại database trống
```

### 2.5. Bên trong hoạt động thế nào

```
Trình duyệt ──► fd-frontend (nginx) :8000
                 ├─ /         → file React đã build
                 └─ /api/**   → bỏ /api → fd-gateway :8080 ──► fd-auth :8081         ┐
                                                           ├─► fd-restaurant :8082   ├─► fd-postgres :5432
                                                           ├─► fd-order :8083        │
                                                           └─► fd-notification :8086 ┘
                               fd-kafka :9092 (sự kiện giữa các service: restaurant ──► notification)
                               (mọi thứ bên phải nginx chỉ nằm trong mạng Docker)
```

- WebSocket `/api/notification/ws` (thông báo tức thời của admin) đi cùng đường `/api/**`: nginx nâng cấp kết nối,
  gateway kiểm tra cookie đăng nhập như với API rồi nối tới notification.
- Mỗi lần `up`, `fd-db-init` chạy sau khi postgres sẵn sàng và tạo database nào còn thiếu (`FD_auth_db`,
  `FD_order_db`, `FD_restaurant_db`, `FD_notification_db`), rồi tắt; auth, restaurant, order, notification chờ nó
  xong mới khởi động (notification chờ thêm Kafka `(healthy)`). Bảng do Flyway của từng service tạo khi service khởi
  động.
- Kafka chạy một node (KRaft, không cần ZooKeeper), dữ liệu nằm trong volume `kafka-data`. Topic do service sở hữu nó
  tạo khi khởi động (restaurant: `restaurant.events.v1`); Kafka không tự tạo topic. Service phát không chờ Kafka: sự
  kiện nằm trong bảng `outbox_events` của nó, được gửi khi Kafka chạy, theo đúng thứ tự.
- Image backend ([backend/Dockerfile](backend/Dockerfile)) build `libs` và 5 service từ source trong **một** lần Maven,
  không chạy test. Image chỉ chứa JRE và file jar.
- Image frontend ([frontend/Dockerfile](frontend/Dockerfile)) chạy `npm run build`, rồi nginx phục vụ kết quả theo
  [frontend/nginx.conf](frontend/nginx.conf).

---

## 3. Cách 2: Code trên máy, chỉ hạ tầng trong Docker

Thứ tự: hạ tầng (database, Kafka) → build libs (lần đầu, hoặc khi `libs` thay đổi) → backend → frontend.

### 3.1. Chạy hạ tầng

```bash
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d postgres db-init kafka
```

- `postgres`, `kafka`: chạy nền. File [docker-compose.dev.yml](docker-compose.dev.yml) mở cổng `5432` (database) và
  `9094` (Kafka) của chúng, chỉ trên `127.0.0.1`.
- `db-init`: chạy một lần, tạo database nào còn thiếu rồi tắt. Phải ghi tên nó trong lệnh: khi chỉ bật vài service,
  Docker không tự chạy nó. Thiếu nó thì service mới (database mới) báo lỗi `database "..." does not exist`.

Kiểm tra:

```bash
docker compose ps -a postgres db-init kafka
# fd-db-init    Exited (0) ...
# fd-kafka      Up ... (healthy)   127.0.0.1:9094->9094/tcp
# fd-postgres   Up ... (healthy)   127.0.0.1:5432->5432/tcp
```

Phải thấy `127.0.0.1:5432->5432/tcp` và `127.0.0.1:9094->9094/tcp`. Nếu chỉ thấy `5432/tcp` hay `9092/tcp`, nghĩa là bạn
đã chạy thiếu `-f docker-compose.dev.yml`. Kafka mất khoảng 10–30 giây mới `(healthy)`.

Nếu cách 1 đang chạy, lệnh trên chỉ tạo lại container postgres và kafka (thêm cổng); dữ liệu giữ nguyên. Các
container backend của cách 1 vẫn chạy: **dừng chúng trước khi chạy backend trên máy** (lệnh ở mục 4.6). Cùng lúc chỉ
được có một notification-service: hai cái cùng chạy thì chia nhau sự kiện, admin mở trang ở bên này không nhận thông
báo do bên kia đọc.

Muốn xem topic và message bằng giao diện web: bật thêm Kafka UI (tuỳ chọn) rồi mở http://localhost:8090.

```bash
docker compose -f docker-compose.yml -f docker-compose.dev.yml --profile tools up -d kafka-ui
```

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
./mvnw spring-boot:run -pl backend/fd-notification-service # 8086
./mvnw spring-boot:run -pl backend/fd-gateway-service      # 8080
```

Thứ tự không bắt buộc. Service tự đọc mật khẩu DB và khoá JWT từ `.env` ở thư mục gốc, không cần cấu hình thêm.

**Dùng IntelliJ:** mở thư mục `backend/` (không mở thư mục gốc), rồi chạy các run configuration có sẵn
`AuthApplication`, `RestaurantApplication`, `OrderApplication`, `NotificationApplication`, `GatewayApplication`. Sửa
`libs` thì chạy lại bước 3.2, rồi **Reload Maven** trong IntelliJ.

Kiểm tra:

```bash
curl http://localhost:8080/gateway/health
curl http://localhost:8081/auth/.well-known/jwks.json
curl http://localhost:8082/restaurant/health
curl http://localhost:8083/order/health
curl http://localhost:8086/notification/health
```

Sửa code backend: dừng service vừa sửa (`Ctrl+C`, hoặc Stop trong IntelliJ) rồi chạy lại.

### 3.4. Chạy frontend

```bash
cd frontend
npm install        # lần đầu, và khi package.json thay đổi
npm run dev
```

Mở **http://localhost:5173** (không dùng `127.0.0.1`). Vite chuyển `/api/**` sang gateway `localhost:8080`, kể cả
WebSocket `/api/notification/ws` (thông báo tức thời của admin). Sửa code frontend thì trình duyệt tự tải lại.

Không cần backend: tạo `frontend/.env.local` có dòng `VITE_USE_MOCK=true`, app dùng dữ liệu giả.

### 3.5. Dừng

- Backend và frontend: `Ctrl+C` ở từng terminal (hoặc Stop trong IntelliJ).
- Hạ tầng: `docker compose stop postgres kafka` (giữ dữ liệu); thêm `kafka-ui` nếu đã bật.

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
   - Sửa `libs` hoặc `backend`: build lại cả 5 image backend (chung một lần Maven, khoảng 1–3 phút).
   - Chỉ sửa `frontend`: chỉ build lại image frontend.
2. **Tạo lại container** dùng image mới. Container không đổi thì giữ nguyên.
3. **Tạo lại postgres và kafka không có cổng 5432, 9094**, vì lệnh không có `-f docker-compose.dev.yml`. Dữ liệu
   vẫn giữ nguyên.

Chỉ build lại một service (vd. chỉ sửa auth):

```bash
docker compose up -d --build auth
```

Lệnh này vẫn chạy Maven cho cả 5 service, nhưng chỉ tạo lại container `fd-auth`.

### 4.5. Kiểm tra

1. `docker compose ps`: chờ tất cả `(healthy)` như mục 2.2.
2. Mở **http://localhost:8000** và thử chức năng vừa sửa.
3. Nếu container không lên `(healthy)`, xem log: `docker compose logs --tail 100 <service>`.

### 4.6. Quay lại code tiếp

Làm lại mục 3: `docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d postgres db-init kafka`, rồi chạy
backend và frontend trên máy.

Trước khi chạy backend trên máy, dừng các container backend của cách 1. Chúng không chiếm cổng trên máy, nhưng
notification trong Docker sẽ đọc chung sự kiện với notification trên máy (chỉ được chạy một cái):

```bash
docker compose stop auth restaurant order notification gateway frontend
```

---

## 5. Các lệnh Docker thường dùng

Tên service dùng trong lệnh: `postgres`, `db-init`, `kafka`, `auth`, `restaurant`, `order`, `notification`, `gateway`,
`frontend`; thêm `kafka-ui` (chỉ có khi dùng `-f docker-compose.dev.yml --profile tools`).

### Chạy và dừng

| Lệnh | Tác dụng |
|---|---|
| `docker compose up -d --build` | Build image từ code hiện tại và chạy toàn bộ (cách 1) |
| `docker compose up -d` | Chạy toàn bộ bằng image đã có, không build lại |
| `docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d postgres db-init kafka` | Chỉ chạy hạ tầng, mở cổng 5432 và 9094 (cách 2) |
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
| `docker compose ps -a` | Như trên, kể cả container đã tắt (`fd-db-init` phải là `Exited (0)`) |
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

Không sửa cấu trúc bảng bằng tay. Mọi thay đổi cấu trúc đi qua migration Flyway (`backend/CLAUDE.md`). Database
không tạo tay: thêm tên vào [docker/postgres/create-databases.sql](docker/postgres/create-databases.sql), `db-init` tạo
ở lần `up` sau.

### Kafka

Lệnh chạy bên trong container `fd-kafka`, nên dùng được ở cả hai cách chạy.

| Lệnh | Tác dụng |
|---|---|
| `docker exec fd-kafka kafka-topics.sh --bootstrap-server localhost:9092 --list` | Liệt kê topic |
| `docker exec fd-kafka kafka-topics.sh --bootstrap-server localhost:9092 --describe --topic <topic>` | Số partition, leader của một topic |
| `docker exec fd-kafka kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic <topic> --from-beginning --property print.key=true --property print.headers=true` | Đọc message từ đầu, kèm key và header (`Ctrl+C` để thoát) |
| `docker exec fd-kafka kafka-consumer-groups.sh --bootstrap-server localhost:9092 --list` | Liệt kê consumer group |
| `docker exec fd-kafka kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group <group>` | Offset và lag (số message chưa đọc) của một group |

Quy ước topic, message và cách kiểm tra một sự kiện: [backend/docs/kafka-conventions.md](backend/docs/kafka-conventions.md).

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
| Service chạy trên máy log liên tục `Connection to node ... (localhost/127.0.0.1:9094) could not be established` | Kafka chưa chạy, chưa `(healthy)`, hoặc chạy không có cổng (thiếu file dev) | Chạy lại lệnh ở mục 3.1, chờ `fd-kafka` `(healthy)` |
| Tạo quán xong nhưng không có message trong topic `restaurant.events.v1` | Restaurant không tới được Kafka; sự kiện nằm chờ trong `outbox_events`, log restaurant có `[OUTBOX] Could not publish` | `docker exec fd-postgres psql -U postgres -d FD_restaurant_db -c 'select id, attempts, last_error from outbox_events where published_at is null'`; sửa theo `last_error` (thường là Kafka tắt), relay tự gửi tiếp |
| Log notification lặp lại `restaurant.events.v1.notification.DLT not present in metadata` | Notification khởi động khi Kafka tắt nên chưa tạo được topic DLT, rồi gặp một message hỏng cần đẩy sang đó | Khởi động lại notification khi Kafka đã `(healthy)`; message hỏng được thử lại, không mất |
| Service báo `database "FD_..._db" does not exist` | `db-init` chưa chạy từ khi database đó được thêm (cách 2 thiếu `db-init` trong lệnh) | Chạy lại lệnh ở mục 3.1 (hoặc `docker compose up -d db-init`) |
| `docker compose up` dừng ở `service "db-init" didn't complete successfully` | Tạo database lỗi, thường do sai `POSTGRES_PASSWORD` | `docker compose logs db-init`; sai mật khẩu thì xem dòng `password authentication failed` bên dưới |
| Đăng nhập trả `403` | Mở app bằng `127.0.0.1` thay vì `localhost` | Mở `http://localhost:8000` (hoặc `:5173` ở cách 2) |
| Container mãi không `(healthy)` hoặc liên tục khởi động lại | Lỗi khi service khởi động | `docker compose logs --tail 100 <service>`, tìm dòng `APPLICATION FAILED` hoặc `Caused by` |
| Trang `http://localhost:8000` báo `502 Bad Gateway` | Gateway chưa sẵn sàng hoặc bị dừng | Chờ `docker compose ps` báo gateway `(healthy)`; vẫn lỗi thì xem log `gateway` |
| Image không có code mới | Chạy `docker compose up -d` mà thiếu `--build` | Chạy `docker compose up -d --build` |
| `./mvnw clean install` báo `Unresolved compilation problems` | VS Code hoặc IntelliJ đang compile cùng lúc vào thư mục `target/` | Đóng IDE (hoặc tắt auto build) rồi build lại |
