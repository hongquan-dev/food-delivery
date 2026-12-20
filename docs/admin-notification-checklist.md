# Checklist: Thông báo cho admin khi chủ quán gửi duyệt quán (Kafka + WebSocket)

Phạm vi: `docker-compose*.yml`, `docker/`, `libs/common-id-lib`, module mới `backend/fd-event-api`,
`fd-restaurant-service`, service mới `fd-notification-service`, `fd-gateway-service`, `frontend` (proxy, trang thông
báo của admin), hướng dẫn chạy (`README.md`, `HowToStart.md`, `backend/README.md`, `backend/.run/`).

Mục tiêu cuối: tính năng chạy được theo **cả hai cách** ở bảng "Hai cách chạy" bên dưới, nghiệm thu ở bước 13 và 14.

Cách dùng file này:

- Làm **lần lượt từng bước**. Mỗi bước có danh sách việc và mục **Kiểm tra**; chỉ tick "Đạt" khi kiểm tra xong.
- Mỗi bước để code ở trạng thái build và test pass, nên commit được ngay. Người kiểm tra tự commit sau khi bước đạt,
  dùng dòng **Commit gợi ý** nếu muốn.
- `[Dx]` tham chiếu tới bảng quyết định ở bước 0. Đổi một quyết định thì sửa bảng trước, rồi mới sửa code.
- Quy tắc của từng phần vẫn áp dụng đầy đủ: `backend/CLAUDE.md` (API flow, test, comment, ba lớp cấu hình,
  migration, cURL), `libs/CLAUDE.md`, `frontend/CLAUDE.md` (`ui-guide.md`, lệnh kiểm tra), `CLAUDE.md` gốc (Docker,
  proxy Vite và nginx đi cùng nhau).

Luồng sau khi xong:

```
FE chủ quán ── POST /restaurant/restaurants hoặc /restaurants/me/resubmit ──► gateway (JwtAuth) ──► restaurant :8082
   1 transaction: restaurants + restaurant_reviews + outbox_events ──► 201 / 200

OutboxRelay (@Scheduled, ~500ms) ── Kafka protocol ──► topic restaurant.events.v1 (key = restaurantId)
   Kafka ack ──► outbox_events.published_at = now

notification :8086, consumer group fd-notification-service
   1 transaction: processed_events (chống trùng) + notifications (role ADMIN, type + data) ──► commit offset
   sau commit ──► WebSocket NOTIFICATION_CREATED tới các admin đang mở trang

FE admin: GET /notification/notifications (nguồn sự thật) + WebSocket /notification/ws (báo nhanh)
   onmessage ──► setQueryData ──► chuông, danh sách, toast cập nhật, không tải lại trang
```

Hai cách chạy sau khi xong [D21] (hướng dẫn cho người dùng nằm ở `HowToStart.md` và `README.md`):

| | Cách 1: Toàn bộ Docker | Cách 2: Code trên máy |
|---|---|---|
| Lệnh Docker | `docker compose up -d --build` | `docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d postgres db-init kafka` |
| Trong Docker | postgres, db-init, kafka, auth, restaurant, order, notification, gateway, frontend | postgres, db-init, kafka |
| Trên máy | Không gì cả | 5 service backend (IntelliJ `backend/.run/` hoặc `./mvnw`), `npm run dev` |
| Mở app | `http://localhost:8000` | `http://localhost:5173` |
| Service tới Kafka | `kafka:9092` (lớp 2) | `localhost:9094` (lớp 1, cổng do file dev mở) |
| Gateway tới notification | `http://notification:8086`, `ws://notification:8086` (lớp 2) | `http://localhost:8086`, `ws://localhost:8086` (lớp 1) |
| Origin WebSocket hợp lệ | `http://localhost:${FRONTEND_PORT:8000}` (lớp 2) | `http://localhost:5173` (lớp 1) |
| Proxy `/api` + WebSocket | nginx (`frontend/nginx.conf`) | Vite (`frontend/vite.config.ts`, `ws: true`) |

Postgres và Kafka là **cùng container, cùng volume** ở hai cách; chỉ khác file dev mở cổng `5432`, `9094` ra máy. Vì
vậy dữ liệu và topic dùng chung, và thiếu database thì `db-init` tạo bù ở cả hai cách [D20].

---

## 0. Quyết định đã chốt

- [x] **D1** Service gọi nhau đồng bộ (cần câu trả lời) qua gRPC; phát sự kiện bất đồng bộ (báo "đã xảy ra") qua
      Kafka. Sửa quy tắc "chỉ gRPC" ở `backend/CLAUDE.md`, `backend/ARCHITECTURE.md`
- [x] **D2** Transactional outbox: sự kiện ghi vào bảng `outbox_events` của restaurant trong cùng transaction với
      dữ liệu quán. Request của chủ quán không gọi Kafka: Kafka chết vẫn tạo quán được
- [x] **D3** `OutboxRelay` chạy bằng `@Scheduled(fixedDelay)` trong restaurant-service: mỗi ~500ms lấy tối đa 50 dòng
      `published_at IS NULL` theo thứ tự `id`, gửi, chờ ack rồi đánh dấu; lỗi thì ghi `attempts`, `last_error` và dừng
      lô (giữ thứ tự). Chỉ một relay chạy tại một thời điểm nhờ `pg_try_advisory_xact_lock`. Dòng đã gửi quá 7 ngày
      bị xoá bằng job định kỳ
- [x] **D4** Topic `restaurant.events.v1`: 3 partition, replication 1 khi chạy local, giữ 7 ngày, key = `restaurantId`.
      Tắt tự tạo topic; restaurant khai báo topic bằng bean `NewTopic` (bên sở hữu topic khai báo)
- [x] **D5** Sự kiện `RestaurantSubmittedForReview`, JSON, envelope `eventId` (UUID), `eventType`, `eventVersion`,
      `occurredAt` (`Instant` UTC), `producer`, `data`. `data.fromStatus`: `null` = tạo lần đầu, `REJECTED` = gửi
      lại; `data.previousReviewNote`: lý do từ chối lần trước (chỉ khi gửi lại). Header `event-type`, `x-request-id`.
      Gửi bằng `StringSerializer` (không dùng header `__TypeId__` của Spring)
- [x] **D6** Hợp đồng sự kiện ở module dùng chung mới `backend/fd-event-api` (như `fd-grpc-api` cho gRPC). Chỉ thêm
      field, consumer bỏ qua field lạ; đổi phá vỡ tương thích thì tăng `eventVersion` hoặc topic `.v2`
