import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router'
import { CheckCheck, ChevronLeft, LoaderCircle } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminPageHeader, FilterChips, LoadError } from '@/features/admin/components/admin-ui'
import { NotificationDetail } from '@/features/admin/components/notification-detail'
import { NotificationIcon } from '@/features/admin/components/notification-icon'
import {
  notificationRows,
  useMarkAllNotificationsRead,
  useNotification,
  useNotificationList,
  useSetNotificationRead,
  useUnreadCount,
} from '@/features/admin/hooks/use-notifications'
import { adminNotificationPath, groupByDay, notificationText } from '@/features/admin/notifications'
import type { AdminNotification } from '@/features/admin/types'
import { ApiError } from '@/lib/api-error'
import { formatRelative } from '@/lib/format'
import { paths } from '@/routes/paths'
import { cn } from '@/lib/utils'

type Filter = 'ALL' | 'UNREAD'

// ID trên đường dẫn; không phải số nguyên dương thì null (trang hiện "Không tìm thấy", không gọi API)
function parseId(id: string | undefined) {
  const value = Number(id)
  return Number.isSafeInteger(value) && value > 0 ? value : null
}

// Lọc "Chưa đọc" vẫn giữ thông báo đang mở (đã đọc thì backend không trả nữa), đặt đúng chỗ theo ID giảm dần, để nó
// không biến khỏi danh sách ngay khi vừa được đánh dấu đã đọc. Chỉ chèn khi nó nằm trong khoảng các trang đã tải
function keepSelected(
  rows: AdminNotification[],
  selected: AdminNotification | undefined,
  complete: boolean,
) {
  if (!selected || rows.some((n) => n.id === selected.id)) return rows
  const last = rows.at(-1)
  if (!complete && last && selected.id < last.id) return rows
  return [...rows, selected].sort((a, b) => b.id - a.id)
}

/**
 * `/admin/notifications/:id?`: từ `lg` là danh sách bên trái, chi tiết bên phải. Dưới `lg` chỉ hiện một trong hai:
 * chưa chọn thì danh sách, đã chọn thì chi tiết kèm nút quay lại. Danh sách 20 cái một lần, "Xem thêm" tải tiếp;
 * thông báo mở từ link mà chưa có trong các trang đã tải thì lấy riêng theo ID.
 */
