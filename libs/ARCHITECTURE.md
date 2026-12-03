# Kiến trúc food-delivery-libs

Bản đồ cấu trúc của thư viện: **được xây thế nào, sửa ở đâu**. Cách *dùng* thư viện (cấu hình, ví dụ cho service) nằm
trong [README.md](README.md) và README của từng module; file này không chép lại.

Đọc file này trước khi thêm, xoá, đổi tên, di chuyển class/package/module, hay đổi một hợp đồng ở mục 6. Mọi thay đổi
như vậy phải cập nhật file này trong cùng commit (xem `CLAUDE.md`). `ArchitectureDocTest` (common-id-lib) fail nếu một
class hoặc module trong `src/main` không được nhắc tới ở đây.

---

## 1. Tổng quan

Bốn thư viện Maven dùng chung cho các microservice Spring Boot của Food Delivery, cùng version `1.0.0-SNAPSHOT`, cài
vào `~/.m2` bằng `mvn install`. Backend (`food-delivery-backend`, thư mục `../backend`) kéo cả bốn qua module `common-lib`.

Chúng giải quyết ba việc, để service chỉ viết nghiệp vụ:

- **Một format response cho mọi API**, thành công và lỗi (`ApiResponse`), kể cả lỗi bất ngờ.
- **Một luồng xử lý request chuẩn**: API phải được khai báo trong `api-routes.xml`, body kiểm tra bằng JSON Schema, rồi
  validator nghiệp vụ, rồi mới tới controller.
- **ID 14 chữ số** sinh theo thời gian, đọc ngược được loại đối tượng.

Công nghệ: Java 21, Spring Boot 4.1.2 (version dependency lấy từ `spring-boot-dependencies` trong `pom.xml` gốc),
Jackson 3 (`tools.jackson.*`; annotation vẫn là `com.fasterxml.jackson.annotation`), Log4j2 API, Maven (`mvn`).

---

## 2. Module và phụ thuộc

```
common-id-lib                                         Java thuần, không phụ thuộc gì

common-dto-lib  ◄──  common-web-lib  ◄──  common-api-flow-lib
 Java thuần +         spring-web,           spring-webmvc,
 jackson-annotations  servlet, autoconfig   jackson-dataformat-xml, autoconfig
```

| Module | Package gốc | Vai trò | Dùng được ở |
|---|---|---|---|
| `common-id-lib` | `com.fooddelivery.id` | Sinh / giải mã ID | Mọi nơi, kể cả gateway WebFlux |
| `common-dto-lib` | `com.fooddelivery.dto` | Model response thuần | Mọi nơi, kể cả gateway WebFlux |
| `common-web-lib` | `com.fooddelivery.web` | Phần Spring MVC của response: dựng, ghi, xử lý exception | Service Spring MVC |
| `common-api-flow-lib` | `com.fooddelivery.apiflow` | Luồng xử lý request (routes, schema, validator) | Service Spring MVC |

Quy tắc phụ thuộc (không được phá):

- Chỉ phụ thuộc theo chiều mũi tên. `common-dto-lib` và `common-id-lib` **không** được kéo Spring vào, vì gateway WebFlux
  dùng chúng; `common-web-lib` không biết gì về `common-api-flow-lib`.
- Servlet API luôn là `provided`: container của service cung cấp.
- Version dependency khai báo ở `<dependencyManagement>` của `pom.xml` gốc, module không ghi version riêng.

---

## 3. Bản đồ class

Mỗi class một dòng. **Lúc chạy**: *startup* (khi service khởi động) hoặc *request* (mỗi request). Cột Test là class
test cùng package trong `src/test/java`.

### common-id-lib (`com.fooddelivery.id.entity`)

| Class | Vai trò | Lúc chạy | Test |
|---|---|---|---|
| `IdUtils` | Sinh ID `<epoch giây 10 số><mã loại 1 số><sequence 3 số>`, giải mã từng phần. Thread-safe, tối đa 1000 ID/giây/JVM | request | `IdUtilsTest` |
| `EntityType` | Loại đối tượng sở hữu ID và mã 1 chữ số của nó; `fromCode`, `fromName` | request | `EntityTypeTest` |

