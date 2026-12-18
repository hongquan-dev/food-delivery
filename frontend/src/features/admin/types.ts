import type { UserDto } from '@/features/auth/types'

/*
 * Kiểu dữ liệu của trang quản trị. Backend chưa có API admin, nên đây là hình dạng dự kiến; khi có API thật thì sửa
 * cho khớp DTO của backend. Trạng thái quán theo `backend/docs/restaurant-role-checklist.md` (đã có `REJECTED`).
 */

export type AdminRestaurantStatus = 'PENDING' | 'ACTIVE' | 'REJECTED' | 'SUSPENDED'

/** Hành động duyệt quán; `reject` và `suspend` bắt buộc có lý do. */
export type RestaurantReviewAction = 'approve' | 'reject' | 'suspend' | 'reactivate'

export interface AdminRestaurant {
  id: number
  ownerUserId: number
  ownerUsername: string
  name: string
  address: string
  /** Dạng `+84xxxxxxxxx` */
  phoneNumber: string
  description: string | null
  status: AdminRestaurantStatus
  /** Lý do của lần từ chối / tạm ẩn gần nhất */
  reviewNote: string | null
  submittedAt: string
  reviewedAt: string | null
  createdAt: string
}

export type AdminUser = UserDto

export type DriverProfileStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

export type DriverReviewAction = 'approve' | 'reject'

export interface DriverProfile {
  id: number
  userId: number
  fullName: string
  phoneNumber: string
  vehicle: string
  licensePlate: string
  area: string
  status: DriverProfileStatus
  reviewNote: string | null
  submittedAt: string
}

export type AdminOrderStatus = 'PLACED' | 'PREPARING' | 'DELIVERING' | 'DELIVERED' | 'CANCELLED'

export interface AdminOrder {
  id: number
  code: string
  customerName: string
  restaurantName: string
  driverName: string | null
  itemCount: number
  total: number
  status: AdminOrderStatus
  createdAt: string
}

export interface AdminPromotion {
  id: number
  code: string
  title: string
  /** Phần trăm (1–100) hoặc số tiền giảm */
  discountType: 'PERCENT' | 'AMOUNT'
  discountValue: number
  minOrder: number
  usedCount: number
  usageLimit: number
  active: boolean
  endsAt: string
}

export interface AdminOverview {
  pendingRestaurants: number
  pendingDrivers: number
  ordersToday: number
  revenueToday: number
  ordersInProgress: number
  lockedUsers: number
}
