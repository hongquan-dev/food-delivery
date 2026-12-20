import { ApiError } from '@/lib/api-error'
import type {
  AdminNotification,
  AdminOrder,
  AdminOverview,
  AdminPromotion,
  AdminRestaurant,
  AdminRestaurantStatus,
  AdminUser,
  DriverProfile,
  DriverReviewAction,
  NotificationListParams,
  NotificationPage,
  RestaurantReviewAction,
} from '@/features/admin/types'
import {
  incomingAdminNotification,
  seedAdminNotifications,
  seedAdminOrders,
  seedAdminPromotions,
  seedAdminRestaurants,
  seedAdminUsers,
  seedDriverProfiles,
} from '@/mocks/data/admin'
import { mockLatency } from '@/mocks/utils'

/*
 * Giả lập API quản trị. Phần quán và thông báo dùng khi `VITE_USE_MOCK=true`, các phần khác luôn dùng vì backend
 * chưa có API.
 * Dữ liệu giữ trong bộ nhớ: F5 là về dữ liệu ban đầu.
 * Không kiểm tra role ở đây vì admin đăng nhập bằng backend thật; `RoleRoute` đã chặn role khác ở phía giao diện.
 */
const db = {
  restaurants: structuredClone(seedAdminRestaurants),
  users: structuredClone(seedAdminUsers),
  drivers: structuredClone(seedDriverProfiles),
  orders: structuredClone(seedAdminOrders),
  promotions: structuredClone(seedAdminPromotions),
  notifications: structuredClone(seedAdminNotifications),
}

// Cỡ trang mặc định và lớn nhất, giống NotificationPage của backend
const NOTIFICATION_PAGE_SIZE = 20
const NOTIFICATION_MAX_PAGE_SIZE = 50

// Giả lập thông báo tới trong lúc đang mở trang: khoảng 30 giây sau lần tải thông báo đầu tiên, quán "Lẩu dê 88"
// (đang bị từ chối) gửi duyệt lại, quán chuyển về chờ duyệt như khi chủ quán gửi lại thật.
const INCOMING_DELAY_MS = 30_000
let incomingAt: number | null = null

function deliverIncoming() {
  if (incomingAt === null) {
    incomingAt = Date.now() + INCOMING_DELAY_MS
    return
  }
  if (Date.now() < incomingAt) return
  incomingAt = Number.POSITIVE_INFINITY
  const nextId = Math.max(...db.notifications.map((n) => n.id)) + 1
  db.notifications.unshift(incomingAdminNotification(nextId))
  const restaurant = db.restaurants.find((r) => r.id === 107)
  if (restaurant?.status === 'REJECTED') {
    restaurant.status = 'PENDING'
    restaurant.reviewNote = null
    restaurant.submittedAt = new Date().toISOString()
  }
}

/** Sơ đồ chuyển trạng thái quán, giống `RestaurantReviewService` của backend */
const RESTAURANT_TRANSITIONS: Record<
  RestaurantReviewAction,
  { from: AdminRestaurantStatus; to: AdminRestaurantStatus; needsNote: boolean }
> = {
  approve: { from: 'PENDING', to: 'ACTIVE', needsNote: false },
  reject: { from: 'PENDING', to: 'REJECTED', needsNote: true },
  suspend: { from: 'ACTIVE', to: 'SUSPENDED', needsNote: true },
  reactivate: { from: 'SUSPENDED', to: 'ACTIVE', needsNote: false },
}

function find<T extends { id: number }>(rows: T[], id: number, code: string): T {
  const row = rows.find((r) => r.id === id)
  if (!row) throw new ApiError(404, code, `Not found: ${id}`)
  return row
}

// Mã lỗi giống AdminRestaurantValidator của backend
function requireNote(note: string | undefined) {
  const trimmed = note?.trim()
  if (!trimmed) {
    throw new ApiError(400, 'INVALID_REVIEW_NOTE', 'Reason is required', [
      { field: 'note', message: 'Nhập lý do' },
    ])
  }
  return trimmed
}

const isToday = (iso: string) => new Date(iso).toDateString() === new Date().toDateString()

