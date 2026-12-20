import { env } from '@/config/env'
import { http } from '@/lib/http'
import { adminMock } from '@/mocks/handlers/admin.mock'
import type { ApiResponse } from '@/types/api'
import type {
  AdminOverview,
  AdminRestaurant,
  AdminRestaurantStatus,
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
 * API quản trị khi chạy với backend thật: phần quán gọi backend, các phần khác (tài khoản, tài xế, đơn, khuyến mãi,
 * thông báo) vẫn là mock vì backend chưa có API. Số quán chờ duyệt ở tổng quan đếm từ backend; các số khác vẫn giả.
 */
const adminHttp: typeof adminMock = {
  ...adminMock,
  ...restaurantReviewHttp,
  async getOverview(): Promise<AdminOverview> {
    const [overview, pending] = await Promise.all([
      adminMock.getOverview(),
      restaurantReviewHttp.listRestaurants('PENDING'),
    ])
    return { ...overview, pendingRestaurants: pending.length }
  },
}

export const adminApi: typeof adminMock = env.useMock ? adminMock : adminHttp
