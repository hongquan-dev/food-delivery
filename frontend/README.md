# Ăn Gì — Food Delivery Web

Frontend của hệ thống giao đồ ăn (backend: Spring Boot microservices trong `../backend`).

| Mảng | Công nghệ |
| --- | --- |
| Build & core | Vite 8 + React 19 + TypeScript 6 |
| Routing | React Router 8 (data router, `createBrowserRouter`) |
| UI | Tailwind CSS 4 (`@tailwindcss/vite`) + shadcn/ui (Radix) + Lucide |
| Server state | TanStack Query 5 + Axios |
| Client state | Zustand |
| API type-gen | Orval (`npm run api:gen`) |
| Form | React Hook Form + Zod |
| Bảng dữ liệu | TanStack Table 9 (`components/common/data-table.tsx`) |
| Animation | Motion (`motion/react`) |

> Cần **Node ≥ 22.22** (React Router 8 và Orval 8 yêu cầu; xem `.nvmrc`, `engines` trong `package.json`).
> TypeScript giữ ở 6.0 vì `typescript-eslint` chưa hỗ trợ TypeScript 7.

## Chạy

```bash
npm install
npm run dev          # http://localhost:5173
```

Mặc định `VITE_USE_MOCK=false` (`.env.development`), nên app gọi **backend thật**. Cần chạy trước
`fd-gateway-service` (:8080) và `fd-auth-service` (:8081, cần PostgreSQL) trong `../backend`; kênh nhà hàng cần thêm
`fd-restaurant-service` (:8082). Mở app bằng `http://localhost:5173` (không phải `127.0.0.1`): auth chỉ nhận đăng
nhập từ origin này. Mọi request `/api/**`
được Vite proxy tới gateway (`VITE_PROXY_TARGET`) sau khi bỏ tiền tố `/api`, rồi gateway chuyển `/auth/**` sang
`fd-auth-service`; cookie `refresh_token` (`Path=/auth`) được đổi thành `Path=/api/auth` để trình duyệt gửi kèm.
Vì frontend và API chạy cùng origin nên cookie HttpOnly của `fd-auth-service` hoạt động, không gặp lỗi CORS.

Chạy trong Docker (`docker compose up -d --build` ở thư mục gốc, mở `http://localhost:8000`): image build bằng
`Dockerfile`, nginx phục vụ bản build và proxy `/api` theo `nginx.conf`, làm đúng như proxy của Vite ở trên. Sửa
proxy của Vite thì sửa cả `nginx.conf`. Chi tiết: mục "Docker" trong `../README.md`.

Sau khi đăng nhập, trang chủ là trang kiểm tra phiên: làm mới phiên bằng `POST /auth/refresh` và ghi nhật ký request.
Muốn thấy access token hết hạn nhanh, đặt `auth.jwt.access-ttl=1m` trong `application.properties` của `fd-auth-service` khi thử.

Chạy không cần backend: tạo file `.env.local` với `VITE_USE_MOCK=true`, app dùng **dữ liệu giả**.
Tài khoản thử: `demo` / `matkhau123` (đăng nhập bằng `demo@angi.vn` hoặc `0901 234 567` cũng được).
Tài khoản `bi.khoa` / `matkhau123` dùng để thử trường hợp tài khoản bị khoá. Tài khoản `chu.quan` / `matkhau123` là
chủ quán, đăng nhập vào thẳng kênh nhà hàng. Tài khoản `quan.tri` / `matkhau123` là quản trị viên, vào thẳng
trang `/admin`. Với backend thật, trang duyệt quán gọi API thật, các trang admin khác vẫn dùng dữ liệu giả. Tài khoản chủ
quán và quản trị viên tạo bằng cách đăng ký rồi đổi role trong database (xem `postman/README.md` của backend).

| Lệnh | Việc |
| --- | --- |
| `npm run build` | typecheck + build production |
| `npm run lint` / `npm run format` | ESLint / Prettier (tự sắp xếp class Tailwind) |
| `npm run api:gen` | sinh client + hook React Query từ OpenAPI (backend phải đang chạy và bật springdoc) |

## Cấu trúc

