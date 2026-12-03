Ở# common-api-flow-lib

Thư viện xử lý luồng request API dùng chung cho các service Spring MVC. Lib giúp mỗi service:

- **Đăng ký API tập trung** trong file `api-routes.xml`. API nào không khai báo thì bị chặn.
- **Kiểm tra cấu trúc body** bằng JSON Schema: đủ field, đúng kiểu dữ liệu, đúng cấu trúc lồng nhau/mảng.
- **Giới hạn role được gọi** từng API (`<roles>`), đọc từ header gateway gắn sau khi kiểm tra token.
- **Gọi validator nghiệp vụ** của service, khai báo theo từng API.
- **Giới hạn kích thước body JSON** để không bị làm sập bằng body lớn.

Lib là một Spring Boot starter: thêm dependency là tự chạy, không cần viết thêm code cấu hình.

> Chỉ dùng cho service **Spring MVC (servlet)**. Service WebFlux (ví dụ Spring Cloud Gateway) sẽ tự bỏ qua lib.

---

## Luồng xử lý một request

```
Request
  │
  ▼
RequestCachingFilter      Body JSON: đọc và cache lại (tối đa max-body-size, vượt quá → 413)
  │                       Content type khác (multipart, form, file): đi thẳng qua
  ▼
Path có trong danh sách loại trừ? ── có ──► Controller (bỏ qua toàn bộ các bước dưới)
  │ không
  ▼
ApiFlowInterceptor
  (api-routes.xml đã được kiểm tra lúc khởi động, xem mục "Kiểm tra cấu hình lúc khởi động")
  1. Tìm route trong api-routes.xml theo method + path     không thấy → 404
     (path không kèm server.servlet.context-path; sai method trên path đã có cũng → 404,
     trừ path trong exclude-paths giữ 405)
  2. Có controller xử lý path này không?                   không có  → 404
  3. Route có <roles>: header X-User-Id có không?          không có  → 401
     Role trong header X-User-Role thuộc <roles>?          không     → 403
  4. Route có <schema>: kiểm tra body theo JSON Schema     sai       → 400
  5. Route có <validator>: gọi hàm validate của service    trả false → 400
     (nhận path variable, query param, header và body)
  ▼
Controller
```

---

## Cấu trúc package

```
com.fooddelivery.apiflow
├── autoconfigure/       Tự cấu hình Spring Boot
│   ├── ApiFlowAutoConfiguration      Khai báo các bean của lib
│   └── ApiFlowProperties             Cấu hình api-flow.*
├── route/               Quản lý route trong api-routes.xml
│   ├── ApiRegistry                   Đọc api-routes.xml, tìm route theo method + path
│   ├── RouteDefinition               Thông tin một route
│   ├── ApiRouteVerifier              Đối chiếu route với controller, resolve validator lúc khởi động
│   └── xml/ApiConfigWrapper          Model map file XML
├── request/
│   ├── ApiRequest                    Thông tin request truyền vào validator/controller (method, path, URL, user, param, header, body, path variable)
│   └── RequestValue                  Giá trị param/header/cookie/path variable, chuyển kiểu bằng asString()/asInt()/asLong()
├── validation/          Kiểm tra request
│   ├── JsonSchemaUtil                Kiểm tra body theo JSON Schema
│   └── ResolvedValidator             Gọi validator nghiệp vụ của service
├── exception/           Lỗi cấu hình lúc khởi động
│   ├── ApiFlowConfigException
│   └── ApiFlowConfigFailureAnalyzer  In lỗi dạng "APPLICATION FAILED TO START"
└── web/
    ├── filter/          RequestCachingFilter, CachedBodyHttpServletRequest (cache body JSON)
    ├── interceptor/     ApiFlowInterceptor (route → role → schema → validator)
    └── resolver/        ApiRequestArgumentResolver (cho phép controller nhận tham số ApiRequest)
```

Response lỗi của filter và interceptor được ghi bằng bean `ApiResponseWriter` của
[common-web-lib](../common-web-lib/README.md).

---

## Cài đặt