- [x] **D7** Service mới `fd-notification-service`, port **8086**, database `FD_notification_db`, dùng `common-lib`,
      `spring-kafka`, `spring-boot-starter-websocket`. Giai đoạn đầu chạy **một instance**
- [x] **D8** Consumer group `fd-notification-service`, `auto-offset-reset=earliest`, ack theo record **sau** khi commit
      DB. Chống trùng bằng bảng `processed_events(event_id)`. Lỗi tạm thời (DB, mạng) thử lại có backoff, không đẩy
      DLT; payload sai đẩy ngay sang `restaurant.events.v1.notification.DLT`
- [x] **D9** Thông báo gửi theo role: một dòng `notifications` với `recipient_role = ADMIN` (cột `recipient_user_id`
      có sẵn cho thông báo gửi riêng một người sau này). Trạng thái đọc **riêng từng admin**: bảng `notification_reads`
- [x] **D10** Backend chỉ lưu `type` + `data` (JSONB), không lưu câu chữ; frontend dựng câu chữ theo `type`. Loại
      thông báo lúc này: `RESTAURANT_SUBMITTED`, `RESTAURANT_RESUBMITTED`
- [x] **D11** REST `/notification/notifications`, `<roles>ADMIN</roles>`: danh sách 20 cái mới nhất, "Xem thêm" bằng
      cursor `before=<id>` (ID của `IdUtils` sắp theo thời gian tạo), lọc `unreadOnly`; số chưa đọc; chi tiết; đánh
      dấu đọc / chưa đọc / đọc hết. Thông báo không thuộc người gọi -> 404 `NOTIFICATION_NOT_FOUND` (không lộ là có)
- [x] **D12** Danh sách xếp theo lúc notification-service nhận sự kiện (`id` giảm dần); thời điểm chủ quán gửi duyệt
      nằm trong `data` để hiển thị
- [x] **D13** WebSocket thuần (không STOMP) tại `/notification/ws`, chỉ server gửi xuống: `NOTIFICATION_CREATED`,
      `READ_STATE_CHANGED` (đồng bộ trạng thái đọc giữa các tab của cùng admin). Mọi thao tác đi REST. Kết nối hoặc
      kết nối lại thì frontend tải lại qua REST
- [x] **D14** Handshake đi qua gateway với `JwtAuth` (cookie `access_token`), chỉ role trong
      `notification.ws.allowed-roles` (lúc này `ADMIN`) được mở; kiểm tra `Origin` theo danh sách như
      `auth.allowed-origins`. Ping mỗi 25 giây; đóng với code `4001` sau 15 phút (bằng thời hạn access token); tối đa
      5 kết nối mỗi user (quá thì đóng kết nối cũ nhất với code `1008`)
- [x] **D15** Chỉ đẩy WebSocket **sau commit**; đẩy lỗi không ảnh hưởng việc xử lý Kafka
- [x] **D16** Thông báo cũ hơn 90 ngày (cấu hình được) bị xoá bằng job định kỳ, cùng trạng thái đọc và
      `processed_events` cùng tuổi
- [x] **D17** `EntityType.NOTIFICATION` (mã 8) ở `common-id-lib` cho ID của thông báo
- [x] **D18** Kiểm thử: unit test bằng mock theo `backend/CLAUDE.md` (không Kafka, DB thật); phần ghép nối kiểm bằng
      checklist end-to-end với `docker compose` (bước 13). Không dùng Testcontainers
- [x] **D19** Frontend: mock (`VITE_USE_MOCK=true`) đổi theo đúng hình dạng API thật và chỉ còn hai loại thông báo
      của D10 (các loại giả khác như tài xế, khiếu nại thêm lại khi backend có); chế độ mock không mở WebSocket mà
      hỏi lại định kỳ như hiện nay
- [x] **D20** Database do container chạy một lần `db-init` tạo (image `postgres:18`, có sẵn `psql`): chạy sau khi
      postgres (healthy), với **mỗi** database trong `docker/postgres/create-databases.sql` thì kiểm tra trong
      `pg_database`, thiếu mới `CREATE DATABASE` (`SELECT ... WHERE NOT EXISTS ... \gexec`), rồi thoát với mã 0.
      Lý do: thư mục `docker-entrypoint-initdb.d` của image postgres chỉ chạy khi volume **trống**, máy đã có dữ liệu
      không bao giờ chạy lại nó. Flyway chỉ tạo bảng bên trong database đã có, nên database phải có trước khi service
      khởi động: auth, restaurant, order, notification `depends_on: db-init` với
      `condition: service_completed_successfully`. Script là nguồn duy nhất danh sách database (bỏ thư mục
      `docker/postgres/init`)
- [x] **D21** Chạy được theo hai cách như bảng ở đầu file. Mỗi property có địa chỉ, host, origin thì có giá trị chạy trên
      máy ở lớp 1 và giá trị Docker ở lớp 2 (`docker/config/`). Cùng lúc chỉ một notification-service chạy [D7]: ở cách
      2 phải dừng các container backend của cách 1 (`docker compose stop auth restaurant order notification gateway
      frontend`), nếu không hai consumer chia nhau partition và admin mở socket ở bên này không nhận thông báo do bên
      kia đọc

---

## Bước 1. Quy ước và tài liệu (chưa có code)

- [x] `backend/CLAUDE.md`: mục "gRPC giữa các service" đổi thành giao tiếp giữa service gồm hai đường [D1]; câu "Service
      gọi nhau chỉ qua gRPC" ở mục cURL sửa theo; thêm trỏ tới `docs/kafka-conventions.md`
- [x] `backend/ARCHITECTURE.md`: mục 2 (quy tắc phụ thuộc), mục 4 (thêm luồng "Sự kiện giữa service"), mục 7 (hợp đồng
      topic, envelope, header), mục 8 (việc thường gặp: "Phát / nhận sự kiện")
- [x] `backend/docs/kafka-conventions.md` (mới): đặt tên topic `<domain>.events.v<n>`, key, envelope, header, quy tắc
      tiến hoá hợp đồng [D5][D6], outbox và relay [D2][D3], consumer chống trùng, ack, phân loại lỗi, DLT [D8], cấu
      hình producer/consumer mặc định, cách viết test
- [x] `CLAUDE.md` gốc: thư mục `docs/` (kế hoạch, checklist dùng chung nhiều phần); Kafka trong danh sách Docker
      (không publish trong `docker-compose.yml`); database mới thêm vào `docker/postgres/create-databases.sql` [D20];
      thay đổi Docker hay cấu hình phải chạy được cả hai cách, cập nhật `HowToStart.md` cùng lúc [D21]

