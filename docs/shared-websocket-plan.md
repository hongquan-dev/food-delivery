# Kế hoạch: chuyển sang một WebSocket dùng chung cho mọi tính năng realtime

Trạng thái: **chưa làm**, chỉ là kế hoạch (viết 2026-12-22).

**Khi nào bắt đầu:** khi có **tính năng thứ hai** ngoài thông báo admin cần đẩy dữ liệu realtime (vd. chat của
`fd-chat-service`, theo dõi đơn của `fd-order-service`/`fd-delivery-service`). Làm phần dùng chung này **trước**,
rồi tính năng mới dùng kênh dùng chung ngay từ đầu. **Không** mở thêm một endpoint WebSocket thứ hai cho tính năng
mới. Trước lúc đó giữ nguyên kênh `/notification/ws` hiện tại.

Phạm vi: `fd-notification-service` (hoặc service mới, xem [D1]), `fd-event-api`, `fd-gateway-service`, service
nguồn của tính năng mới, `frontend` (socket dùng chung, proxy Vite và nginx), `docker/config`, tài liệu
(`README.md`, `HowToStart.md`, `backend/ARCHITECTURE.md`, `frontend/ARCHITECTURE.md`).

Quy tắc của từng phần vẫn áp dụng: `backend/CLAUDE.md`, `frontend/CLAUDE.md`, `CLAUDE.md` gốc (proxy Vite và nginx
đi cùng nhau, ba lớp cấu hình, hai cách chạy). Lúc bắt đầu, chuyển file này thành checklist từng bước có mục
**Kiểm tra** như [admin-notification-checklist.md](admin-notification-checklist.md).

## 1. Hiện trạng (kênh riêng của thông báo)

| Chỗ | Hiện tại | Vì sao chưa dùng chung được |
|---|---|---|
| Endpoint | `/notification/ws` trong `fd-notification-service` (`WebSocketConfig`) | Tên và route gắn với thông báo |
| Bắt tay | `UserHandshakeInterceptor`, `notification.ws.allowed-roles=ADMIN` | Chỉ admin mở được socket |
| Tin gửi xuống | `SocketMessage {type, notification}`, 2 type `NOTIFICATION_CREATED`, `READ_STATE_CHANGED` | Không có khoá phân biệt tính năng; payload có field riêng `notification` |
| Đẩy tin | `NotificationPusher` nghe event Spring sau commit, trong cùng service | Service khác không có đường gửi tin vào socket |
| Phiên | `SessionRegistry` theo user và role, **chỉ của instance này** | Chạy >1 instance thì tin chỉ tới người nối vào instance tạo ra tin |
| Frontend | `features/admin/hooks/use-notification-socket.ts` tự `new WebSocket`, gắn trong `admin-layout.tsx` | Chỉ trang admin mở socket; tính năng khác không đăng ký nhận tin được |
| Proxy | gateway route `notification-ws-route`; `location = /api/notification/ws` (nginx); `ws: true` (Vite) | Path cố định cho thông báo |
| Cấu hình | `notification.ws.*` (`application.properties`, `docker/config/notification.properties`), `services.notification.ws-url` | Tên gắn với thông báo |

Phần giữ nguyên vì đã đúng cho kênh dùng chung: client chỉ nhận, mọi hành động đi qua REST; tin realtime là "báo
nhanh", REST là nguồn sự thật, nối lại thì tải lại qua REST; heartbeat, `max-lifetime` (đóng `4001`),
`max-sessions-per-user` (đóng `1008`), giới hạn gửi.

## 2. Mục tiêu

- Mỗi tab mở **một** WebSocket, cho mọi vai trò đã đăng nhập, mọi tính năng dùng chung.
- Mỗi tin có `topic` (tính năng nào) và `type` (sự kiện gì trong tính năng đó).
- Service bất kỳ gửi được tin tới user hoặc role mà không cần tự giữ WebSocket.
- Frontend: một module socket dùng chung; mỗi tính năng chỉ đăng ký topic của mình.
- Thêm tính năng realtime sau này **không** cần sửa gateway, nginx, Vite hay cấu hình Docker.

Ngoài phạm vi: STOMP/SockJS, client gửi dữ liệu nghiệp vụ qua socket, đảm bảo giao tin (vẫn best-effort, REST là
nguồn sự thật).

## 3. Quyết định cần chốt trước khi làm

