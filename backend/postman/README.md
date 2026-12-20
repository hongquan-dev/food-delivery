# cURL của các API

Mỗi API HTTP của backend có một file `.txt` chứa đúng một lệnh cURL, chia thư mục theo service:

```
postman/
├── fd-gateway-service/      GET_gateway_health.txt
├── fd-auth-service/         POST_auth_register.txt, POST_auth_login.txt, GET_auth_me.txt, POST_auth_refresh.txt,
│                            POST_auth_logout.txt, GET_auth_.well-known_jwks.json.txt
├── fd-order-service/        GET_order_health.txt
├── fd-restaurant-service/   GET_restaurant_health.txt, POST_restaurant_restaurants.txt,
│                            GET_restaurant_restaurants_me.txt, POST_restaurant_restaurants_me_resubmit.txt,
│                            GET_restaurant_admin_restaurants.txt,
│                            POST_restaurant_admin_restaurants_{id}_approve.txt (và _reject, _suspend, _reactivate)
├── fd-notification-service/ GET_notification_health.txt, GET_notification_notifications.txt,
│                            GET_notification_notifications_unread-count.txt, GET_notification_notifications_{id}.txt,
│                            POST_notification_notifications_{id}_read.txt (và _unread),
│                            POST_notification_notifications_read-all.txt
├── fd-delivery-service/     GET_delivery_health.txt
└── fd-chat-service/         GET_chat_health.txt
```

**Tên file:** method viết hoa + path của API, `/` đổi thành `_` vì tên file không được chứa `/`, vd.
`POST /auth/login` → `POST_auth_login.txt`, `GET /auth/.well-known/jwks.json` → `GET_auth_.well-known_jwks.json.txt`.

Biến trong path giữ nguyên như trong `api-routes.xml`, vd. `POST /restaurant/admin/restaurants/{id}/approve` →
`POST_restaurant_admin_restaurants_{id}_approve.txt`.

**Dùng với Postman:** mở file, chọn hết (Ctrl+A), copy, dán vào thanh URL của một request mới. Postman tự chuyển
thành request đủ method, header, body.

**Dữ liệu giả cần thay** trước khi gửi:

| Giá trị giả | Thay bằng |
|---|---|
| `PASTE_ACCESS_TOKEN` | Cookie `access_token` nhận được khi login |
| `PASTE_REFRESH_TOKEN` | Cookie `refresh_token` nhận được khi login |
| `17939522301001` | ID thật của một user |
| `17939522302001` | ID thật của một nhà hàng (`id` trong kết quả `GET_restaurant_admin_restaurants.txt`) |
| `17939522308001` | ID thật của một thông báo (`id` trong `items` của `GET_notification_notifications.txt`) |
| `quan.nguyen`, `Abc@12345`, `quan.nguyen@example.com`, `0912345678` | Tài khoản muốn đăng ký / đăng nhập |
| `Phở Hà Nội`, `12 Lý Thái Tổ, Hoàn Kiếm, Hà Nội` | Thông tin nhà hàng muốn tạo |

Đã login bằng Postman thì Postman tự lưu và gửi cookie: có thể xoá header `Cookie` trong request thay vì dán token.

**URL:** API công khai đi qua gateway `http://localhost:8080`, như frontend. Health check và service chưa có route ở
gateway (delivery, chat) gọi thẳng cổng của service, chỉ được từ chính máy chạy service (cổng nghe trên
`127.0.0.1`). Không có API HTTP nội bộ: service nói chuyện với nhau qua gRPC hoặc sự kiện Kafka.

**Tài khoản có role khác `CUSTOMER`:** đăng ký luôn ra `CUSTOMER`, chưa có API cấp role. Để thử API của chủ quán
(`POST_restaurant_restaurants.txt`) hay của admin (`*_restaurant_admin_*.txt`, `*_notification_notifications*.txt`, role `ADMIN`), đăng ký một tài khoản bằng `POST_auth_register.txt`, đổi role trong database
`FD_auth_db`, rồi **đăng nhập lại** (token cũ vẫn mang role cũ):

```sql
UPDATE users SET role = 'RESTAURANT_OWNER' WHERE username = 'quan.nguyen';
```

Role hợp lệ: `CUSTOMER`, `RESTAURANT_OWNER`, `DRIVER`, `ADMIN` (`UserRole` của common-dto-lib). Đây là dữ liệu thử của
riêng máy mình, không viết thành migration.
