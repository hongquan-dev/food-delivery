# Kiến trúc food-delivery-web

Bản đồ cấu trúc của frontend: **được xây thế nào, sửa ở đâu**. Cách chạy, lệnh và tài khoản thử nằm trong
[README.md](README.md); quy tắc làm việc trong [CLAUDE.md](CLAUDE.md); quy ước giao diện trong
[docs/design/ui-guide.md](docs/design/ui-guide.md); giải thích từng thư viện trong [src/TECH-STACK.md](src/TECH-STACK.md).
File này không chép lại.

Đọc file này trước khi thêm, xoá, đổi tên, di chuyển file hay thư mục trong `src/`, hay đổi một hợp đồng ở mục 6.
Mọi thay đổi như vậy phải cập nhật file này trong cùng commit.

---

## 1. Tổng quan

Web đặt đồ ăn "Ăn Gì": SPA Vite 8 + React 19 + TypeScript 6, React Router 8 (data router), Tailwind 4 + shadcn/ui,
TanStack Query 5 + Axios cho dữ liệu từ API, Zustand cho state thuần client, React Hook Form + Zod cho form. Node ≥ 22.22.

Frontend chỉ gọi backend qua API Gateway (`fd-gateway-service` :8080), không gọi thẳng service. Dev: mọi request
`/api/**` được Vite proxy tới gateway sau khi bỏ tiền tố `/api` (mục 4). Có chế độ mock (`VITE_USE_MOCK=true`) chạy
không cần backend.

Trạng thái hiện tại:

- Chạy với backend thật: đăng nhập, đăng ký, đăng xuất, làm mới phiên (auth-service); kênh nhà hàng tạo, xem quán và
  gửi duyệt lại quán bị từ chối; admin duyệt / từ chối / tạm ẩn / mở lại quán (restaurant-service); thông báo của
  admin khi quán gửi duyệt, nhận tức thì qua WebSocket (notification-service).
- Các trang quản trị khác (tài khoản, tài xế, đơn, khuyến mãi) và các số liệu ở tổng quan trừ số quán chờ duyệt chỉ có
  giao diện: dữ liệu giả trong bộ nhớ (F5 là về ban đầu) vì backend chưa có API.
- Trang chủ `/` tạm thời là **trang kiểm tra phiên** (`session-test`) cho người đã đăng nhập: làm mới phiên, nhật ký
  request, đăng xuất.
- Giao diện khách đặt món (`features/catalog`, `features/cart`) đã có component và dữ liệu giả, nhưng **chưa gắn vào
  route nào**; đường dẫn API của catalog chỉ là dự kiến.
- `src/api/generated` (Orval) chưa có code: các `*.api.ts` đang viết tay.

---

## 2. Lớp và phụ thuộc

```
main.tsx -> app/ (providers, router)
               │
               ▼
            pages/            một file cho mỗi route, chỉ ghép component
               │
               ▼
            features/<x>/     nghiệp vụ: api/ -> hooks/ -> components/, store/, schemas.ts, types.ts
               │                 │
               │                 └── api/*.api.ts chọn bản HTTP (lib/http) hoặc bản mock (mocks/handlers) theo env.useMock
               ▼
   components/ (ui, common, layout)   lib/ (http, lỗi, form, format)   stores/   config/   types/   hooks/
```

- `pages/` chỉ import từ `features/`, `components/`, `routes/`; không gọi API trực tiếp.
- Một feature không import nội bộ feature khác, trừ store và kiểu dữ liệu (vd `cart` dùng kiểu `Dish` của `catalog`,
  `session-test` dùng store và api của `auth`).
- `components/ui/` (shadcn) không chứa logic nghiệp vụ; `components/layout/` được phép dùng store/hook của `auth`,
  `cart`.
- `lib/http.ts` là nơi duy nhất tạo axios instance; mọi gọi API đi qua nó (kể cả code Orval, qua `api/mutator`).
- `mocks/` chỉ được import từ `features/*/api/*.api.ts` (chọn bản mock) và form đăng nhập (`DEMO_ACCOUNT`).