Gợi ý mặc định ở cột "Đề xuất"; đổi thì sửa bảng trước rồi mới sửa code.

| # | Câu hỏi | Đề xuất | Lý do / phương án khác |
|---|---|---|---|
| D1 | Service nào giữ socket? | Giữ trong `fd-notification-service` | Đã có sẵn bắt tay, heartbeat, giới hạn, test. Tách ra `fd-realtime-service` riêng (không cần DB) khi tải socket cần scale độc lập với thông báo |
| D2 | Path | `/realtime/ws` (qua nginx/Vite: `/api/realtime/ws`) | Không gắn với tính năng nào; đổi service giữ socket sau này chỉ cần đổi `uri` của route gateway |
| D3 | Giao thức | WebSocket thường + JSON envelope tự định nghĩa | STOMP có sẵn destination/subscribe nhưng nặng hơn, cần client lib và broker; chỉ cân nhắc nếu D5 chọn client tự subscribe nhiều |
| D4 | Định dạng tin | `{"topic":"notification","type":"CREATED","data":{...}}` | `topic` và `type` là chuỗi, `data` tuỳ topic, có thể không có. Topic lạ thì client bỏ qua |
| D5 | Ai quyết định người nhận? | Server: service nguồn chỉ rõ `userIds` hoặc `role` | Không cần client subscribe, không cần kiểm quyền theo tài nguyên trên socket. Chỉ thêm tin điều khiển `SUBSCRIBE`/`UNSUBSCRIBE` khi có nhu cầu "chỉ nhận khi đang mở trang X" mà lọc ở client không đủ |
| D6 | Vai trò được mở socket | Mọi role đã đăng nhập (`realtime.ws.allowed-roles` liệt kê đủ) | Người nhận lọc theo D5, không theo bắt tay |
| D7 | Service khác gửi tin vào socket thế nào? | Kafka topic `realtime.push.v1` (hằng số trong `Topics` của `fd-event-api`), service nguồn ghi qua outbox như `restaurant.events.v1` | Gọi gRPC/REST trực tiếp thì service nguồn phải biết instance nào giữ phiên; Kafka tách được hai bên |
| D8 | Nhiều instance của service giữ socket | Consumer của `realtime.push.v1` dùng group riêng cho từng instance (vd. `fd-notification-service-push-<uuid>`), `auto-offset-reset=latest`; mỗi instance tự lọc phiên của mình | Chỉ bắt buộc khi chạy >1 instance; lúc đó thông báo cũng phải đẩy qua đường này thay vì event Spring trong process |
| D9 | Chuyển đổi | Đổi một lần cả backend lẫn frontend trong cùng việc, không giữ `/notification/ws` song song | Frontend và backend cùng repo, không có client ngoài. Tab mở bundle cũ sẽ nối lại thất bại đến khi tải lại trang |

## 4. Thiết kế

```
Service nguồn (vd. order) ── outbox ──► Kafka realtime.push.v1  {target:{userIds|role}, topic, type, data}
                                              │ (D8: mỗi instance một group)
notification :8086 ◄──────────────────────────┘
   RealtimePushListener ──► RealtimePublisher.publish(target, topic, type, data)
   NotificationService ── event Spring sau commit ──► RealtimePublisher   (thông báo vẫn đi trong process)
   RealtimePublisher ── SessionRegistry (user/role) ──► các WebSocketSession

FE: RealtimeProvider (1 socket / tab, ở cấp app khi đã đăng nhập)
   onmessage ──► dispatch theo topic ──► useRealtime('notification', handler), useRealtime('order', handler)...
   nối lại ──► gọi onResync của từng tính năng đã đăng ký (mỗi tính năng tự tải lại qua REST)
```

### Backend (`fd-notification-service`)

- `WebSocketConfig.PATH = "/realtime/ws"`; `api-flow.exclude-paths` đổi theo.
- `SocketMessage` thành `RealtimeMessage(String topic, String type, Object data)`. Hai tin hiện tại thành
  `{"topic":"notification","type":"CREATED","data":<NotificationDto>}` và `{"topic":"notification","type":"READ_STATE_CHANGED"}`.
- Tách phần gửi chung ra khỏi `NotificationPusher`: `RealtimePublisher` (ghi JSON một lần, gửi tới từng phiên,
  đóng phiên lỗi, log) với `toUsers(...)`, `toRole(...)`. `NotificationPusher` chỉ còn chuyển event thông báo thành
  lời gọi `RealtimePublisher`.
