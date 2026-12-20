import { Info, RefreshCw, Store, type LucideIcon } from 'lucide-react'
import type {
  AdminNotification,
  AdminNotificationType,
  RestaurantNotificationData,
} from '@/features/admin/types'
import { formatDateTime, formatPhone } from '@/lib/format'
import { paths } from '@/routes/paths'

export interface NotificationKindStyle {
  /** Tên loại, hiện cạnh thời gian ở trang chi tiết */
  label: string
  icon: LucideIcon
  /** Trang để xử lý việc mà thông báo nhắc tới; `null` khi chỉ để đọc */
  target: { path: string; action: string } | null
}

/** Câu chữ của một thông báo, dựng từ `type` + `data` (backend không gửi câu chữ, D10). */
export interface NotificationText {
  title: string
  /** Một câu cho danh sách và toast */
  summary: string
  /** Các đoạn của trang chi tiết */
  paragraphs: string[]
  /** Thông tin của quán liên quan, đã định dạng để hiển thị */
  facts: { label: string; value: string }[]
}

const REVIEW_RESTAURANTS = { path: paths.adminRestaurants, action: 'Mở trang duyệt quán' }

const NOTIFICATION_KIND: Record<AdminNotificationType, NotificationKindStyle> = {
  RESTAURANT_SUBMITTED: { label: 'Quán gửi duyệt', icon: Store, target: REVIEW_RESTAURANTS },
  RESTAURANT_RESUBMITTED: {
    label: 'Quán gửi duyệt lại',
    icon: RefreshCw,
    target: REVIEW_RESTAURANTS,
  },
}

// Loại mà bản frontend này chưa biết (backend mới hơn): vẫn hiện được, chỉ không có câu chữ riêng
const UNKNOWN_KIND: NotificationKindStyle = { label: 'Thông báo', icon: Info, target: null }

const REVIEW_HINT =
  'Kiểm tra tên, địa chỉ và số điện thoại. Thông tin chưa đúng thì từ chối kèm lý do để chủ quán sửa rồi gửi lại.'

const isKnownType = (type: string): type is AdminNotificationType => type in NOTIFICATION_KIND

export const notificationKind = (type: string): NotificationKindStyle =>
  isKnownType(type) ? NOTIFICATION_KIND[type] : UNKNOWN_KIND

// Backend luôn gửi đủ ba trường này cho thông báo về quán; thiếu thì coi như loại lạ thay vì hiện "undefined"
function isRestaurantData(
  data: Record<string, unknown>,
): data is Record<string, unknown> & RestaurantNotificationData {
  return (
    typeof data.restaurantName === 'string' &&
    typeof data.address === 'string' &&
    typeof data.phoneNumber === 'string'
  )
}

// "102 Cầu Giấy, Cầu Giấy, Hà Nội" -> "Cầu Giấy, Hà Nội"; địa chỉ ít hơn ba phần thì giữ nguyên
function areaOf(address: string) {
  const parts = address
    .split(',')
    .map((part) => part.trim())
    .filter(Boolean)
  return parts.length >= 3 ? parts.slice(-2).join(', ') : address.trim()
}

function restaurantFacts(data: RestaurantNotificationData) {
  const facts = [
    { label: 'Tên quán', value: data.restaurantName },
    { label: 'Địa chỉ', value: data.address },
    { label: 'Số điện thoại', value: formatPhone(data.phoneNumber) },
  ]
  if (data.submittedAt) facts.push({ label: 'Gửi lúc', value: formatDateTime(data.submittedAt) })
  return facts
}

const UNKNOWN_TEXT: NotificationText = {
  title: 'Bạn có một thông báo mới',
  summary: 'Trang quản trị đang mở là bản cũ nên chưa hiện được nội dung thông báo này.',
  paragraphs: [
    'Trang quản trị đang mở là bản cũ nên chưa hiện được nội dung thông báo này.',
    'Tải lại trang để dùng bản mới nhất.',
  ],
  facts: [],
}

/** Tiêu đề, tóm tắt, nội dung và bảng thông tin của một thông báo; loại lạ có câu mặc định. */
export function notificationText(notification: AdminNotification): NotificationText {
  const { type, data } = notification
  if (!isKnownType(type) || !isRestaurantData(data)) return UNKNOWN_TEXT

  if (type === 'RESTAURANT_RESUBMITTED') {
    const facts = restaurantFacts(data)
    if (data.previousReviewNote) {
      facts.push({ label: 'Lý do từ chối lần trước', value: data.previousReviewNote })
    }
    return {
      title: `${data.restaurantName} gửi duyệt lại quán`,
      summary: 'Quán đã sửa thông tin sau lần bị từ chối.',
      paragraphs: [
        'Chủ quán đã sửa thông tin và gửi duyệt lại. Xem lý do từ chối lần trước để kiểm tra quán đã sửa đúng chưa.',
        REVIEW_HINT,
      ],
      facts,
    }
  }

  return {
    title: `${data.restaurantName} gửi duyệt quán`,
    summary: `Quán mới ở ${areaOf(data.address)} đang chờ bạn duyệt.`,
    paragraphs: [
      'Chủ quán đã gửi thông tin để mở bán. Quán chưa nhận được đơn nào cho tới khi bạn duyệt.',
      REVIEW_HINT,
    ],
    facts: restaurantFacts(data),
  }
}

export const adminNotificationPath = (id: number) => `${paths.adminNotifications}/${id}`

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
