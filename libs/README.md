# food-delivery-libs

Các thư viện dùng chung cho các microservice của dự án Food Delivery.

Tài liệu này hướng dẫn **dùng** thư viện. Cấu trúc bên trong (vai trò từng class, luồng chạy, sửa ở đâu) xem
[ARCHITECTURE.md](ARCHITECTURE.md).

## Danh sách thư viện

| Thư viện | Mô tả | Phụ thuộc | Có cấu hình properties? |
|---|---|---|---|
| [common-id-lib](common-id-lib/README.md) | Sinh và giải mã ID 14 chữ số theo thời gian. Java thuần | Không | Không |
| [common-dto-lib](common-dto-lib/README.md) | Model thuần dùng chung: format response (`ApiResponse`, `ApiStatus`, `FieldErrorDetail`, `PageMeta`), enum và DTO trao đổi giữa các service | Chỉ `jackson-annotations` | Không |
| [common-web-lib](common-web-lib/README.md) | Phần Spring MVC của format response: `ResponseHandler`, `ApiResponseWriter`, `BusinessException`, `GlobalExceptionHandler` | `common-dto-lib` | Không |
| [common-api-flow-lib](common-api-flow-lib/README.md) | Đăng ký API, check JSON Schema, gọi validator, giới hạn body | `common-web-lib` | **Có** (`api-flow.*`) |

```
common-id-lib

common-dto-lib  ◄──  common-web-lib  ◄──  common-api-flow-lib
 (Java thuần)         (Spring MVC)          (Spring MVC)
```

- Service Spring MVC (auth, order, restaurant...) dùng cả bốn lib, qua `common-lib` của backend.
- Service không phải Spring MVC, ví dụ gateway chạy WebFlux, chỉ dùng được `common-id-lib` và `common-dto-lib`.
  `common-web-lib` và `common-api-flow-lib` cần servlet; riêng `common-api-flow-lib` kéo theo `spring-webmvc`, làm
  Spring Boot nhận nhầm ứng dụng là servlet.

Yêu cầu: Java 21, Maven, Spring Boot 4.1.2, Jackson 3 (`tools.jackson.*`) (version của các dependency Spring được quản lý chung qua `spring-boot-dependencies` trong `pom.xml` gốc).

---

## Các service dùng thư viện như thế nào

Các service không kéo từng lib riêng lẻ mà kéo qua `common-lib` (nằm trong project backend):

```
food-delivery-libs  ──(mvn install)──►  ~/.m2  ──►  common-lib  ──►  service-auth, service-order, ...
```

`backend/pom.xml` khai báo version chung qua property `food-delivery-libs.version`, `common-lib/pom.xml` dùng property đó:

```xml
<properties>
    <food-delivery-libs.version>1.0.0-SNAPSHOT</food-delivery-libs.version>
</properties>

<dependency>
    <groupId>com.fooddelivery</groupId>
    <artifactId>common-api-flow-lib</artifactId>
    <version>${food-delivery-libs.version}</version>
</dependency>
```

---

## Build và cài đặt

### Trên máy cá nhân

```bash
# 1. Build và cài các lib vào ~/.m2 (từ thư mục gốc food-delivery)
cd libs
mvn clean install

# Chỉ build lại một lib
mvn install -pl common-api-flow-lib

# 2. Cài lại common-lib (chỉ cần khi common-lib/pom.xml thay đổi, ví dụ thêm lib mới)
cd ../backend
./mvnw install -pl common-lib

# 3. Build lại service
./mvnw package -pl fd-auth-service
```

Sau đó **reload Maven trong IDE** và restart service.

Cách gọn hơn: chạy `./mvnw clean install` ở thư mục gốc `food-delivery`. `pom.xml` ở đó gom `libs` và `backend`, Maven
tự build `libs` trước rồi tới backend, nên backend luôn dùng code lib mới nhất.

### Máy khác / CI

Lib không được publish lên repository nào: nguồn duy nhất là thư mục `libs` này. Máy nào (kể cả CI) cũng phải
`mvn install` trong `libs` trước khi build `backend`, vì backend chỉ lấy lib từ `~/.m2` của máy đó.

---

## Quản lý version

- **Đang phát triển:** dùng version `-SNAPSHOT` (hiện tại `1.0.0-SNAPSHOT`). Mỗi lần `mvn install` sẽ ghi đè bản cũ.
- **Khi ổn định:** release version cố định (ví dụ `1.0.0`). Các service dùng bản cố định để không bị ảnh hưởng khi lib thay đổi.
- Đổi version: sửa ở `pom.xml` gốc và `<parent>` của từng module, rồi sửa `food-delivery-libs.version` trong `backend/pom.xml`.

---

## Thêm thư viện mới

1. Tạo thư mục module, ví dụ `common-xxx-lib/`, với `pom.xml` có `<parent>` là `food-delivery-libs`.
2. Thêm `<module>common-xxx-lib</module>` vào `pom.xml` gốc.
3. Thêm version mapping vào `<dependencyManagement>` của `pom.xml` gốc.
4. Nếu lib cần tự tạo bean Spring: viết class `@AutoConfiguration` và khai báo trong `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`. Xem `common-api-flow-lib` làm mẫu.
5. Viết `README.md` cho lib. Nếu có cấu hình properties, liệt kê đầy đủ: tên, giá trị mặc định, ý nghĩa.
6. Thêm dependency vào `common-lib/pom.xml` và cập nhật bảng ở đầu file này.