---

## 3. Bản đồ file

Mỗi file một dòng. Frontend chưa có unit test; kiểm tra bằng typecheck, lint, build (mục 8).

### app/, routes/, config/, types/

| File | Vai trò |
|---|---|
| `main.tsx` | Entry: render `App` trong `StrictMode`, nạp `styles/globals.css` |
| `app/app.tsx` | `AppProviders` bọc `RouterProvider` |
| `app/providers.tsx` | QueryClient, `MotionConfig` (tôn trọng giảm chuyển động), `Toaster`, devtools khi dev; gọi `startRequestLog()` và `useSessionBootstrap()` |
| `app/router.tsx` | Cây route (`createBrowserRouter`), mỗi trang lazy một chunk; guard bọc từng nhóm route |
| `app/route-error.tsx` | Trang lỗi khi render route hỏng; chi tiết lỗi chỉ hiện khi dev |
| `routes/paths.ts` | Hằng số đường dẫn: `/`, `/login`, `/register`, `/merchant`, `/admin` và 6 trang con của admin |
| `routes/role-home.ts` | Trang đầu tiên của từng role (`RESTAURANT_OWNER` -> `/merchant`, `ADMIN` -> `/admin`, role khác -> `/`) |
| `routes/guards.tsx` | `ProtectedRoute`, `RoleRoute`, `RoleHomeRedirect`, `GuestRoute` |
| `config/env.ts` | Biến môi trường có kiểu (`apiBaseUrl`, `useMock`, `isDev`); chỉ đọc env qua đây |
| `config/site.ts` | Tên, mô tả, hotline, email hỗ trợ |
| `types/api.ts` | `ApiResponse<T>`, `FieldErrorDetail`, `PageMeta`, `Paged<T>` khớp common-dto-lib |
| `vite-env.d.ts` | Kiểu của Vite |

### lib/, api/, hooks/, stores/

| File | Vai trò |
|---|---|
| `lib/http.ts` | Axios instance (`withCredentials`, timeout 15s); interceptor 401 -> `refreshSession()` một lần rồi gọi lại; `refreshSession()` chỉ một refresh tại một thời điểm, 409 `REFRESH_CONFLICT` coi là thành công; `onHttpLog` cho nhật ký request |
| `lib/api-error.ts` | `ApiError` (`status`, `code`, `fieldErrors`); `ApiError.from()` chuẩn hoá mọi lỗi, `status=0` `NETWORK_ERROR` khi không tới được máy chủ |
| `lib/form.ts` | `applyApiErrors(form, error, messages)`: lỗi theo field vào đúng ô, trả câu thông báo chung |
| `lib/query-client.ts` | QueryClient: `staleTime` 60s, không retry lỗi 4xx, mutation không retry |
| `lib/format.ts` | Định dạng tiền VND, khoảng cách, giờ, ngày, ngày giờ, thời gian tương đối (`5 phút trước`), số điện thoại (`+84...` -> `0912 345 678`), số gọn (`12,4k`) |
| `lib/utils.ts` | `cn()` (clsx + tailwind-merge), `sleep()` |
| `api/mutator/custom-instance.ts` | Mutator cho code Orval: gọi qua `http`, `unwrap()` bóc `data`; chưa dùng |
| `api/generated/` | Code Orval sinh (`npm run api:gen`), không sửa tay; hiện chỉ có README |
| `hooks/use-debounce.ts` | Debounce một giá trị; chưa dùng |
| `hooks/use-meal-time.ts` | Buổi trong ngày và gợi ý món theo giờ (dùng ở `hero-section`) |
| `stores/location.store.ts` | Địa chỉ giao đang chọn (persist `delivery-address`), danh sách địa chỉ giả |

### components/

