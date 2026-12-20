import { Link } from 'react-router'
import { Bell } from 'lucide-react'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { Skeleton } from '@/components/ui/skeleton'
import { NotificationIcon } from '@/features/admin/components/notification-icon'
import {
  notificationRows,
  useMarkAllNotificationsRead,
  useNotificationList,
  useUnreadCount,
} from '@/features/admin/hooks/use-notifications'
import { adminNotificationPath, notificationText } from '@/features/admin/notifications'
import { formatRelative } from '@/lib/format'
import { paths } from '@/routes/paths'
import { cn } from '@/lib/utils'

const PREVIEW_COUNT = 5

/**
 * Chuông thông báo của trang quản trị: số chưa đọc trên chuông (từ API, tính cả thông báo chưa tải), bấm mở 5
 * thông báo mới nhất và lối sang trang thông báo. Dùng chung cache với trang thông báo. `tone="dark"` cho menu nền cà tím, `light` cho thanh trên di động.
 */
export function NotificationBell({
  tone,
  align = 'end',
}: {
  tone: 'dark' | 'light'
  align?: 'start' | 'end'
}) {
  const notifications = useNotificationList()
  const unread = useUnreadCount().data ?? 0
  const markAll = useMarkAllNotificationsRead()
  const preview = notificationRows(notifications.data).slice(0, PREVIEW_COUNT)

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button
          variant={tone === 'dark' ? 'ghost' : 'outline'}
          size="icon"
          className={cn(
            'relative',
            tone === 'dark' && 'text-white hover:bg-aubergine-soft hover:text-white',
          )}
        >
          <Bell aria-hidden />
          <span className="sr-only">Thông báo{unread > 0 && `, ${unread} thông báo chưa đọc`}</span>
          {unread > 0 && (
            <span
              aria-hidden
              className="absolute -top-1 -right-1 grid h-5 min-w-5 place-items-center rounded-md bg-turmeric px-1 text-[11px] font-bold text-aubergine tabular-nums"
            >
              {unread > 9 ? '9+' : unread}
            </span>
          )}
        </Button>
      </DropdownMenuTrigger>

      <DropdownMenuContent align={align} className="w-[22rem] max-w-[calc(100vw-2rem)]">
        <div className="flex items-center justify-between gap-3 py-1 pr-1 pl-3">
          <p className="font-display text-base font-bold">Thông báo</p>
          {unread > 0 && (
            <DropdownMenuItem
              // Giữ menu mở để thấy các chấm chưa đọc biến mất
              onSelect={(event) => {
                event.preventDefault()
                markAll.mutate()
              }}
              disabled={markAll.isPending}
              className="px-2 py-1 text-[13px] font-medium text-primary focus:bg-accent"
            >
              Đánh dấu đã đọc hết
            </DropdownMenuItem>
          )}
        </div>
        <DropdownMenuSeparator />

        {notifications.isPending ? (
          <div role="status" aria-label="Đang tải thông báo" className="space-y-1 p-1">
            {Array.from({ length: 3 }, (_, i) => (
              <div key={i} className="flex items-center gap-3 px-2 py-2">
                <Skeleton className="size-9 rounded-full" />
                <div className="flex-1 space-y-1.5">
                  <Skeleton className="h-4 w-4/5" />
                  <Skeleton className="h-3 w-1/4" />
                </div>
              </div>
            ))}
          </div>
        ) : notifications.isError ? (
          <DropdownMenuItem
            onSelect={(event) => {
              event.preventDefault()
              void notifications.refetch()
            }}
            className="flex-col items-start gap-0.5 py-3"
          >
            <span className="font-semibold">Chưa tải được thông báo</span>
            <span className="text-[13px] text-muted-foreground">Bấm để thử lại.</span>
          </DropdownMenuItem>
        ) : preview.length === 0 ? (
          <p className="px-3 py-6 text-center text-sm text-muted-foreground">
            Chưa có thông báo nào.
          </p>
        ) : (
          preview.map((notification) => (
            <DropdownMenuItem key={notification.id} asChild className="items-start gap-3 py-2.5">
              <Link to={adminNotificationPath(notification.id)}>
                <NotificationIcon
                  type={notification.type}
                  unread={!notification.readAt}
                  className="size-9"
                />
                <span className="min-w-0 flex-1">
                  <span
                    className={cn(
                      'line-clamp-2',
                      notification.readAt ? 'text-muted-foreground' : 'font-semibold',
                    )}
                  >
                    {notificationText(notification).title}
                  </span>
                  <time
                    dateTime={notification.createdAt}
                    className="mt-0.5 block text-xs text-muted-foreground"
                  >
                    {formatRelative(notification.createdAt)}
                  </time>
                </span>
              </Link>
            </DropdownMenuItem>
          ))
        )}

        <DropdownMenuSeparator />
        <DropdownMenuItem asChild className="justify-center font-semibold">
          <Link to={paths.adminNotifications}>Xem tất cả thông báo</Link>
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}
