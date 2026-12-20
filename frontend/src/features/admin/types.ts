import type { UserDto } from '@/features/auth/types'

/*
 * Kiểu dữ liệu của trang quản trị. Quán (`AdminRestaurant`) khớp `RestaurantDto` của fd-restaurant-service; các kiểu
 * còn lại là hình dạng dự kiến cho tới khi backend có API, khi đó sửa cho khớp DTO.
 */

export type AdminRestaurantStatus = 'PENDING' | 'ACTIVE' | 'REJECTED' | 'SUSPENDED'

/** Hành động duyệt quán; `reject` và `suspend` bắt buộc có lý do. */
export type RestaurantReviewAction = 'approve' | 'reject' | 'suspend' | 'reactivate'

/** Khớp `RestaurantDto` của fd-restaurant-service. Tên chủ quán chưa có: cần gRPC sang auth-service. */
export interface AdminRestaurant {
  id: number
  ownerUserId: number
  name: string
  address: string
  /** Dạng `+84xxxxxxxxx` */
  phoneNumber: string
  description: string | null
  status: AdminRestaurantStatus
  /** Lý do của lần từ chối / tạm ẩn gần nhất; `null` khi quán đang chờ duyệt hoặc đang mở bán */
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

/** Loại thông báo gửi tới admin; quyết định icon, nhãn và trang xử lý (`notifications.ts`). */
export type AdminNotificationKind =
  | 'RESTAURANT_SUBMITTED'
  | 'RESTAURANT_RESUBMITTED'
  | 'DRIVER_SUBMITTED'
  | 'ORDER_REPORTED'
  | 'PROMOTION_LIMIT'
  | 'SYSTEM'

/** Hình dạng dự kiến của một thông báo, chưa có API ở backend. */
export interface AdminNotification {
  id: number
  kind: AdminNotificationKind
  title: string
  /** Một câu cho danh sách */
  summary: string
  /** Nội dung đầy đủ cho trang chi tiết, các đoạn cách nhau bằng một dòng trống */
  body: string
  /** Thông tin của quán / hồ sơ / đơn liên quan, đã định dạng sẵn để hiển thị */
  facts: { label: string; value: string }[]
  createdAt: string
  /** `null` khi chưa đọc */
  readAt: string | null
}

export interface AdminOverview {
  pendingRestaurants: number
  pendingDrivers: number
  ordersToday: number
  revenueToday: number
  ordersInProgress: number
  lockedUsers: number
}
