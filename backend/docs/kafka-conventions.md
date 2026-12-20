# Quy ước Kafka: phát và nhận sự kiện giữa các service

Tài liệu này là **mẫu bắt buộc** cho mọi sự kiện Kafka của backend, dù là sự kiện đầu tiên hay thứ mười. Làm đủ các
bước ở mục 2, theo đúng quy tắc ở mục 3-7; không tự nghĩ cách khác. Đổi một quy tắc ở đây thì sửa tài liệu này trước,
trong cùng commit với code.

Ví dụ xuyên suốt: restaurant-service phát `RestaurantSubmittedForReview` khi chủ quán tạo quán hoặc gửi duyệt lại,
notification-service nhận để tạo thông báo cho admin. Khi làm sự kiện khác, thay:

| Trong ví dụ | Ý nghĩa | Ví dụ khác |
|---|---|---|
| `restaurant` | Service **phát** (sở hữu dữ liệu và topic, ghi outbox) | `order` |
| `notification` | Service **nhận** (consumer group riêng) | `delivery` |
| `restaurant.events.v1` | Topic của domain | `order.events.v1` |
| `RestaurantSubmittedForReview` | Tên sự kiện: việc **đã xảy ra**, thì quá khứ | `OrderPlaced`, `OrderCancelled` |
| `restaurantId` | Key: ID của đối tượng sự kiện nói về | `orderId` |

---

## 1. Khi nào dùng Kafka, khi nào dùng gRPC

| Cần | Dùng | Ví dụ |
|---|---|---|
| Câu trả lời ngay để làm tiếp (đọc dữ liệu của service khác, hỏi "được không") | gRPC, theo [grpc-conventions.md](grpc-conventions.md) | order hỏi giá món của restaurant |
| Báo "việc này đã xảy ra" cho ai quan tâm; bên phát không chờ, không cần biết ai nhận | Kafka, theo tài liệu này | quán được gửi duyệt -> thông báo cho admin |

- Request của client **không bao giờ** gọi Kafka trực tiếp: Kafka chết thì nghiệp vụ vẫn chạy, sự kiện gửi sau (mục 5).
- Không dùng Kafka để hỏi và chờ trả lời (request/reply): đó là việc của gRPC.
- Không viết API HTTP nội bộ thay cho cả hai.

---

## 2. Các bước

Làm theo thứ tự; mỗi bước tham chiếu mục có quy tắc.

1. **Hợp đồng** (mục 3, 4): record sự kiện trong `fd-event-api` (`com.fooddelivery.event.<domain>`), hằng số topic
   trong `Topics`; topic mới thì service phát khai báo `NewTopic`.
2. **Bên phát** (mục 5): bảng `outbox_events` (migration), `XxxEventWriter` ghi sự kiện trong cùng transaction với dữ
   liệu, `OutboxRelay` gửi lên Kafka. Service đã có outbox thì chỉ thêm writer.
3. **Bên nhận** (mục 6): cấu hình consumer, `XxxEventListener`, xử lý chống trùng bằng `processed_events`, DLT.
4. **Cấu hình** (mục 7): lớp 1 cho chạy trên máy, lớp 2 cho Docker.
5. **Test** (mục 8).
6. **Tài liệu** (mục 9): `ARCHITECTURE.md` (class, mục 4 "Sự kiện giữa service", mục 7 bảng topic), README.
7. **Kiểm tra** (mục 10): `./mvnw clean install` pass; chạy thật hai service, xem message trong topic và lag của group.

---

## 3. Topic và key

- Tên: `<domain>.events.v<n>`, chữ thường, vd. `restaurant.events.v1`. Một domain một topic; mọi loại sự kiện của
  domain đi chung topic, phân biệt bằng header `event-type`, nhờ vậy các sự kiện của cùng một đối tượng giữ đúng thứ
  tự.
- **Bên phát sở hữu topic** và khai báo nó bằng bean `NewTopic` (`KafkaTopicConfig`); bên nhận không khai báo topic của
  người khác. Broker tắt tự tạo topic (`auto.create.topics.enable=false`), nên gõ sai tên là lỗi ngay chứ không âm thầm
  tạo topic mới.
- Mặc định: **3 partition**, replication 1 khi chạy local (một broker), giữ **7 ngày** (`retention.ms`). Đổi số
  partition sau này làm đổi partition của key, nên chọn một lần.
