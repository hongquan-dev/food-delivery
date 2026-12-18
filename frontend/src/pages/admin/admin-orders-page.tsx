import { useState } from 'react'
import { DataTable, type DataTableColumn } from '@/components/common/data-table'
import {
  AdminPageHeader,
  CellStack,
  FilterChips,
  LoadError,
  TableSkeleton,
} from '@/features/admin/components/admin-ui'
import { StatusBadge } from '@/features/admin/components/status-badges'
import { ORDER_STATUS } from '@/features/admin/status'
import { useAdminOrders } from '@/features/admin/hooks/use-admin'
import type { AdminOrder, AdminOrderStatus } from '@/features/admin/types'
import { formatCurrency, formatDateTime, formatRelative } from '@/lib/format'

type Filter = 'ALL' | 'RUNNING' | 'DELIVERED' | 'CANCELLED'
const RUNNING: AdminOrderStatus[] = ['PLACED', 'PREPARING', 'DELIVERING']

const matches = (order: AdminOrder, filter: Filter) =>
  filter === 'ALL' ||
  (filter === 'RUNNING' ? RUNNING.includes(order.status) : order.status === filter)

const columns: DataTableColumn<AdminOrder>[] = [
  {
    accessorKey: 'code',
    header: 'Mã đơn',
    cell: ({ row }) => (
      <CellStack
        primary={<span className="tabular-nums">{row.original.code}</span>}
        secondary={`${row.original.itemCount} món`}
      />
    ),
  },
  {
    accessorKey: 'restaurantName',
    header: 'Quán',
    cell: ({ row }) => (
      <CellStack
        primary={row.original.restaurantName}
        secondary={`Khách: ${row.original.customerName}`}
      />
    ),
  },
  {
    accessorKey: 'driverName',
    header: 'Tài xế',
    enableSorting: false,
    cell: ({ row }) =>
      row.original.driverName ?? <span className="text-muted-foreground">Chưa có</span>,
  },
  {
    accessorKey: 'createdAt',
    header: 'Đặt lúc',
    cell: ({ row }) => (
      <time
        dateTime={row.original.createdAt}
        title={formatDateTime(row.original.createdAt)}
        className="whitespace-nowrap"
      >
        {formatRelative(row.original.createdAt)}
      </time>
    ),
  },
  {
    accessorKey: 'status',
    header: 'Trạng thái',
    enableSorting: false,
    cell: ({ row }) => <StatusBadge style={ORDER_STATUS[row.original.status]} />,
  },
  {
    accessorKey: 'total',
    header: 'Tổng tiền',
    cell: ({ row }) => (
      <span className="block text-right font-semibold whitespace-nowrap tabular-nums">
        {formatCurrency(row.original.total)}
      </span>
    ),
  },
]

/** `/admin/orders`: xem đơn trên toàn hệ thống, lọc theo tình trạng. Chỉ xem, không sửa đơn. */
export default function AdminOrdersPage() {
  const orders = useAdminOrders()
  const [filter, setFilter] = useState<Filter>('ALL')
  const rows = orders.data ?? []
  const visible = rows.filter((o) => matches(o, filter))
  const count = (f: Filter) => orders.data && rows.filter((o) => matches(o, f)).length

  return (
    <div>
      <AdminPageHeader
        title="Đơn hàng"
        description="Theo dõi đơn của mọi quán. Đơn mới nhất ở trên cùng."
      />
      <div className="mt-8">
        <FilterChips
          label="Lọc theo tình trạng đơn"
          value={filter}
          onChange={setFilter}
          options={[
            { value: 'ALL', label: 'Tất cả', count: count('ALL') },
            { value: 'RUNNING', label: 'Đang chạy', count: count('RUNNING') },
            { value: 'DELIVERED', label: 'Đã giao', count: count('DELIVERED') },
            { value: 'CANCELLED', label: 'Đã huỷ', count: count('CANCELLED') },
          ]}
        />
      </div>
      <div className="mt-5">
        {orders.isPending ? (
          <TableSkeleton label="Đang tải đơn hàng" />
        ) : orders.isError ? (
          <LoadError
            what="danh sách đơn"
            onRetry={() => void orders.refetch()}
            retrying={orders.isFetching}
          />
        ) : visible.length === 0 ? (
          <div className="rounded-3xl bg-secondary px-6 py-14 text-center">
            <h2 className="font-display text-lg font-bold">Không có đơn nào ở đây</h2>
            <p className="mt-1 text-sm text-muted-foreground">
              Chọn tình trạng khác để xem các đơn còn lại.
            </p>
          </div>
        ) : (
          <DataTable columns={columns} data={visible} />
        )}
      </div>
    </div>
  )
}