Các service trong dự án đã có lib này qua `common-lib`, không cần làm gì thêm.

Nếu một service muốn dùng trực tiếp:

```xml
<dependency>
    <groupId>com.fooddelivery</groupId>
    <artifactId>common-api-flow-lib</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

---

## Bắt đầu nhanh

Ví dụ thêm API `POST /orders/{id}/items` cho service order.

### Bước 1: Khai báo route trong `src/main/resources/api-routes.xml`

File này **bắt buộc** phải có ở mọi service dùng lib. Thiếu file thì service không khởi động được.

```xml
<?xml version="1.0" encoding="UTF-8"?>
<routes>
    <route>
        <method>POST</method>
        <path>/orders/{id}/items</path>
        <roles>CUSTOMER</roles>
        <schema>schemas/add-order-item.json</schema>
        <validator>com.fooddelivery.order.validation.OrderValidator.validateAddItem</validator>
        <controller>OrderController</controller>
    </route>

    <!-- API không cần kiểm tra body thì để trống schema và validator -->
    <route>
        <method>GET</method>
        <path>/orders/{id}</path>
        <schema></schema>
        <validator></validator>
        <controller>OrderController</controller>
    </route>
</routes>
```

| Thẻ | Bắt buộc | Ý nghĩa |
|---|---|---|
| `<method>` | Có | `GET`, `POST`, `PUT`, `DELETE`... |
| `<path>` | Có | Đường dẫn API, cùng cú pháp với `@GetMapping`/`@PostMapping` của Spring. Hỗ trợ biến (`{id}`, `{id:\d+}`) và wildcard (`*`, `**`). Nếu có cả `/orders/new` và `/orders/{id}` thì path cụ thể hơn được ưu tiên. |
| `<roles>` | Không | Các role được gọi API, tên trong `UserRole` (common-dto-lib), cách nhau bằng dấu phẩy, vd. `RESTAURANT_OWNER,ADMIN`. Không có thẻ thì ai cũng gọi được (API công khai). Có thẻ thì request phải có header user do gateway gắn: thiếu user → 401 `UNAUTHENTICATED`, role không thuộc danh sách → 403 `ACCESS_DENIED`. Thẻ rỗng hoặc role sai tên thì service không khởi động. |
| `<schema>` | Không | Đường dẫn file JSON Schema trong `resources`. Để trống nếu không cần kiểm tra cấu trúc body. |
| `<validator>` | Không | `<tên class đầy đủ>.<tên method>` của validator nghiệp vụ. Để trống nếu không cần. |
| `<controller>` | Không | Tên class controller xử lý route này, tên ngắn (`OrderController`) hoặc tên đầy đủ (`com.fooddelivery.order.controller.OrderController`). Để trống thì không kiểm tra. Đã điền thì phải đúng: lúc khởi động lib kiểm tra class đó là controller và chính nó có method map với method + path của route. |

### Bước 2: Viết JSON Schema trong `src/main/resources/schemas/`

Schema chỉ dùng để kiểm tra **cấu trúc và kiểu dữ liệu**. Các rule về giá trị (độ dài, định dạng, nghiệp vụ) đặt trong validator.

```json
{
  "type": "object",
  "required": ["foodId", "quantity", "options"],
  "properties": {
    "foodId":   { "type": "integer" },
    "quantity": { "type": "integer" },
    "note":     { "type": ["string", "null"] },
    "options":  {
      "type": "array",
      "items": {
        "type": "object",
        "required": ["name"],
        "properties": { "name": { "type": "string" } }
      }
    }
  }
}
```

Các keyword được hỗ trợ:

| Keyword | Ý nghĩa |
|---|---|
| `type` | `object`, `array`, `string`, `integer`, `number`, `boolean`, `null`. Có thể là mảng, ví dụ `["string", "null"]`. |
| `required` | Mảng tên field bắt buộc phải có, vd. `["name"]`. Viết sai dạng (vd. chuỗi `"name"`) thì service không khởi động được. |
| `properties` | Định nghĩa từng field, lồng nhau được không giới hạn cấp. |
| `items` | Schema áp dụng cho từng phần tử của mảng. Không khai báo thì phần tử nào cũng hợp lệ. |
| `additionalProperties` | **Mặc định là `false`**: body có field không khai báo trong `properties` thì bị chặn, ở mọi cấp. Đặt `true` để cho phép field lạ. Chỉ nhận `true`/`false`, không nhận schema. |

Ngoài ra được ghi các keyword chú thích, lib không kiểm tra: `$schema`, `$id`, `$comment`, `title`, `description`,
`examples`, `default`.

Lưu ý:
- **Khác chuẩn JSON Schema:** chuẩn mặc định `additionalProperties` là `true`. Lib đặt mặc định `false` để body phải giống hệt cấu trúc schema.
- **Giá trị `null`** chỉ hợp lệ khi `type` của field có `"null"`.
- **Keyword không hỗ trợ thì service không khởi động**, ví dụ `minLength`, `maxLength`, `pattern`, `format`, `enum`,
  `minimum`, `maximum`, `$ref`, `oneOf`, hoặc `type` sai tên. Như vậy schema không bao giờ trông chặt hơn những gì lib
  thực sự kiểm tra. Các ràng buộc về giá trị (độ dài, định dạng, khoảng giá trị) viết trong validator.

```
- [POST] /auth/register: cannot load <schema> 'schemas/register.json': #/properties/username: unsupported keyword 'minLength'
```

### Bước 3: Viết validator nghiệp vụ

Validator bắt buộc:
- Là Spring bean (`@Component`), nằm trong package được scan (package con của class `@SpringBootApplication`).
- Class là `public` (class không public thì service không khởi động được).
- Có method đúng chữ ký `public void tenHam(ApiRequest request)` (nên dùng) hoặc `public boolean tenHam(ApiRequest request)`.

| Chữ ký | Hợp lệ | Không hợp lệ | Client nhận |
|---|---|---|---|
| `void` (nên dùng) | Chạy hết method | Ném `BusinessException` | Đúng status, code và danh sách field lỗi đã ném |
| `boolean` | Trả `true` | Trả `false` | 400 `REQUEST_VALIDATION_FAILED`, không biết field nào sai |

Validator `boolean` vẫn ném `BusinessException` được, kết quả giống `void`.

`ApiRequest` (package `com.fooddelivery.apiflow.request`) cho lấy các thông tin sau của request:

| Method | Lấy gì | Ví dụ với `POST http://localhost:8083/orders/7/items?source=web`, body `{"quantity": 2}` |
|---|---|---|
| `getMethod()` | Method HTTP | `"POST"` |
| `getPath()` | Path, không gồm query string | `"/orders/7/items"` |
| `getFullUrl()` | URL đầy đủ, gồm cả query string | `"http://localhost:8083/orders/7/items?source=web"` |
| `getRemoteAddr()` | IP của client kết nối trực tiếp. Sau proxy/gateway thì là IP của proxy; không đọc `X-Forwarded-For` vì client tự giả được | `"127.0.0.1"` |
| `getUserId()` | ID người gọi, header `X-User-Id` do gateway gắn từ access token. Không có nếu route không qua kiểm tra token | `getUserId().asLong()` → `17939522301001` |
| `getUserRole()` | Role người gọi (tên trong `UserRole`), header `X-User-Role` | `getUserRole().asString()` → `"CUSTOMER"` |
| `getParam(name)` | Query param theo tên. Lặp lại (`?s=a&s=b`) thì lấy giá trị đầu. Đã URL-decode | `getParam("source").asString()` → `"web"` |
| `getHeader(name)` | Header theo tên, **không phân biệt hoa thường** | `getHeader("x-client-id").asString()` |
| `getCookie(name)` | Cookie theo tên, **phân biệt hoa thường**. Trùng tên thì lấy giá trị đầu. Giữ nguyên như client gửi, không URL-decode | `getCookie("refresh_token").asString()` |
| `getBody(name)` | Field cấp 1 của body JSON, kiểu `JsonNode` để giữ nguyên kiểu dữ liệu | `getBody("quantity").asInt()` → `2` |
| `getBody(Dto.class)` | Cả body gán vào DTO (class hoặc record). Field body có mà DTO không khai báo thì bỏ qua, DTO có mà body thiếu thì `null`. Không chuyển được (sai kiểu) thì trả `null` | `getBody(AddOrderItemRequest.class)` → `AddOrderItemRequest[quantity=2]` |
| `getPathVariable(name)` | Biến trên URL, **tên theo `<path>` trong `api-routes.xml`**. Đã URL-decode | `getPathVariable("id").asInt()` → `7` |