- **Key** = ID của đối tượng sự kiện nói về, dạng chuỗi, vd. `"17939522302001"`. Cùng key thì cùng partition, nên mọi
  sự kiện của một quán tới bên nhận đúng thứ tự gửi. Không để key `null`.
- DLT (topic chứa message hỏng của một bên nhận): `<topic>.<service nhận>.DLT`, vd.
  `restaurant.events.v1.notification.DLT`; **bên nhận** khai báo `NewTopic` cho DLT của mình, cùng số partition,
  giữ 30 ngày (lâu hơn topic gốc, vì message ở đây chờ người xem). Partition trong DLT do producer chọn theo key.

---

## 4. Message: envelope, header, tiến hoá hợp đồng

Value là chuỗi JSON UTF-8 (`StringSerializer`), gồm envelope bọc `data`:

```json
{
  "eventId": "3f1c2a9e-8b7d-4c1e-9a55-0d6b2f4e7a10",
  "eventType": "RestaurantSubmittedForReview",
  "eventVersion": 1,
  "occurredAt": "2026-12-20T08:15:30.123Z",
  "producer": "fd-restaurant-service",
  "data": {
    "restaurantId": 17939522302001,
    "ownerUserId": 17939522301001,
    "name": "Phở Hà Nội",
    "address": "12 Lý Thái Tổ, Hoàn Kiếm, Hà Nội",
    "phoneNumber": "+84912345678",
    "submittedAt": "2026-12-20T08:15:30.100Z",
    "fromStatus": null,
    "previousReviewNote": null
  }
}
```

| Field | Ý nghĩa |
|---|---|
| `eventId` | UUID, sinh khi ghi outbox; bên nhận chống trùng theo nó |
| `eventType` | Tên sự kiện, bằng header `event-type` |
| `eventVersion` | Version của `data`, bắt đầu từ 1 |
| `occurredAt` | Lúc việc xảy ra (lúc ghi outbox, không phải lúc gửi), `Instant` UTC dạng ISO-8601 |
| `producer` | Tên module của service phát, vd. `fd-restaurant-service` |
| `data` | Nội dung riêng của sự kiện; thời điểm trong `data` cũng là `Instant` UTC |

Trong `RestaurantSubmittedForReview`, `fromStatus` là `null` khi tạo quán lần đầu, `"REJECTED"` khi gửi duyệt lại;
`previousReviewNote` là lý do bị từ chối lần trước (chỉ có khi gửi lại).

Header (giá trị UTF-8, tên trong `EventHeaders`):

| Header | Giá trị | Dùng để |
|---|---|---|
| `event-type` | Bằng `eventType` | Bên nhận bỏ qua loại không quan tâm mà không phải parse JSON |
| `x-request-id` | Request ID của request đã sinh ra sự kiện (`RequestIds` của common-dto-lib); không có thì bỏ header | Bên nhận đặt vào `ThreadContext`: tìm một ID là thấy log ở gateway, bên phát và bên nhận |

Không dùng `JsonSerializer` của Spring và header `__TypeId__` (gắn tên class Java vào message, buộc hai bên cùng
class). Đọc ghi JSON chỉ qua `EventJson` của `fd-event-api`.

**Tiến hoá hợp đồng** (message cũ còn nằm trong topic tới 7 ngày, bên nhận có thể chạy bản cũ):

- Chỉ **thêm** field vào `data`. Bên nhận bỏ qua field lạ (`EventJson` cấu hình sẵn), nên bên phát nâng cấp trước được.
- Field mới phải chấp nhận `null` ở bên nhận (message cũ không có nó).
- Không đổi tên, đổi kiểu, đổi nghĩa hay xoá field đã phát. Cần đổi phá vỡ: sự kiện mới với `eventVersion` tăng (bên
  nhận đọc được cả hai trong thời gian chuyển), hoặc topic mới `.v2`.
- Không đổi tên sự kiện đã phát; sự kiện không dùng nữa thì ngừng phát, bên nhận giữ code đọc tới khi hết hạn giữ.
- `data` chỉ chứa thứ bên nhận cần, không chứa bí mật (mật khẩu, token) hay dữ liệu "phòng khi cần".

---

## 5. Bên phát: transactional outbox

Request **không gọi Kafka**. Sự kiện được ghi thành một dòng trong bảng `outbox_events` của service phát, **trong cùng
transaction** với dữ liệu nghiệp vụ: transaction commit thì có cả hai, rollback thì không có gì. Job `OutboxRelay` gửi
dòng đó lên Kafka sau.

