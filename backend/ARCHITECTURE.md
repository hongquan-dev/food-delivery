# Kiến trúc food-delivery-backend

Bản đồ cấu trúc của backend: **được xây thế nào, sửa ở đâu**. Cách chạy và thử (port, Postman) nằm trong
[README.md](README.md) và README của từng service; quy tắc làm việc trong [CLAUDE.md](CLAUDE.md). File này không chép
lại.

Đọc file này trước khi thêm, xoá, đổi tên, di chuyển class/package/module, hay đổi một hợp đồng ở mục 7. Mọi thay đổi
như vậy phải cập nhật file này trong cùng commit. `ArchitectureDocTest` (common-lib) fail nếu một class hoặc module
trong `src/main` không được nhắc tới ở đây.

---

## 1. Tổng quan

Backend microservice của ứng dụng giao đồ ăn: Maven multi-module, Java 21, Spring Boot 4.1.2, Spring Cloud 2025.1
(Gateway WebFlux), Spring gRPC, PostgreSQL + Flyway, Log4j2. Build bằng Maven Wrapper `./mvnw` (Maven 3.9.16).

Thư viện dùng chung `food-delivery-libs` nằm ở thư mục `../libs`, cùng cấp với `backend` (format `ApiResponse`, luồng
`api-routes.xml` -> role `<roles>` -> JSON Schema -> validator, enum `UserRole`, ID 14 chữ số; xem
[../libs/ARCHITECTURE.md](../libs/ARCHITECTURE.md)), cài vào `~/.m2` trước khi build backend.

Trạng thái hiện tại: gateway và auth-service đã có chức năng (đăng ký, đăng nhập, phiên, kiểm tra token ở gateway).
Restaurant-service: chủ quán tạo quán (tự gửi duyệt) và gửi duyệt lại sau khi bị từ chối; admin duyệt, từ chối,
tạm ẩn, mở lại quán (giới hạn theo role, mỗi bước ghi lịch sử). Order, delivery, chat mới chỉ có
health check. Chưa có API gRPC nào: `fd-grpc-api` mới có phần hỗ trợ
dùng chung, sẵn cho API gRPC đầu tiên. Sự kiện Kafka: `fd-event-api` có hợp đồng của sự kiện đầu tiên
(`RestaurantSubmittedForReview`); restaurant ghi nó vào bảng outbox khi chủ quán gửi duyệt và `OutboxRelay` gửi lên
topic `restaurant.events.v1`; notification-service nhận nó và tạo một thông báo cho mọi admin (chống trùng, payload
hỏng sang DLT); quy ước ở `docs/kafka-conventions.md`. Notification-service có API cho admin qua gateway (danh sách
theo cursor, số chưa đọc, chi tiết, đọc / chưa đọc / đọc hết, trạng thái đọc riêng từng người) và xoá thông báo cũ hơn
90 ngày; WebSocket `/notification/ws` (qua gateway với `JwtAuth`) đẩy thông báo mới và thay đổi trạng thái đọc xuống
admin đang mở trang.

---

## 2. Module và phụ thuộc

```
food-delivery-libs (~/.m2)
        │
        ▼
   common-lib ─────────────┬──────────────► fd-auth-service
   (bundle dependency)     ├──────────────► fd-order-service
                           ├──────────────► fd-restaurant-service
                           └──────────────► fd-notification-service

   common-dto-lib ─────────────────────────► fd-gateway-service (WebFlux, không dùng common-lib)

   spring-boot-starter-webmvc ─────────────► fd-delivery-service, fd-chat-service

   fd-grpc-api ── (chưa service nào dùng) ──► service có gRPC server / client sau này

   fd-event-api ────────────────────────────► fd-restaurant-service (phát: outbox -> Kafka)
                                     └──────► fd-notification-service (nhận: listener -> thông báo, DLT)
   spring-boot-starter-kafka ───────────────► fd-restaurant-service (KafkaTemplate, KafkaAdmin của relay),
                                              fd-notification-service (@KafkaListener, gửi DLT)
   spring-boot-starter-websocket ───────────► fd-notification-service (WebSocket /notification/ws)
```

| Module | Port | Vai trò | Database |
|---|---:|---|---|
| `common-lib` | - | Không có code Java: gom dependency chung cho service Spring MVC (4 lib của `food-delivery-libs`, JPA, PostgreSQL, Flyway, Log4j2) và `log4j2-spring.xml` chung | - |
| `fd-grpc-api` | - | Thư viện (jar), không chạy như service. Hợp đồng gRPC giữa service: file `.proto` trong `src/main/proto` (sinh code bằng `protobuf-maven-plugin`; hiện chưa có), `GrpcMetadataKeys`; và phần hỗ trợ gRPC dùng chung, tự đăng ký vào mọi service có gRPC server/client (`GrpcSupportAutoConfiguration`) | - |
| `fd-event-api` | - | Thư viện (jar), không chạy như service. Hợp đồng sự kiện Kafka giữa service: tên topic (`Topics`), tên header (`EventHeaders`), envelope JSON (`EventEnvelope`), một record cho mỗi sự kiện, và cách đọc ghi JSON duy nhất (`EventJson`). Chỉ phụ thuộc Jackson (`optional`), không phụ thuộc Kafka hay Spring | - |
| `fd-gateway-service` | 8080 | Cổng duy nhất cho client: route `/auth/**`, `/order/**`, `/restaurant/**`, `/notification/**` và WebSocket `/notification/ws`; kiểm tra access token (`JwtAuth`) trước order, restaurant và notification | - |
| `fd-auth-service` | 8081 | Tài khoản, đăng nhập, phiên (refresh token), ký access token RS256, JWKS | `FD_auth_db` |
| `fd-order-service` | 8083 | Đơn hàng (chưa có nghiệp vụ, chỉ có health check) | `FD_order_db` (chưa có bảng) |
| `fd-restaurant-service` | 8082 | Nhà hàng (chủ quán tạo, gửi duyệt lại; admin duyệt), sau này món ăn, menu; phát sự kiện Kafka qua bảng outbox | `FD_restaurant_db` |
| `fd-notification-service` | 8086 | Thông báo trong app (vd. báo admin khi chủ quán gửi duyệt quán): nhận sự kiện Kafka, lưu theo role hoặc theo user, trạng thái đọc riêng từng người; API REST cho admin, xoá thông báo cũ | `FD_notification_db` |
| `fd-delivery-service` | 8084 | Giao hàng (chưa có nghiệp vụ) | - |
| `fd-chat-service` | 8085 | Chat (chưa có nghiệp vụ) | - |

Quy tắc phụ thuộc (không được phá):

- Service **không** phụ thuộc service khác (không khai báo module của nhau trong pom, không đọc database của nhau).
  Chúng nói chuyện qua đúng hai đường:
  - **gRPC** khi cần câu trả lời ngay; hợp đồng chỉ nằm trong `fd-grpc-api`, quy ước
    [`docs/grpc-conventions.md`](docs/grpc-conventions.md).
  - **Sự kiện Kafka** khi báo "việc đã xảy ra", bên phát không chờ ai; hợp đồng (topic, envelope JSON, record sự kiện)
    chỉ nằm trong module dùng chung `fd-event-api`, quy ước
    [`docs/kafka-conventions.md`](docs/kafka-conventions.md).
    Bên phát ghi sự kiện vào bảng outbox trong cùng transaction rồi gửi sau; request không gọi Kafka trực tiếp.

  Không viết API HTTP nội bộ (`/internal/**`) cho service khác gọi: HTTP chỉ dành cho client đi qua gateway và các
  chuẩn bắt buộc là HTTP (JWKS cho gateway, callback/webhook của bên thứ ba). Mỗi đường có một chỗ duy nhất làm phần
  chung: xác thực, log, retry, ánh xạ lỗi của gRPC ở `fd-grpc-api`; đọc ghi JSON và tên header của sự kiện ở
  `fd-event-api`.