- [x] Các câu "service gọi nhau chỉ qua gRPC" còn lại: `backend/README.md` (cuối mục "Service Ports"),
      `backend/postman/README.md` (đoạn URL), `backend/docs/grpc-conventions.md` (bảng "Không làm"). Checklist cũ trong
      `backend/docs/` là nhật ký, giữ nguyên

**Kiểm tra:** đọc lại các file trên, không còn câu nào nói "chỉ gRPC" mâu thuẫn với [D1] (`grep -rn "chỉ qua gRPC"
backend --include=*.md` chỉ còn trong checklist cũ); ví dụ trong `kafka-conventions.md` khớp bảng quyết định;
`./mvnw test -pl backend/common-lib` pass (`ArchitectureDocTest` đọc `ARCHITECTURE.md`).
- [x] Đạt

Commit gợi ý: `docs: allow Kafka events between services and add Kafka conventions`

---

## Bước 2. Kafka và database mới trong Docker

- [x] `docker-compose.yml`: service `kafka` (`apache/kafka`, ghi tag 4.x cụ thể, không dùng `latest`),
      `container_name: fd-kafka`, KRaft một node (vừa broker vừa controller), listener trong mạng Docker `kafka:9092`,
      listener cho máy `localhost:9094`, controller `9093`; `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`; replication của
      topic nội bộ = 1; `KAFKA_LOG_DIRS` trỏ vào volume `kafka-data`; healthcheck bằng
      `kafka-broker-api-versions.sh`; **không** có `ports`
  - [x] `PATH` của container thêm `/opt/kafka/bin`, để lệnh trong tài liệu là `docker exec fd-kafka kafka-topics.sh ...`:
        Git Bash đổi tham số `/opt/kafka/bin/...` thành đường dẫn Windows nên lệnh đầy đủ đường dẫn chạy lỗi
  - [x] Advertised listener là đúng địa chỉ client dùng: `INTERNAL://kafka:9092` cho container,
        `HOST://localhost:9094` cho service chạy trên máy (client hỏi broker rồi nối tới địa chỉ broker trả về; sai
        thì nối được lần đầu rồi treo)
- [x] `docker-compose.dev.yml`: publish `127.0.0.1:9094:9094` cho service chạy trên máy; sửa comment đầu file (giờ là
      postgres, db-init, kafka); Kafka UI `kafbat/kafka-ui` (tuỳ chọn, `profiles: [tools]` nên chỉ chạy khi gọi tên,
      `127.0.0.1:8090`)
- [x] Tạo database bằng `db-init` [D20]:
  - [x] `docker/postgres/create-databases.sql` (chuyển từ `docker/postgres/init/01-create-databases.sql`): mỗi database
        một câu `SELECT 'CREATE DATABASE "FD_x_db"' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname =
        'FD_x_db')\gexec`, gồm `FD_auth_db`, `FD_order_db`, `FD_restaurant_db`, `FD_notification_db`
  - [x] Service `db-init` trong `docker-compose.yml`: `image: postgres:18`, `container_name: fd-db-init`,
        `restart: "no"`, `PGHOST`, `PGUSER`, `PGPASSWORD` (từ `POSTGRES_PASSWORD`), `PGDATABASE=postgres`, chạy
        `psql -v ON_ERROR_STOP=1 -f /sql/create-databases.sql`, mount file chỉ đọc, `depends_on: postgres` (healthy)
  - [x] `postgres`: bỏ mount `docker-entrypoint-initdb.d`, sửa comment; healthcheck `pg_isready -h 127.0.0.1` (qua
        TCP: lần chạy đầu image dựng database bằng một server tạm chỉ nghe socket, chưa nhận client, không được báo
        healthy sớm để `db-init` nối vào)
  - [x] `auth`, `restaurant`, `order`: thêm `depends_on: db-init: { condition: service_completed_successfully }`
        (giữ postgres healthy)
- [x] `HowToStart.md`: bảng mục 0 (Kafka, db-init, cổng `9094`), lệnh của cách 2 thành `up -d postgres db-init kafka`
      (mục 3.1, 4.6, bảng mục 5), mục 2.2 (`docker compose ps -a` thấy `fd-db-init` `Exited (0)`), mục 2.5 (sơ đồ có
      Kafka, database do `db-init` tạo), mục 4.4 (chạy không có file dev thì kafka cũng đóng cổng `9094`), mục 5 (lệnh
      xem topic và consumer group, tên service), mục 6 (lỗi: service trên máy không nối được `localhost:9094`; `db-init`
      không `Exited (0)` thì xem `docker compose logs db-init`)
- [x] README gốc: sơ đồ hai cách chạy, mục Docker, mục "Code trên máy", câu "ba database" ở mục lệnh Docker
- [x] Chỗ khác còn nhắc `docker/postgres/init`: `backend/README.md` (mục chạy service), `backend/ARCHITECTURE.md` mục 5,
      comment datasource trong `application.properties` của order và restaurant; `CLAUDE.md` gốc ghi tên
      `create-databases.sql`
- [x] Không có bí mật mới (Kafka local không có mật khẩu), `.env.example` giữ nguyên

**Kiểm tra cách 2** (chỉ hạ tầng trong Docker):
- [x] `docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d postgres db-init kafka`: `docker compose ps
      -a` báo `fd-postgres`, `fd-kafka` (healthy), `fd-db-init` `Exited (0)`; `docker port fd-postgres` và
      `docker port fd-kafka` có `127.0.0.1:5432`, `127.0.0.1:9094`
- [x] Trên máy đang có volume postgres cũ: `docker exec fd-postgres psql -U postgres -c '\l'` có `FD_notification_db`,
      ba database cũ còn nguyên dữ liệu
- [x] Chạy lại lệnh trên lần nữa: `db-init` vẫn `Exited (0)` (không lỗi "already exists"), log không có dòng
      `CREATE DATABASE` mới
- [x] Script vẫn chạy khi file có đuôi dòng CRLF (Git trên Windows checkout ra như vậy)
- [x] `docker exec fd-postgres psql -U postgres -c 'DROP DATABASE "FD_notification_db"'`, chạy lại lệnh: database
      được tạo lại
- [x] `docker exec fd-kafka kafka-topics.sh --bootstrap-server localhost:9092 --list` chạy được (chưa
      có topic nào của mình)
- [x] Lệnh Kafka trong `HowToStart.md` mục 5 chạy được ở cả Git Bash và PowerShell
- [x] Từ máy, cổng `9094` mở (PowerShell `Test-NetConnection localhost -Port 9094` báo `TcpTestSucceeded : True`).
      Advertised listener được kiểm thật ở bước 6, khi restaurant chạy trên máy gửi được message