```
Request ──► RestaurantService (@Transactional)
              ├─ restaurants, restaurant_reviews
              └─ RestaurantEventWriter ──► outbox_events (published_at = null)
                                                │
OutboxRelay (@Scheduled, mỗi ~500ms) ◄──────────┘
   lấy tối đa 50 dòng chưa gửi theo id ──► Kafka (chờ ack) ──► published_at = now
```

Bảng `outbox_events` (migration của service phát):

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | `BIGINT GENERATED ALWAYS AS IDENTITY` | Thứ tự gửi |
| `event_id` | `UUID` unique | Bằng `eventId` trong envelope |
| `aggregate_id` | `BIGINT` | ID đối tượng, để tra cứu |
| `event_type` | `VARCHAR(100)` | |
| `topic` | `VARCHAR(200)` | |
| `message_key` | `VARCHAR(100)` | |
| `payload` | `JSONB` | Envelope đầy đủ |
| `headers` | `JSONB` | Tên -> giá trị |
| `created_at` | `TIMESTAMPTZ` | |
| `published_at` | `TIMESTAMPTZ` null | `null` = chưa gửi |
| `attempts` | `INT` default 0 | Số lần gửi lỗi |
| `last_error` | `VARCHAR(1000)` null | Lỗi gần nhất |

Kèm index một phần `WHERE published_at IS NULL` để relay tìm nhanh.

Quy tắc:

- `XxxEventWriter` dựng envelope và ghi dòng outbox; nó được gọi **bên trong** method `@Transactional` của service
  nghiệp vụ, sau khi dữ liệu đã đúng. Đường lỗi (409, 404...) không được ghi sự kiện.
- `OutboxRelay` (`@Scheduled(fixedDelay)`) mỗi lượt: giữ `pg_try_advisory_xact_lock` (không lấy được thì bỏ lượt, nên
  nhiều instance không gửi trùng), lấy lô theo `id`, gửi từng dòng và **chờ ack** có timeout, đánh dấu `published_at`.
  Gửi lỗi thì tăng `attempts`, ghi `last_error` và **dừng lô** để không gửi dòng sau trước dòng lỗi.
- Một job dọn xoá dòng đã gửi quá 7 ngày (bằng thời gian giữ của topic).
- Kafka tắt: request vẫn thành công, dòng nằm chờ; Kafka bật lại thì relay gửi tiếp đúng thứ tự. Service phát phải
  khởi động được khi Kafka tắt (không phụ thuộc Kafka trong `docker-compose.yml`).
- Relay có thể gửi một dòng hai lần (gửi được nhưng chết trước khi đánh dấu): đây là **at-least-once**, bên nhận phải
  chống trùng (mục 6).

Producer (lớp 1): `acks=all`, `enable.idempotence=true`, key và value `StringSerializer`. Cấu hình relay
`<service>.outbox.*` (`OutboxProperties`, kiểm tra lúc startup): chu kỳ quét, kích thước lô, thời gian chờ ack, thời
gian giữ dòng đã gửi, lịch dọn.

---

## 6. Bên nhận: chống trùng, ack, lỗi

```
Kafka ──► XxxEventListener (@KafkaListener)
            đặt x-request-id vào ThreadContext; event-type không quan tâm -> bỏ qua
            EventJson.read -> InvalidEventException nếu hỏng
          ──► XxxService (@Transactional)
            INSERT processed_events(event_id); đã có -> dừng (message trùng)
            ghi dữ liệu của mình
          commit DB ──► ack offset ──► việc ngoài DB (vd. đẩy WebSocket) sau commit
```

- **Consumer group** = tên module của service nhận, vd. `fd-notification-service`. Mỗi service nhận một group: mọi
  service đều nhận đủ message, các instance của cùng service chia nhau partition.
- `auto-offset-reset=earliest`: group mới đọc từ đầu phần còn giữ của topic, không bỏ sót sự kiện.
- `enable-auto-commit=false`, `ack-mode=record`: offset chỉ commit **sau** khi transaction DB của message đó commit.
  Chết giữa chừng thì message được đọc lại, và `processed_events` biến lần đọc lại thành không làm gì.
- Bảng `processed_events(event_id UUID PRIMARY KEY, processed_at TIMESTAMPTZ)` ở database của service nhận; ghi
  **trong cùng transaction** với dữ liệu. Job dọn xoá dòng cùng tuổi với dữ liệu nó bảo vệ.