- Service Spring MVC kéo thư viện qua `common-lib`, không khai báo từng lib. Gateway là WebFlux nên chỉ dùng
  `common-dto-lib` (cùng format response), không dùng `common-lib`.
- `common-lib` chỉ chứa thứ **mọi** service nghiệp vụ cần; thư viện của riêng một service khai báo ở pom của service
  đó (vd. `spring-security-crypto`, `nimbus-jose-jwt` ở auth). `common-lib` có JPA: service dùng nó phải có database
  PostgreSQL riêng; service không có database thì không dùng `common-lib` (hoặc tách phần JPA ra module riêng).
- Mỗi service (không phải `common-lib`, `fd-grpc-api`, `fd-event-api`) khai báo `spring-boot-maven-plugin` để
  `package` ra jar chạy được bằng `java -jar`.
- Comment trong mọi `pom.xml` chỉ một dòng.
- Mọi starter kéo Logback (vd. gRPC) phải exclude `spring-boot-starter-logging`: dự án dùng Log4j2. Hai starter
  gRPC đã có sẵn exclusion trong `dependencyManagement` của `pom.xml` gốc, service chỉ khai báo `groupId` +
  `artifactId` (tự ghi `<exclusions>` sẽ thay thế, không cộng thêm).
- Version khai báo ở `pom.xml` gốc (`dependencyManagement`, BOM Spring Boot / Spring Cloud / gRPC). Biến
  `spring-boot.version` phải bằng version của `spring-boot-starter-parent`.
- Starter gRPC **không** nằm trong `common-lib`: starter server mở cổng ở mọi service có nó, nên chỉ service có API
  gRPC mới khai báo.

---

## 3. Bản đồ class

Mỗi class một dòng. Cột Test là class test cùng package trong `src/test/java`; "(không cần)" là class không có logic theo quy tắc test
trong `CLAUDE.md`; "-" là còn thiếu test.

### fd-grpc-api (`com.fooddelivery.grpc`)

| Class / file | Vai trò | Test |
|---|---|---|
| `GrpcMetadataKeys` | Tên metadata dùng chung: trailer `error-code` (mã lỗi nghiệp vụ), header `x-caller-service`, `x-request-id` | (hằng số) |
| `GrpcSupportAutoConfiguration` | Auto-configuration: service có gRPC server được `BusinessExceptionGrpcHandler` + `GrpcLoggingInterceptor` + `RequestIdServerInterceptor`, service có gRPC client được `CallerServiceClientInterceptor` + `DefaultDeadlineClientInterceptor` + `RequestIdClientInterceptor`; nhường bean cùng loại của service | `GrpcSupportAutoConfigurationTest` |
| `GrpcServerDefaultsEnvironmentPostProcessor` | (server) Mặc định an toàn lúc startup: `spring.grpc.server.address=127.0.0.1`, `reflection.enabled=false`; mọi nguồn cấu hình khác thắng | `GrpcServerDefaultsEnvironmentPostProcessorTest` |
| `GrpcStatuses` | Bảng duy nhất HTTP status <-> gRPC code, đọc hai chiều bởi server và client | `GrpcStatusesTest` |
| `BusinessExceptionGrpcHandler` | (server) `BusinessException` -> status gRPC + trailer `error-code`; lỗi khác -> `INTERNAL` không lộ chi tiết | `BusinessExceptionGrpcHandlerTest` |
| `GrpcLoggingInterceptor` | (server) Log mỗi lời gọi gRPC: method, caller, request ID, status, thời gian | `GrpcLoggingInterceptorTest` |
| `RequestIdServerInterceptor` | (server) Request ID từ `x-request-id` (thiếu/sai thì tạo mới) vào `ThreadContext` trong từng callback, trả lại giá trị cũ của thread | `RequestIdServerInterceptorTest` |
| `GrpcClientErrors` | (client) `StatusRuntimeException` -> `BusinessException`: giữ mã lỗi của service nhận; không tới được -> 503 `<TARGET>_UNAVAILABLE`; còn lại -> 502 `<TARGET>_CALL_FAILED` | `GrpcClientErrorsTest` |
| `CallerServiceClientInterceptor` | (client) Gắn `x-caller-service` = `spring.application.name` vào mọi lời gọi gRPC | `CallerServiceClientInterceptorTest` |
| `RequestIdClientInterceptor` | (client) Gửi request ID của `ThreadContext` trong `x-request-id` | `RequestIdClientInterceptorTest` |
| `DefaultDeadlineClientInterceptor` | (client) Lời gọi chưa có deadline thì gắn `fooddelivery.grpc.client.default-deadline` (mặc định 2s) | `DefaultDeadlineClientInterceptorTest` |
| `GrpcClientProperties` | (client) Bind `fooddelivery.grpc.client.*`, kiểm tra lúc startup | `GrpcClientPropertiesTest` |

Phần hỗ trợ nằm ở package `com.fooddelivery.grpc.support`, đăng ký trong
`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` (bean) và
`META-INF/spring.factories` (`GrpcServerDefaultsEnvironmentPostProcessor`). Dependency Spring gRPC,
`common-web-lib`, Log4j2 là `optional`: service dùng gRPC đã có chúng qua starter gRPC và `common-lib`.

Test của phần hỗ trợ gọi gRPC thật (in-process) qua `src/test/proto/test/v1/echo_service.proto`
(`fooddelivery.test.v1.EchoService`): proto chỉ dùng cho test, không nằm trong jar, nên test không phụ thuộc hợp
đồng của service nào. `src/main/proto` rỗng là hợp lệ (`failOnMissingSources=false`).

### fd-event-api (`com.fooddelivery.event`)

| Class / file | Vai trò | Test |
|---|---|---|
| `Topics` | Tên topic (`RESTAURANT_EVENTS` = `restaurant.events.v1`); `deadLetter(topic, consumer)` -> `<topic>.<consumer>.DLT` | `TopicsTest` |
| `EventHeaders` | Tên header của mọi message: `event-type`, `x-request-id` | (hằng số) |
| `EventEnvelope` | Record bọc mọi sự kiện: `eventId`, `eventType`, `eventVersion`, `occurredAt` (UTC), `producer`, `data`; thiếu field -> `IllegalArgumentException`; `create` sinh `eventId` | `EventEnvelopeTest` |
| `EventJson` | Đọc ghi JSON duy nhất của sự kiện, mapper riêng: giờ ISO UTC, bỏ qua field lạ, giữ field `null`; `read` đọc sai, thiếu field, sai `eventType` -> `InvalidEventException` | `EventJsonTest` |
| `InvalidEventException` | Message không đọc được thành sự kiện mong đợi; bên nhận không thử lại mà đẩy sang DLT | (không cần) |
| `RestaurantSubmittedForReview` | (`event.restaurant`) Sự kiện chủ quán gửi duyệt: tạo quán (`created`, `fromStatus` `null`) hoặc gửi lại sau khi bị từ chối (`resubmitted`, `fromStatus` `REJECTED` + lý do cũ); `EVENT_TYPE`, `EVENT_VERSION` | `RestaurantSubmittedForReviewTest` |

