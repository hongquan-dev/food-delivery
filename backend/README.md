# Food Delivery Backend

Tài liệu này hướng dẫn build, chạy và thử. Cấu trúc bên trong (module, vai trò từng class, luồng chạy, sửa ở đâu) xem
[ARCHITECTURE.md](ARCHITECTURE.md); quy tắc làm việc xem [CLAUDE.md](CLAUDE.md).

## Build

Dùng **Maven Wrapper** `./mvnw` (Windows: `mvnw.cmd`) ở thư mục gốc, không dùng `mvn` cài trên máy: wrapper tự tải
đúng Maven 3.9.16 (ghi trong `.mvn/wrapper/maven-wrapper.properties`). Module `fd-grpc-api` sinh code gRPC bằng
`protobuf-maven-plugin`, plugin này cần Maven 3.9.6 trở lên.

```bash
./mvnw clean install                              # build và test mọi module
./mvnw spring-boot:run -pl fd-auth-service        # chạy một service
java -jar fd-auth-service/target/fd-auth-service-1.0.0.jar   # chạy jar đã build (đủ thư viện bên trong)
```

Thư viện dùng chung `food-delivery-libs` (thư mục `../libs`, cùng cấp với `backend`) phải được `mvn install` vào
`~/.m2` trước: `cd ../libs && mvn install`. Hoặc chạy `./mvnw clean install` ở thư mục gốc `food-delivery`: `pom.xml`
ở đó gom `libs` và `backend`, build `libs` trước rồi tới backend trong một lần.

## Cấu hình

Cấu hình của mỗi service chia ba lớp, lớp sau ghi đè lớp trước. Quy tắc khi thêm property: mục "File cấu hình" của
[CLAUDE.md](CLAUDE.md).

| Lớp | File | Commit | Nội dung |
|---|---|---|---|
| 1. Trong jar, image | `fd-*/src/main/resources/application.properties` | Có | Mọi property, giá trị cho chạy trên máy; bí mật chỉ ghi `${POSTGRES_PASSWORD}`, `${AUTH_JWT_PRIVATE_KEY}`... |
| 2. Ngoài image | `../docker/config/<service>.properties`, mount thành `/app/config/application.properties` | Có | Chỉ khi chạy trong Docker: `server.address=0.0.0.0`, host `postgres`, `http://auth:8081`... |
| 3. Ngoài cùng | `../.env` | **Không** | Bí mật: mật khẩu DB, cặp khoá JWT |

Trước lần chạy đầu chỉ cần tạo `../.env` (mục "Docker" trong [../README.md](../README.md), có lệnh sinh khoá JWT).
Service chạy trên máy (IntelliJ, `./mvnw spring-boot:run`) tự đọc `../.env` qua `spring.config.import`, dù thư mục làm
việc là `backend/`, module hay thư mục gốc; trong Docker, compose truyền các giá trị đó thành biến môi trường.

Ý nghĩa từng property có comment ngay trong `application.properties`; riêng `auth.*` xem thêm mục 8 của
[fd-auth-service/README.md](fd-auth-service/README.md).

## Chạy gateway, auth, order, restaurant và notification

1. PostgreSQL ở `localhost:5432` và Kafka ở `localhost:9094`: ở thư mục gốc `food-delivery` chạy
   `docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d postgres db-init kafka` (cách 2 trong
   [../HowToStart.md](../HowToStart.md)). `db-init` tạo database còn thiếu (`FD_auth_db`, `FD_order_db`,
   `FD_restaurant_db`, `FD_notification_db`); bảng do Flyway tạo khi service khởi động.

2. Khởi động, mỗi lệnh một terminal. Thứ tự không bắt buộc: gateway chỉ tải public key của auth ở request đầu tiên.

   ```bash
   ./mvnw spring-boot:run -pl fd-auth-service       # 8081
   ./mvnw spring-boot:run -pl fd-order-service      # 8083
   ./mvnw spring-boot:run -pl fd-restaurant-service # 8082
   ./mvnw spring-boot:run -pl fd-notification-service # 8086
   ./mvnw spring-boot:run -pl fd-gateway-service    # 8080
   ```