- [x] Kafka UI (tuỳ chọn): lệnh trong `HowToStart.md` mục 3.1, `http://localhost:8090` thấy cluster `local` ONLINE
- [x] Bốn service cũ chạy trên máy như trước, `npm run dev` đăng nhập được

**Kiểm tra cách 1** (toàn bộ Docker):
- [x] `docker compose up -d --build`: mọi container (healthy), `fd-db-init` `Exited (0)`; auth, restaurant, order chỉ
      khởi động sau `db-init`
- [x] `docker port fd-kafka` và `docker port fd-postgres` rỗng; chỉ `fd-frontend` có cổng
- [x] `docker compose down -v` rồi `docker compose up -d --build` (volume trống): bốn database được tạo, các service
      (healthy), `http://localhost:8000` đăng nhập được
- [x] Đạt

Commit gợi ý: `build: add Kafka (KRaft) and a db-init container that creates missing databases`

---

## Bước 3. `EntityType.NOTIFICATION` trong `libs`

- [x] `common-id-lib`: `NOTIFICATION(8, "Notification", "Thông báo")` [D17]; cập nhật test có kiểm tra danh sách mã
- [x] `libs/ARCHITECTURE.md` nếu có liệt kê các loại

**Kiểm tra:** `./mvnw clean install` ở gốc pass (libs rồi backend).
- [x] Đạt

Commit gợi ý: `feat(libs): add NOTIFICATION entity type`

---

## Bước 4. Module hợp đồng sự kiện `backend/fd-event-api`

- [x] Module jar mới, thêm vào `<modules>` và `dependencyManagement` của `backend/pom.xml`; Jackson là `optional` (service
      đã có qua Spring Boot), giống cách `fd-grpc-api` khai báo
- [x] Package `com.fooddelivery.event`:
  - [x] `Topics`: `RESTAURANT_EVENTS = "restaurant.events.v1"`
  - [x] `EventHeaders`: `event-type`, `x-request-id`
  - [x] `EventEnvelope<T>` (record) [D5]
  - [x] `restaurant.RestaurantSubmittedForReview` (record, kèm hằng số tên và version của sự kiện; factory `created`,
        `resubmitted` cho bước 5)
  - [x] `EventJson`: envelope <-> chuỗi JSON, bỏ qua field lạ; `read(json, expectedEventType, dataType)`: JSON hỏng,
        thiếu field bắt buộc hoặc sai `eventType` -> `InvalidEventException`
  - [x] `Topics.deadLetter(topic, consumer)` -> `<topic>.<consumer>.DLT` (bước 8 dùng)
  - [x] `InvalidEventException`: Javadoc nói rõ consumer coi nó là lỗi không thử lại [D8]
- [x] Test `EventJsonTest`: ghi rồi đọc lại ra cùng giá trị; field mới không làm lỗi; `occurredAt` dạng ISO UTC; JSON
      hỏng / thiếu `eventId` -> `InvalidEventException`
- [x] `backend/ARCHITECTURE.md`: module (mục 2), class (mục 3)

**Kiểm tra:** `./mvnw clean install` ở gốc pass, `ArchitectureDocTest` pass.
- [x] Đạt

Commit gợi ý: `feat(event-api): add shared module for Kafka event contracts`

---

## Bước 5. Restaurant ghi sự kiện vào outbox

- [x] `pom.xml` của restaurant: `fd-event-api` (Kafka thêm ở bước 6)
- [x] Migration `V3__create_outbox_events.sql`: `id` identity (thứ tự gửi), `event_id` UUID unique, `aggregate_id`,
      `event_type`, `topic`, `message_key`, `payload` JSONB, `headers` JSONB, `created_at`, `published_at` (null =
      chưa gửi), `attempts`, `last_error`; index một phần `WHERE published_at IS NULL`
- [x] Entity `OutboxEvent`, `OutboxEventRepository`
- [x] `RestaurantEventWriter`: dựng `RestaurantSubmittedForReview` từ quán, ghi một dòng outbox; `x-request-id` lấy từ
      `ThreadContext`
- [x] `RestaurantService.create`: ghi sự kiện `fromStatus = null` trong cùng transaction
- [x] `RestaurantService.resubmit`: đọc `reviewNote` **trước khi** xoá, ghi sự kiện `fromStatus = REJECTED`,
      `previousReviewNote` = lý do cũ
- [x] Test: `RestaurantServiceTest` (tạo quán và gửi lại đều ghi đúng sự kiện; 409 / 404 thì không ghi gì),
      `RestaurantEventWriterTest` (nội dung envelope, header, key)
- [x] `backend/ARCHITECTURE.md` (class, bảng của `FD_restaurant_db`)

**Kiểm tra** (restaurant chạy từ IDE, postgres trong Docker):
- [x] `./mvnw test -pl backend/fd-restaurant-service` pass
- [x] Service khởi động: Flyway chạy V3, `validate` pass
- [x] Tạo quán bằng cURL: có một dòng `outbox_events`, `published_at` null, `payload` đúng thông tin quán, `fromStatus`
      null
- [x] Gửi lại sau khi bị từ chối: dòng mới có `fromStatus = REJECTED` và đúng lý do cũ
- [x] Tạo quán lần hai (409): không có dòng outbox mới
- [x] Đạt

Commit gợi ý: `feat(restaurant): write restaurant submission events to a transactional outbox`

---

## Bước 6. Restaurant gửi outbox lên Kafka

- [x] `pom.xml`: `spring-boot-starter-kafka` (Boot 4: `spring-kafka` + auto-config), loại Logback
- [x] Cấu hình lớp 1: `spring.kafka.bootstrap-servers=localhost:9094`, key/value `StringSerializer`, `acks=all`,
      `enable.idempotence=true`, giới hạn thời gian khi Kafka tắt (`max.block.ms`, `delivery.timeout.ms`, admin
      `operation-timeout`, `close-timeout`); lớp 2 (`docker/config/restaurant.properties`): `kafka:9092`
- [x] `OutboxProperties` (`restaurant.outbox.*`: chu kỳ quét, kích thước lô, thời gian chờ ack, thời gian giữ dòng
      đã gửi, lịch dọn); kiểm tra giá trị lúc startup
- [x] `KafkaTopicConfig`: `NewTopic` cho `restaurant.events.v1` [D4]
- [x] `SchedulingConfig` (`@EnableScheduling`)
- [x] `OutboxRelay` [D3]: advisory lock, lấy lô, gửi `ProducerRecord` (key, header), chờ ack có timeout, đánh dấu; lỗi
      thì ghi `attempts`, `last_error` (kèm nguyên nhân gốc) và dừng lô; xin `KafkaAdmin` tạo topic trước lần gửi đầu
      nếu Kafka tắt lúc khởi động; job dọn dòng đã gửi