### common-dto-lib (`com.fooddelivery.dto.response`, `com.fooddelivery.dto.requestid`, `com.fooddelivery.dto.auth`)

| Class | Vai trò | Test |
|---|---|---|
| `ApiResponse` | Record body của mọi response; factory `success`, `ok`, `page`, `error`; `withStatus` gắn HTTP status. Bất biến (copy list `errors` và item của `page`) | `ApiResponseTest`, `ApiResponseJsonTest` (format JSON) |
| `ApiStatus` | Enum các HTTP status được phép dùng, kèm `code` và message mặc định | `ApiStatusTest` |
| `FieldErrorDetail` | Một phần tử của `errors`: `field` + `message` | (record không logic) |
| `PageMeta` | Thông tin phân trang trong `meta`; `of` tính `totalPages` | `PageMetaTest` |
| `UserRole` | Role của tài khoản (`CUSTOMER`, `RESTAURANT_OWNER`, `DRIVER`, `ADMIN`): giá trị của `users.role`, claim `role`, header `X-User-Role`, thẻ `<roles>`; `fromName` trả `null` nếu sai tên | `UserRoleTest` |
| `RequestIds` | Hợp đồng request ID dùng chung cho gateway, HTTP và gRPC: header `X-Request-Id`, khoá `requestId` của `ThreadContext`, định dạng hợp lệ, `orGenerate` | `RequestIdsTest` |

### common-web-lib (`com.fooddelivery.web`)

| Class | Package | Vai trò | Lúc chạy | Test |
|---|---|---|---|---|
| `CommonWebAutoConfiguration` | `autoconfigure` | Đăng ký `GlobalExceptionHandler`, `ApiResponseWriter` và `RequestIdFilter` (bean `requestIdFilter`, `HIGHEST_PRECEDENCE`) cho service servlet; nhường bean của service | startup | `CommonWebAutoConfigurationTest` |
| `BusinessException` | `exception` | Lỗi nghiệp vụ có chủ đích: status 4xx/5xx, mã lỗi, message, danh sách field lỗi | request | `BusinessExceptionTest` |
| `GlobalExceptionHandler` | `exception` | `@RestControllerAdvice` thứ tự thấp nhất: `BusinessException` -> body của nó; lỗi Spring có status -> status đó; còn lại -> 500 không lộ chi tiết | request | `GlobalExceptionHandlerTest` |
| `ResponseHandler` | `handler` | Cách duy nhất controller dựng `ResponseEntity<ApiResponse<T>>`; gắn `path` từ request hiện tại | request | `ResponseHandlerTest` |
| `ApiResponseWriter` | `handler` | Ghi `ApiResponse` thẳng ra servlet response, cho filter/interceptor (nơi không có controller) | request | `ApiResponseWriterTest` |
| `RequestIdFilter` | `requestid` | Filter đầu tiên: request ID (header `X-Request-Id` của gateway, thiếu/sai thì tạo mới) vào `ThreadContext` trong lúc xử lý và vào response header; giữ cho error/async dispatch; trả lại giá trị cũ của thread | request | `RequestIdFilterTest` |

### common-api-flow-lib (`com.fooddelivery.apiflow`)