export const adminMock = {
  async getOverview(): Promise<AdminOverview> {
    await mockLatency(200, 500)
    const today = db.orders.filter((o) => isToday(o.createdAt))
    return {
      pendingRestaurants: db.restaurants.filter((r) => r.status === 'PENDING').length,
      pendingDrivers: db.drivers.filter((d) => d.status === 'PENDING').length,
      ordersToday: today.length,
      revenueToday: today
        .filter((o) => o.status !== 'CANCELLED')
        .reduce((sum, o) => sum + o.total, 0),
      ordersInProgress: db.orders.filter((o) =>
        ['PLACED', 'PREPARING', 'DELIVERING'].includes(o.status),
      ).length,
      lockedUsers: db.users.filter((u) => !u.active).length,
    }
  },

  /** Quán theo trạng thái; không truyền thì lấy tất cả. Quán chờ duyệt lâu nhất đứng đầu. */
  async listRestaurants(status?: AdminRestaurantStatus): Promise<AdminRestaurant[]> {
    await mockLatency()
    return structuredClone(
      db.restaurants
        .filter((r) => !status || r.status === status)
        .sort((a, b) => a.submittedAt.localeCompare(b.submittedAt)),
    )
  },

  /** Chuyển sai sơ đồ -> 409 `INVALID_STATUS_TRANSITION`; `reject`/`suspend` thiếu lý do -> 400. */
  async reviewRestaurant(
    id: number,
    action: RestaurantReviewAction,
    note?: string,
  ): Promise<AdminRestaurant> {
    await mockLatency(400, 800)
    const restaurant = find(db.restaurants, id, 'RESTAURANT_NOT_FOUND')
    const rule = RESTAURANT_TRANSITIONS[action]
    if (restaurant.status !== rule.from) {
      throw new ApiError(
        409,
        'INVALID_STATUS_TRANSITION',
        `Cannot ${action} a ${restaurant.status} restaurant`,
      )
    }
    restaurant.reviewNote = rule.needsNote ? requireNote(note) : null
    restaurant.status = rule.to
    restaurant.reviewedAt = new Date().toISOString()
    return structuredClone(restaurant)
  },

  async listUsers(): Promise<AdminUser[]> {
    await mockLatency()
    return structuredClone(db.users)
  },

  /** Khoá / mở khoá tài khoản. Không tự khoá tài khoản admin. */
  async setUserActive(id: number, active: boolean): Promise<AdminUser> {
    await mockLatency(300, 600)
    const user = find(db.users, id, 'USER_NOT_FOUND')
    if (user.role === 'ADMIN') {
      throw new ApiError(409, 'CANNOT_LOCK_ADMIN', 'Admin accounts cannot be locked here')
    }
    user.active = active
    return structuredClone(user)
  },

  async listDrivers(): Promise<DriverProfile[]> {
    await mockLatency()
    return structuredClone(
      [...db.drivers].sort((a, b) => a.submittedAt.localeCompare(b.submittedAt)),
    )
  },

  /** Hồ sơ tài xế chỉ duyệt được khi đang `PENDING`; từ chối bắt buộc có lý do. */
  async reviewDriver(
    id: number,
    action: DriverReviewAction,
    note?: string,
  ): Promise<DriverProfile> {
    await mockLatency(400, 800)
    const driver = find(db.drivers, id, 'DRIVER_PROFILE_NOT_FOUND')
    if (driver.status !== 'PENDING') {
      throw new ApiError(409, 'INVALID_STATUS_TRANSITION', `Driver profile is ${driver.status}`)
    }
    driver.reviewNote = action === 'reject' ? requireNote(note) : null
    driver.status = action === 'approve' ? 'APPROVED' : 'REJECTED'
    return structuredClone(driver)
  },

  /** Đơn mới nhất trước. */
  async listOrders(): Promise<AdminOrder[]> {
    await mockLatency()
    return structuredClone([...db.orders].sort((a, b) => b.createdAt.localeCompare(a.createdAt)))
  },

  async listPromotions(): Promise<AdminPromotion[]> {
    await mockLatency()
    return structuredClone(db.promotions)
  },

  async setPromotionActive(id: number, active: boolean): Promise<AdminPromotion> {
    await mockLatency(300, 600)
    const promotion = find(db.promotions, id, 'PROMOTION_NOT_FOUND')
    promotion.active = active
    return structuredClone(promotion)
  },

  /**
   * Một trang thông báo, mới nhất (ID lớn nhất) trước, như `GET /notification/notifications`: `before` lấy cái cũ
   * hơn ID đó, `unreadOnly` chỉ lấy cái chưa đọc. Sai tham số -> 400 `INVALID_QUERY_PARAMETERS`.
   */
  async listNotifications({
    before,
    unreadOnly = false,
    size = NOTIFICATION_PAGE_SIZE,
  }: NotificationListParams = {}): Promise<NotificationPage> {
    await mockLatency(200, 500)
    if (size < 1 || size > NOTIFICATION_MAX_PAGE_SIZE || (before !== undefined && before <= 0)) {
      throw new ApiError(400, 'INVALID_QUERY_PARAMETERS', 'Query parameters are invalid')
    }
    deliverIncoming()
    const rows = db.notifications
      .filter((n) => (before === undefined || n.id < before) && (!unreadOnly || !n.readAt))
      .sort((a, b) => b.id - a.id)
    const items = rows.slice(0, size)
    return structuredClone({
      items,
      nextCursor: rows.length > size ? items[items.length - 1].id : null,
    })
  },

  async getUnreadCount(): Promise<number> {
    await mockLatency(100, 250)
    deliverIncoming()
    return db.notifications.filter((n) => !n.readAt).length
  },

  /** Một thông báo, không đánh dấu đã đọc; không có -> 404 `NOTIFICATION_NOT_FOUND`. */
  async getNotification(id: number): Promise<AdminNotification> {
    await mockLatency(150, 300)
    return structuredClone(find(db.notifications, id, 'NOTIFICATION_NOT_FOUND'))
  },

  /** Đánh dấu đã đọc / chưa đọc một thông báo; đọc rồi thì giữ mốc đọc lần đầu. */
  async setNotificationRead(id: number, read: boolean): Promise<AdminNotification> {
    await mockLatency(150, 300)
    const notification = find(db.notifications, id, 'NOTIFICATION_NOT_FOUND')
    notification.readAt = read ? (notification.readAt ?? new Date().toISOString()) : null
    return structuredClone(notification)
  },

  /** Đánh dấu đã đọc hết; trả số chưa đọc sau đó (luôn 0), như `POST .../read-all`. */
  async markAllNotificationsRead(): Promise<number> {
    await mockLatency(200, 400)
    const now = new Date().toISOString()
    db.notifications.forEach((n) => (n.readAt ??= now))
    return 0
  },
}