- [x] `docker-compose.yml`: restaurant **không** phụ thuộc Kafka để khởi động
- [x] Test: `OutboxRelayTest` (mock `KafkaTemplate`: gửi được thì đánh dấu; lỗi thì giữ nguyên và không gửi dòng sau;
      không lấy được lock thì không làm gì; dọn đúng dòng quá hạn), `OutboxPropertiesTest`, `OutboxEventTest`
- [x] `backend/ARCHITECTURE.md`, README (property mới nếu cần nói)

**Kiểm tra** (postgres + Kafka trong Docker, restaurant từ IDE):
- [x] `./mvnw test -pl backend/fd-restaurant-service` pass
- [x] Khởi động restaurant: topic được tạo, `kafka-topics.sh --describe --topic restaurant.events.v1` có 3 partition
- [x] Tạo quán: trong khoảng 1 giây `published_at` có giá trị
- [x] `kafka-console-consumer.sh --topic restaurant.events.v1 --from-beginning --property print.key=true
      --property print.headers=true` thấy message: key = ID quán, header `event-type`, `x-request-id`, value JSON
      đúng [D5]
- [x] Tắt Kafka, tạo quán: vẫn 201; dòng outbox chưa gửi, `attempts` tăng. Bật Kafka: dòng được gửi, thứ tự giữ
      nguyên
- [x] Restaurant khởi động được khi Kafka đang tắt
- [x] Cách 1: dừng restaurant trên máy, `docker compose up -d --build`, tạo quán qua `http://localhost:8000`: message
      mới có trong topic (restaurant trong container gửi qua `kafka:9092`)
- [x] Đạt

Commit gợi ý: `feat(restaurant): publish outbox events to Kafka`

---

## Bước 7. Khung `fd-notification-service`

- [x] Module mới, thêm vào `backend/pom.xml`; dependency: `common-lib`, `fd-event-api`, `spring-boot-starter-kafka`,
      `spring-boot-starter-websocket` (hai starter loại Logback), `spring-boot-maven-plugin`
- [x] `application.properties` (lớp 1, theo mẫu restaurant): port 8086, `server.address=127.0.0.1`, tên
      `service-notification`, `spring.config.import`, datasource `FD_notification_db`, Flyway, `validate`,
      `open-in-view=false`, API flow, `spring.kafka.bootstrap-servers=localhost:9094`
- [x] `NotificationApplication`, `NotificationController` với `GET /notification/health`, `api-routes.xml`
- [x] Migration `V1__create_notifications.sql`:
  - [x] `notifications`: `id` (IdUtils), `type`, `recipient_role`, `recipient_user_id`, `data` JSONB, `source_event_id`,
        `created_at`; `CHECK` đúng một trong hai người nhận, `CHECK` `type`; index theo người nhận + `id` giảm dần
  - [x] `notification_reads`: khoá `(notification_id, user_id)`, `read_at`, khoá ngoại `ON DELETE CASCADE`
  - [x] `processed_events`: `event_id` khoá chính, `processed_at`
- [x] Entity `Notification`, `NotificationRead`, `ProcessedEvent`, enum `NotificationType`; repository
- [x] `ClockConfig`, `SchedulingConfig`
- [x] Docker: `backend/Dockerfile` (thêm module vào `-pl` và comment danh sách `SERVICE`), service `notification` trong
      compose (`environment: *database-env`; `depends_on` postgres healthy, `db-init` completed, kafka healthy;
      healthcheck `curl /notification/health`),
      `docker/config/notification.properties` (`server.address=0.0.0.0`, datasource `postgres:5432`, `kafka:9092`)
- [x] Chạy trên máy: `backend/.run/NotificationApplication.run.xml` (theo mẫu `RestaurantApplication.run.xml`)
- [x] `postman/fd-notification-service/GET_notification_health.txt`, `postman/README.md`
- [x] `backend/README.md` bảng "Service Ports" (`8086`, health check); `backend/ARCHITECTURE.md` (module, port,
      database)
- [x] `HowToStart.md`: mục 0 (5 service, cổng `8080`–`8083`, `8086`), 2.2 (`fd-notification`), 2.5 (sơ đồ), 3.3 (lệnh
      `./mvnw spring-boot:run -pl backend/fd-notification-service`, run configuration `NotificationApplication`, `curl`
      health), 4.4 ("5 image backend"), 4.6 và bảng mục 5 (tên service `notification`); README gốc (sơ đồ, danh sách
      lệnh chạy)

**Kiểm tra:**
- [x] `./mvnw clean install` ở gốc pass
- [x] Cách 2: chạy `NotificationApplication` trong IntelliJ và bằng `./mvnw spring-boot:run -pl
      backend/fd-notification-service`: Flyway chạy V1, `validate` pass; `curl http://localhost:8086/notification/health`
      -> 200
- [x] Cách 1: `docker compose up -d --build`: `fd-notification` (healthy), không có cổng trên máy
- [x] Đạt

Commit gợi ý: `feat(notification): add notification service skeleton with its database`

---

## Bước 8. Nhận sự kiện từ Kafka

- [x] Cấu hình consumer: group `fd-notification-service`, `auto-offset-reset=earliest`, `StringDeserializer`,
      `ack-mode=record`; lớp 1 `localhost:9094`, lớp 2 `kafka:9092`
- [x] `KafkaConsumerConfig` [D8]: `DefaultErrorHandler` với backoff tăng dần cho lỗi tạm thời (1s, 2s, ... tối đa
      30s, thử mãi); `InvalidEventException` không thử lại, đẩy sang `restaurant.events.v1.notification.DLT` (khai báo
      `NewTopic` cho DLT, giữ 30 ngày)
- [x] `RestaurantEventListener`: `@KafkaListener` topic `restaurant.events.v1`; đặt `x-request-id` vào `ThreadContext`;
      bỏ qua `event-type` không quan tâm; parse bằng `EventJson`; thiếu header `event-type`, JSON hỏng, sai kiểu body
      hay `eventVersion` lạ -> `InvalidEventException`
- [x] `NotificationService.createFromSubmission` (một transaction): chèn `processed_events` (đã có thì dừng); ánh xạ
      `fromStatus` -> `RESTAURANT_SUBMITTED` / `RESTAURANT_RESUBMITTED` [D10]; lưu thông báo `recipient_role = ADMIN`
      với `data` = thông tin quán; phát sự kiện nội bộ `NotificationCreated` (cho bước 10)