```
src/
├── app/                 # Khởi tạo app: providers, router, trang lỗi
├── api/
│   ├── generated/       # Code do Orval sinh (không sửa tay)
│   └── mutator/         # customInstance: Orval gọi qua axios dùng chung
├── assets/              # Ảnh, SVG import trong code
├── components/
│   ├── ui/              # shadcn/ui (chỉ chỉnh style, không chứa logic nghiệp vụ)
│   ├── common/          # Component dùng chung: Logo, FoodImage, DataTable...
│   └── layout/          # MainLayout, AuthLayout, header, footer
├── config/              # env.ts (biến môi trường có kiểu), site.ts
├── features/            # Mỗi nghiệp vụ một thư mục, tự chứa
│   ├── auth/            #   api/ hooks/ store/ components/ schemas.ts types.ts
│   ├── catalog/         #   quán, món, danh mục, voucher
│   ├── merchant/        #   kênh nhà hàng: quán của chủ quán, tạo quán
│   ├── session-test/    #   trang kiểm tra phiên: làm mới phiên, nhật ký request
│   └── cart/            #   giỏ hàng (Zustand + localStorage)
├── hooks/               # Hook dùng chung: useDebounce, useMealTime
├── lib/                 # http (axios + refresh token), api-error, query-client, format, utils
├── mocks/               # Dữ liệu giả + handler giả lập backend
├── pages/               # Một file cho mỗi route, chỉ ghép các component của feature
├── routes/              # paths, role-home, guard: ProtectedRoute / RoleRoute / RoleHomeRedirect / GuestRoute
├── stores/              # Store Zustand dùng chung nhiều feature (địa chỉ giao)
├── styles/              # globals.css: token màu (CSS variables) cho shadcn
└── types/               # Kiểu dùng chung: ApiResponse<T> khớp backend
```

**Quy ước**

- `pages/` chỉ ghép component lại, logic nằm trong `features/*`. Một feature không import nội bộ feature khác,
  trừ store và kiểu dữ liệu.
- Server state (dữ liệu từ API) dùng **TanStack Query**. **Zustand** chỉ giữ state thuần client (đăng nhập, giỏ,
  địa chỉ). Không copy dữ liệu từ API vào Zustand.
- Mỗi `features/*/api/*.api.ts` có 2 bản cùng chữ ký: gọi HTTP thật và mock. `env.useMock` quyết định dùng bản nào.
  Khi có code Orval thì thay bản HTTP, hook và component giữ nguyên.
- Lỗi luôn là `ApiError` (`status`, `code`, `fieldErrors`). Dùng `applyApiErrors(form, error)` để hiện lỗi
  của backend dưới đúng ô input.
- Không lưu token. Access/refresh token nằm trong cookie HttpOnly, trạng thái đăng nhập lấy từ `GET /auth/me`.
  Khi một request bị 401, interceptor gọi `/auth/refresh` một lần rồi gửi lại request.
- Thêm component shadcn: `npx shadcn@latest add <tên>`, cấu hình trong `components.json`. Tailwind 4 không còn
  `tailwind.config.ts`: token khai báo trong `src/styles/globals.css` (`@theme inline`).

## Trang hiện có

| Route | Trang | Ghi chú |
| --- | --- | --- |
| `/` | Kiểm tra phiên | Cần đăng nhập (chủ quán được chuyển sang `/merchant`); làm mới phiên, nhật ký request, đăng xuất |
| `/login` | Đăng nhập | username / email / SĐT; lỗi theo field, `INVALID_CREDENTIALS`, `ACCOUNT_DISABLED` |
| `/register` | Đăng ký | Validate giống `AuthValidator`; đăng ký xong tự đăng nhập |
| `/merchant` | Kênh nhà hàng | Chỉ role `RESTAURANT_OWNER` (`RoleRoute`); chưa có quán thì form tạo quán, có rồi thì tổng quan quán |
| mọi đường dẫn khác | Không tìm thấy | Trong `MainLayout` (header, footer, giỏ hàng) |

**Trang theo role:** sau khi đăng nhập, mỗi role vào trang chủ của mình (`routes/role-home.ts`): chủ quán vào
`/merchant`, role khác vào `/`. Vào trang không dành cho role của mình thì bị đưa về trang chủ của role đó. Đây chỉ là
chọn giao diện; backend vẫn tự kiểm tra role của từng API.

Giao diện khách đặt món (`features/catalog`: tìm kiếm, voucher, món bán chạy, danh sách quán; `features/cart`: giỏ
hàng) đã có component và dữ liệu giả nhưng **chưa gắn vào route nào**. API của `fd-restaurant-service` trong
`features/catalog/api/catalog.api.ts` mới là đường dẫn **dự kiến**, cần sửa lại cho khớp khi backend xong.