### fd-gateway-service (`com.fooddelivery.gateway`)

| Class | Package | Vai trò | Test |
|---|---|---|---|
| `GatewayApplication` | (gốc) | Entry point | (không cần) |
| `GatewayController` | `controller` | `GET /gateway/health` | (không cần) |
| `ClockConfig` | `config` | Bean `Clock`, để test dùng thời gian cố định | (không cần) |
| `ServiceDnsConfig` | `config` | `HttpClientCustomizer`: giữ IP đã tra của tên service tối đa `gateway.dns-cache-ttl` (10s), để container bị tạo lại (IP mới) được tìm lại ngay; áp cho route HTTP, WebSocket và `JwksKeyProvider` | `ServiceDnsConfigTest` |
| `JwtAuthGatewayFilterFactory` | `filter` | Filter `JwtAuth`: đọc cookie `access_token`, xoá `X-User-Id`/`X-User-Role` client gửi, gắn lại từ token; sai -> 401/503 | `JwtAuthGatewayFilterFactoryTest` |
| `RequestIdGlobalFilter` | `filter` | Global filter chạy đầu tiên: `X-Request-Id` (của client nếu hợp lệ, không thì tạo mới) gửi xuống service và trả về client | `RequestIdGlobalFilterTest` |
| `RateLimitGatewayFilterFactory` | `filter` | Filter `RateLimit`: giới hạn request theo IP client + path; quá -> 429 `TOO_MANY_REQUESTS` + `Retry-After` | `RateLimitGatewayFilterFactoryTest` |
| `ErrorResponses` | `filter` | Ghi lỗi dạng `ApiResponse` cho các filter của gateway | (kiểm qua test của hai filter) |
| `FixedWindowRateLimiter` | `ratelimit` | Đếm request theo key trong cửa sổ cố định, lưu RAM, tự dọn key hết hạn | `FixedWindowRateLimiterTest` |
| `RateLimitDecision` | `ratelimit` | Cho qua / từ chối kèm thời gian chờ | (record) |
| `RateLimitProperties` | `ratelimit` | Bind `gateway.rate-limit.*`, kiểm tra giá trị lúc startup | `RateLimitPropertiesTest` |
| `AccessTokenVerifier` | `auth` | Kiểm tra JWT RS256 (format, `kid`, chữ ký, `iss`, `exp`...), cùng thứ tự với auth-service | `AccessTokenVerifierTest` |
| `TokenVerification` | `auth` | Kết quả kiểm tra: hợp lệ (userId, role) / hết hạn / sai / không kiểm tra được | (kiểm qua `AccessTokenVerifierTest`) |
| `PublicKeySource` | `auth` | Interface lấy public key theo `kid` | (interface) |
| `JwksKeyProvider` | `auth` | Tải JWKS của auth bằng `WebClient`, cache, tải lại có giới hạn tần suất | `JwksKeyProviderTest` |
| `JwksUnavailableException` | `auth` | Chưa từng lấy được key -> 503 `AUTH_UNAVAILABLE` | (kiểm qua `JwksKeyProviderTest`) |
| `GatewayAuthProperties` | `auth` | Bind `gateway.auth.*`, kiểm tra giá trị lúc startup | `GatewayAuthPropertiesTest` |

### fd-auth-service (`com.fooddelivery.auth`)

| Class | Package | Vai trò | Test |
|---|---|---|---|
| `AuthApplication` | (gốc) | Entry point | (không cần) |
| `AuthController` | `controller` | `/auth/register`, `/login`, `/me`, `/refresh`, `/logout`; đặt/xoá cookie | `AuthControllerTest` |
| `JwksController` | `controller` | `GET /auth/.well-known/jwks.json` (path exclude khỏi API flow) | `JwksControllerTest` |
| `AuthValidator` | `validation` | Validator của register, login: bắt buộc, độ dài, định dạng | `AuthValidatorTest` |
| `AuthService` | `service.auth` | Đăng ký (trùng username/email/SĐT), đăng nhập, user hiện tại | `AuthServiceLoginTest` (login, me), `AuthServiceRegisterTest` |
| `LoginResult` | `service.auth` | User + token của một lần đăng nhập | (record) |
| `LoginThrottleService` | `service.auth` | Khoá tạm theo tài khoản / identifier sau nhiều lần đăng nhập sai -> 429 `TOO_MANY_LOGIN_ATTEMPTS` | `LoginThrottleServiceTest` |
| `DataCleanupService` | `service.cleanup` | Job định kỳ: xoá phiên đã chết quá `retention` và dòng `login_failures` hết tác dụng, theo lô | `DataCleanupServiceTest` |
| `SessionService` | `service.session` | Phiên = chuỗi refresh token: tạo, xoay vòng, phát hiện dùng lại, đăng xuất | `SessionServiceTest` |
| `IssuedTokens` | `service.session` | Access + refresh token để controller đặt cookie | (record) |
| `TokenService` | `service.token` | Ký / kiểm tra access token RS256, sinh và hash refresh token; không DB | `TokenServiceTest` |
| `AccessTokenVerification` | `service.token` | Kết quả kiểm tra access token | (kiểm qua `TokenServiceTest`) |
| `AuthCookies` | `web` | Dựng `Set-Cookie` cho `access_token`, `refresh_token` | `AuthCookiesTest` |
| `OriginCheckFilter` | `web` | Chống CSRF: request thay đổi dữ liệu từ origin lạ -> 403 `ORIGIN_NOT_ALLOWED` | `OriginCheckFilterTest` |
| `WebFilterConfig` | `config.web` | Đăng ký filter với thứ tự rõ ràng | (không cần) |
| `JwtKeyConfig` | `config.security` | Dựng cặp khoá RSA từ `auth.jwt.*`, kiểm tra lúc startup | `JwtKeyConfigTest` |
| `PasswordConfig` | `config.security` | Bean BCrypt `PasswordEncoder` | (không cần) |
| `AuthProperties` | `config.properties` | Bind `auth.*`, kiểm tra giá trị lúc startup | `AuthPropertiesTest` |
| `LoginThrottleProperties` | `config.properties` | Bind `auth.login.*` (số lần sai, cửa sổ, thời gian khoá) | `LoginThrottlePropertiesTest` |
| `CleanupProperties` | `config.properties` | Bind `auth.cleanup.*` (thời gian giữ lại, kích thước lô) | `CleanupPropertiesTest` |
| `ClockConfig` | `config.common` | Bean `Clock` | (không cần) |
| `SchedulingConfig` | `config.common` | Bật scheduler cho `@Scheduled` | (không cần) |
| `User` | `common.model` | Entity bảng `users`; `role` là `UserRole` (common-dto-lib) | (entity) |
| `RefreshToken` | `common.model` | Entity bảng `refresh_tokens` (chỉ lưu hash) | (entity) |
| `LoginFailure` | `common.model` | Entity bảng `login_failures` (khoá là SHA-256, không lưu identifier) | (entity) |
| `IdentifierNormalizer` | `common.util` | Chuẩn hoá username/email/SĐT về dạng lưu DB | `IdentifierNormalizerTest` |
| `LogMasker` | `common.util` | Che bớt email/SĐT trước khi ghi log | `LogMaskerTest` |
| `UserRepository` | `repository` | JPA `users` | (Spring Data) |
| `RefreshTokenRepository` | `repository` | JPA `refresh_tokens`, tra theo hash | (Spring Data) |
| `LoginFailureRepository` | `repository` | JPA `login_failures`: tạo dòng nếu chưa có, khoá dòng khi cập nhật | (Spring Data) |
| `UserDto` | `dto` | User trả về client (không có hash mật khẩu) | (record) |
| `LoginRequest` | `dto` | Body `POST /auth/login` | (record) |
| `RegisterRequest` | `dto` | Body `POST /auth/register`; `normalized()` dùng `IdentifierNormalizer` | `RegisterRequestTest` |

