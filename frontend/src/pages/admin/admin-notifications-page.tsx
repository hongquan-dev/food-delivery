import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router'
import { CheckCheck, ChevronLeft } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminPageHeader, FilterChips, LoadError } from '@/features/admin/components/admin-ui'
import { NotificationDetail } from '@/features/admin/components/notification-detail'
import { NotificationIcon } from '@/features/admin/components/notification-icon'
import {
  useAdminNotifications,
  useMarkAllNotificationsRead,
  useSetNotificationRead,
} from '@/features/admin/hooks/use-admin'
import { adminNotificationPath, countUnread, groupByDay } from '@/features/admin/notifications'
import type { AdminNotification } from '@/features/admin/types'
import { formatRelative } from '@/lib/format'
import { paths } from '@/routes/paths'
import { cn } from '@/lib/utils'

type Filter = 'ALL' | 'UNREAD'

/**
 * `/admin/notifications/:id?`: từ `lg` là danh sách bên trái, chi tiết bên phải. Dưới `lg` chỉ hiện một trong hai:
 * chưa chọn thì danh sách, đã chọn thì chi tiết kèm nút quay lại.
 */
export default function AdminNotificationsPage() {
  const { id } = useParams()
  const selectedId = id ? Number(id) : null
  const notifications = useAdminNotifications()
  const markAll = useMarkAllNotificationsRead()
  const setRead = useSetNotificationRead()
  const markRead = setRead.mutate
  const [filter, setFilter] = useState<Filter>('ALL')

  const rows = notifications.data ?? []
  const unread = countUnread(rows)
  const selected = rows.find((n) => n.id === selectedId)

  // Mở chi tiết là đã đọc. Mỗi lần mở chỉ tự đánh dấu một lần, để "Đánh dấu chưa đọc" không bị ghi đè ngay
  const autoRead = useRef<number | null>(null)
  useEffect(() => {
    if (!selected || selected.readAt || autoRead.current === selected.id) return
    autoRead.current = selected.id
    markRead({ id: selected.id, read: true })
  }, [selected, markRead])

  // Lọc "Chưa đọc" vẫn giữ thông báo đang mở, để nó không biến khỏi danh sách ngay khi vừa được đánh dấu đã đọc
  const visible = filter === 'UNREAD' ? rows.filter((n) => !n.readAt || n.id === selectedId) : rows

  return (
    <div>
      <div className={cn(selectedId !== null && 'max-lg:hidden')}>
        <AdminPageHeader
          title="Thông báo"
          description="Quán và tài xế gửi duyệt, khiếu nại về đơn, tin từ hệ thống."
        >
          <Button
            variant="outline"
            onClick={() => markAll.mutate()}
            disabled={unread === 0 || markAll.isPending}
          >
            <CheckCheck aria-hidden />
            Đánh dấu đã đọc hết
          </Button>
        </AdminPageHeader>
      </div>

      {notifications.isPending ? (
        <PageSkeleton />
      ) : notifications.isError ? (
        <div className="mt-8">
          <LoadError
            what="thông báo"
            onRetry={() => void notifications.refetch()}
            retrying={notifications.isFetching}
          />
        </div>
      ) : (
        <div className="grid gap-8 lg:mt-8 lg:grid-cols-[minmax(0,22rem)_minmax(0,1fr)] lg:items-start">
          <div className={cn('mt-8 lg:mt-0', selectedId !== null && 'max-lg:hidden')}>
            <FilterChips
              label="Lọc thông báo"
              value={filter}
              onChange={setFilter}
              options={[
                { value: 'ALL', label: 'Tất cả', count: rows.length },
                { value: 'UNREAD', label: 'Chưa đọc', count: unread },
              ]}
            />
            <NotificationList rows={visible} selectedId={selectedId} filter={filter} />
          </div>

          <div
            className={cn(
              'lg:sticky lg:top-10 lg:max-h-[calc(100dvh-5rem)] lg:overflow-y-auto',
              selectedId === null && 'max-lg:hidden',
            )}
          >
            {selectedId !== null && (
              <Button asChild variant="ghost" size="sm" className="mb-4 -ml-3 lg:hidden">
                <Link to={paths.adminNotifications}>
                  <ChevronLeft aria-hidden />
                  Tất cả thông báo
                </Link>
              </Button>
            )}
            {selected ? (
              <NotificationDetail
                notification={selected}
                toggling={setRead.isPending}
                onToggleRead={() => markRead({ id: selected.id, read: !selected.readAt })}
              />
            ) : selectedId !== null ? (
              <div className="rounded-3xl border border-dashed px-6 py-14 text-center">
                <h2 className="font-display text-lg font-bold">Không tìm thấy thông báo này</h2>
                <p className="mt-1 text-sm text-muted-foreground">
                  Đường dẫn có thể đã cũ. Chọn một thông báo trong danh sách.
                </p>
              </div>
            ) : (
              <div className="rounded-3xl bg-secondary px-6 py-14 text-center">
                <h2 className="font-display text-lg font-bold">
                  Chọn một thông báo để xem chi tiết
                </h2>
                <p className="mt-1 text-sm text-muted-foreground">
                  {unread > 0
                    ? `Bạn còn ${unread} thông báo chưa đọc.`
                    : 'Bạn đã đọc hết thông báo.'}
                </p>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  )
}

function NotificationList({
  rows,
  selectedId,
  filter,
}: {
  rows: AdminNotification[]
  selectedId: number | null
  filter: Filter
}) {
  if (rows.length === 0) {
    return (
      <div className="mt-5 rounded-3xl bg-secondary px-6 py-14 text-center">
        <h2 className="font-display text-lg font-bold">
          {filter === 'UNREAD' ? 'Bạn đã đọc hết thông báo' : 'Chưa có thông báo nào'}
        </h2>
        <p className="mt-1 text-sm text-muted-foreground">
          {filter === 'UNREAD'
            ? 'Chọn "Tất cả" để xem lại thông báo cũ.'
            : 'Khi quán hay tài xế gửi duyệt, thông báo sẽ hiện ở đây.'}
        </p>
      </div>
    )
  }

  return (
    <div className="mt-5 space-y-5">
      {groupByDay(rows).map((group) => (
        <div key={group.label}>
          <h2 className="px-3 font-sans text-[13px] font-semibold tracking-normal text-muted-foreground">
            {group.label}
          </h2>
          <ul className="mt-1.5 space-y-1">
            {group.items.map((notification) => (
              <li key={notification.id}>
                <NotificationLink
                  notification={notification}
                  selected={notification.id === selectedId}
                />
              </li>
            ))}
          </ul>
        </div>
      ))}
    </div>
  )
}

function NotificationLink({
  notification,
  selected,
}: {
  notification: AdminNotification
  selected: boolean
}) {
  const unread = !notification.readAt
  return (
    <Link
      to={adminNotificationPath(notification.id)}
      aria-current={selected ? 'page' : undefined}
      className={cn(
        'flex gap-3 rounded-2xl px-3 py-3 transition-colors focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden',
        selected ? 'bg-secondary' : 'hover:bg-secondary/60',
      )}
    >
      <NotificationIcon kind={notification.kind} unread={unread} className="size-10" />
      <div className="min-w-0 flex-1">
        <div className="flex items-baseline gap-2">
          <p className={cn('min-w-0 flex-1 text-sm', unread && 'font-semibold')}>
            {notification.title}
          </p>
          <time
            dateTime={notification.createdAt}
            className="shrink-0 text-xs text-muted-foreground"
          >
            {formatRelative(notification.createdAt)}
          </time>
        </div>
        <p className="mt-0.5 line-clamp-2 text-[13px] text-muted-foreground">
          {notification.summary}
        </p>
      </div>
    </Link>
  )
}

function PageSkeleton() {
  return (
    <div
      role="status"
      aria-label="Đang tải thông báo"
      className="mt-8 grid gap-8 lg:grid-cols-[minmax(0,22rem)_minmax(0,1fr)]"
    >
      <div className="space-y-2">
        <Skeleton className="h-9 w-48 rounded-full" />
        {Array.from({ length: 6 }, (_, i) => (
          <div key={i} className="flex gap-3 px-3 py-3">
            <Skeleton className="size-10 shrink-0 rounded-full" />
            <div className="flex-1 space-y-1.5">
              <Skeleton className="h-4 w-4/5" />
              <Skeleton className="h-3 w-full" />
            </div>
          </div>
        ))}
      </div>
      <Skeleton className="hidden h-96 rounded-3xl lg:block" />
    </div>
  )
}