| File | Vai trò |
|---|---|
| `ui/*` | Component shadcn/ui: `avatar`, `badge`, `button`, `checkbox`, `dialog`, `dropdown-menu`, `form`, `input`, `label`, `separator` (chưa dùng), `sheet`, `skeleton`, `sonner`, `textarea` |
| `common/logo.tsx` | Logo HQ Food (huy hiệu "hq" + chữ "food"), hai tông sáng/tối |
| `common/food-image.tsx` | Ảnh món/quán có nền tạm khi tải và hình thay thế khi lỗi |
| `common/page-loader.tsx` | Màn chờ toàn trang (tải chunk, kiểm tra phiên) |
| `common/data-table.tsx` | Bảng TanStack Table: sắp xếp, phân trang phía client; các trang admin dùng |
| `layout/main-layout.tsx` | Header + nội dung + footer + giỏ hàng; hiện chỉ trang 404 dùng |
| `layout/auth-layout.tsx` | Khung trang đăng nhập/đăng ký với phần minh hoạ bên cạnh |
| `layout/site-header.tsx` | Logo, chọn địa chỉ, nút giỏ, menu tài khoản |
| `layout/site-footer.tsx` | Footer, thông tin liên hệ từ `siteConfig` |
| `layout/address-picker.tsx` | Chọn địa chỉ giao (`location.store`) |
| `layout/user-menu.tsx` | Nút đăng nhập hoặc menu tài khoản + đăng xuất |
| `layout/admin-layout.tsx` | Khung trang admin: menu trái nền cà tím (từ `lg`), ngăn kéo menu trên di động, số việc chờ, chuông thông báo, đăng xuất |

### features/auth

| File | Vai trò |
|---|---|
| `api/auth.api.ts` | `login`, `register`, `me`, `logout`, `refresh` (fd-auth-service) |
| `hooks/use-auth.ts` | `useSessionBootstrap` (`GET /auth/me` khi mở app), `useLogin`, `useRegister`, `useLogout`; key `authKeys.me` |
| `store/auth.store.ts` | `status` (`checking`/`authenticated`/`anonymous`), `user`, `notice` (thông báo khi phiên tự kết thúc); không lưu token |
| `schemas.ts` | Zod của đăng nhập, đăng ký, cùng quy tắc `AuthValidator` của backend |
| `types.ts` | `UserRole`, `UserDto`, `LoginRequest`, `RegisterRequest`, `AuthStatus` |
| `components/login-form.tsx`, `register-form.tsx` | Form đăng nhập, đăng ký (đăng ký xong tự đăng nhập) |
| `components/password-input.tsx`, `password-strength.tsx` | Ô mật khẩu ẩn/hiện, thanh độ mạnh mật khẩu |
| `components/form-alert.tsx` | Thông báo lỗi chung phía trên form |
| `components/legal-dialog.tsx`, `legal.ts` | Hộp thoại Điều khoản sử dụng / Chính sách bảo mật ở trang đăng ký ("Tôi đồng ý" đánh dấu ô đồng ý); nội dung minh hoạ |
| `components/auth-aside.tsx`, `order-tracking-card.tsx` | Phần minh hoạ bên cạnh form: ảnh món, thẻ đơn đang giao |
| `showcase.ts` | 8 món cho phần minh hoạ (ảnh, dòng món, nguồn ảnh CC BY để tra cứu); `pickShowcase()` bốc món, mã đơn `HQxxxx`, giờ nhận đơn mỗi lần mở trang |

### features/merchant (kênh nhà hàng)

| File | Vai trò |
|---|---|
| `api/restaurant.api.ts` | `getMine` (404 `RESTAURANT_NOT_FOUND` -> `null`), `create`, `resubmit` (fd-restaurant-service) |
| `hooks/use-restaurant.ts` | `useMyRestaurant`, `useCreateRestaurant`, `useResubmitRestaurant`; key theo id tài khoản |
| `schemas.ts` | Zod tạo quán, cùng quy tắc `RestaurantValidator` của backend |
| `types.ts` | `RestaurantDto` (có `reviewNote`, `submittedAt`, `reviewedAt`), `RestaurantStatus` (có `REJECTED`), `CreateRestaurantRequest` |
| `components/restaurant-onboarding.tsx`, `create-restaurant-form.tsx` | Chưa có quán: các bước + form tạo quán |
| `components/restaurant-info-fields.tsx` | Bốn ô thông tin quán, dùng chung cho form tạo quán và form gửi duyệt lại |
| `components/restaurant-overview.tsx`, `restaurant-status-badge.tsx` | Đã có quán: tổng quan, nhãn trạng thái; tạm ẩn thì hiện lý do; bị từ chối thì hiện lý do + form gửi lại |
| `components/resubmit-restaurant-form.tsx` | Quán bị từ chối: form điền sẵn, nút "Gửi duyệt lại" chỉ bấm được khi đã sửa |
| `components/merchant-header.tsx` | Đầu trang kênh nhà hàng |