- Việc không nằm trong DB (WebSocket, email) chạy **sau commit** (`@TransactionalEventListener(AFTER_COMMIT)`); lỗi ở đó
  không làm message bị xử lý lại.
- Phân loại lỗi (`DefaultErrorHandler` trong `KafkaConsumerConfig`):

  | Lỗi | Xử lý |
  |---|---|
  | `InvalidEventException` (thiếu header `event-type`, JSON hỏng, thiếu field bắt buộc, `eventType` trong JSON khác header, `eventVersion` listener không biết, giá trị ngoài hợp đồng) | Không thử lại: đẩy ngay sang DLT, đọc message tiếp |
  | Mọi lỗi khác (DB, mạng, bug) | Thử lại tại chỗ với backoff tăng dần (tối đa ~30s một lần), không bỏ message; partition đứng chờ, lag tăng cho tới khi sửa xong |

- Message trong DLT giữ nguyên key, value và header gốc (kèm header lỗi của Spring). Xử lý lại bằng tay sau khi sửa.
- Listener không chứa logic nghiệp vụ: chỉ đọc header, parse, gọi service. Service nhận nhận record đã parse, không
  biết Kafka.

---

## 7. Cấu hình

Theo ba lớp của `CLAUDE.md`. Kafka local không có mật khẩu, nên không có bí mật mới.

| Property | Lớp 1 (chạy trên máy) | Lớp 2 (`../docker/config/<service>.properties`) |
|---|---|---|
| `spring.kafka.bootstrap-servers` | `localhost:9094` | `kafka:9092` |

Broker có hai listener: `kafka:9092` cho container trong mạng Docker, `localhost:9094` cho service chạy trên máy
(chỉ mở khi chạy kèm `docker-compose.dev.yml`, trên `127.0.0.1`). Client hỏi broker rồi nối tới địa chỉ broker trả về,
nên mỗi bên phải dùng đúng listener của mình.

Dependency: `spring-boot-starter-kafka` (Spring Boot 4 tách auto-config Kafka ra module riêng, chỉ `spring-kafka` thì
không có `KafkaTemplate`), loại `spring-boot-starter-logging` như các starter khác (dự án dùng Log4j2).

Bên phát (lớp 1): `spring.kafka.producer.key-serializer`, `value-serializer` = `StringSerializer`,
`spring.kafka.producer.acks=all`, `spring.kafka.producer.properties[enable.idempotence]=true`. Thêm các giới hạn
thời gian để relay không đứng lâu khi Kafka tắt (mẫu: `application.properties` của `fd-restaurant-service`):
`max.block.ms=5000` (chờ metadata), `request.timeout.ms=10000`, `delivery.timeout.ms=15000` (producer tự bỏ một lần
gửi), `spring.kafka.admin.operation-timeout=5s`, `close-timeout=1s` (kiểm tra topic); `<service>.outbox.send-timeout` (mặc định `20s`)
phải lớn hơn `delivery.timeout.ms`, để producer luôn tự trả lỗi trước và không còn bản gửi treo trong bộ đệm.

Bên nhận (lớp 1): `spring.kafka.consumer.group-id`, `auto-offset-reset=earliest`, `enable-auto-commit=false`, key và
value `StringDeserializer`, `spring.kafka.listener.ack-mode=record`.

---

## 8. Test

Theo `CLAUDE.md`: unit test **không** dùng Kafka hay DB thật (không embedded Kafka, không Testcontainers). Ghép nối
kiểm bằng tay với Docker (mục 10).

| Class | Test | Cách |
|---|---|---|
| `EventJson` (fd-event-api) | Ghi rồi đọc lại ra cùng giá trị; field lạ không lỗi; `occurredAt` dạng ISO UTC; JSON hỏng, thiếu `eventId` -> `InvalidEventException` | Gọi thẳng |
| `XxxEventWriter` | Envelope (`eventType`, `eventVersion`, `data`), topic, key, header `x-request-id` | Repository mock, `Clock` cố định |
| Service nghiệp vụ bên phát | Thành công thì ghi đúng sự kiện; đường lỗi không ghi | Mock writer |
| `OutboxRelay` | Gửi được thì đánh dấu; lỗi thì giữ dòng, ghi lỗi, không gửi dòng sau; không lấy được lock thì không làm gì; dọn đúng dòng quá hạn | Mock `KafkaTemplate` (trả `CompletableFuture` xong / lỗi), repository mock |
| `XxxEventListener` | Bỏ qua `event-type` khác; JSON hỏng -> `InvalidEventException`; gọi service với record đã parse; request ID vào `ThreadContext` | Dựng `ConsumerRecord` bằng tay |
| Service nghiệp vụ bên nhận | Ánh xạ đúng; `event_id` đã xử lý thì không ghi thêm | Repository mock |
| `*Properties` | Giá trị sai bị từ chối lúc startup | Context runner hoặc dựng tay |