export default function AdminNotificationsPage() {
  const { id } = useParams()
  const hasSelection = id !== undefined
  const selectedId = parseId(id)
  const [filter, setFilter] = useState<Filter>('ALL')
  const list = useNotificationList(filter === 'UNREAD')
  const unread = useUnreadCount().data ?? 0
  const markAll = useMarkAllNotificationsRead()
  const setRead = useSetNotificationRead()
  const markRead = setRead.mutate

  const rows = notificationRows(list.data)
  const inList = rows.find((n) => n.id === selectedId)
  const detail = useNotification(selectedId, !inList && !list.isPending)
  const selected = inList ?? detail.data
  const detailLoading = selectedId !== null && !selected && (list.isPending || detail.isPending)

  // Mở chi tiết là đã đọc. Mỗi lần mở chỉ tự đánh dấu một lần, để "Đánh dấu chưa đọc" không bị ghi đè ngay
  const autoRead = useRef<number | null>(null)
  useEffect(() => {
    if (!selected || selected.readAt || autoRead.current === selected.id) return
    autoRead.current = selected.id
    markRead({ id: selected.id, read: true })
  }, [selected, markRead])

  const visible =
    filter === 'UNREAD'
      ? keepSelected(
          rows.filter((n) => !n.readAt || n.id === selectedId),
          selected,
          !list.hasNextPage,
        )
      : rows

  return (
    <div>
      <div className={cn(hasSelection && 'max-lg:hidden')}>
        <AdminPageHeader
          title="Thông báo"
          description="Quán mới gửi duyệt và quán gửi duyệt lại sau khi bị từ chối."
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

      <div className="grid gap-8 lg:mt-8 lg:grid-cols-[minmax(0,22rem)_minmax(0,1fr)] lg:items-start">
        <div className={cn('mt-8 lg:mt-0', hasSelection && 'max-lg:hidden')}>
          <FilterChips
            label="Lọc thông báo"
            value={filter}
            onChange={setFilter}
            options={[
              { value: 'ALL', label: 'Tất cả' },
              { value: 'UNREAD', label: 'Chưa đọc', count: unread },
            ]}
          />
          {list.isPending ? (
            <ListSkeleton />
          ) : list.isError && !list.data ? (
            <div className="mt-5">
              <LoadError
                what="thông báo"
                onRetry={() => void list.refetch()}
                retrying={list.isFetching}
              />
            </div>
          ) : (
            <>
              <NotificationList rows={visible} selectedId={selectedId} filter={filter} />
              {list.hasNextPage && (
                <div className="mt-4">
                  <Button
                    variant="outline"
                    className="w-full"
                    onClick={() => void list.fetchNextPage()}
                    disabled={list.isFetchingNextPage}
                  >
                    {list.isFetchingNextPage && (
                      <LoaderCircle className="animate-spin" aria-hidden />
                    )}
                    {list.isFetchingNextPage ? 'Đang tải' : 'Xem thêm'}
                  </Button>
                  {list.isFetchNextPageError && (
                    <p role="alert" className="mt-2 text-center text-[13px] text-muted-foreground">
                      Chưa tải được thông báo cũ hơn. Bấm "Xem thêm" để thử lại.
                    </p>
                  )}
                </div>
              )}
            </>
          )}
        </div>

        <div
          className={cn(
            'lg:sticky lg:top-10 lg:max-h-[calc(100dvh-5rem)] lg:overflow-y-auto',
            !hasSelection && 'max-lg:hidden',
          )}
        >
          {hasSelection && (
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
          ) : detailLoading ? (
            <Skeleton role="status" aria-label="Đang tải thông báo" className="h-96 rounded-3xl" />
          ) : hasSelection && detail.isError && ApiError.from(detail.error).status !== 404 ? (
            <LoadError
              what="thông báo này"
              onRetry={() => void detail.refetch()}
              retrying={detail.isFetching}
            />
          ) : hasSelection ? (
            <div className="rounded-3xl border border-dashed px-6 py-14 text-center">
              <h2 className="font-display text-lg font-bold">Không tìm thấy thông báo này</h2>
              <p className="mt-1 text-sm text-muted-foreground">
                Đường dẫn có thể đã cũ. Chọn một thông báo trong danh sách.
              </p>
            </div>
          ) : (
            <div className="rounded-3xl bg-secondary px-6 py-14 text-center">
              <h2 className="font-display text-lg font-bold">Chọn một thông báo để xem chi tiết</h2>
              <p className="mt-1 text-sm text-muted-foreground">
                {unread > 0 ? `Bạn còn ${unread} thông báo chưa đọc.` : 'Bạn đã đọc hết thông báo.'}
              </p>
            </div>
          )}
        </div>
      </div>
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
            : 'Khi chủ quán gửi duyệt quán, thông báo sẽ hiện ở đây.'}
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
  const text = notificationText(notification)
  return (
    <Link
      to={adminNotificationPath(notification.id)}
      aria-current={selected ? 'page' : undefined}
      className={cn(
        'flex gap-3 rounded-2xl px-3 py-3 transition-colors focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden',
        selected ? 'bg-secondary' : 'hover:bg-secondary/60',
      )}
    >
      <NotificationIcon type={notification.type} unread={unread} className="size-10" />
      <div className="min-w-0 flex-1">
        <div className="flex items-baseline gap-2">
          <p className={cn('min-w-0 flex-1 text-sm', unread && 'font-semibold')}>{text.title}</p>
          <time
            dateTime={notification.createdAt}
            className="shrink-0 text-xs text-muted-foreground"
          >
            {formatRelative(notification.createdAt)}
          </time>
        </div>
        <p className="mt-0.5 line-clamp-2 text-[13px] text-muted-foreground">{text.summary}</p>
      </div>
    </Link>
  )
}

function ListSkeleton() {
  return (
    <div role="status" aria-label="Đang tải thông báo" className="mt-5 space-y-1">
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
  )
}
