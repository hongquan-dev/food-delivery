import { useState } from 'react'
import {
  AdminPageHeader,
  FilterChips,
  LoadError,
  TableSkeleton,
} from '@/features/admin/components/admin-ui'
import { RestaurantReviewTable } from '@/features/admin/components/restaurant-review-table'
import { RESTAURANT_STATUS } from '@/features/admin/status'
import { useAdminRestaurants } from '@/features/admin/hooks/use-admin'
import type { AdminRestaurantStatus } from '@/features/admin/types'

type Filter = AdminRestaurantStatus | 'ALL'
const ORDER: AdminRestaurantStatus[] = ['PENDING', 'ACTIVE', 'SUSPENDED', 'REJECTED']

/** `/admin/restaurants`: duyệt quán mới, tạm ẩn và mở lại quán. Mở trang là thấy ngay quán chờ duyệt. */
export default function AdminRestaurantsPage() {
  const [filter, setFilter] = useState<Filter>('PENDING')
  // Lấy tất cả một lần để chip lọc có số đếm; lọc ngay trên máy
  const restaurants = useAdminRestaurants()
  const rows = restaurants.data ?? []
  const visible = filter === 'ALL' ? rows : rows.filter((r) => r.status === filter)

  return (
    <div>
      <AdminPageHeader
        title="Duyệt quán"
        description="Duyệt quán mới gửi lên, tạm ẩn quán vi phạm và mở lại khi quán đã khắc phục."
      />
      <div className="mt-8">
        <FilterChips
          label="Lọc theo trạng thái"
          value={filter}
          onChange={setFilter}
          options={[
            ...ORDER.map((status) => ({
              value: status,
              label: RESTAURANT_STATUS[status].label,
              count: restaurants.data && rows.filter((r) => r.status === status).length,
            })),
            { value: 'ALL' as const, label: 'Tất cả', count: restaurants.data && rows.length },
          ]}
        />
      </div>
      <div className="mt-5">
        {restaurants.isPending ? (
          <TableSkeleton label="Đang tải danh sách quán" />
        ) : restaurants.isError ? (
          <LoadError
            what="danh sách quán"
            onRetry={() => void restaurants.refetch()}
            retrying={restaurants.isFetching}
          />
        ) : visible.length === 0 ? (
          <div className="rounded-3xl bg-secondary px-6 py-14 text-center">
            <h2 className="font-display text-lg font-bold">
              {filter === 'PENDING'
                ? 'Không còn quán nào chờ duyệt'
                : 'Không có quán nào ở trạng thái này'}
            </h2>
            <p className="mt-1 text-sm text-muted-foreground">
              {filter === 'PENDING'
                ? 'Quán mới gửi duyệt sẽ hiện ở đây.'
                : 'Chọn trạng thái khác để xem các quán còn lại.'}
            </p>
          </div>
        ) : (
          <RestaurantReviewTable restaurants={visible} />
        )}
      </div>
    </div>
  )
}