3. Thử bằng Postman: mỗi API có một file cURL trong `postman/<service>/`, copy toàn bộ rồi dán vào thanh URL của
   Postman (xem `postman/README.md`).

```
Client ──> gateway :8080 ── /auth/**  (login, register: RateLimit theo IP) ──> auth :8081
                         ├─ /order/** (JwtAuth: kiểm tra token, gắn X-User-Id, X-User-Role) ──> order :8083
                         ├─ /restaurant/** (JwtAuth như order; role từng API do service kiểm tra) ──> restaurant :8082
                         └─ /notification/** (JwtAuth như restaurant) ──> notification :8086
```

Mỗi response có header `X-Request-Id`; mọi dòng log của request đó, ở mọi service, có cùng ID trong `[...]` sau tên
service (gateway ghi `requestId=` trong dòng log của nó). Khi client báo lỗi, tìm ID này trong log là thấy cả chuỗi xử
lý.

Chi tiết từng bước và kết quả kiểm thử: [`docs/gateway-grpc-checklist.md`](docs/gateway-grpc-checklist.md) (nhật ký
giai đoạn trước; gRPC `GetUser` trong đó đã bị xoá). Việc còn lại để gRPC sau này đồng nhất:
[`docs/grpc-hardening-checklist.md`](docs/grpc-hardening-checklist.md).

## Service Ports

Client (frontend, Postman) chỉ gọi qua API Gateway `8080`; gateway chuyển `/auth/**` sang auth-service,
`/order/**`, `/restaurant/**` và `/notification/**` (sau khi kiểm tra token) sang order-service, restaurant-service và
notification-service. Các port còn lại là nội bộ, không được mở ra ngoài: service
phía sau tin header `X-User-Id` do gateway gắn.

Vì vậy chỉ gateway nghe trên mọi địa chỉ. Các service khác chỉ nghe trên `127.0.0.1` (`server.address`; gRPC server
sau này cũng vậy, `spring.grpc.server.address`): máy khác trong LAN gọi thẳng `<IP>:8081` bị từ chối kết nối, còn
gateway, các service và Postman trên **cùng máy** vẫn gọi được.

Trong Docker (`../docker-compose.yml`), các service nghe `0.0.0.0` (`../docker/config/`) để container khác gọi được,
nhưng **không** port nào của backend được publish: trình duyệt chỉ vào nginx ở `http://localhost:8000`, nginx chuyển
`/api/**` sang gateway. Bảng dưới là port khi chạy trên máy; trong Docker chỉ gọi được từ container khác.

| Service | Port | Health check |
|---|---:|---|
| API Gateway | `8080` | `GET http://localhost:8080/gateway/health` |
| Auth Service | `8081` | `GET http://localhost:8081/auth/.well-known/jwks.json` |
| Restaurant Service | `8082` | `GET http://localhost:8082/restaurant/health` |
| Order Service | `8083` | `GET http://localhost:8083/order/health` |
| Delivery Service | `8084` | `GET http://localhost:8084/delivery/health` |
| Chat Service | `8085` | `GET http://localhost:8085/chat/health` |
| Notification Service | `8086` | `GET http://localhost:8086/notification/health` |

Service nói chuyện với nhau qua gRPC (cần câu trả lời ngay) hoặc sự kiện Kafka (báo việc đã xảy ra, quy ước trong
[docs/kafka-conventions.md](docs/kafka-conventions.md)); không có API HTTP nội bộ.

Hiện chưa có API gRPC nào. Hợp đồng (file `.proto`) sẽ nằm trong `fd-grpc-api/src/main/proto/<service>/v1/`, phần hỗ
trợ dùng chung (lỗi, log, header caller) đã có sẵn trong `fd-grpc-api`.