Resource: `api-routes.xml` (khai báo 8 API), `schemas/login.json`, `schemas/register.json`,
`db/migration/V1__create_users_and_refresh_tokens.sql`, `V2__add_unique_phone_number_to_users.sql`,
`V3__create_login_failures.sql`, `V4__constrain_user_role.sql`, `application.properties` (mô tả từng property
`auth.*`).

### fd-order-service (`com.fooddelivery.order`)

| Class | Package | Vai trò | Test |
|---|---|---|---|
| `OrderApplication` | (gốc) | Entry point | (không cần) |
| `OrderController` | `controller` | `GET /order/health` | (không cần) |

Resource: `api-routes.xml` (1 API), `application.properties`.

### fd-restaurant-service (`com.fooddelivery.restaurant`)

| Class | Package | Vai trò | Test |
|---|---|---|---|
| `RestaurantApplication` | (gốc) | Entry point | (không cần) |
| `RestaurantController` | `controller` | API của chủ quán (người gọi, từ `X-User-Id`): `GET /restaurant/health`, `POST /restaurant/restaurants`, `GET /restaurant/restaurants/me`, `POST /restaurant/restaurants/me/resubmit` | `RestaurantControllerTest` |
| `AdminRestaurantController` | `controller` | API của admin, `/restaurant/admin/restaurants`: `GET` (lọc `?status=`), `POST /{id}/approve`, `/{id}/reject`, `/{id}/suspend`, `/{id}/reactivate` | `AdminRestaurantControllerTest` |
| `RestaurantValidator` | `validation` | Validator của tạo quán và gửi duyệt lại (cùng quy tắc): bắt buộc, độ dài, SĐT di động Việt Nam | `RestaurantValidatorTest` |
| `AdminRestaurantValidator` | `validation` | Validator của API admin: tên trạng thái lọc, `{id}` là số dương, lý do bắt buộc (tối đa 1000 ký tự) | `AdminRestaurantValidatorTest` |
| `RestaurantService` | `service` | Phía chủ quán: tạo quán `PENDING` (ghi `SUBMITTED`), mỗi chủ quán một quán -> 409 `RESTAURANT_ALREADY_EXISTS`; quán của người gọi, chưa có -> 404 `RESTAURANT_NOT_FOUND`; gửi duyệt lại `REJECTED` -> `PENDING`, trạng thái khác -> 409 `INVALID_STATUS_TRANSITION`. Tạo quán và gửi lại đều ghi sự kiện `RestaurantSubmittedForReview` qua `RestaurantEventWriter` trong cùng transaction | `RestaurantServiceTest` |
| `RestaurantEventWriter` | `event` | Ghi sự kiện của quán vào `outbox_events` (topic `restaurant.events.v1`, key = ID quán, header `event-type`, `x-request-id` từ `ThreadContext`); `@Transactional(MANDATORY)`: chỉ chạy trong transaction của thay đổi; không gọi Kafka | `RestaurantEventWriterTest` |
| `OutboxRelay` | `event` | Job gửi `outbox_events` lên Kafka: mỗi `restaurant.outbox.poll-interval` giữ advisory lock, lấy lô dòng chưa gửi theo `id`, gửi từng dòng (key, header) và chờ ack, đánh dấu `published_at`; lỗi thì tăng `attempts`, ghi `last_error`, dừng lô. Xin `KafkaAdmin` tạo topic trước lần gửi đầu nếu Kafka tắt lúc khởi động. Job dọn (`restaurant.outbox.cleanup-cron`) xoá dòng đã gửi quá `retention` | `OutboxRelayTest` |
| `RestaurantReviewService` | `service` | Phía admin: danh sách theo trạng thái (chờ lâu nhất trước); duyệt, từ chối, tạm ẩn, mở lại theo sơ đồ trạng thái, sai sơ đồ -> 409 `INVALID_STATUS_TRANSITION`; khoá dòng, ghi người duyệt và lịch sử | `RestaurantReviewServiceTest` |
| `ClockConfig` | `config` | Bean `Clock` cho `submitted_at`, `reviewed_at`, thời điểm của sự kiện và của relay (test dùng clock cố định) | (bean) |
| `OutboxProperties` | `config` | `restaurant.outbox.*` (chu kỳ quét, kích thước lô, thời gian chờ ack, thời gian giữ dòng đã gửi), kiểm tra lúc startup | `OutboxPropertiesTest` |
| `KafkaTopicConfig` | `config` | `NewTopic` `restaurant.events.v1`: 3 partition, replication 1, giữ 7 ngày; `KafkaAdmin` tạo khi thiếu | (bean) |
| `SchedulingConfig` | `config` | Bật scheduler cho `@Scheduled` của `OutboxRelay` | (không cần) |
| `Restaurant` | `common.model` | Entity bảng `restaurants`, gồm cả cột duyệt (`review_note`, `submitted_at`, `reviewed_at`, `reviewed_by`) | (entity) |
| `RestaurantStatus` | `common.model` | `PENDING` (chờ duyệt), `ACTIVE`, `REJECTED` (bị từ chối, có lý do), `SUSPENDED` | (enum) |
| `RestaurantReview` | `common.model` | Entity bảng `restaurant_reviews`: một bước duyệt, chỉ thêm, không sửa, không xoá | (entity) |
| `ReviewAction` | `common.model` | Bước duyệt: `SUBMITTED`, `APPROVED`, `REJECTED`, `SUSPENDED`, `REACTIVATED` | (enum) |
| `OutboxEvent` | `common.model` | Entity bảng `outbox_events`: một sự kiện chờ gửi (`published_at` null) hoặc đã gửi; `payload`, `headers` là JSONB; `markPublished`, `recordFailure` (cắt lỗi còn 1000 ký tự) do relay gọi | `OutboxEventTest` |
| `RestaurantRepository` | `repository` | JPA `restaurants`; `findForUpdate...` khoá dòng (`SELECT ... FOR UPDATE`) khi đổi trạng thái | (Spring Data) |
| `RestaurantReviewRepository` | `repository` | JPA `restaurant_reviews` | (Spring Data) |
| `OutboxEventRepository` | `repository` | JPA `outbox_events`: advisory lock theo transaction, lô dòng chưa gửi theo `id`, xoá theo lô dòng đã gửi trước một mốc | (Spring Data) |
| `CreateRestaurantRequest` | `dto` | Body tạo quán và gửi duyệt lại; `normalized()` trim, SĐT về `+84` | `CreateRestaurantRequestTest` |
| `ReviewNoteRequest` | `dto` | Body `reject`, `suspend` (`note`); `normalized()` trim | `ReviewNoteRequestTest` |
| `RestaurantDto` | `dto` | Nhà hàng trả về chủ quán và admin, gồm `reviewNote`, `submittedAt`, `reviewedAt` | (record) |

Resource: `api-routes.xml` (9 API), `schemas/create-restaurant.json`, `schemas/review-note.json`,
`db/migration/V1__create_restaurants.sql`, `V2__add_restaurant_review.sql`, `V3__create_outbox_events.sql`,
`application.properties`.

