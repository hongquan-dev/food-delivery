import { Link } from 'react-router'
import { Bike, Check } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminPageHeader, LoadError } from '@/features/admin/components/admin-ui'
import { StatusBadge } from '@/features/admin/components/status-badges'
import { ORDER_STATUS } from '@/features/admin/status'
import {
  useAdminOrders,
  useAdminOverview,
  useAdminRestaurants,
} from '@/features/admin/hooks/use-admin'
import { formatCurrency, formatRelative } from '@/lib/format'
import { paths } from '@/routes/paths'

/** `/admin`: việc đang chờ (quán, tài xế) lên trước, số liệu hôm nay và đơn gần đây ở dưới. */
export default function AdminOverviewPage() {
  const overview = useAdminOverview()

  return (
    <div>
      <AdminPageHeader
        title="Tổng quan"
        description="Việc đang chờ bạn xử lý và tình hình đơn hàng hôm nay."
      />
      <PendingQueue />
      {overview.isError ? (
        <div className="mt-12">
          <LoadError
            what="số liệu hôm nay"
            onRetry={() => void overview.refetch()}
            retrying={overview.isFetching}
          />
        </div>
      ) : (
        <section aria-labelledby="today" className="mt-12">
          <h2 id="today" className="text-2xl font-bold sm:text-[28px]">
            Hôm nay
          </h2>
          <dl className="mt-5 grid grid-cols-2 gap-y-6 border-y py-6 md:grid-cols-4 md:divide-x">
            <Figure label="Đơn đã đặt" value={overview.data?.ordersToday} />
            <Figure
              label="Tiền hàng (trừ đơn huỷ)"
              value={overview.data && formatCurrency(overview.data.revenueToday)}
            />
            <Figure label="Đơn đang chạy" value={overview.data?.ordersInProgress} />
            <Figure label="Tài khoản đang khoá" value={overview.data?.lockedUsers} />
          </dl>
        </section>
      )}
      <RecentOrders />
    </div>
  )
}

function Figure({ label, value }: { label: string; value: string | number | undefined }) {
  return (
    <div className="md:px-6 md:first:pl-0">
      <dt className="text-[13px] text-muted-foreground">{label}</dt>
      <dd className="mt-1 font-display text-2xl font-bold tabular-nums sm:text-3xl">
        {value ?? <Skeleton className="h-8 w-20" />}
      </dd>
    </div>
  )
}

// Điểm nhấn của trang: quán chờ lâu nhất đứng đầu, kèm thời gian đã chờ
function PendingQueue() {
  const pending = useAdminRestaurants('PENDING')
  const overview = useAdminOverview()
  const drivers = overview.data?.pendingDrivers ?? 0

  if (pending.isPending) {
    return (
      <Skeleton
        role="status"
        aria-label="Đang tải quán chờ duyệt"
        className="mt-8 h-80 rounded-3xl"
      />
    )
  }
  if (pending.isError) {
    return (
      <div className="mt-8">
        <LoadError
          what="danh sách quán chờ duyệt"
          onRetry={() => void pending.refetch()}
          retrying={pending.isFetching}
        />
      </div>
    )
  }

  const queue = pending.data
  return (
    <section aria-labelledby="queue" className="mt-8 rounded-3xl bg-secondary p-6 sm:p-8">
      {queue.length === 0 ? (
        <div className="flex items-center gap-4">
          <span className="grid size-12 shrink-0 place-items-center rounded-full bg-basil/10 text-basil">
            <Check className="size-5" aria-hidden />
          </span>
          <div>
            <h2 id="queue" className="font-display text-lg font-bold">
              Không còn quán nào chờ duyệt
            </h2>
            <p className="text-sm text-muted-foreground">Quán mới gửi duyệt sẽ hiện ở đây.</p>
          </div>
        </div>
      ) : (
        <>
          <h2
            id="queue"
            className="text-[44px] leading-[0.95] font-extrabold tracking-[-0.03em] sm:text-6xl"
          >
            {queue.length} quán đang chờ duyệt
          </h2>
          <p className="mt-3 max-w-xl text-sm text-muted-foreground">
            Quán chờ lâu nhất ở trên cùng. Chủ quán chưa bán được món nào cho tới khi bạn duyệt.
          </p>
          <ol className="mt-6 divide-y divide-border rounded-2xl bg-background">
            {queue.slice(0, 4).map((restaurant) => (
              <li key={restaurant.id} className="flex items-center gap-4 px-4 py-3.5 sm:px-5">
                <div className="min-w-0 flex-1">
                  <p className="truncate font-semibold">{restaurant.name}</p>
                  <p className="truncate text-[13px] text-muted-foreground">{restaurant.address}</p>
                </div>
                <p className="shrink-0 text-right text-[13px] text-muted-foreground">
                  Gửi{' '}
                  <time dateTime={restaurant.submittedAt}>
                    {formatRelative(restaurant.submittedAt)}
                  </time>
                </p>
              </li>
            ))}
          </ol>
          <Button asChild className="mt-6">
            <Link to={paths.adminRestaurants}>Duyệt quán</Link>
          </Button>
        </>
      )}
      {drivers > 0 && (
        <Link
          to={paths.adminDrivers}
          className="mt-6 flex items-center gap-2 rounded-xl text-sm font-medium underline-offset-4 hover:underline focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden"
        >
          <Bike className="size-4" aria-hidden />
          {drivers} hồ sơ tài xế cũng đang chờ duyệt
        </Link>
      )}
    </section>
  )
}

function RecentOrders() {
  const orders = useAdminOrders()

  return (
    <section aria-labelledby="recent" className="mt-12">
      <div className="flex items-end justify-between gap-4">
        <h2 id="recent" className="text-2xl font-bold sm:text-[28px]">
          Đơn gần đây
        </h2>
        <Button asChild variant="link" className="h-auto px-0">
          <Link to={paths.adminOrders}>Xem tất cả đơn</Link>
        </Button>
      </div>
      {orders.isPending ? (
        <div role="status" aria-label="Đang tải đơn gần đây" className="mt-5 space-y-3">
          {Array.from({ length: 5 }, (_, i) => (
            <Skeleton key={i} className="h-12" />
          ))}
        </div>
      ) : orders.isError ? (
        <div className="mt-5">
          <LoadError
            what="đơn gần đây"
            onRetry={() => void orders.refetch()}
            retrying={orders.isFetching}
          />
        </div>
      ) : (
        <ul className="mt-5 divide-y border-y">
          {orders.data.slice(0, 5).map((order) => (
            <li key={order.id} className="flex flex-wrap items-center gap-x-4 gap-y-1 py-3">
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-semibold">{order.restaurantName}</p>
                <p className="truncate text-[13px] text-muted-foreground">
                  {order.code}, {order.customerName}, {formatRelative(order.createdAt)}
                </p>
              </div>
              <StatusBadge style={ORDER_STATUS[order.status]} />
              <p className="w-24 text-right text-sm font-semibold tabular-nums">
                {formatCurrency(order.total)}
              </p>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
