import { LoaderCircle } from 'lucide-react'
import { toast } from 'sonner'
import { DataTable, type DataTableColumn } from '@/components/common/data-table'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  AdminPageHeader,
  CellStack,
  LoadError,
  TableSkeleton,
} from '@/features/admin/components/admin-ui'
import { useAdminPromotions, useSetPromotionActive } from '@/features/admin/hooks/use-admin'
import type { AdminPromotion } from '@/features/admin/types'
import { formatCompact, formatCurrency, formatDate } from '@/lib/format'

const discountText = (p: AdminPromotion) =>
  p.discountType === 'PERCENT'
    ? `Giảm ${p.discountValue}%`
    : `Giảm ${formatCurrency(p.discountValue)}`

/** `/admin/promotions`: xem mã giảm giá, lượt đã dùng; bật / tắt mã. Tạo mã mới chưa làm. */
export default function AdminPromotionsPage() {
  const promotions = useAdminPromotions()
  const setActive = useSetPromotionActive()
  const busyId = setActive.isPending ? setActive.variables.id : null

  const columns: DataTableColumn<AdminPromotion>[] = [
    {
      accessorKey: 'code',
      header: 'Mã',
      cell: ({ row }) => (
        <CellStack
          primary={<span className="font-display text-base font-bold">{row.original.code}</span>}
          secondary={row.original.title}
        />
      ),
    },
    {
      accessorKey: 'discountValue',
      header: 'Ưu đãi',
      enableSorting: false,
      cell: ({ row }) => (
        <CellStack
          primary={discountText(row.original)}
          secondary={
            row.original.minOrder > 0
              ? `Đơn từ ${formatCurrency(row.original.minOrder)}`
              : 'Không cần đơn tối thiểu'
          }
        />
      ),
    },
    {
      accessorKey: 'usedCount',
      header: 'Đã dùng',
      cell: ({ row }) => {
        const { usedCount, usageLimit } = row.original
        const ratio = Math.min(usedCount / usageLimit, 1)
        return (
          <div className="w-32">
            <p className="text-sm tabular-nums">
              {formatCompact(usedCount)} / {formatCompact(usageLimit)} lượt
            </p>
            <div
              role="meter"
              aria-label={`Đã dùng ${usedCount} trên ${usageLimit} lượt`}
              aria-valuemin={0}
              aria-valuemax={usageLimit}
              aria-valuenow={usedCount}
              className="mt-1.5 h-1.5 overflow-hidden rounded-full bg-secondary"
            >
              <div
                className={ratio >= 0.9 ? 'h-full bg-primary' : 'h-full bg-basil'}
                style={{ width: `${ratio * 100}%` }}
              />
            </div>
          </div>
        )
      },
    },
    {
      accessorKey: 'endsAt',
      header: 'Hết hạn',
      cell: ({ row }) => formatDate(row.original.endsAt),
    },
    {
      accessorKey: 'active',
      header: 'Trạng thái',
      cell: ({ row }) =>
        row.original.active ? (
          <Badge variant="freeship">Đang chạy</Badge>
        ) : (
          <Badge variant="secondary">Đã tắt</Badge>
        ),
    },
    {
      id: 'actions',
      header: () => <span className="sr-only">Thao tác</span>,
      enableSorting: false,
      cell: ({ row }) => {
        const promotion = row.original
        const busy = busyId === promotion.id
        return (
          <div className="flex justify-end">
            <Button
              size="sm"
              variant="outline"
              disabled={busy}
              onClick={() => setActive.mutate({ id: promotion.id, active: !promotion.active })}
            >
              {busy && <LoaderCircle className="animate-spin" aria-hidden />}
              {promotion.active ? 'Tắt mã' : 'Bật mã'}
            </Button>
          </div>
        )
      },
    },
  ]

  return (
    <div>
      <AdminPageHeader
        title="Khuyến mãi"
        description="Mã giảm giá đang áp dụng cho khách. Tắt mã thì khách không nhập được nữa."
      >
        <Button onClick={() => toast.info('Tạo mã khuyến mãi đang được xây dựng')}>Tạo mã</Button>
      </AdminPageHeader>
      <div className="mt-8">
        {promotions.isPending ? (
          <TableSkeleton label="Đang tải mã khuyến mãi" rows={4} />
        ) : promotions.isError ? (
          <LoadError
            what="mã khuyến mãi"
            onRetry={() => void promotions.refetch()}
            retrying={promotions.isFetching}
          />
        ) : promotions.data.length === 0 ? (
          <div className="rounded-3xl bg-secondary px-6 py-14 text-center">
            <h2 className="font-display text-lg font-bold">Chưa có mã khuyến mãi nào</h2>
            <p className="mt-1 text-sm text-muted-foreground">
              Tạo mã đầu tiên để khách dùng khi đặt món.
            </p>
          </div>
        ) : (
          <DataTable columns={columns} data={promotions.data} />
        )}
      </div>
    </div>
  )
}