### features/admin (trang quản trị; duyệt quán và thông báo gọi backend, phần còn lại dữ liệu giả)

| File | Vai trò |
|---|---|
| `api/admin.api.ts` | Bản HTTP: danh sách và duyệt quán gọi fd-restaurant-service, thông báo (trang theo cursor, số chưa đọc, chi tiết, đọc / chưa đọc / đọc hết) gọi fd-notification-service, số quán chờ duyệt ở tổng quan đếm từ backend, các hàm khác lấy từ `adminMock`; mock khi `env.useMock` |
| `hooks/use-admin.ts` | `adminKeys`, query/mutation cho tổng quan, quán, tài khoản, tài xế, đơn, khuyến mãi; `adminErrorMessage` theo mã lỗi |
| `hooks/use-notifications.ts` | Thông báo: danh sách `useInfiniteQuery` (20 cái, "Xem thêm", lọc chưa đọc ở backend), số chưa đọc, chi tiết theo ID, đọc / chưa đọc / đọc hết cập nhật cache trước; chèn thông báo mới tới vào cache; chỉ hỏi lại định kỳ ở chế độ mock |
| `hooks/use-notification-socket.ts` | `useNotificationSocket`, gọi một lần trong `AdminLayout`: WebSocket `/api/notification/ws` (mở thì tải lại thông báo, nối lại thì mọi dữ liệu admin, qua REST; tin mới -> cache + toast "Xem" + làm mới số quán chờ duyệt, nối lại theo close code); chế độ mock thì báo thông báo mới thấy khi hỏi lại |
| `types.ts` | `AdminRestaurant` khớp `RestaurantDto`, `AdminNotification` / `NotificationPage` khớp DTO của notification-service (`data` theo loại: `NotificationDataByType`); hình dạng dự kiến: `DriverProfile`, `AdminOrder`, `AdminPromotion`, `AdminOverview` |
| `status.ts` | Nhãn + màu badge của từng trạng thái quán, hồ sơ tài xế, đơn |
| `notifications.ts` | Nhãn, icon, trang xử lý của từng loại thông báo; tiêu đề, tóm tắt, nội dung, bảng thông tin dựng từ `type` + `data` (loại lạ có câu mặc định); đường dẫn chi tiết, nhóm theo ngày |
| `components/admin-ui.tsx` | `AdminPageHeader`, `FilterChips`, `TableSkeleton`, `LoadError`, `CellStack` |
| `components/status-badges.tsx` | `StatusBadge` |
| `components/reason-sheet.tsx` | Ngăn kéo nhập lý do (bắt buộc) cho từ chối / tạm ẩn |
| `components/restaurant-review-table.tsx`, `driver-review-table.tsx` | Bảng duyệt quán, hồ sơ tài xế kèm thao tác hợp lệ theo trạng thái |
| `components/notification-bell.tsx` | Chuông ở khung admin: số chưa đọc từ API, 5 thông báo mới nhất, đánh dấu đã đọc hết |
| `components/notification-detail.tsx`, `notification-icon.tsx` | Nội dung đầy đủ của một thông báo; icon tròn theo loại kèm chấm chưa đọc |

### features/session-test (trang kiểm tra phiên)