`getUserId`, `getUserRole`, `getParam`, `getHeader`, `getCookie`, `getPathVariable` trả về `RequestValue` (không bao giờ `null`), chuyển kiểu bằng cách gọi tiếp:

| Hàm của `RequestValue` | Trả về | Ví dụ |
|---|---|---|
| `asString()` | Chuỗi gốc | `"7"` |
| `asInt()` | `Integer`, bỏ qua khoảng trắng 2 đầu. Không phải số nguyên hoặc vượt giới hạn `int` thì `null` | `" 7 "` → `7`, `"abc"` → `null` |
| `asLong()` | `Long`, như `asInt()` nhưng giới hạn `long`; dùng cho ID 14 chữ số | `"17939522301001"` → `17939522301001` |

Không có giá trị (thiếu param/header/field/biến, hoặc body rỗng/không phải JSON) thì các hàm trả `null`, không ném lỗi.

> Muốn so sánh thì chuyển kiểu trước: `getParam("page").asInt()`, `getParam("source").asString()`. Gọi thẳng `getParam("source").equals("web")` luôn ra `false`, vì đang so `RequestValue` với `String`.

```java
@Component
public class OrderValidator {

    // Cấu trúc và kiểu dữ liệu của body đã được kiểm tra qua schema, ở đây chỉ kiểm tra giá trị
    public void validateAddItem(ApiRequest request) {
        Integer orderId = request.getPathVariable("id").asInt();  // từ URL /orders/{id}/items
        String source = request.getParam("source").asString();   // từ ?source=...
        String clientId = request.getHeader("X-Client-Id").asString(); // từ header
        JsonNode quantity = request.getBody("quantity");         // từ body

        List<FieldErrorDetail> errors = new ArrayList<>();
        if (orderId == null || orderId <= 0) {
            errors.add(new FieldErrorDetail("id", "must be a positive integer"));
        }
        if (source != null && !List.of("web", "mobile").contains(source)) {
            errors.add(new FieldErrorDetail("source", "must be web or mobile"));
        }
        if (clientId == null || clientId.isBlank()) {
            errors.add(new FieldErrorDetail("X-Client-Id", "is required"));
        }
        if (quantity.asInt() <= 0) {
            errors.add(new FieldErrorDetail("quantity", "must be greater than 0"));
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(ApiStatus.BAD_REQUEST, "INVALID_ORDER_ITEM", "Order item is invalid", errors);
        }
    }
}
```