| Class | Package | Vai trò | Lúc chạy | Test |
|---|---|---|---|---|
| `ApiFlowAutoConfiguration` | `autoconfigure` | Điểm vào: tạo mọi bean của luồng, đăng ký filter, interceptor, argument resolver | startup | `ApiFlowAutoConfigurationTest` |
| `ApiFlowProperties` | `autoconfigure` | Bind `api-flow.*` (kể cả tên header user ID / role); `resolveExcludePaths` = `/error` + mặc định + cấu hình | startup | `ApiFlowPropertiesTest` |
| `ApiFlowConfigException` | `exception` | Lỗi cấu hình routes, gom mọi vấn đề trong một lần; service không khởi động | startup | `ApiFlowConfigExceptionTest` |
| `ApiFlowConfigFailureAnalyzer` | `exception` | Biến `ApiFlowConfigException` thành báo cáo "APPLICATION FAILED TO START" dễ đọc | startup | `ApiFlowConfigFailureAnalyzerTest` |
| `ApiFlowErrorCode` | `exception` | Mã lỗi của luồng: `PAYLOAD_TOO_LARGE`, `API_NOT_FOUND`, `UNAUTHENTICATED`, `ACCESS_DENIED`, `INVALID_REQUEST_BODY`, `REQUEST_VALIDATION_FAILED` | request | (enum không logic; kiểm qua test filter/interceptor/end-to-end) |
| `ApiRegistry` | `route` | Đọc `api-routes.xml`, kiểm tra từng route (cả `<roles>` theo `UserRole`), nạp JSON Schema; `getRoute(method, path)` (path chính xác trước, rồi pattern cụ thể nhất) | startup + request | `ApiRegistryTest` |
| `ApiRouteVerifier` | `route` | `SmartInitializingSingleton`: đối chiếu routes với controller, mọi endpoint phải được khai báo hoặc exclude, resolve `<validator>` thành `ResolvedValidator` | startup | `ApiRouteVerifierTest` |
| `RouteDefinition` | `route` | Một `<route>` đã kiểm tra: method, path pattern, roles (rỗng = ai cũng gọi được), schema, validator; tách path variable | request | `RouteDefinitionTest` |
| `ApiConfigWrapper` | `route.xml` | Binding XML thô của file routes (Jackson XML), chưa kiểm tra gì | startup | (kiểm qua `ApiRegistryTest`) |
| `JsonSchemaUtil` | `validation` | JSON Schema tối giản (`type`, `required`, `properties`, `items`, `additionalProperties`); từ chối keyword khác lúc startup | startup + request | `JsonSchemaUtilTest` |
| `ResolvedValidator` | `validation` | Bean + method validator đã resolve; gọi và gỡ `InvocationTargetException` | request | `ResolvedValidatorTest` |
| `ApiRequest` | `request` | View chỉ đọc của request (user ID / role từ header gateway, param, header, cookie, body field, path variable, body thành DTO); tham số của validator và controller | request | `ApiRequestTest` |
| `RequestValue` | `request` | Một giá trị text của request, chuyển kiểu `asInt`, `asLong`...; không bao giờ `null` | request | `RequestValueTest` |
| `RequestPaths` | `web` | Path của request không kèm context path, dùng để tra route | request | `RequestPathsTest` |
| `ApiFlowExceptionHandler` | `web.advice` | Sai method trên path đã có -> 404 `API_NOT_FOUND` thay vì 405 (path exclude giữ 405) | request | `ApiFlowExceptionHandlerTest` |
| `RequestCachingFilter` | `web.filter` | Bước đầu: cache body JSON, giới hạn `api-flow.max-body-size` (413) | request | `RequestCachingFilterTest` |
| `CachedBodyHttpServletRequest` | `web.filter` | Wrapper giữ body trong bộ nhớ để đọc nhiều lần | request | `CachedBodyHttpServletRequestTest` |
| `ApiFlowInterceptor` | `web.interceptor` | Lõi của luồng: route khai báo? -> role (`<roles>`) -> schema -> validator; từ chối thì ghi lỗi bằng `ApiResponseWriter` | request | `ApiFlowInterceptorTest` |
| `ApiRequestArgumentResolver` | `web.resolver` | Cho controller nhận tham số `ApiRequest` (dùng lại instance validator đã thấy) | request | `ApiRequestArgumentResolverTest` |

### File resource đăng ký với Spring Boot

| File | Nội dung |
|---|---|
| `common-web-lib/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` | `CommonWebAutoConfiguration` |
| `common-api-flow-lib/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` | `ApiFlowAutoConfiguration` |
| `common-api-flow-lib/src/main/resources/META-INF/spring.factories` | `ApiFlowConfigFailureAnalyzer` (FailureAnalyzer) |

---

## 4. Luồng chạy

### Lúc service khởi động