| File | Vai trò |
|---|---|
| `hooks/use-session-test.ts` | `useRefreshSession` (401 -> đăng xuất) |
| `store/request-log.store.ts` | 50 request gần nhất từ `onHttpLog`; `startRequestLog()` gọi một lần lúc khởi động |
| `components/request-log.tsx` | Bảng nhật ký request, chú thích chuỗi 401 -> làm mới phiên -> gọi lại |

### features/catalog, features/cart (chưa gắn route)

| File | Vai trò |
|---|---|
| `catalog/api/catalog.api.ts` | Danh mục, voucher, món bán chạy, danh sách quán; đường dẫn **dự kiến** |
| `catalog/hooks/use-catalog.ts` | `useCategories`, `usePromotions`, `usePopularDishes`, `useRestaurants`; key `catalogKeys` |
| `catalog/types.ts` | `Category`, `Restaurant`, `Dish`, `Promotion`, `RestaurantQuery`, `RestaurantSort` |
| `catalog/components/hero-section.tsx`, `popular-dishes.tsx`, `promo-tickets.tsx`, `restaurant-section.tsx` | Các khối của trang chủ khách; chưa trang nào dùng |
| `catalog/components/category-rail.tsx`, `category-icon.tsx`, `dish-card.tsx`, `restaurant-card.tsx` | Thành phần của các khối trên |
| `cart/store/cart.store.ts` | Giỏ (persist localStorage): một quán một giỏ, `addItem` trả `conflict` khi khác quán |
| `cart/hooks.ts` | `useAddToCart`: thêm món, hỏi tạo giỏ mới khi khác quán |
| `cart/components/cart-button.tsx`, `cart-sheet.tsx` | Nút giỏ ở header, ngăn kéo giỏ hàng |

### pages/, mocks/, styles/

| File | Vai trò |
|---|---|
| `pages/session-test/session-test-page.tsx` | `/` (đã đăng nhập, không phải chủ quán): làm mới phiên, nhật ký request, đăng xuất |
| `pages/merchant/merchant-home-page.tsx` | `/merchant`: chưa có quán thì onboarding, có rồi thì tổng quan |
| `pages/admin/admin-overview-page.tsx` | `/admin`: hàng đợi quán chờ duyệt, số liệu hôm nay, đơn gần đây |
| `pages/admin/admin-restaurants-page.tsx`, `admin-drivers-page.tsx` | `/admin/restaurants`, `/admin/drivers`: duyệt theo trạng thái |
| `pages/admin/admin-users-page.tsx`, `admin-orders-page.tsx`, `admin-promotions-page.tsx` | `/admin/users` (khoá/mở), `/admin/orders` (chỉ xem), `/admin/promotions` (bật/tắt mã) |
| `pages/admin/admin-notifications-page.tsx` | `/admin/notifications/:id?`: danh sách theo ngày + chi tiết (hai cột từ `lg`), mở là đã đọc |
| `pages/auth/login-page.tsx`, `register-page.tsx` | `/login`, `/register` |
| `pages/not-found-page.tsx` | Mọi đường dẫn khác, trong `MainLayout` |
| `mocks/handlers/auth.mock.ts`, `restaurant.mock.ts` | Bản giả của `auth.api`, `restaurant.api`, cùng chữ ký; lưu tạm trong localStorage, kiểm tra role như backend |
| `mocks/handlers/catalog.mock.ts` | Bản giả của `catalog.api` |
| `mocks/handlers/admin.mock.ts` | API admin giả, giữ trong bộ nhớ; sơ đồ duyệt quán giống `RestaurantReviewService` (sai -> 409 `INVALID_STATUS_TRANSITION`, thiếu lý do -> 400 `INVALID_REVIEW_NOTE`); thông báo theo trang và cursor như notification-service, thông báo mới tới khoảng 30 giây sau lần tải đầu |
| `mocks/data/admin.ts` | Quán, tài khoản, hồ sơ tài xế, đơn, mã khuyến mãi, thông báo (hai loại của backend, hơn 20 cái) cho trang admin; mốc thời gian tính lùi từ lúc tải |
| `mocks/data/users.ts` | Tài khoản thử (`DEMO_ACCOUNT`, `seedAccounts`) |
| `mocks/data/restaurants.ts`, `dishes.ts`, `categories.ts`, `promotions.ts`, `images.ts` | Quán, món, danh mục, voucher, ảnh Unsplash cho dữ liệu giả |
| `mocks/utils.ts` | `mockLatency`, `ok()` dựng `ApiResponse`, `unsplash()` |
| `assets/illustrations/empty-bag.svg` | Hình giỏ trống trong `cart-sheet` |
| `assets/dishes/*.jpg` | Ảnh món Việt (Wikimedia Commons, vuông 900px) cho phần minh hoạ trang đăng nhập; nguồn và giấy phép ghi trong `features/auth/showcase.ts` |
| `styles/globals.css` | Token màu, font, bo góc (CSS variables, `@theme inline` của Tailwind 4) |
| `TECH-STACK.md` | Giải thích công nghệ dùng trong frontend |

