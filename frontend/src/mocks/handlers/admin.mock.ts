import { ApiError } from '@/lib/api-error'
import type {
  AdminOrder,
  AdminOverview,
  AdminPromotion,
  AdminRestaurant,
  AdminRestaurantStatus,
  AdminUser,
  DriverProfile,
  DriverReviewAction,
  RestaurantReviewAction,
} from '@/features/admin/types'
import {
  seedAdminOrders,
  seedAdminPromotions,
  seedAdminRestaurants,
  seedAdminUsers,
  seedDriverProfiles,
} from '@/mocks/data/admin'
import { mockLatency } from '@/mocks/utils'

/*
 * Giả lập API quản trị. Phần quán dùng khi `VITE_USE_MOCK=true`, các phần khác luôn dùng vì backend chưa có API.
 * Dữ liệu giữ trong bộ nhớ: F5 là về dữ liệu ban đầu.
 * Không kiểm tra role ở đây vì admin đăng nhập bằng backend thật; `RoleRoute` đã chặn role khác ở phía giao diện.
 */
const db = {
  restaurants: structuredClone(seedAdminRestaurants),
  users: structuredClone(seedAdminUsers),
  drivers: structuredClone(seedDriverProfiles),
  orders: structuredClone(seedAdminOrders),
  promotions: structuredClone(seedAdminPromotions),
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
}
