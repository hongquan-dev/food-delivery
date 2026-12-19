/** Khớp `RestaurantStatus` của fd-restaurant-service. */
export type RestaurantStatus = 'PENDING' | 'ACTIVE' | 'REJECTED' | 'SUSPENDED'

/** Khớp `RestaurantDto` của fd-restaurant-service. Ngày giờ là giờ máy chủ, không kèm múi giờ. */
export interface RestaurantDto {
  id: number
  ownerUserId: number
  name: string
  address: string
  /** Dạng `+84xxxxxxxxx` */
  phoneNumber: string
  description: string | null
  status: RestaurantStatus
  /** Lý do của lần từ chối / tạm ẩn gần nhất; `null` khi quán đang chờ duyệt hoặc đang mở bán */
  reviewNote: string | null
  /** Lần gần nhất chủ quán gửi duyệt (tạo quán hoặc gửi lại) */
  submittedAt: string
  /** Lần gần nhất admin quyết định; `null` khi chưa duyệt lần nào */
  reviewedAt: string | null
  createdAt: string
}

/**
 * Body `POST /restaurant/restaurants` và `POST /restaurant/restaurants/me/resubmit` (gửi duyệt lại quán bị từ chối).
 * Chủ quán không nằm trong body: backend lấy từ tài khoản đang đăng nhập.
 */
export interface CreateRestaurantRequest {
  name: string
  address: string
  phoneNumber: string
  description: string | null
}