Sơ đồ trạng thái quán (mỗi bước một dòng `restaurant_reviews`):

```
tạo quán ──SUBMITTED──> PENDING ──approve──> ACTIVE ──suspend (lý do)──> SUSPENDED
                          │  ▲                  ▲                            │
           reject (lý do) │  │ resubmit         └─────────reactivate─────────┘
                          ▼  │ (chủ quán)
                        REJECTED
```

### fd-notification-service (`com.fooddelivery.notification`)

| Class | Package | Vai trò | Test |
|---|---|---|---|
| `NotificationApplication` | (gốc) | Entry point | (không cần) |
| `WebSocketProperties` | `config` | `notification.ws.*`: origin cho phép, role cho phép (`ADMIN`), chu kỳ ping 25s, thời gian sống 15 phút, tối đa 5 kết nối mỗi user, giới hạn thời gian gửi và bộ đệm; sai -> không khởi động | `WebSocketPropertiesTest` |
| `WebSocketConfig` | `config` | `@EnableWebSocket`: WebSocket thuần tại `/notification/ws`, kiểm tra `Origin` theo `allowed-origins` (lạ -> 403), rồi `UserHandshakeInterceptor`, rồi `NotificationSocketHandler`; path nằm trong `api-flow.exclude-paths` | (không cần) |
| `UserHandshakeInterceptor` | `websocket` | Handshake: `X-User-Id` / `X-User-Role` của gateway vào thuộc tính session; thiếu hoặc sai -> 401, role ngoài `allowed-roles` -> 403 | `UserHandshakeInterceptorTest` |
| `NotificationSocketHandler` | `websocket` | Mở kết nối: bọc `ConcurrentWebSocketSessionDecorator`, đăng ký vào `SessionRegistry`, quá số kết nối thì đóng cái cũ nhất `1008`; đóng hoặc lỗi thì gỡ; tin client gửi bị bỏ qua | `NotificationSocketHandlerTest` |
| `SessionRegistry` | `websocket` | Kết nối đang mở theo user và role (thread-safe), trả kết nối cũ nhất vượt giới hạn, `close` = gỡ + đóng | `SessionRegistryTest` |
| `NotificationPusher` | `websocket` | `@TransactionalEventListener(AFTER_COMMIT)`: `NotificationCreated` -> `NOTIFICATION_CREATED` cho kết nối của role / user nhận, `ReadStateChanged` -> `READ_STATE_CHANGED` cho kết nối của user đó; kết nối gửi lỗi bị đóng, không ném lỗi | `NotificationPusherTest` |
| `SocketHeartbeat` | `websocket` | `@Scheduled` mỗi `ping-interval`: ping từng kết nối; kết nối quá `max-lifetime` -> đóng `4001`; ping lỗi -> đóng | `SocketHeartbeatTest` |
| `SocketMessage` | `websocket` | Tin JSON server gửi: `{"type":"NOTIFICATION_CREATED","notification":{...}}`, `{"type":"READ_STATE_CHANGED"}` | (record) |
| `NotificationController` | `controller` | `GET /notification/health`; API của người nhận dưới `/notification/notifications` (`<roles>ADMIN</roles>`): danh sách, số chưa đọc, chi tiết, đọc, chưa đọc, đọc hết; người gọi từ `X-User-Id` / `X-User-Role` | `NotificationControllerTest` |
| `NotificationValidator` | `validation` | `validateList`: `size` 1-50, `before` số dương, `unreadOnly` đúng `true` / `false`, sai -> 400 `INVALID_QUERY_PARAMETERS` (mỗi tham số một field lỗi); `validateId`: `{id}` số dương, sai -> 400 `INVALID_NOTIFICATION_ID` | `NotificationValidatorTest` |
| `ClockConfig` | `config` | Bean `Clock` (UTC), để test dùng thời gian cố định | (bean) |
| `SchedulingConfig` | `config` | Bật scheduler cho `@Scheduled` | (không cần) |
| `NotificationProperties` | `config` | `notification.*`: thời gian giữ (mặc định 90 ngày), số dòng xoá mỗi lệnh; sai -> không khởi động | `NotificationPropertiesTest` |
| `KafkaConsumerConfig` | `config` | `DefaultErrorHandler` của mọi listener: `InvalidEventException` không thử lại, gửi nguyên record sang `<topic>.notification.DLT`; lỗi khác thử lại tại chỗ 1s, 2s... tối đa 30s một lần, không giới hạn; `NewTopic` của DLT (3 partition, giữ 30 ngày) | `KafkaConsumerConfigTest` |
| `RestaurantEventListener` | `event` | `@KafkaListener` `restaurant.events.v1` (group `fd-notification-service`): `x-request-id` -> `ThreadContext`; bỏ qua `event-type` khác; thiếu `event-type`, JSON hỏng, `eventVersion` lạ -> `InvalidEventException`; gọi `NotificationService` | `RestaurantEventListenerTest` |
| `NotificationCreated` | `event` | Sự kiện Spring trong transaction tạo thông báo, cho việc chạy sau commit (đẩy WebSocket) | (record) |
| `ReadStateChanged` | `event` | Sự kiện Spring trong transaction đổi trạng thái đọc của một user (chỉ khi thật sự đổi), cho việc chạy sau commit (đồng bộ các tab) | (record) |
| `NotificationService` | `service` | `createFromSubmission`: một transaction ghi `processed_events` (đã có -> không làm gì) và một thông báo `recipient_role = ADMIN`, `fromStatus` `null` -> `RESTAURANT_SUBMITTED`, `REJECTED` -> `RESTAURANT_RESUBMITTED`, giá trị khác -> `InvalidEventException`; phát `NotificationCreated`. Phía đọc: người gọi thấy thông báo gửi cho role của họ hoặc cho chính họ, khác -> 404 `NOTIFICATION_NOT_FOUND` (không lộ là có); trang theo cursor `before` (lấy thừa một dòng để biết còn trang sau); đọc / chưa đọc / đọc hết trên trạng thái của chính người gọi, gọi lại không lỗi, phát `ReadStateChanged` khi có đổi | `NotificationServiceTest` |
| `NotificationCleanupService` | `service` | `@Scheduled` (`notification.cleanup-cron`): xoá thông báo cũ hơn `notification.retention` (trạng thái đọc xoá theo nhờ `ON DELETE CASCADE`) và `processed_events` cùng tuổi, từng lô tới hết | `NotificationCleanupServiceTest` |
| `NotificationDto` | `dto` | Thông báo trả cho client: `id`, `type`, `data` (object JSON), `createdAt`, `readAt` của người gọi (`null` = chưa đọc) | `NotificationDtoTest` |
| `NotificationPage` | `dto` | Một trang: `items` mới nhất trước, `nextCursor` (`null` khi hết); kích thước mặc định 20, tối đa 50 | (record) |
| `UnreadCountDto` | `dto` | `count`: số chưa đọc của người gọi | (record) |
| `RestaurantNotificationData` | `common.model` | `data` JSON của hai loại thông báo quán (ID quán, chủ quán, tên, địa chỉ, SĐT, lúc gửi, lý do từ chối trước) | (record) |
| `Notification` | `common.model` | Entity bảng `notifications`: `type`, đúng một trong `recipientRole` / `recipientUserId`, `data` JSONB (frontend dựng câu chữ), `sourceEventId`; ID từ `IdUtils` (`EntityType.NOTIFICATION`), không sửa sau khi tạo | (entity) |
| `NotificationType` | `common.model` | `RESTAURANT_SUBMITTED`, `RESTAURANT_RESUBMITTED` | (enum) |
| `NotificationRead` | `common.model` | Entity bảng `notification_reads`: một người đã đọc một thông báo (có dòng = đã đọc) | (entity) |
| `NotificationReadId` | `common.model` | Khoá `(notification_id, user_id)` của `NotificationRead` | (record) |
| `ProcessedEvent` | `common.model` | Entity bảng `processed_events`: `eventId` của sự kiện Kafka đã xử lý, để chống trùng | (entity) |
| `NotificationRepository` | `repository` | JPA `notifications`; truy vấn theo người đọc (gửi cho role hoặc cho user, kèm `read_at` của người đó): `findVisible` (trang theo `id` giảm dần), `findVisibleById`, `countUnread`; `deleteCreatedBefore` theo lô | (Spring Data) |
| `VisibleNotification` | `repository` | Dòng kết quả: thông báo + `readAt` của người đọc | (record) |
| `NotificationReadRepository` | `repository` | JPA `notification_reads`; `insertIfAbsent`, `deleteRead`, `insertAllVisible` trả số dòng đổi, để biết trạng thái có thật sự đổi | (Spring Data) |
| `ProcessedEventRepository` | `repository` | JPA `processed_events`; `insertIfAbsent` (`ON CONFLICT DO NOTHING`) trả 0 khi sự kiện đã xử lý; `deleteProcessedBefore` theo lô | (Spring Data) |

