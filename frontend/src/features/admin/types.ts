import type { UserDto } from '@/features/auth/types'

/*
 * Kiểu dữ liệu của trang quản trị. Quán (`AdminRestaurant`) khớp `RestaurantDto` của fd-restaurant-service, thông báo
 * (`AdminNotification`, `NotificationPage`) khớp DTO của fd-notification-service; các kiểu còn lại là hình dạng dự kiến
 * cho tới khi backend có API, khi đó sửa cho khớp DTO.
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

/**
 * `data` của từng loại thông báo, khớp record `data` của fd-notification-service (D10: backend chỉ lưu `type` +
 * `data`, câu chữ do `notifications.ts` dựng). Loại mới ở backend thì thêm vào đây cùng câu chữ của nó.
 */
export interface NotificationDataByType {
  RESTAURANT_SUBMITTED: RestaurantNotificationData
  RESTAURANT_RESUBMITTED: RestaurantNotificationData
}

/** Loại thông báo frontend biết cách hiển thị. Backend có thể gửi loại khác (bản mới hơn): hiện câu mặc định. */
export type AdminNotificationType = keyof NotificationDataByType

/** Khớp `RestaurantNotificationData` của backend: quán lúc chủ quán gửi duyệt. */
export interface RestaurantNotificationData {
  restaurantId: number
  ownerUserId: number
  restaurantName: string
  address: string
  /** Dạng `+84xxxxxxxxx` */
  phoneNumber: string
  submittedAt: string
  /** Lý do của lần từ chối mà lần gửi lại này trả lời; `null` hoặc không có với `RESTAURANT_SUBMITTED` */
  previousReviewNote?: string | null
}

/** Khớp `NotificationDto` của fd-notification-service, như người gọi thấy (trạng thái đọc của riêng họ). */
export interface AdminNotification {
  /** ID 14 chữ số, thông báo mới hơn có ID lớn hơn */
  id: number
  /** Tên `NotificationType` của backend, vd `RESTAURANT_SUBMITTED`; có thể là loại frontend chưa biết */
  type: string
  /** Hình dạng theo `type` (`NotificationDataByType`) */
  data: Record<string, unknown>
  createdAt: string
  /** `null` khi người gọi chưa đọc */
  readAt: string | null
}

/** Một trang danh sách, khớp `NotificationPage`: `nextCursor` là `before` của trang sau, `null` ở trang cuối. */
export interface NotificationPage {
  items: AdminNotification[]
  nextCursor: number | null
}

/** Tham số của danh sách thông báo; không truyền `before` là trang mới nhất. */
export interface NotificationListParams {
  before?: number
  unreadOnly?: boolean
  size?: number
}

export interface AdminOverview {
  pendingRestaurants: number
  pendingDrivers: number
  ordersToday: number
  revenueToday: number
  ordersInProgress: number
  lockedUsers: number
}