- [x] Test: `RestaurantEventListenerTest` (bỏ qua loại khác, JSON hỏng -> `InvalidEventException`, request ID),
      `NotificationServiceTest` (ánh xạ hai loại, sự kiện trùng không tạo thêm, nội dung `data`),
      `KafkaConsumerConfigTest` (lỗi hợp đồng vào DLT ngay, lỗi khác thử lại, dãy backoff, tên topic DLT)
- [x] `backend/ARCHITECTURE.md` (class, luồng sự kiện)

**Kiểm tra** (`docker compose up -d --build`):
- [x] `./mvnw test -pl backend/fd-notification-service` pass
- [x] Tạo quán: có một dòng `notifications` `RESTAURANT_SUBMITTED`, `recipient_role = ADMIN`; gửi lại sau khi bị từ
      chối: `RESTAURANT_RESUBMITTED` kèm lý do cũ trong `data`
- [x] `kafka-consumer-groups.sh --describe --group fd-notification-service`: lag = 0
- [x] Dừng `fd-notification`, tạo quán, bật lại: thông báo được tạo, không bị trùng
- [x] Đưa offset về đầu (`--reset-offsets --to-earliest --execute`, lúc service đang dừng) rồi bật lại: không có thông
      báo trùng
- [x] Gửi tay một message JSON hỏng bằng `kafka-console-producer.sh` (có hoặc không có header `event-type`): nằm
      trong topic DLT, consumer vẫn xử lý các message sau
- [x] Cùng một request ID có trong log của gateway, restaurant và notification
- [x] Đạt

Commit gợi ý: `feat(notification): consume restaurant submission events into admin notifications`

---

## Bước 9. REST API cho admin

- [x] `api-routes.xml` (`<roles>ADMIN</roles>`) [D11]:

  | API | Việc |
  |---|---|
  | `GET /notification/notifications?before=&size=&unreadOnly=` | Mới nhất trước, `size` mặc định 20 (1–50), trả `items` + `nextCursor` (`null` khi hết) |
  | `GET /notification/notifications/unread-count` | Số chưa đọc của người gọi |
  | `GET /notification/notifications/{id}` | Chi tiết; không thuộc người gọi -> 404 `NOTIFICATION_NOT_FOUND` |
  | `POST /notification/notifications/{id}/read` | Đánh dấu đã đọc, gọi lại không lỗi |
  | `POST /notification/notifications/{id}/unread` | Đánh dấu chưa đọc |
  | `POST /notification/notifications/read-all` | Đánh dấu đã đọc mọi thông báo người gọi thấy |

- [x] `NotificationValidator`: `size` 1–50, `before` số dương, `unreadOnly` đúng `true` / `false` (sai -> 400
      `INVALID_QUERY_PARAMETERS`, mỗi tham số sai một field lỗi); `{id}` số dương (sai -> 400 `INVALID_NOTIFICATION_ID`)
- [x] `NotificationService`: người gọi thấy thông báo có `recipient_role` = role của họ hoặc `recipient_user_id` = ID của
      họ; `readAt` là của chính người gọi [D9]; trạng thái đọc thật sự đổi thì phát sự kiện nội bộ
      `ReadStateChanged(userId)` (cho bước 10); `read` / `unread` trả thông báo sau khi đổi, `read-all` trả số chưa đọc
- [x] DTO: `NotificationDto` (`id`, `type`, `data` là object JSON, `createdAt`, `readAt` giờ UTC), `NotificationPage`,
      `UnreadCountDto`
- [x] `NotificationCleanupService` + `NotificationProperties` (`notification.retention=90d`,
      `notification.cleanup-cron`, `notification.cleanup-batch-size`) [D16]
- [x] Gateway: `services.notification.http-url` (lớp 1 `http://localhost:8086`, lớp 2 `http://notification:8086`),
      route `/notification/**` với `JwtAuth`, `/notification/health` vào `gateway.auth.public-paths`; `backend/README.md`
      (câu gateway chuyển path nào sang service nào)
- [x] Một file cURL cho mỗi API, `postman/README.md`
- [x] Test: `NotificationValidatorTest`, `NotificationServiceTest` (quyền xem, 404 với thông báo không thuộc mình, đọc
      hai lần, chưa đọc, đọc hết, `unreadOnly`, `nextCursor`), `NotificationCleanupServiceTest`,
      `NotificationPropertiesTest`, `NotificationDtoTest`, `NotificationControllerTest` (mỏng). Quyền xem nằm trong
      truy vấn JPQL nên kiểm bằng hai admin ở phần kiểm tra bên dưới
- [x] `backend/ARCHITECTURE.md`, mã lỗi mới vào mục 7

**Kiểm tra** (qua gateway `:8080` bằng cURL, hai tài khoản admin `admin01`, `admin02`, một tài khoản chủ quán):
- [x] `./mvnw clean install` ở gốc pass
- [x] Không cookie -> 401; cookie chủ quán -> 403 `ACCESS_DENIED`
- [x] `admin01` lấy danh sách thấy thông báo vừa tạo, `unread-count` đúng
- [x] `admin01` đánh dấu đã đọc: số chưa đọc của `admin01` giảm, của `admin02` giữ nguyên
- [x] Đánh dấu chưa đọc, đọc hết chạy đúng; `unreadOnly=true` chỉ trả chưa đọc
- [x] `size=2` rồi đi theo `nextCursor` tới hết: không thiếu, không lặp
- [x] `size=51` -> 400; ID không tồn tại -> 404 `NOTIFICATION_NOT_FOUND`
- [x] Đặt tạm `notification.retention` ngắn (vd. `1m`, kèm `notification.cleanup-cron=0 * * * * *`; trong Docker là
      biến `NOTIFICATION_RETENTION`, `NOTIFICATION_CLEANUPCRON`): thông báo cũ và trạng thái đọc của nó bị xoá
- [x] Đạt

Commit gợi ý: `feat(notification): add notification REST API for admins`

---

## Bước 10. WebSocket ở notification-service

- [x] `WebSocketProperties` (`notification.ws.*`): `allowed-origins` (lớp 1 `http://localhost:5173`; lớp 2
      `http://localhost:${FRONTEND_PORT:8000}`, giống `auth.allowed-origins`; compose truyền thêm `FRONTEND_PORT` cho
      notification), `allowed-roles=ADMIN`, `ping-interval=25s`, `max-lifetime=15m`,
      `max-sessions-per-user=5`, giới hạn thời gian gửi và bộ đệm (`send-time-limit=10s`, `send-buffer-size=512KB`)
      [D14]
