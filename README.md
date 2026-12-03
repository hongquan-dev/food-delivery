# Food Delivery

Hệ thống đặt và giao đồ ăn, gồm ba phần trong cùng một thư mục:

| Thư mục | Nội dung | Công nghệ | Tài liệu |
|---|---|---|---|
| [`libs/`](libs) | 4 thư viện Maven dùng chung cho các service (`food-delivery-libs`) | Java 21, Spring | [libs/README.md](libs/README.md) |
| [`backend/`](backend) | Các microservice và API Gateway (`food-delivery-backend`) | Java 21, Spring Boot 4, PostgreSQL, gRPC | [backend/README.md](backend/README.md) |
| [`frontend/`](frontend) | Web đặt đồ ăn "Ăn Gì" | Vite, React 19, TypeScript, Tailwind | [frontend/README.md](frontend/README.md) |

```
frontend :5173 ──(/api, Vite proxy)──► gateway :8080 ──► auth :8081, restaurant :8082, order :8083, ...
                                                          │
                                   libs ──(mvn install)──► ~/.m2 ──► common-lib của backend
```

## Yêu cầu

- Java 21
- Maven 3.9.6 trở lên, hoặc dùng `./mvnw` có sẵn (tự tải Maven 3.9.16)
- PostgreSQL ở `localhost:5432`
- Node ≥ 22.22 cho frontend (xem `frontend/.nvmrc`)

## Build libs và backend

`pom.xml` ở thư mục này gom `libs` và `backend`. Maven build `libs` trước rồi tới backend, nên backend luôn dùng code
lib mới nhất:

```bash
./mvnw clean install                 # build và chạy test toàn bộ libs và backend
./mvnw clean install -DskipTests     # bỏ qua test cho nhanh
```

Vẫn build riêng từng phần được: `cd libs && mvn install`, `cd backend && ./mvnw clean install`. Khi build riêng
backend, lib được lấy từ `~/.m2`, nên sửa `libs` thì phải `mvn install` lại `libs` trước.

## Chạy

1. **Cấu hình backend** (một lần): tạo `application.properties` từ file mẫu và tạo database. Làm theo mục
   "Tạo file cấu hình trước khi chạy" và "Chạy gateway, auth, order và restaurant" trong
   [backend/README.md](backend/README.md).
2. **Backend**, mỗi service một terminal:

   ```bash
   ./mvnw spring-boot:run -pl backend/fd-auth-service         # 8081
   ./mvnw spring-boot:run -pl backend/fd-restaurant-service   # 8082
   ./mvnw spring-boot:run -pl backend/fd-order-service        # 8083
   ./mvnw spring-boot:run -pl backend/fd-gateway-service      # 8080
   ```

   Trong IntelliJ: dùng các run configuration chung trong `backend/.run/` (`AuthApplication`, `GatewayApplication`...).

3. **Frontend**:

   ```bash
   cd frontend
   npm install
   npm run dev      # mở http://localhost:5173 (không dùng 127.0.0.1)
   ```

   Không có backend thì bật mock: đặt `VITE_USE_MOCK=true` trong `frontend/.env.local`.

Client chỉ gọi qua gateway `8080`; port của các service khác là nội bộ. Bảng port và health check đầy đủ ở mục
"Service Ports" trong [backend/README.md](backend/README.md).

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