Resource: `api-routes.xml` (7 API), `db/migration/V1__create_notifications.sql`, `application.properties`.

### fd-delivery-service, fd-chat-service

Chỉ có entry point và health check, chưa dùng `common-lib` hay API flow:

| Module | Class |
|---|---|
| `fd-delivery-service` | `DeliveryApplication`, `DeliveryController` (`GET /delivery/health`) |
| `fd-chat-service` | `ChatApplication`, `ChatController` (`GET /chat/health`) |

---

## 4. Luồng chạy

### Request từ client

```
Client ──> gateway :8080
            ├─ POST /auth/login, /auth/register  RateLimit: quá N request/IP/path -> 429 ──> auth :8081
            ├─ /auth/**   ───────────────────────────────────────────────> auth :8081
            └─ /order/**, /restaurant/**, /notification/** (cả WebSocket /notification/ws)
                          JwtAuth: cookie access_token -> AccessTokenVerifier (key từ JwksKeyProvider)
                          sai/thiếu -> 401 UNAUTHENTICATED, hết hạn -> 401 TOKEN_EXPIRED, chưa có key -> 503
                          hợp lệ -> xoá X-User-Id/X-User-Role của client, gắn từ token
                          ──> order :8083 / restaurant :8082 / notification :8086
```

WebSocket `/notification/ws` có route riêng `notification-ws-route` (`order=-1`, đích `services.notification.ws-url`)
với cùng `JwtAuth`: handshake thiếu hoặc sai token bị gateway trả 401 trước khi nâng cấp. Gateway chuyển tiếp `Origin`
nên notification vẫn kiểm tra origin; handshake bị notification từ chối (403: role, origin) tới client thành `101`
rồi đóng ngay `1002`, vì gateway nâng cấp phía client trước khi nối tới notification. Close code của notification
(`4001`, `1008`) tới client nguyên vẹn.

Mọi request qua gateway có **request ID**: `RequestIdGlobalFilter` (chạy trước mọi filter) gắn `X-Request-Id` gửi
xuống service và trả về client; `RequestIdFilter` (common-web-lib) đặt nó vào `ThreadContext` của service, log
pattern in `[requestId]`; gọi gRPC thì `RequestIdClientInterceptor` -> `RequestIdServerInterceptor` mang nó sang
service nhận. Tìm một ID là thấy mọi dòng log của request ở mọi service. Hợp đồng (tên header, định dạng) là
`RequestIds` của common-dto-lib.

Trong mỗi service Spring MVC (auth, order, restaurant, notification), request đi qua luồng của `common-api-flow-lib`:
`api-routes.xml` (404) -> `<roles>` của route so với `X-User-Role` (thiếu `X-User-Id` -> 401 `UNAUTHENTICATED`, sai
role -> 403 `ACCESS_DENIED`) -> JSON Schema (400) -> validator (400 + field lỗi) -> controller -> service (lỗi nghiệp
vụ, cần DB, quyền trên dữ liệu như "quán này có phải của người gọi") -> `ApiResponse`. Auth có thêm
`OriginCheckFilter` trước luồng này.

### Phân quyền

- **Gateway** chỉ xác thực (token hợp lệ chưa) và gắn `X-User-Id` / `X-User-Role`; không biết API nào cần role nào.
- **Role theo API** khai báo bằng `<roles>` trong `api-routes.xml` của service, tên trong `UserRole`
  (`CUSTOMER`, `RESTAURANT_OWNER`, `DRIVER`, `ADMIN`); route không có `<roles>` thì ai cũng gọi được.
- **Quyền trên dữ liệu** (sở hữu) kiểm tra trong service bằng `X-User-Id` + DB; ID chủ sở hữu luôn lấy từ header,
  không bao giờ từ body.
- Mỗi tài khoản một role. Đăng ký công khai luôn ra `CUSTOMER`; role khác hiện cấp tay bằng SQL (`postman/README.md`),
  sau này qua API admin. Đổi role thì người dùng phải đăng nhập lại để token có role mới.

### Đăng nhập và phiên (auth)

```
POST /auth/login   AuthValidator -> AuthService.login: LoginThrottleService (bị khoá -> 429) -> BCrypt (sai -> đếm, 401)
                   -> SessionService.start -> TokenService
                   -> AuthController đặt cookie access_token (JWT RS256, ngắn) + refresh_token (opaque, dài)
POST /auth/refresh SessionService: refresh token cũ hết hiệu lực, cấp cặp mới; token đã xoay bị dùng lại
                   -> 409 REFRESH_CONFLICT (tab khác vừa refresh) hoặc 401 REFRESH_TOKEN_REUSED (thu hồi cả phiên)
POST /auth/logout  SessionService.end, xoá cookie
```

Gateway và service khác kiểm tra access token **tự mình** bằng public key từ `GET /auth/.well-known/jwks.json`, không
gọi auth mỗi request.

### Gọi giữa service

Chưa có lời gọi nào. Khi có, luồng là (phần hỗ trợ của `fd-grpc-api` tự gắn vào hai đầu):

```
service gọi:   ... -> XxxGrpcClient (stub, deadline) ── gRPC, CallerServiceClientInterceptor ──>
service nhận:  GrpcLoggingInterceptor -> XxxGrpcService -> service nghiệp vụ
               BusinessException -> BusinessExceptionGrpcHandler -> status gRPC + trailer error-code
```

Lỗi của service nhận giữ nguyên mã: status + trailer `error-code` -> `BusinessException` cùng mã ở service gọi.

### Sự kiện giữa service

Sự kiện đầu tiên: `RestaurantSubmittedForReview` trên `restaurant.events.v1`, restaurant phát qua outbox,
notification nhận (`RestaurantEventListener` -> `NotificationService`) thành một thông báo cho mọi admin. Luồng chung
(quy ước chi tiết: [`docs/kafka-conventions.md`](docs/kafka-conventions.md)):

