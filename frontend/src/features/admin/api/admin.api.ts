import { env } from '@/config/env'
import { http } from '@/lib/http'
import { adminMock } from '@/mocks/handlers/admin.mock'
import type { ApiResponse } from '@/types/api'
import type {
  AdminNotification,
  AdminOverview,
  AdminRestaurant,
  AdminRestaurantStatus,
  NotificationListParams,
  NotificationPage,
  RestaurantReviewAction,
} from '@/features/admin/types'

// Thao tác mà backend bắt buộc gửi kèm lý do (`{"note": "..."}`); hai thao tác còn lại không có body
const NOTE_ACTIONS: ReadonlySet<RestaurantReviewAction> = new Set(['reject', 'suspend'])

/** Duyệt quán gọi fd-restaurant-service qua gateway; chỉ tài khoản `ADMIN`, role khác nhận 403 `ACCESS_DENIED`. */
const restaurantReviewHttp = {
  /** Quán theo trạng thái, không truyền thì lấy tất cả; quán chờ duyệt lâu nhất đứng đầu. */
  listRestaurants: (status?: AdminRestaurantStatus): Promise<AdminRestaurant[]> =>
    http
      .get<ApiResponse<AdminRestaurant[]>>('/restaurant/admin/restaurants', {
        params: status ? { status } : undefined,
      })
      .then((r) => r.data.data),

  /**
   * `approve` / `reject` / `suspend` / `reactivate` là đoạn cuối của path. Chuyển sai sơ đồ -> 409
   * `INVALID_STATUS_TRANSITION`; `reject`/`suspend` thiếu lý do -> 400 `INVALID_REVIEW_NOTE`.
   */
  reviewRestaurant: (
    id: number,
    action: RestaurantReviewAction,
    note?: string,
  ): Promise<AdminRestaurant> =>
    http
      .post<ApiResponse<AdminRestaurant>>(
        `/restaurant/admin/restaurants/${id}/${action}`,
        NOTE_ACTIONS.has(action) ? { note: note ?? null } : undefined,
      )
      .then((r) => r.data.data),
}

/**
 * Thông báo của admin gọi fd-notification-service qua gateway (`<roles>ADMIN</roles>`). Thông báo không thuộc người
 * gọi -> 404 `NOTIFICATION_NOT_FOUND`. Đổi trạng thái đọc thì các tab khác của cùng admin nhận `READ_STATE_CHANGED`
 * qua WebSocket (`use-notification-socket.ts`).
 */
const notificationHttp = {
  /** Một trang, mới nhất trước; trang sau gửi `before = nextCursor`. Sai tham số -> 400 `INVALID_QUERY_PARAMETERS`. */
  listNotifications: ({ before, unreadOnly, size }: NotificationListParams = {}) =>
    http
      .get<ApiResponse<NotificationPage>>('/notification/notifications', {
        params: { before, unreadOnly: unreadOnly || undefined, size },
      })
      .then((r) => r.data.data),

  getUnreadCount: () =>
    http
      .get<ApiResponse<{ count: number }>>('/notification/notifications/unread-count')
      .then((r) => r.data.data.count),

  /** Không đánh dấu đã đọc, dùng khi mở chi tiết của thông báo chưa có trong các trang đã tải. */
  getNotification: (id: number) =>
    http
      .get<ApiResponse<AdminNotification>>(`/notification/notifications/${id}`)
      .then((r) => r.data.data),

  setNotificationRead: (id: number, read: boolean) =>
    http
      .post<ApiResponse<AdminNotification>>(
        `/notification/notifications/${id}/${read ? 'read' : 'unread'}`,
      )
      .then((r) => r.data.data),

  /** Trả số chưa đọc sau đó. */
  markAllNotificationsRead: () =>
    http
      .post<ApiResponse<{ count: number }>>('/notification/notifications/read-all')
      .then((r) => r.data.data.count),
}

/**
 * API quản trị khi chạy với backend thật: phần quán và thông báo gọi backend, các phần khác (tài khoản, tài xế, đơn,
 * khuyến mãi) vẫn là mock vì backend chưa có API. Số quán chờ duyệt ở tổng quan đếm từ backend; các số khác vẫn giả.
 */
const adminHttp: typeof adminMock = {
  ...adminMock,
  ...restaurantReviewHttp,
  ...notificationHttp,
  async getOverview(): Promise<AdminOverview> {
    const [overview, pending] = await Promise.all([
      adminMock.getOverview(),
      restaurantReviewHttp.listRestaurants('PENDING'),
    ])
    return { ...overview, pendingRestaurants: pending.length }
  },
}

export const adminApi: typeof adminMock = env.useMock ? adminMock : adminHttp