```
CommonWebAutoConfiguration        GlobalExceptionHandler, ApiResponseWriter (dùng ObjectMapper của service),
                                  RequestIdFilter đăng ký ở HIGHEST_PRECEDENCE
        │ (after)
ApiFlowAutoConfiguration
  ├─ ApiRegistry                  đọc api-routes.xml, kiểm tra route, nạp schema (JsonSchemaUtil.loadSchema)
  ├─ RequestCachingFilter         đăng ký ở HIGHEST_PRECEDENCE + 10
  ├─ ApiFlowInterceptor           đăng ký cho mọi path trừ resolveExcludePaths()
  ├─ ApiRequestArgumentResolver
  ├─ ApiFlowExceptionHandler
  └─ ApiRouteVerifier             sau khi mọi singleton được tạo: routes <-> controller, resolve validator
                                  có lỗi -> ApiFlowConfigException -> FailureAnalyzer -> service không khởi động
```

### Mỗi request

```
RequestIdFilter           request ID vào ThreadContext (log %X{requestId}) và response header X-Request-Id
RequestCachingFilter      body JSON > max-body-size                 -> 413 PAYLOAD_TOO_LARGE
DispatcherServlet         sai method trên path có controller        -> ApiFlowExceptionHandler -> 404 API_NOT_FOUND
ApiFlowInterceptor        (bỏ qua nếu path bị exclude)
  1. ApiRegistry.getRoute(method, RequestPaths.withinApplication)  không có -> 404 API_NOT_FOUND
  2. handler không phải controller method                          -> 404 API_NOT_FOUND
  3. <roles>: thiếu header user ID                                 -> 401 UNAUTHENTICATED
              role trong header không thuộc <roles>                -> 403 ACCESS_DENIED
  4. <schema>: JsonSchemaUtil.validate                             sai -> 400 INVALID_REQUEST_BODY
  5. <validator>: ResolvedValidator.validate(ApiRequest)           ném BusinessException -> lỗi của nó
                                                                   trả false -> 400 REQUEST_VALIDATION_FAILED
Controller                nhận ApiRequest (ApiRequestArgumentResolver), trả ResponseHandler.generateResponse(...)
Exception bất kỳ          GlobalExceptionHandler -> ApiResponse lỗi
```

Lỗi do filter/interceptor tự trả được ghi bằng `ApiResponseWriter`; lỗi từ controller trở đi đi qua
`GlobalExceptionHandler`. Cả hai cho cùng một format.

---

## 5. Điểm mở rộng cho service

- **Property `api-flow.*`** (`ApiFlowProperties`): `routes-location`, `max-body-size`, `exclude-paths`,
  `use-default-excludes`. Chi tiết trong README của `common-api-flow-lib`.
- **Thay bean** (auto-configuration dùng `@ConditionalOnMissingBean`): `ApiRegistry`, `ApiFlowInterceptor`,
  `ApiFlowExceptionHandler`, bean tên `requestCachingFilter`, `GlobalExceptionHandler`, `ApiResponseWriter`, bean tên
  `requestIdFilter`.
- **`@RestControllerAdvice` riêng của service** luôn thắng: `GlobalExceptionHandler` có thứ tự thấp nhất,
  `ApiFlowExceptionHandler` ngay trên nó.

---

## 6. Hợp đồng không được phá

Đổi những thứ dưới đây là đổi hành vi của **mọi service và client**. Chỉ làm khi có chủ đích, cập nhật README + file
này, và build lại backend.

- **Format JSON của `ApiResponse`**: tên field, thứ tự (`@JsonPropertyOrder`), field nào bị bỏ khi `null`/rỗng.
  `ApiResponseJsonTest` khoá lại.
- **Mã lỗi gửi cho client**: `code` của `ApiStatus` và tên của `ApiFlowErrorCode`. Client rẽ nhánh theo chúng.
- **Định dạng ID** và **mã của `EntityType`**: đã nằm trong dữ liệu lưu trong DB; không bao giờ đổi mã cũ, loại mới
  dùng mã chưa dùng (1-9).