```
service phát:  request -> service nghiệp vụ (@Transactional): dữ liệu + XxxEventWriter -> bảng outbox_events
               OutboxRelay (@Scheduled): dòng chưa gửi -> Kafka topic <domain>.events.v<n> (key = ID đối tượng)
                                         chờ ack -> published_at
service nhận:  XxxEventListener (consumer group = tên module): header x-request-id -> ThreadContext
               -> service (@Transactional): processed_events (trùng thì dừng) + dữ liệu -> commit -> ack offset
               payload hỏng (InvalidEventException) -> DLT <topic>.<service nhận>.DLT; lỗi khác thử lại có backoff
```

Gửi là at-least-once: relay có thể gửi trùng, bên nhận chống trùng bằng `eventId`. Request ID đi theo header
`x-request-id`, nên một ID cho thấy log ở gateway, service phát và service nhận.

### WebSocket của notification

Chỉ server gửi xuống, mọi thao tác của người dùng đi REST. Kết nối lại thì client tải lại danh sách qua REST, nên tin
bị lỡ lúc mất kết nối không làm sai dữ liệu.

```
handshake:  trình duyệt /api/notification/ws -> Vite hoặc nginx (bỏ /api) -> gateway (JwtAuth, 401)
            -> GET /notification/ws (Upgrade) -> Origin trong notification.ws.allowed-origins (lạ -> 403)
            -> UserHandshakeInterceptor: X-User-Id / X-User-Role (thiếu -> 401, role không cho phép -> 403)
            -> NotificationSocketHandler -> SessionRegistry (quá 5 kết nối / user: đóng cái cũ nhất 1008)
đẩy:        NotificationService (@Transactional) phát NotificationCreated / ReadStateChanged
            -> commit -> NotificationPusher -> kết nối của role / user nhận (gửi lỗi: đóng kết nối đó)
giữ sống:   SocketHeartbeat mỗi 25s: ping; mở quá 15 phút (hạn access token) -> đóng 4001, client nối lại
```

Một instance giữ kết nối của chính nó; giai đoạn này chỉ chạy một notification-service nên mọi admin đều nối vào nó.

---

## 5. Database

- Mỗi service sở hữu database riêng (`FD_auth_db`, `FD_order_db`, `FD_restaurant_db`, `FD_notification_db`); service
  không đọc database
  của service khác. PostgreSQL chạy trong container `fd-postgres` (`../docker-compose.yml`); container chạy một lần
  `db-init` tạo database còn thiếu theo `../docker/postgres/create-databases.sql` ở mỗi lần `up`; bảng do Flyway tạo.
- Cấu trúc chỉ đổi qua migration Flyway trong `src/main/resources/db/migration` của service đó; Hibernate
  `ddl-auto=validate`. Quy tắc chi tiết trong `CLAUDE.md`.
- `FD_auth_db`: bảng `users`, `refresh_tokens` (V1; V2 thêm unique `phone_number`), `login_failures` (V3).
  `DataCleanupService` xoá định kỳ phiên đã chết quá 7 ngày và dòng `login_failures` hết tác dụng; phiên còn sống
  không bao giờ bị đụng tới (token đã bị thay của nó cần để phát hiện token bị đánh cắp). `users.role` bắt buộc,
  `CHECK` theo tên `UserRole` (V4).
- `FD_restaurant_db`: bảng `restaurants` (V1), `owner_user_id` unique (mỗi chủ quán một quán, không khoá ngoại vì
  user nằm ở database khác), `status` `CHECK` theo `RestaurantStatus`. V2 chuẩn bị cho việc admin duyệt quán: thêm
  `REJECTED` (bắt buộc có `review_note`), `submitted_at`, `reviewed_at` / `reviewed_by`, và bảng lịch sử
  `restaurant_reviews` (mỗi bước duyệt một dòng, không sửa, không xoá).
  Cột duyệt do `RestaurantService` (gửi duyệt) và `RestaurantReviewService` (quyết định của admin) ghi; ID của
  `restaurant_reviews` là `EntityType.RESTAURANT_REVIEW` (mã 7). V3: bảng `outbox_events` (transactional outbox,
  `docs/kafka-conventions.md` mục 5), ID identity theo thứ tự ghi, `event_id` unique, index một phần cho dòng chưa
  gửi; giờ là `TIMESTAMPTZ` (`Instant`).
- `FD_notification_db` (V1): `notifications` (ID `EntityType.NOTIFICATION` (mã 8), tăng theo thời gian tạo; `CHECK`
  đúng một người nhận: `recipient_role` theo tên `UserRole` hoặc `recipient_user_id`, không khoá ngoại vì user ở
  database khác; `type` `CHECK` theo `NotificationType`; `data` JSONB; index theo người nhận + `id` giảm dần),
  `notification_reads` (khoá `(notification_id, user_id)`, khoá ngoại `ON DELETE CASCADE`), `processed_events`
  (`event_id` khoá chính). Mọi giờ là `TIMESTAMPTZ` (`Instant`). `NotificationCleanupService` xoá định kỳ thông báo
  cũ hơn 90 ngày (cấu hình được) cùng trạng thái đọc của chúng, và `processed_events` cùng tuổi.

---

## 6. Điểm mở rộng và cấu hình

- Cấu hình ba lớp (quy tắc: mục "File cấu hình" của `CLAUDE.md`): `application.properties` của mỗi service (trên git,
  trong jar, không chứa bí mật, mô tả từng property; `GrpcConventionsTest` đọc file này), `../docker/config/` (ghi đè
  khi chạy trong Docker), `../.env` (bí mật, đọc qua `spring.config.import` hoặc biến môi trường). Nhóm chính: `auth.*`
  (`AuthProperties`: JWT, cookie, thời hạn token, origin cho phép), `auth.login.*` (`LoginThrottleProperties`),
  `auth.cleanup.*` (`CleanupProperties`, lịch chạy `auth.cleanup.cron`), `restaurant.outbox.*` (`OutboxProperties`,
  lịch chạy `poll-interval`, `cleanup-cron`), `notification.*` (`NotificationProperties`, lịch chạy
  `notification.cleanup-cron`), `notification.ws.*` (`WebSocketProperties`, lịch ping
  `notification.ws.ping-interval`), `gateway.auth.*` (`GatewayAuthProperties`),
  `gateway.rate-limit.*` (`RateLimitProperties`), `api-flow.*` (thư viện).
- Route của gateway: `spring.cloud.gateway.server.webflux.routes[*]` trong `application.properties` của gateway; route
  cần đăng nhập thêm `filters[0]=JwtAuth`, route cần chống spam thêm `RateLimit`.
- Thêm API gRPC: làm đúng theo [`docs/grpc-conventions.md`](docs/grpc-conventions.md) (mẫu code từng file,
  thứ tự các bước). `GrpcConventionsTest` (common-lib) fail nếu proto hay class gRPC sai quy ước. Xử lý lỗi, log,
  header caller, deadline mặc định và cấu hình an toàn của server có sẵn nhờ `fd-grpc-api`, service không viết lại.
- Thêm sự kiện Kafka: làm đúng theo [`docs/kafka-conventions.md`](docs/kafka-conventions.md) (hợp đồng trong
  `fd-event-api`, outbox ở bên phát, chống trùng và DLT ở bên nhận). Địa chỉ broker theo lớp cấu hình: lớp 1
  `localhost:9094` (service chạy trên máy), lớp 2 `kafka:9092` (trong Docker).

---

## 7. Hợp đồng không được phá

