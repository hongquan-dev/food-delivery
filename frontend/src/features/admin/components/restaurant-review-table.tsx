import { useState } from 'react'
import { LoaderCircle } from 'lucide-react'
import { DataTable, type DataTableColumn } from '@/components/common/data-table'
import { Button } from '@/components/ui/button'
import { CellStack } from '@/features/admin/components/admin-ui'
import { ReasonSheet, type ReasonRequest } from '@/features/admin/components/reason-sheet'
import { StatusBadge } from '@/features/admin/components/status-badges'
import { RESTAURANT_STATUS } from '@/features/admin/status'
import { useReviewRestaurant } from '@/features/admin/hooks/use-admin'
import type { AdminRestaurant, RestaurantReviewAction } from '@/features/admin/types'
import { formatDateTime, formatPhone, formatRelative } from '@/lib/format'

type NoteAction = Extract<RestaurantReviewAction, 'reject' | 'suspend'>

const REASON_COPY: Record<NoteAction, (name: string) => ReasonRequest> = {
  reject: (name) => ({
    title: `Từ chối ${name}`,
    description: 'Chủ quán sẽ thấy lý do, sửa thông tin rồi gửi lại để duyệt.',
    confirmLabel: 'Từ chối quán',
    placeholder: 'Vd: Ảnh giấy phép kinh doanh bị mờ, chụp lại rõ số giấy phép.',
  }),
  suspend: (name) => ({
    title: `Tạm ẩn ${name}`,
    description: 'Quán sẽ không hiện với khách cho tới khi bạn mở lại.',
    confirmLabel: 'Tạm ẩn quán',
    placeholder: 'Vd: Nhiều đơn bị huỷ vì quán báo hết món.',
  }),
}

/** Bảng quán kèm thao tác hợp lệ theo trạng thái: chờ duyệt -> duyệt / từ chối, đang bán -> tạm ẩn, tạm ẩn -> mở lại. */
export function RestaurantReviewTable({ restaurants }: { restaurants: AdminRestaurant[] }) {
  const review = useReviewRestaurant()
  const [asking, setAsking] = useState<{ restaurant: AdminRestaurant; action: NoteAction } | null>(
    null,
  )

  const busyId = review.isPending ? review.variables.id : null
  const run = (restaurant: AdminRestaurant, action: RestaurantReviewAction, note?: string) =>
    review.mutate({ id: restaurant.id, action, note }, { onSuccess: () => setAsking(null) })

  const columns: DataTableColumn<AdminRestaurant>[] = [
    {
      accessorKey: 'name',
      header: 'Quán',
      cell: ({ row }) => (
        <div className="max-w-72">
          <CellStack primary={row.original.name} secondary={row.original.address} />
        </div>
      ),
    },
    {
      // Tạm hiện mã tài khoản chủ quán; tên chủ quán cần gRPC sang auth-service
      accessorKey: 'ownerUserId',
      header: 'Chủ quán',
      cell: ({ row }) => (
        <CellStack
          primary={<span className="tabular-nums">Mã {row.original.ownerUserId}</span>}
          secondary={formatPhone(row.original.phoneNumber)}
        />
      ),
    },
    {
      accessorKey: 'submittedAt',
      header: 'Gửi duyệt',
      cell: ({ row }) => (
        <time
          dateTime={row.original.submittedAt}
          title={formatDateTime(row.original.submittedAt)}
          className="whitespace-nowrap"
        >
          {formatRelative(row.original.submittedAt)}
        </time>
      ),
    },
    {
      accessorKey: 'status',
      header: 'Trạng thái',
      enableSorting: false,
      cell: ({ row }) => (
        <div className="max-w-64 space-y-1">
          <StatusBadge style={RESTAURANT_STATUS[row.original.status]} />
          {row.original.reviewNote && (
            <p className="line-clamp-2 text-[13px] text-muted-foreground">
              {row.original.reviewNote}
            </p>
          )}
        </div>
      ),
    },
    {
      id: 'actions',
      header: () => <span className="sr-only">Thao tác</span>,
      enableSorting: false,
      cell: ({ row }) => {
        const restaurant = row.original
        const busy = busyId === restaurant.id
        const spinner = busy && <LoaderCircle className="animate-spin" aria-hidden />
        return (
          <div className="flex justify-end gap-2">
            {restaurant.status === 'PENDING' && (
              <>
                <Button
                  size="sm"
                  variant="ghost"
                  disabled={busy}
                  onClick={() => setAsking({ restaurant, action: 'reject' })}
                >
                  Từ chối
                </Button>
                <Button size="sm" disabled={busy} onClick={() => run(restaurant, 'approve')}>
                  {spinner}
                  Duyệt quán
                </Button>
              </>
            )}
            {restaurant.status === 'ACTIVE' && (
              <Button
                size="sm"
                variant="outline"
                disabled={busy}
                onClick={() => setAsking({ restaurant, action: 'suspend' })}
              >
                Tạm ẩn
              </Button>
            )}
            {restaurant.status === 'SUSPENDED' && (
              <Button
                size="sm"
                variant="outline"
                disabled={busy}
                onClick={() => run(restaurant, 'reactivate')}
              >
                {spinner}
                Mở lại
              </Button>
            )}
            {restaurant.status === 'REJECTED' && (
              <span className="text-[13px] whitespace-nowrap text-muted-foreground">
                Chờ chủ quán gửi lại
              </span>
            )}
          </div>
        )
      },
    },
  ]

  return (
    <>
      <DataTable
        columns={columns}
        data={restaurants}
        emptyText="Không có quán nào ở trạng thái này"
      />
      <ReasonSheet
        request={asking && REASON_COPY[asking.action](asking.restaurant.name)}
        pending={review.isPending}
        onClose={() => setAsking(null)}
        onConfirm={(note) => asking && run(asking.restaurant, asking.action, note)}
      />
    </>
  )
}