---

## 4. Luồng chạy

### Mở app

1. `providers.tsx` gọi `startRequestLog()` (trước request đầu tiên), rồi `useSessionBootstrap()` gọi `GET /auth/me`.
2. Trong lúc chờ, `auth.store.status = 'checking'`, các guard hiện `PageLoader`.
3. Có user -> `authenticated`; lỗi (401...) -> `anonymous`. Không lưu token hay user vào localStorage.

### Một request HTTP

```
component -> hook (TanStack Query) -> features/x/api/x.api.ts -> lib/http (axios, baseURL /api)
   -> Vite proxy /api/** -> bỏ /api -> gateway :8080 -> service
   (trong Docker: nginx /api/** -> bỏ /api -> container gateway, theo nginx.conf)
```

- Cookie HttpOnly `access_token`, `refresh_token` do auth đặt; frontend không đọc token, chỉ gửi `withCredentials`.
- WebSocket `/api/notification/ws` đi cùng đường (Vite `ws: true`, nginx có location riêng nâng cấp HTTP/1.1); trình
  duyệt tự gửi cookie `access_token` lúc handshake, gateway kiểm tra như request HTTP.
- Proxy (Vite, hoặc nginx trong Docker) đổi `Path=/auth` của cookie thành `Path=/api/auth` để trình duyệt gửi
  `refresh_token` kèm `/api/auth/refresh`.
- Response 401 (trừ `/auth/login`, `/register`, `/refresh`, `/logout`): gọi `refreshSession()` một lần rồi gửi lại
  request; refresh hỏng -> `signOut('Phiên đăng nhập đã hết hạn...')` và về `/login`.
- Mọi lỗi tới UI là `ApiError`. Form dùng `applyApiErrors` để hiện lỗi theo field.

### Phân quyền giao diện

- `ProtectedRoute`: chưa đăng nhập -> `/login`, nhớ trang định vào (`state.from`).
- `RoleRoute roles={[...]}`: sai role -> trang chủ của role đó (`homePathFor`).
- `RoleHomeRedirect`: ở `/`, role có trang riêng (chủ quán, admin) được chuyển sang trang đó.
- `GuestRoute`: đã đăng nhập mà vào `/login`, `/register` -> trang định vào trước đó, hoặc trang chủ của role.
- Chỉ để chọn giao diện: backend vẫn kiểm tra role của từng API (`<roles>` trong `api-routes.xml`).

### Mock

`env.useMock` (`VITE_USE_MOCK=true` trong `.env.local`) được đọc **khi nạp module**: mỗi `*.api.ts` export bản mock
thay cho bản HTTP, hook và component không biết khác biệt. Đổi biến cần khởi động lại `npm run dev`.
Riêng `admin.api.ts` ở chế độ backend thật chỉ gọi backend cho phần quán và thông báo; tài khoản, tài xế, đơn, khuyến mãi
vẫn là mock. Ở chế độ mock không mở WebSocket: thông báo hỏi lại mỗi 20 giây.

### Thông báo của admin (WebSocket)

