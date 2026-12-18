import type { BadgeProps } from '@/components/ui/badge'
import type {
  AdminOrderStatus,
  AdminRestaurantStatus,
  DriverProfileStatus,
} from '@/features/admin/types'

/** Nhãn và màu badge của từng trạng thái, dùng cho `StatusBadge` và chip lọc. */
export type BadgeStyle = { label: string; variant: BadgeProps['variant'] }

// Quy ước chung: chờ xử lý = nghệ, ổn = húng quế, bị từ chối = chỉ viền, đã dừng = xám
export const RESTAURANT_STATUS: Record<AdminRestaurantStatus, BadgeStyle> = {
  PENDING: { label: 'Chờ duyệt', variant: 'promo' },
  ACTIVE: { label: 'Đang mở bán', variant: 'freeship' },
  REJECTED: { label: 'Bị từ chối', variant: 'outline' },
  SUSPENDED: { label: 'Tạm ẩn', variant: 'secondary' },
}

export const DRIVER_STATUS: Record<DriverProfileStatus, BadgeStyle> = {
  PENDING: { label: 'Chờ duyệt', variant: 'promo' },
  APPROVED: { label: 'Đã duyệt', variant: 'freeship' },
  REJECTED: { label: 'Bị từ chối', variant: 'outline' },
}

export const ORDER_STATUS: Record<AdminOrderStatus, BadgeStyle> = {
  PLACED: { label: 'Mới đặt', variant: 'promo' },
  PREPARING: { label: 'Quán đang làm', variant: 'promo' },
  DELIVERING: { label: 'Đang giao', variant: 'default' },
  DELIVERED: { label: 'Đã giao', variant: 'freeship' },
  CANCELLED: { label: 'Đã huỷ', variant: 'secondary' },
}