- Thuộc tính `notification.ws.*` thành `realtime.ws.*` (record `WebSocketProperties` đổi prefix), `allowed-roles`
  liệt kê mọi role (D6). Cập nhật cả lớp Docker (`docker/config/notification.properties`).
- `RealtimePushListener`: `@KafkaListener` trên `realtime.push.v1`, kiểm tra hợp lệ (topic/type không rỗng, có
  target), sai thì vào dead letter như `RestaurantEventListener`; không cần `processed_events` vì gửi trùng chỉ làm
  client tải lại.
- Test: chuyển test hiện có sang tên mới; thêm test listener (tin hợp lệ, tin hỏng, target theo user và theo role).

### `fd-event-api`

- `Topics.REALTIME_PUSH = "realtime.push.v1"` và record `RealtimePush(Target target, String topic, String type,
  JsonNode data)`, `Target(List<Long> userIds, String role)` (đúng một trong hai), có test như `RestaurantSubmittedForReviewTest`.

### Gateway, proxy, Docker

- Route `notification-ws-route` thành `realtime-ws-route`, `Path=/realtime/ws`, vẫn `JwtAuth`, `order=-1`;
  `services.notification.ws-url` giữ nguyên (D1) hoặc đổi theo service mới.
- `frontend/nginx.conf`: `location = /api/realtime/ws` (giữ nguyên upgrade, `proxy_read_timeout`).
  `frontend/vite.config.ts`: sửa comment; `ws: true` đã áp dụng cho cả `/api`.
- Tạo topic `realtime.push.v1` theo cách dự án đang tạo `restaurant.events.v1`.

### Frontend

- `src/lib/realtime/`: client dùng chung chuyển nguyên logic nối lại từ `use-notification-socket.ts` (mã `4001`,
  `1008`, refresh qua `authApi.me()`, lùi dần tối đa 30s), đọc envelope, phát theo `topic`.
- `RealtimeProvider` gắn ở cấp app, chỉ mở socket khi đã đăng nhập, đóng khi đăng xuất.
- `useRealtime(topic, { onMessage, onResync })`: tính năng đăng ký khi mount, huỷ khi unmount. `onResync` chạy sau
  mỗi lần nối lại để tính năng tự tải lại dữ liệu của mình qua REST (thay `reloadAll` hiện tại).
- `use-notification-socket.ts` chỉ còn phần riêng của thông báo (cập nhật cache, toast, làm mới số liệu admin),
  đăng ký `topic: 'notification'`.

## 5. Thứ tự làm (mỗi bước build và test pass)

1. Chốt bảng D1–D9.
2. Backend: envelope mới, `RealtimePublisher`, path và thuộc tính mới; gateway route; nginx và Vite; frontend dùng
   module chung và chuyển hook thông báo sang `useRealtime`. Bước này phải làm cùng lúc (D9). Tính năng thông báo
   chạy như cũ qua kênh mới.
3. `fd-event-api`: hợp đồng `RealtimePush` và topic; `RealtimePushListener` ở service giữ socket.
4. Tính năng thứ hai: service nguồn ghi `RealtimePush` qua outbox; frontend dùng `useRealtime('<topic>')`.
5. Tài liệu: `backend/ARCHITECTURE.md`, `frontend/ARCHITECTURE.md`, `README.md`, `HowToStart.md` (path mới, thuộc
   tính mới, cách thêm một topic realtime).
6. Nghiệm thu theo "Kiểm tra trước khi báo xong" của `CLAUDE.md` gốc, **cả hai cách chạy**: thông báo admin vẫn tới
   ngay; tính năng thứ hai nhận tin; mỗi tab chỉ có một kết nối WebSocket (DevTools → Network → WS); tắt và bật lại
   service giữ socket thì client tự nối lại và tải lại dữ liệu.

## 6. Khi nào vẫn nên tách kênh riêng

- Luồng tin rất dày (vd. vị trí shipper mỗi giây) làm chậm các tin khác hoặc vượt `send-buffer-size`.
- Đối tượng hoặc xác thực khác hẳn (vd. kênh công khai không đăng nhập).
- Cần scale phần socket độc lập: khi đó tách service giữ socket theo D1, vẫn là một kênh với client.