> Validator được tìm và kiểm tra ngay lúc khởi động. Sai tên class, sai tên method, sai chữ ký, hoặc class không phải bean thì service **không khởi động được** (xem mục [Kiểm tra cấu hình lúc khởi động](#kiểm-tra-cấu-hình-lúc-khởi-động)).

### Bước 4: Viết controller như bình thường

```java
@PostMapping("/orders/{id}/items")
public ResponseEntity<ApiResponse<OrderItemDto>> addItem(@PathVariable Long id, @RequestBody AddOrderItemRequest request) {
    return ResponseHandler.generateResponse(ApiStatus.CREATED, ApiResponse.success(orderService.addItem(id, request)));
}
```

Controller đọc `@RequestBody` bình thường, vì body đã được cache lại.

Hoặc khai báo một tham số `ApiRequest` thay cho `@PathVariable`/`@RequestParam`/`@RequestHeader`/`@RequestBody`, đọc dữ liệu giống hệt trong validator:

```java
@PostMapping("/orders/{id}/items")
public ResponseEntity<ApiResponse<OrderItemDto>> addItem(ApiRequest request) {
    Integer id = request.getPathVariable("id").asInt();
    int quantity = request.getBody("quantity").asInt();
    ...
}
```

- Route có `<validator>`: controller nhận **đúng object** validator đã kiểm tra, không đọc lại request, không parse lại body.
- Route không có `<validator>` (hoặc path thuộc danh sách loại trừ): lib tạo mới. Path variable lấy tên theo `<path>` trong XML; path bị loại trừ thì lấy theo mapping của controller.
- Khác với `@RequestParam`/`@RequestHeader`, thiếu giá trị thì nhận `null` chứ không tự trả 400. Giá trị bắt buộc nên kiểm tra trong validator.
- `getBody(...)` chỉ có dữ liệu với body JSON (`Content-Type: application/json`), vì chỉ body JSON được cache.

---

## Cấu hình (`application.properties`)

Mọi cấu hình đều có tiền tố `api-flow.` và đều **không bắt buộc**.

| Property | Mặc định | Ý nghĩa |
|---|---|---|
| `api-flow.routes-location` | `api-routes.xml` | Đường dẫn file route trong classpath. |
| `api-flow.max-body-size` | `1MB` | Kích thước tối đa của body JSON. Vượt quá trả **413**. Đơn vị: `B`, `KB`, `MB`, `GB`. |
| `api-flow.exclude-paths` | (trống) | Các path bỏ qua toàn bộ luồng (không check route, schema, validator). Ngăn cách bằng dấu phẩy, dùng cú pháp pattern của Spring. |
| `api-flow.use-default-excludes` | `true` | Đặt `false` để tắt danh sách loại trừ mặc định (xem bên dưới). |
| `api-flow.user-id-header` | `X-User-Id` | Header chứa ID người gọi, phải trùng header gateway gắn. Dùng cho `<roles>` và `ApiRequest.getUserId()`. |
| `api-flow.user-role-header` | `X-User-Role` | Header chứa role người gọi, so với `<roles>`; đọc bằng `ApiRequest.getUserRole()`. |

Ví dụ:

```properties
api-flow.routes-location=api-routes.xml
api-flow.max-body-size=2MB
api-flow.exclude-paths=/auth/.well-known/**,/auth/oauth2/callback/**
#api-flow.use-default-excludes=false
```

### Danh sách loại trừ

Lib tự loại trừ sẵn các endpoint hệ thống, vì chúng không phải API nghiệp vụ và không cần khai báo trong `api-routes.xml`:

| Path | Dùng cho | Tắt được? |
|---|---|---|
| `/error` | Trang lỗi của Spring Boot | **Không** (tắt đi thì mọi lỗi đều thành 404) |
| `/actuator/**` | Spring Boot Actuator (health check, metrics) | Có |
| `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` | Tài liệu API (springdoc/Swagger) | Có |
| `/favicon.ico` | Icon của trình duyệt | Có |

Danh sách cuối cùng = `/error` + danh sách mặc định (nếu `use-default-excludes=true`) + `exclude-paths`.

Khi khởi động, lib in danh sách cuối cùng ra log để kiểm tra:

```
API flow excluded paths: [/error, /actuator/**, /v3/api-docs/**, ..., /auth/.well-known/**]
```

Lưu ý:
- **Cú pháp pattern:** `/abc/**` khớp **cả** `/abc` lẫn mọi path bên dưới. `/abc/*` chỉ khớp một cấp bên dưới.
- **Không loại trừ quá rộng.** Ví dụ `/api/**` sẽ làm toàn bộ lớp kiểm tra vô dụng.
- **Loại trừ khỏi lib không có nghĩa là bảo mật.** Ví dụ `/actuator/env` hay `/actuator/heapdump` lộ cấu hình và bộ nhớ. Hãy giới hạn bằng `management.endpoints.web.exposure.include=health,prometheus` hoặc Spring Security.

---

## Response lỗi

Mọi lỗi dùng format chung `ApiResponse` của [common-dto-lib](../common-dto-lib/README.md), ví dụ:

```json
{
  "success": false,
  "status": 400,
  "code": "INVALID_REQUEST_BODY",
  "message": "Request body does not match the expected structure",
  "data": null,
  "timestamp": "2026-10-22T10:00:00.123Z",
  "path": "/orders/7/items"
}
```

| HTTP | `code` | Nguyên nhân |
|---|---|---|
| 404 | `API_NOT_FOUND` | Method + path không có trong `api-routes.xml`, hoặc không có controller xử lý. |
| 401 | `UNAUTHENTICATED` | Route có `<roles>` nhưng request không có header user ID (không đi qua bước kiểm tra token của gateway). |
| 403 | `ACCESS_DENIED` | Route có `<roles>`, role của người gọi thiếu, sai tên hoặc không thuộc danh sách. |
| 400 | `INVALID_REQUEST_BODY` | Body không đúng schema: thiếu field, sai kiểu, thừa field, không phải JSON, body rỗng. |
| 400 | `REQUEST_VALIDATION_FAILED` | Validator kiểu `boolean` trả `false`. |
| 413 | `PAYLOAD_TOO_LARGE` | Body JSON vượt `api-flow.max-body-size`. |

Các mã `PAYLOAD_TOO_LARGE`, `API_NOT_FOUND`, `UNAUTHENTICATED`, `ACCESS_DENIED`, `INVALID_REQUEST_BODY`,
`REQUEST_VALIDATION_FAILED` khai báo trong `ApiFlowErrorCode`.

Exception do validator ném ra được `GlobalExceptionHandler` của [common-web-lib](../common-web-lib/README.md) trả về:
`BusinessException` giữ nguyên status, code và field lỗi; exception khác thành 500 `INTERNAL_ERROR`.

---

## Kiểm tra cấu hình lúc khởi động

Lib kiểm tra `api-routes.xml` ngay khi service khởi động, **trước khi mở cổng nhận request**. Có lỗi thì service không khởi động và in toàn bộ lỗi một lần:

```
***************************
APPLICATION FAILED TO START
***************************

Description:

The API routes config 'api-routes.xml' has 2 error(s):

    - [POST] /orders/{id}: duplicate route (same as /orders/{orderId})
    - [GET] /orders: validator class not found: com.fooddelivery.order.validation.OrderValidatr

Action:

Fix the routes above in 'api-routes.xml' (or the controllers/validators they point to). ...
```

| Kiểm tra | Khi sai |
|---|---|
| `<method>` là method HTTP hợp lệ (`GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `HEAD`, `OPTIONS`, `TRACE`) | Không khởi động |
| `<path>` không rỗng, bắt đầu bằng `/`, đúng cú pháp pattern | Không khởi động |
| Không có route trùng. `/items/{id}` và `/items/{itemId}` cùng method được coi là trùng | Không khởi động |
| `<roles>` (nếu có): không rỗng, mỗi phần tử là tên trong `UserRole` | Không khởi động |
| File `<schema>` tồn tại, là JSON object và chỉ dùng keyword được hỗ trợ | Không khởi động |
| Mỗi route có controller xử lý đúng method và path | Không khởi động |
| `<controller>` (nếu có): là class controller (`@Controller`/`@RestController`) có thật, và chính class đó xử lý method + path của route | Không khởi động |
| `<validator>`: đúng định dạng `class.method`, class tồn tại, là Spring bean (đúng 1 bean), có method `public void tenHam(ApiRequest)` hoặc `public boolean tenHam(ApiRequest)` | Không khởi động |
| Endpoint có trong controller nhưng **không** khai báo trong xml và không thuộc danh sách loại trừ | Không khởi động; endpoint bị thiếu được liệt kê trong lỗi cấu hình |

Các endpoint thuộc danh sách `api-flow.exclude-paths` (cũng như các path hệ thống được loại trừ mặc định) không cần khai báo trong XML.

Khởi động thành công thì log có dòng:

```
INFO  ApiRouteVerifier - API flow: 12 routes verified against controllers
```