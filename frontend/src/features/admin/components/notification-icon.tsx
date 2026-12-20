import { notificationKind } from '@/features/admin/notifications'
import { cn } from '@/lib/utils'

/**
 * Icon tròn theo loại thông báo (loại lạ: icon chung); chưa đọc thì có chấm ớt ở góc. Cỡ vòng tròn truyền qua `className` (vd `size-10`).
 */
export function NotificationIcon({
  type,
  unread,
  className,
}: {
  /** `type` của thông báo, vd `RESTAURANT_SUBMITTED` */
  type: string
  unread?: boolean
  className?: string
}) {
  const Icon = notificationKind(type).icon
  return (
    <span
      className={cn(
        'relative grid shrink-0 place-items-center rounded-full bg-secondary text-foreground',
        className,
      )}
    >
      <Icon className="size-4" aria-hidden />
      {unread && (
        <span className="absolute -top-0.5 -right-0.5 size-2.5 rounded-full bg-primary ring-2 ring-background">
          <span className="sr-only">Chưa đọc</span>
        </span>
      )}
    </span>
  )
}