- [x] `WebSocketConfig`: `/notification/ws`, Origin cho phép; thêm `/notification/ws` vào `api-flow.exclude-paths`
- [x] `UserHandshakeInterceptor`: đọc `X-User-Id`, `X-User-Role` vào session; thiếu -> 401, role không cho phép -> 403
- [x] `SessionRegistry`: session theo user và role; quá giới hạn thì đóng kết nối cũ nhất (`1008`)
- [x] `NotificationSocketHandler`: mở thì đăng ký (bọc `ConcurrentWebSocketSessionDecorator`); đóng thì gỡ; client
      gửi tin thì bỏ qua [D13]
- [x] `NotificationPusher` [D15]: `@TransactionalEventListener(AFTER_COMMIT)`; `NotificationCreated` -> các session
      đúng role / user; `ReadStateChanged` -> các session của user đó; gửi lỗi thì gỡ session, không ném lỗi ra ngoài
- [x] `SocketHeartbeat`: `@Scheduled` gửi ping; đóng với `4001` các kết nối quá `max-lifetime` (dùng `Clock`), ở lần
      chạy đầu tiên sau mốc đó (trễ tối đa một chu kỳ ping)
- [x] `SocketMessage`: `{"type":"NOTIFICATION_CREATED","notification":{...}}`, `{"type":"READ_STATE_CHANGED"}`
- [x] Test: interceptor (thiếu header, sai role, đúng), `SessionRegistryTest` (giới hạn, tìm theo role / user, gỡ),
      `NotificationPusherTest` (đúng người nhận, một session lỗi không chặn session khác), `SocketHeartbeatTest`
      (`Clock` cố định), `WebSocketPropertiesTest`, `NotificationSocketHandlerTest` (đăng ký, đóng cái cũ nhất, gỡ)
- [x] `backend/ARCHITECTURE.md` (class, luồng WebSocket, hợp đồng tin và close code)

**Kiểm tra** (gọi thẳng `:8086`, tự gắn header như gateway; công cụ `npx wscat`):
- [x] `./mvnw test -pl backend/fd-notification-service` pass
- [x] `wscat -c ws://localhost:8086/notification/ws -H "X-User-Id: <id admin>" -H "X-User-Role: ADMIN"
      -o http://localhost:5173 -P`: kết nối được, thấy ping mỗi ~25 giây
- [x] Tạo quán: wscat nhận `NOTIFICATION_CREATED` khoảng 1 giây sau
- [x] Đánh dấu đọc bằng REST với cùng user: kết nối nhận `READ_STATE_CHANGED`
- [x] Thiếu header -> 401; `X-User-Role: CUSTOMER` -> 403; Origin lạ -> 403
- [x] Mở 6 kết nối cùng user: kết nối đầu tiên bị đóng `1008`
- [x] Đặt tạm `max-lifetime=1m` (biến `NOTIFICATION_WS_MAXLIFETIME=1m`): kết nối bị đóng `4001` ở lần ping đầu tiên
      sau 1 phút
- [x] Đạt

Commit gợi ý: `feat(notification): push new notifications to admins over WebSocket`

---

## Bước 11. Route WebSocket ở gateway, proxy Vite và nginx

- [x] Gateway: `services.notification.ws-url=ws://localhost:8086` (lớp 2 `ws://notification:8086`); route
      `notification-ws-route` với `order=-1`, `Path=/notification/ws`, `JwtAuth`
- [x] `frontend/vite.config.ts`: `ws: true` cho proxy `/api`
- [x] `frontend/nginx.conf`: location `/api/notification/ws` cùng cách bỏ `/api`, `proxy_http_version 1.1`, header
      `Upgrade` / `Connection`, `proxy_read_timeout` lớn hơn chu kỳ ping; giữ khớp với Vite (`CLAUDE.md` gốc)
- [x] `backend/ARCHITECTURE.md` (route gateway), `frontend/ARCHITECTURE.md` (proxy)

**Kiểm tra:**
- [x] Qua gateway: `wscat -c ws://localhost:8080/notification/ws -H "Cookie: access_token=<token admin>"
      -o http://localhost:5173` kết nối được; không cookie -> 401; token hết hạn -> 401
- [x] `npm run dev`, đăng nhập admin, DevTools > Network > WS: `/api/notification/ws` trả `101 Switching Protocols`
- [x] `docker compose up -d --build`, `http://localhost:8000`: như trên
- [x] REST `/api/notification/notifications` qua Vite và nginx vẫn chạy
- [x] Đạt

Commit gợi ý: `feat(gateway): route notification WebSocket through the gateway, Vite and nginx`

---

## Bước 12. Frontend dùng API thật và WebSocket

- [ ] `features/admin/types.ts`: `AdminNotification` = `{ id, type, data, createdAt, readAt }`, kiểu `data` theo từng
      loại, `NotificationPage`
- [ ] `features/admin/notifications.ts`: dựng tiêu đề, tóm tắt, nội dung, bảng thông tin từ `type` + `data` [D10];
      loại lạ có câu mặc định
- [ ] `admin.api.ts`: các hàm thông báo gọi REST thật; `admin.mock.ts` và `mocks/data/admin.ts` đổi theo hình dạng mới,
      chỉ còn hai loại [D19]; cùng chữ ký
- [ ] Hook: danh sách bằng `useInfiniteQuery` (20 cái, "Xem thêm"), `useUnreadCount`, chi tiết theo ID
      (`GET /{id}` khi không có trong trang đã tải), đọc / chưa đọc / đọc hết
- [ ] `useNotificationSocket` trong `AdminLayout` (thay cho hỏi lại định kỳ và `useNotificationAlerts`):
  - [ ] Mở `ws(s)://<host>/api/notification/ws` dựng từ `VITE_API_BASE_URL`: giá trị tương đối (`/api`, cả hai cách
        chạy) thì ghép với `location.host`, `wss` khi trang là `https`; giá trị là URL đầy đủ thì đổi `http` thành
        `ws`. Cùng một code chạy qua Vite `:5173` và nginx `:8000`
  - [ ] `onopen`: tải lại danh sách và số chưa đọc
  - [ ] `NOTIFICATION_CREATED`: chèn vào trang đầu của cache, cập nhật số chưa đọc, toast "Xem", làm mới số quán chờ
        duyệt
  - [ ] `READ_STATE_CHANGED`: tải lại danh sách và số chưa đọc
  - [ ] Đóng `4001`: kết nối lại ngay; đóng mà chưa từng mở: gọi `authApi.me()` (axios tự refresh) rồi kết nối lại
        sau 1s, 2s, 4s… tối đa 30s; rời trang admin hoặc đăng xuất thì đóng
  - [ ] Chế độ mock: không mở socket, hỏi lại định kỳ [D19]