- **Header danh tính**: service phía sau gateway tin `X-User-Id` / `X-User-Role` do gateway gắn; gateway luôn xoá bản
  client gửi. Port nội bộ (8081-8086, và port gRPC khi có) không được mở ra ngoài: chúng chỉ nghe trên `127.0.0.1`
  (`server.address`, `spring.grpc.server.address`), chỉ gateway nghe trên mọi địa chỉ. Trong Docker chúng nghe
  `0.0.0.0` nhưng không được publish trong `../docker-compose.yml`; chỉ nginx (frontend) được publish.
- **Role**: tên trong `UserRole` (common-dto-lib) nằm trong `users.role`, claim `role`, header `X-User-Role` và thẻ
  `<roles>`; không đổi tên hay xoá role đã có. Thêm role: hằng số mới + migration nới `ck_users_role`.
- **Access token**: RS256, `kid` khớp JWKS, claim `sub` (user ID), `role`, `iss`, `iat`, `exp`, `jti`. Đổi ở `TokenService` thì phải
  đổi `AccessTokenVerifier` của gateway.
- **Cookie**: tên `access_token`, `refresh_token` và thuộc tính (`HttpOnly`, `SameSite`, `Secure`, `Path`) trong
  `AuthCookies`; frontend dựa vào chúng.
- **gRPC**: `.proto` đã commit chỉ thêm field mới, không đổi số/kiểu field cũ, field bỏ đi thì `reserved`; package có
  version (`fooddelivery.<service>.v1`). Lỗi nghiệp vụ trả trailer `error-code` (`GrpcMetadataKeys`).
- **Sự kiện Kafka** (`docs/kafka-conventions.md`): tên topic `<domain>.events.v<n>`, key = ID đối tượng (thứ tự theo
  key), envelope JSON (`eventId`, `eventType`, `eventVersion`, `occurredAt` UTC, `producer`, `data`), header
  `event-type` và `x-request-id`. Đã phát thì chỉ thêm field vào `data`, không đổi tên, kiểu hay xoá field, không đổi
  tên sự kiện; đổi phá vỡ thì tăng `eventVersion` hoặc topic `.v2`. Message còn trong topic tới hết thời gian giữ, bên
  nhận có thể chạy bản cũ.
- **Mã lỗi** gửi client (`USER_ALREADY_EXISTS`, `TOKEN_EXPIRED`, `AUTH_UNAVAILABLE`, `INVALID_STATUS_TRANSITION`,
  `NOTIFICATION_NOT_FOUND`, `INVALID_NOTIFICATION_ID`, `INVALID_QUERY_PARAMETERS`...): client và service khác rẽ nhánh
  theo chúng.
- **WebSocket `/notification/ws`** (frontend dựa vào): tin JSON `SocketMessage` với `type` `NOTIFICATION_CREATED`
  (kèm `notification` cùng dạng với REST) hoặc `READ_STATE_CHANGED`; close code `4001` (hết thời gian sống, nối lại
  sau khi refresh token) và `1008` (quá số kết nối của một user). Chỉ thêm loại tin hay field mới, không đổi tên.
- **Migration đã commit** không sửa, không xoá.

---

## 8. Việc thường gặp: sửa ở đâu

| Việc | Sửa ở | Lưu ý |
|---|---|---|
| Thêm API vào một service | `api-routes.xml`, `schemas/*.json`, `validation/*Validator`, controller, service | Theo "Luồng xử lý một API" trong `CLAUDE.md`; API cần đăng nhập thì thêm `<roles>`; thêm file cURL `postman/<module>/<METHOD>_<path>.txt` (`/` thành `_`) |
| Đổi role được gọi một API | `<roles>` của route trong `api-routes.xml` | Quyền trên dữ liệu (sở hữu) vẫn kiểm tra trong service |
| Cho client gọi API qua gateway | `routes[*]` trong `application.properties` của gateway | Cần đăng nhập thì thêm `JwtAuth`; dễ bị spam (login, đăng ký, gửi OTP...) thì thêm `RateLimit` |
| Đổi bảng / thêm cột | Migration mới `V<n>__...sql` + entity cùng commit | Không sửa migration cũ |
| Gọi service khác | Client `XxxGrpcClient` trong `client/` của service gọi, bọc stub gRPC; không dùng HTTP | Ánh xạ lỗi thành `BusinessException`, có deadline |
| Thêm API gRPC | Theo `docs/grpc-conventions.md`: `.proto` trong `fd-grpc-api/src/main/proto/<service>/v1/` + `XxxGrpcService` (server) + `GrpcClientConfig` và `XxxGrpcClient` (client) | Starter `spring-boot-starter-grpc-server` / `-client` chỉ `groupId` + `artifactId` (version, exclusion Logback lấy từ `pom.xml` gốc); `GrpcConventionsTest` kiểm tra quy ước |
| Đổi xử lý lỗi / log / header chung của gRPC | `fd-grpc-api`, package `com.fooddelivery.grpc.support` | Áp dụng cho mọi service có gRPC |
| Phát một sự kiện | Theo `docs/kafka-conventions.md`: record trong `fd-event-api` + `XxxEventWriter` gọi trong transaction nghiệp vụ; service chưa có outbox thì thêm migration `outbox_events`, `OutboxRelay`, `KafkaTopicConfig` | Không gọi `KafkaTemplate` trong request; chỉ thêm field vào sự kiện đã phát |
| Nhận một sự kiện | Theo `docs/kafka-conventions.md`: `XxxEventListener` + service ghi `processed_events` trong cùng transaction; `KafkaConsumerConfig` (backoff, DLT) | Group = tên module; việc ngoài DB chạy sau commit |
| Đổi nội dung access token | `TokenService` (auth) **và** `AccessTokenVerifier` (gateway) | Hai bên cùng thứ tự kiểm tra |
| Thêm service mới | Module `fd-xxx-service` + `<module>` trong `pom.xml` gốc + route ở gateway | Dùng `common-lib`; cập nhật mục 2, 3 của file này và bảng port trong README |

---

## 9. Test và kiểm thử

- Unit test mỗi service: `./mvnw test -pl <module>`; cả repo: `./mvnw clean install`. Quy tắc và mức độ test trong
  `CLAUDE.md`. Không dùng tài nguyên thật: Mockito, `HttpServer` cục bộ, gRPC in-process, `KafkaTemplate` mock và
  `ConsumerRecord` dựng tay, `Clock` cố định. Sự kiện Kafka giữa service kiểm bằng tay với Docker
  (`docs/kafka-conventions.md` mục 10).
- Test dùng chung trong gateway: `AccessTokenVerifierTestSupport` (tạo khoá và token mẫu).
- Kiểm thử ghép nối: mỗi API HTTP một file cURL trong `postman/<module>/` (cách dùng: `postman/README.md`).
- Checklist nghiệm thu theo từng phần: `docs/auth-login-checklist.md`, `docs/gateway-grpc-checklist.md` (nhật ký giai
  đoạn trước, gRPC `GetUser` trong đó đã bị xoá), `docs/grpc-hardening-checklist.md`,
  `docs/restaurant-role-checklist.md`.
- `ArchitectureDocTest` (common-lib): mọi module và mọi class trong `src/main/java` phải được nhắc trong file này.
- Test gRPC của service dùng `InProcessGrpcServer` (test jar của fd-grpc-api, `<type>test-jar</type>`): server
  in-process có đúng các interceptor của service đang chạy; mẫu trong `docs/grpc-conventions.md`.
- `GrpcConventionsTest` (common-lib, quy tắc trong `GrpcConventions`): mọi `.proto` và class gRPC theo
  `docs/grpc-conventions.md`. Fail thì sửa code cho đúng quy ước, không sửa test.
