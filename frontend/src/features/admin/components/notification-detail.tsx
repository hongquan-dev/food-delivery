import { Link } from 'react-router'
import { motion } from 'motion/react'
import { Button } from '@/components/ui/button'
import { NotificationIcon } from '@/features/admin/components/notification-icon'
import { NOTIFICATION_KIND } from '@/features/admin/notifications'
import type { AdminNotification } from '@/features/admin/types'
import { formatDateTime, formatRelative } from '@/lib/format'

/** Nội dung đầy đủ của một thông báo: loại, thời gian, các đoạn nội dung, thông tin liên quan, lối sang trang xử lý. */
export function NotificationDetail({
  notification,
  onToggleRead,
  toggling,
}: {
  notification: AdminNotification
  onToggleRead: () => void
  toggling: boolean
}) {
  const kind = NOTIFICATION_KIND[notification.kind]
  const paragraphs = notification.body.split(/\n\s*\n/)

  return (
    // Hiện nhẹ khi chọn thông báo khác, để thấy nội dung đã đổi
    <motion.article
      key={notification.id}
      initial={{ opacity: 0, y: 6 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
      aria-labelledby="notification-title"
      className="rounded-3xl border p-6 sm:p-8"
    >
      <div className="flex items-center gap-3">
        <NotificationIcon kind={notification.kind} className="size-11" />
        <p className="text-[13px] text-muted-foreground">
          <span className="block font-medium text-foreground">{kind.label}</span>
          Nhận{' '}
          <time dateTime={notification.createdAt}>
            {formatRelative(notification.createdAt)}, lúc {formatDateTime(notification.createdAt)}
          </time>
        </p>
      </div>

      <h2 id="notification-title" className="mt-6 text-2xl font-bold sm:text-[28px]">
        {notification.title}
      </h2>
      <div className="mt-3 max-w-xl space-y-3 text-[15px] leading-relaxed">
        {paragraphs.map((paragraph, i) => (
          <p key={i}>{paragraph}</p>
        ))}
      </div>

      {notification.facts.length > 0 && (
        <dl className="mt-6 divide-y border-y">
          {notification.facts.map((fact) => (
            <div
              key={fact.label}
              className="grid gap-0.5 py-3 sm:grid-cols-[11rem_minmax(0,1fr)] sm:gap-4"
            >
              <dt className="text-[13px] text-muted-foreground">{fact.label}</dt>
              <dd className="text-sm font-medium">{fact.value}</dd>
            </div>
          ))}
        </dl>
      )}

      <div className="mt-6 flex flex-wrap gap-3">
        {kind.target && (
          <Button asChild>
            <Link to={kind.target.path}>{kind.target.action}</Link>
          </Button>
        )}
        <Button variant="outline" onClick={onToggleRead} disabled={toggling}>
          {notification.readAt ? 'Đánh dấu chưa đọc' : 'Đánh dấu đã đọc'}
        </Button>
      </div>
    </motion.article>
  )
}