---

## 9. Tài liệu cần cập nhật

- `ARCHITECTURE.md`: mục 2 (module dùng `fd-event-api`, `spring-kafka`), mục 3 (class mới), mục 4 "Sự kiện giữa
  service" (thêm dòng vào bảng sự kiện), mục 5 (bảng `outbox_events`, `processed_events`), mục 7 (topic, sự kiện mới).
- README của service phát và nhận: property mới cần nói.
- Topic mới: `README.md` gốc / `HowToStart.md` nếu có lệnh xem riêng.

---

## 10. Kiểm tra bằng tay

Chạy postgres, `db-init`, kafka trong Docker (`HowToStart.md`), hai service trên máy hoặc trong Docker.

```bash
# Danh sách topic, chi tiết một topic
docker exec fd-kafka kafka-topics.sh --bootstrap-server localhost:9092 --list
docker exec fd-kafka kafka-topics.sh --bootstrap-server localhost:9092 --describe --topic restaurant.events.v1

# Đọc message từ đầu, kèm key và header
docker exec fd-kafka kafka-console-consumer.sh --bootstrap-server localhost:9092 \
  --topic restaurant.events.v1 --from-beginning --property print.key=true --property print.headers=true

# Offset và lag của một consumer group
docker exec fd-kafka kafka-consumer-groups.sh --bootstrap-server localhost:9092 \
  --describe --group fd-notification-service

# Dòng outbox chưa gửi
docker exec fd-postgres psql -U postgres -d FD_restaurant_db \
  -c 'select id, event_type, attempts, last_error from outbox_events where published_at is null order by id'
```

Đạt khi:

1. Làm thao tác sinh sự kiện: dòng outbox có `published_at` trong khoảng 1 giây, message có đúng key, header, JSON.
2. Bên nhận ghi dữ liệu, lag của group = 0.
3. Tắt Kafka, làm thao tác: vẫn thành công; bật lại: sự kiện tới, đúng thứ tự.
4. Tắt bên nhận, làm thao tác, bật lại: dữ liệu tới, không trùng. Đưa offset về đầu (`--reset-offsets --to-earliest
   --execute` lúc bên nhận đang tắt) rồi bật lại: không trùng.
5. Gửi tay một message hỏng (`kafka-console-producer.sh`): nằm trong DLT, các message sau vẫn được xử lý.

---

## 11. Không làm

| Không | Vì sao |
|---|---|
| Gọi `KafkaTemplate.send` trong request hoặc trong transaction nghiệp vụ | Kafka chậm hay chết làm hỏng request; commit DB và gửi Kafka không cùng thành công hay cùng thất bại. Dùng outbox |
| `@TransactionalEventListener` gửi thẳng lên Kafka thay cho outbox | Service chết sau commit là mất sự kiện |
| Bật `auto.create.topics.enable`, bên nhận tự tạo topic của bên phát | Gõ sai tên thành topic mới, cấu hình partition không ai quản |
| Key `null` hoặc key ngẫu nhiên | Mất thứ tự giữa các sự kiện của cùng một đối tượng |
| `JsonSerializer` / header `__TypeId__` của Spring | Buộc hai service dùng chung class Java cùng tên package |
| Đổi tên, đổi kiểu, xoá field đã phát | Message cũ trong topic và bên nhận bản cũ đọc sai |
| Commit offset trước khi commit DB (`enable-auto-commit=true`) | Chết giữa chừng là mất message |
| Bên nhận không có `processed_events` | At-least-once: message trùng tạo dữ liệu trùng |
| Đẩy mọi lỗi sang DLT | Lỗi tạm thời (DB khởi động lại) làm mất message khỏi luồng chính |
| Dùng Kafka để hỏi và chờ trả lời | Việc của gRPC |