```
AdminLayout -> useNotificationSocket -> ws(s)://<host>/api/notification/ws (cookie access_token gửi kèm)
   -> Vite / nginx (bỏ /api) -> gateway (JwtAuth) -> notification-service
   mở lần đầu          -> tải lại danh sách và số chưa đọc qua REST
   nối lại             -> tải lại mọi dữ liệu admin (cả số quán chờ duyệt), vì tin bị lỡ lúc mất kết nối
   NOTIFICATION_CREATED -> chèn vào trang đầu của cache, số chưa đọc +1, toast "Xem", làm mới số quán chờ duyệt
   READ_STATE_CHANGED   -> tải lại danh sách và số chưa đọc (tab khác của cùng admin vừa đổi trạng thái đọc)
   đóng 4001 -> nối lại ngay; chưa từng mở -> authApi.me() (axios refresh) rồi nối lại sau 1s, 2s... tối đa 30s;
   1008 -> nối lại khi tab được xem lại; khác -> nối lại sau 1s, tăng dần nếu cứ đóng ngay sau khi mở
```

Mọi thao tác (đọc, chưa đọc, đọc hết) đi REST; socket chỉ để biết sớm. Rời trang admin hoặc đăng xuất thì socket
đóng theo `AdminLayout`.

---

## 5. Cấu hình và điểm mở rộng

| Biến | Mặc định (`.env.development`) | Dùng ở |
|---|---|---|
| `VITE_API_BASE_URL` | `/api` | `config/env.ts` -> `baseURL` của `http`; production: URL của gateway |
| `VITE_USE_MOCK` | `false` | `config/env.ts`; `true` trong `.env.local` để chạy không cần backend |
| `VITE_PROXY_TARGET` | `http://localhost:8080` | `vite.config.ts`, đích proxy `/api` khi dev |
| `ORVAL_AUTH_SPEC` | `http://localhost:8081/v3/api-docs` | `orval.config.ts`, OpenAPI để sinh code |

- `.env.development`, `.env.example` được commit; `.env.local` riêng từng máy (xem `.gitignore`).
- `vite.config.ts`: alias `@` -> `src`, tách chunk vendor (`react`, `query`, `ui`), proxy `/api` (cả WebSocket).
- `Dockerfile`: build production (`npm run build`, giá trị mặc định của `src/config/env.ts`) rồi chép `dist` vào nginx.
- `nginx.conf`: nginx của image Docker, phục vụ `dist` (đường dẫn lạ -> `index.html`) và proxy `/api` giống
  `vite.config.ts`, riêng `/api/notification/ws` có location nâng cấp WebSocket; cách chạy: mục "Docker" trong `../README.md`.
- `components.json`: cấu hình shadcn (`npx shadcn@latest add <tên>`).
- `orval.config.ts`: mỗi service một khối, output `src/api/generated/<service>`, mutator `customInstance`.

---

## 6. Hợp đồng không được phá

- **`ApiResponse<T>`** (`types/api.ts`) khớp `ApiResponse` của common-dto-lib (`success`, `status`, `code`,
  `message`, `data`, `errors[]`, `meta`). Backend đổi format thì sửa ở đây và `ApiError.from`.
- **Mã lỗi** UI rẽ nhánh theo: `REFRESH_CONFLICT` (`lib/http.ts`), `RESTAURANT_NOT_FOUND`, `RESTAURANT_ALREADY_EXISTS`,
  `INVALID_STATUS_TRANSITION` (merchant, admin), `INVALID_REVIEW_NOTE`, `NOTIFICATION_NOT_FOUND` (admin), `INVALID_CREDENTIALS`,
  `ACCOUNT_DISABLED` (form đăng nhập). Backend đổi tên mã thì phải sửa frontend cùng lúc.
- **`UserRole`** (`features/auth/types.ts`) khớp enum `UserRole` của common-dto-lib; thêm role ở backend thì thêm ở
  đây và quyết định trang chủ trong `role-home.ts`.
