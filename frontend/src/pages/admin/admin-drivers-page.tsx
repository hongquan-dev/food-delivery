import { useState } from 'react'
import {
  AdminPageHeader,
  FilterChips,
  LoadError,
  TableSkeleton,
} from '@/features/admin/components/admin-ui'
import { DriverReviewTable } from '@/features/admin/components/driver-review-table'
import { DRIVER_STATUS } from '@/features/admin/status'
import { useDriverProfiles } from '@/features/admin/hooks/use-admin'
import type { DriverProfileStatus } from '@/features/admin/types'

type Filter = DriverProfileStatus | 'ALL'
const ORDER: DriverProfileStatus[] = ['PENDING', 'APPROVED', 'REJECTED']

/** `/admin/drivers`: duyệt hồ sơ đăng ký làm tài xế. */
export default function AdminDriversPage() {
  const [filter, setFilter] = useState<Filter>('PENDING')
  const drivers = useDriverProfiles()
  const rows = drivers.data ?? []
  const visible = filter === 'ALL' ? rows : rows.filter((d) => d.status === filter)

  return (
    <div>
      <AdminPageHeader
        title="Hồ sơ tài xế"
        description="Kiểm tra giấy tờ và xe của người đăng ký giao hàng trước khi cho nhận đơn."
      />
      <div className="mt-8">
        <FilterChips
          label="Lọc theo trạng thái"
          value={filter}
          onChange={setFilter}
          options={[
            ...ORDER.map((status) => ({
              value: status,
              label: DRIVER_STATUS[status].label,
              count: drivers.data && rows.filter((d) => d.status === status).length,
            })),
            { value: 'ALL' as const, label: 'Tất cả', count: drivers.data && rows.length },
          ]}
        />
      </div>
      <div className="mt-5">
        {drivers.isPending ? (
          <TableSkeleton label="Đang tải hồ sơ tài xế" />
        ) : drivers.isError ? (
          <LoadError
            what="hồ sơ tài xế"
            onRetry={() => void drivers.refetch()}
            retrying={drivers.isFetching}
          />
        ) : visible.length === 0 ? (
          <div className="rounded-3xl bg-secondary px-6 py-14 text-center">
            <h2 className="font-display text-lg font-bold">
              {filter === 'PENDING' ? 'Không còn hồ sơ nào chờ duyệt' : 'Không có hồ sơ nào ở đây'}
            </h2>
            <p className="mt-1 text-sm text-muted-foreground">
              Chọn trạng thái khác để xem các hồ sơ còn lại.
            </p>
          </div>
        ) : (
          <DriverReviewTable drivers={visible} />
        )}
      </div>
    </div>
  )
}
