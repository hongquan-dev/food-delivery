import {
  Bike,
  Info,
  MessageSquareWarning,
  RefreshCw,
  Store,
  TicketPercent,
  type LucideIcon,
} from 'lucide-react'
import type { AdminNotification, AdminNotificationKind } from '@/features/admin/types'
import { paths } from '@/routes/paths'

export interface NotificationKindStyle {
  /** Tên loại, hiện cạnh thời gian ở trang chi tiết */
  label: string
  icon: LucideIcon
  /** Trang để xử lý việc mà thông báo nhắc tới; `null` khi chỉ để đọc */
  target: { path: string; action: string } | null
}

const REVIEW_RESTAURANTS = { path: paths.adminRestaurants, action: 'Mở trang duyệt quán' }

export const NOTIFICATION_KIND: Record<AdminNotificationKind, NotificationKindStyle> = {
  RESTAURANT_SUBMITTED: { label: 'Quán gửi duyệt', icon: Store, target: REVIEW_RESTAURANTS },
  RESTAURANT_RESUBMITTED: {
    label: 'Quán gửi duyệt lại',
    icon: RefreshCw,
    target: REVIEW_RESTAURANTS,
  },
  DRIVER_SUBMITTED: {
    label: 'Hồ sơ tài xế',
    icon: Bike,
    target: { path: paths.adminDrivers, action: 'Mở trang hồ sơ tài xế' },
  },
  ORDER_REPORTED: {
    label: 'Khiếu nại',
    icon: MessageSquareWarning,
    target: { path: paths.adminOrders, action: 'Mở trang đơn hàng' },
  },
  PROMOTION_LIMIT: {
    label: 'Khuyến mãi',
    icon: TicketPercent,
    target: { path: paths.adminPromotions, action: 'Mở trang khuyến mãi' },
  },
  SYSTEM: { label: 'Hệ thống', icon: Info, target: null },
}

export const adminNotificationPath = (id: number) => `${paths.adminNotifications}/${id}`

export const countUnread = (rows: AdminNotification[] | undefined) =>
  rows?.filter((n) => !n.readAt).length ?? 0

/** Nhóm theo ngày nhận cho danh sách: "Hôm nay", "Hôm qua", "Trước đó"; bỏ nhóm trống. */
export function groupByDay(rows: AdminNotification[], now: Date = new Date()) {
  const startOfToday = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
  const startOfYesterday = startOfToday - 86_400_000
  const groups = [
    { label: 'Hôm nay', items: [] as AdminNotification[] },
    { label: 'Hôm qua', items: [] as AdminNotification[] },
    { label: 'Trước đó', items: [] as AdminNotification[] },
  ]
  for (const row of rows) {
    const time = new Date(row.createdAt).getTime()
    groups[time >= startOfToday ? 0 : time >= startOfYesterday ? 1 : 2].items.push(row)
  }
  return groups.filter((g) => g.items.length > 0)
}