- **Request ID** (`RequestIds`): header `X-Request-Id` (gRPC: `x-request-id`), khoá `requestId` của `ThreadContext`
  mà log pattern của backend in ra, định dạng hợp lệ. Gateway, filter HTTP và interceptor gRPC của backend cùng dựa
  vào chúng.
- **Role và header user** (`UserRole`, `api-flow.user-id-header` / `user-role-header` mặc định `X-User-Id` /
  `X-User-Role`): tên role nằm trong DB và token đã phát, không đổi tên hay xoá; header phải trùng với header gateway
  gắn. Thư viện tin header như nhận được, vì gateway xoá bản client gửi và service chỉ nghe địa chỉ nội bộ.
- **Thứ tự ưu tiên exception handler**: advice của service > `ApiFlowExceptionHandler` > `GlobalExceptionHandler`.
- **Không lộ chi tiết lỗi**: lỗi 500 chỉ trả code/message mặc định, chi tiết chỉ nằm trong log.
- **Kiểm tra lúc startup thay vì lúc request**: routes, schema, validator sai thì service không khởi động, không để lỗi
  hiện ra ở request đầu tiên.

---

## 7. Việc thường gặp: sửa ở đâu

| Việc | Sửa ở | Lưu ý |
|---|---|---|
| Thêm loại đối tượng có ID | `EntityType` | Mã mới chưa dùng; cập nhật `EntityTypeTest` |
| Thêm HTTP status cho API | `ApiStatus` | Thêm `code` mặc định; cập nhật bảng trong `ApiStatusTest` |
| Thêm mã lỗi của luồng | `ApiFlowErrorCode` | Javadoc của enum + README api-flow |
| Hỗ trợ thêm keyword JSON Schema | `JsonSchemaUtil` (`CHECKED_KEYWORDS`, `checkKeywords`, `matches`) | Phải kiểm tra lúc `loadSchema` lẫn lúc `validate` |
| Thêm bước kiểm tra lúc startup | `ApiRegistry` (không cần Spring) hoặc `ApiRouteVerifier` (cần Spring context) | Gom lỗi vào danh sách, ném `ApiFlowConfigException` một lần |
| Thêm bước kiểm tra mỗi request | `ApiFlowInterceptor` | Từ chối bằng `ApiResponseWriter` + `ApiFlowErrorCode` |
| Thêm property `api-flow.*` | `ApiFlowProperties` + `ApiFlowAutoConfiguration` | Ghi mặc định trong Javadoc và README |
| Thêm bean tự động cho service | `ApiFlowAutoConfiguration` / `CommonWebAutoConfiguration` | `@ConditionalOnMissingBean`; test bằng context runner |
| Thêm module mới | Theo mục "Thêm thư viện mới" trong `README.md` | Thêm vào mục 2 và 3 của file này |

Sau khi đổi API công khai: `mvn install` ở đây, rồi `./mvnw clean install` ở backend để chắc không vỡ.

---

## 8. Test

- Mỗi class có logic có `<TênClass>Test` cùng package; quy tắc và mức độ test trong `CLAUDE.md`.
- Chạy: `mvn test` (cả repo) hoặc `mvn test -pl <module>`; `mvn install` chạy test rồi cài vào `~/.m2`.
- `common-api-flow-lib` có thêm:
  - `ApiFlowEndToEndTest`: MockMvc qua filter -> interceptor -> validator -> controller, trên app mẫu
    `testapp/flow` (`FlowTestConfig`, `ItemController`, `ItemValidator`) với `routes/flow/flow-routes.xml`.
  - `testapp/verifier`: controller và validator mẫu (đúng và cố tình sai) cho `ApiRouteVerifierTest`, với các file
    `routes/verifier/*.xml`.
  - `routes/registry/*.xml`, `schemas/util/*.json`: file cấu hình đúng/sai cho `ApiRegistryTest`, `JsonSchemaUtilTest`.
- `ArchitectureDocTest` (common-id-lib): mọi class top-level trong `src/main/java` và mọi module phải được nhắc trong
  file này.