- **Cookie và origin**: frontend không đọc hay lưu token; chạy ở `http://localhost:5173`, trong Docker ở
  `http://localhost:8000` (auth chỉ nhận đăng nhập từ các origin này); proxy đổi path cookie `/auth` -> `/api/auth`.
  Đổi tên/path cookie ở `AuthCookies` của backend thì sửa `vite.config.ts` và `nginx.conf`.
- **`*.api.ts`**: bản HTTP và bản mock cùng chữ ký (`typeof xxxHttp`); thay bằng code Orval thì giữ nguyên chữ ký để
  hook và component không đổi.
- **Thông báo của admin**: `AdminNotification` và `data` theo từng `type` (`features/admin/types.ts`) khớp
  `NotificationDto` / `RestaurantNotificationData` của notification-service; backend chỉ thêm field mới vào `data`.
  Loại mới ở backend thì thêm vào `NotificationDataByType` và `notifications.ts` (trước đó hiện câu mặc định).
- **WebSocket `/api/notification/ws`**: tin JSON `{"type":"NOTIFICATION_CREATED","notification":{...}}` (cùng dạng
  với REST) và `{"type":"READ_STATE_CHANGED"}`, loại lạ bị bỏ qua; close code `4001` (hết thời gian sống, nối lại
  ngay) và `1008` (user mở quá nhiều kết nối) trong `use-notification-socket.ts`. Backend đổi tên tin hay close code
  thì sửa cùng lúc.
- **Schema Zod** (`features/*/schemas.ts`) cùng quy tắc với validator của backend (`AuthValidator`,
  `RestaurantValidator`); sửa một bên thì sửa bên kia.

---

## 7. Việc thường gặp: sửa ở đâu

| Việc | Sửa ở | Lưu ý |
|---|---|---|
| Thêm trang | `pages/<khu>/<tên>-page.tsx` (export default) + `routes/paths.ts` + `app/router.tsx` | Chọn guard phù hợp; trang chỉ ghép component |
| Thêm nghiệp vụ mới | `features/<tên>/` với `api/`, `hooks/`, `components/`, `types.ts`, có `schemas.ts`/`store/` khi cần | Thêm bản mock trong `mocks/handlers/` cùng chữ ký |
| Gọi API mới | `features/<x>/api/<x>.api.ts` (HTTP + mock) -> hook TanStack Query -> component | Kiểu khớp DTO backend; dữ liệu API không chép vào Zustand |
| Form mới | Zod trong `schemas.ts` + React Hook Form + `applyApiErrors` | Cùng quy tắc với validator backend |
| Trang chỉ cho một role | Bọc bằng `RoleRoute roles={[...]}` trong `router.tsx` | Role mới có trang riêng: thêm vào `role-home.ts` |
| Component dùng chung | `components/common/` (nghiệp vụ chung) hoặc `npx shadcn@latest add` (`components/ui/`) | Theo `docs/design/ui-guide.md` |
| Đổi màu, font, bo góc | `styles/globals.css` và `docs/design/ui-guide.md` cùng lúc | Hỏi người dùng trước (CLAUDE.md) |
| Sinh code từ OpenAPI | `orval.config.ts` + `npm run api:gen` (backend đang chạy) | Thay phần HTTP trong `*.api.ts`, giữ chữ ký |
| Đổi cách làm mới phiên | `lib/http.ts` | Giữ một refresh tại một thời điểm và danh sách `NO_REFRESH_PATHS` |

---

## 8. Kiểm tra

- Chưa có unit test. Trước khi báo xong: `npm run typecheck && npm run lint && npx prettier --check
  "src/**/*.{ts,tsx,css}" && npm run build` (CLAUDE.md).
- Thử với backend thật (`VITE_USE_MOCK=false`): chạy gateway, auth, restaurant (README gốc), mở
  `http://localhost:5173`.
- Thử không cần backend: `VITE_USE_MOCK=true` trong `.env.local`, tài khoản thử trong README.
- Trang kiểm tra phiên (`/`) cho thấy chuỗi 401 -> làm mới phiên -> gọi lại trong nhật ký request; đặt
  `auth.jwt.access-ttl=1m` ở auth-service để token hết hạn nhanh.