- [ ] Trang `/admin/notifications`: nút "Xem thêm"; lọc "Chưa đọc" gọi `unreadOnly`; chip chỉ hiện số cho "Chưa đọc";
      chuông dùng số chưa đọc từ API và 5 cái đầu
- [ ] `frontend/ARCHITECTURE.md` (file, luồng, mục 6: tin WebSocket và close code là hợp đồng với backend)

**Kiểm tra:**
- [ ] `npm run typecheck && npm run lint && npx prettier --check "src/**/*.{ts,tsx,css}" && npm run build`
- [ ] `VITE_USE_MOCK=true`: chuông, danh sách, chi tiết, "Xem thêm", lọc chạy như trước với dữ liệu giả
- [ ] Giao diện theo `docs/design/ui-guide.md`, chạy tốt ở 360px
- [ ] Đạt

Commit gợi ý: `feat(frontend): load admin notifications from the API and receive them over WebSocket`

---

## Bước 13. Nghiệm thu end-to-end, cách 1 (toàn bộ Docker)

Dừng mọi service backend và `npm run dev` đang chạy trên máy. Chạy `docker compose up -d --build`, đợi mọi container
(healthy), dùng `http://localhost:8000`, hai trình duyệt (hoặc một cửa sổ ẩn danh) cho `admin01`, `admin02`, một
trình duyệt cho chủ quán.

- [ ] `./mvnw clean install` ở gốc pass (ghi lại số test từng module); lệnh kiểm tra frontend pass
- [ ] Hai admin mở trang; chủ quán tạo quán: trong 1–2 giây cả hai admin thấy chuông +1, toast, số quán chờ duyệt tăng
- [ ] Từ chối quán, chủ quán gửi lại: thông báo "gửi duyệt lại" có lý do lần trước
- [ ] `admin01` đọc: chỉ `admin01` hết chấm chưa đọc; tab khác của `admin01` cập nhật theo (`READ_STATE_CHANGED`)
- [ ] `docker stop fd-kafka`, chủ quán tạo quán: thành công; `docker start fd-kafka`: thông báo tới
- [ ] `docker stop fd-notification`, tạo quán, `docker start fd-notification`: thông báo tới, không trùng
- [ ] Admin tắt mạng (DevTools offline) rồi bật lại: socket tự nối lại, thông báo tạo trong lúc mất mạng có trong danh
      sách
- [ ] Đặt tạm `auth.jwt.access-ttl=1m` và `notification.ws.max-lifetime=1m`: để trang mở vài phút, socket nối lại,
      vẫn nhận thông báo, không bị đăng xuất
- [ ] Admin không mở trang khi chủ quán gửi; mở sau: thấy thông báo trong danh sách, số chưa đọc đúng
- [ ] Hơn 20 thông báo: "Xem thêm" tải tiếp đúng
- [ ] Mở `ws://localhost:8000/api/notification/ws` từ một trang ở origin khác: bị từ chối
- [ ] Tìm một request ID của lần tạo quán: thấy ở gateway, restaurant và notification
- [ ] Trả các cấu hình đặt tạm về giá trị cũ
- [ ] Đạt

---

## Bước 14. Nghiệm thu cách 2 (code trên máy) và chuyển qua lại

Làm đúng theo `HowToStart.md` mục 3, như một người mới đọc hướng dẫn lần đầu; chỗ nào phải làm khác hướng dẫn thì sửa
hướng dẫn.

- [ ] `docker compose stop auth restaurant order notification gateway frontend` (theo mục 4.6 của `HowToStart.md`)
- [ ] `docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d postgres db-init kafka`: `fd-postgres`,
      `fd-kafka` (healthy), `fd-db-init` `Exited (0)`, cổng `127.0.0.1:5432`, `127.0.0.1:9094`
- [ ] Chạy 5 service trên máy bằng run configuration trong IntelliJ (một lần) và bằng `./mvnw spring-boot:run` (một
      lần); `curl` health của cả 5 trả 200
- [ ] `npm run dev`, mở `http://localhost:5173`: DevTools > Network > WS thấy `/api/notification/ws` `101`
- [ ] Chủ quán tạo quán: admin thấy chuông +1 và toast trong 1–2 giây; gửi lại sau khi bị từ chối: có lý do lần trước
- [ ] `admin01` đọc ở một tab: tab khác của `admin01` cập nhật, `admin02` không đổi
- [ ] Dừng `NotificationApplication`, tạo quán, chạy lại: socket tự nối lại, thông báo tới, không trùng
- [ ] `docker compose stop kafka`, tạo quán (vẫn thành công), `docker compose start kafka`: thông báo tới; restaurant
      và notification trên máy tự nối lại Kafka, không cần restart
- [ ] Log của gateway, restaurant, notification trên máy có cùng request ID của lần tạo quán

Chuyển qua lại, cùng một dữ liệu:

- [ ] Từ cách 2 sang cách 1: dừng tiến trình trên máy, `docker compose up -d --build`: mọi container (healthy), thông
      báo và trạng thái đọc tạo ở cách 2 vẫn còn ở `http://localhost:8000`; consumer group lag = 0, không thông báo trùng
- [ ] Từ cách 1 về cách 2: làm lại các bước đầu của mục này, vẫn thấy dữ liệu tạo ở cách 1
- [ ] Máy sạch (`docker compose down -v`): cách 2 chạy được ngay từ đầu, `db-init` tạo đủ bốn database
- [ ] Không còn hướng dẫn nào trong `README.md`, `HowToStart.md`, `backend/README.md` nhắc "4 service", "ba
      database", lệnh `up -d postgres` thiếu `db-init kafka`
- [ ] Đạt

Commit gợi ý: `docs: complete the admin notification checklist`

---

## Việc tiếp theo (ngoài phạm vi)

- [ ] Nhiều instance notification-service: topic `notification.push.v1`, mỗi instance một group id để cùng nhận và
      đẩy tới session của mình
- [ ] Thông báo cho chủ quán khi quán được duyệt / từ chối / tạm ẩn (cùng topic `restaurant.events.v1`,
      `recipient_user_id`)
- [ ] Tên tài khoản chủ quán trong thông báo: gRPC `GetUser` của auth-service (`backend/docs/grpc-conventions.md`)
- [ ] Theo dõi: số dòng outbox chưa gửi và tuổi dòng cũ nhất, lag của consumer, số message trong DLT, số kết nối
      WebSocket
- [ ] Production: Kafka cluster 3 broker (replication 3, `min.insync.replicas=2`), SASL/SSL và ACL theo service
- [ ] Debezium thay cho `OutboxRelay` khi lượng sự kiện lớn
