import { useState } from 'react'
import { LoaderCircle } from 'lucide-react'
import { DataTable, type DataTableColumn } from '@/components/common/data-table'
import { Button } from '@/components/ui/button'
import { CellStack } from '@/features/admin/components/admin-ui'
import { ReasonSheet } from '@/features/admin/components/reason-sheet'
import { StatusBadge } from '@/features/admin/components/status-badges'
import { DRIVER_STATUS } from '@/features/admin/status'
import { useReviewDriver } from '@/features/admin/hooks/use-admin'
import type { DriverProfile } from '@/features/admin/types'
import { formatDateTime, formatPhone, formatRelative } from '@/lib/format'

/** Bảng hồ sơ tài xế: hồ sơ chờ duyệt có nút duyệt / từ chối (bắt buộc lý do). */
export function DriverReviewTable({ drivers }: { drivers: DriverProfile[] }) {
  const review = useReviewDriver()
  const [rejecting, setRejecting] = useState<DriverProfile | null>(null)
  const busyId = review.isPending ? review.variables.id : null

  const columns: DataTableColumn<DriverProfile>[] = [
    {
      accessorKey: 'fullName',
      header: 'Tài xế',
      cell: ({ row }) => (
        <CellStack
          primary={row.original.fullName}
          secondary={formatPhone(row.original.phoneNumber)}
        />
      ),
    },
    {
      accessorKey: 'vehicle',
      header: 'Xe',
      cell: ({ row }) => (
        <CellStack primary={row.original.licensePlate} secondary={row.original.vehicle} />
      ),
    },
    { accessorKey: 'area', header: 'Khu vực nhận đơn' },
    {
      accessorKey: 'submittedAt',
      header: 'Gửi hồ sơ',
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
          <StatusBadge style={DRIVER_STATUS[row.original.status]} />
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
        const driver = row.original
        if (driver.status !== 'PENDING') return null
        const busy = busyId === driver.id
        return (
          <div className="flex justify-end gap-2">
            <Button size="sm" variant="ghost" disabled={busy} onClick={() => setRejecting(driver)}>
              Từ chối
            </Button>
            <Button
              size="sm"
              disabled={busy}
              onClick={() => review.mutate({ id: driver.id, action: 'approve' })}
            >
              {busy && <LoaderCircle className="animate-spin" aria-hidden />}
              Duyệt hồ sơ
            </Button>
          </div>
        )
      },
    },
  ]

  return (
    <>
      <DataTable columns={columns} data={drivers} emptyText="Chưa có hồ sơ tài xế nào" />
      <ReasonSheet
        request={
          rejecting && {
            title: `Từ chối hồ sơ của ${rejecting.fullName}`,
            description: 'Tài xế sẽ thấy lý do, bổ sung giấy tờ rồi gửi lại.',
            confirmLabel: 'Từ chối hồ sơ',
            placeholder: 'Vd: Ảnh bằng lái bị mờ, chụp lại rõ số bằng.',
          }
        }
        pending={review.isPending}
        onClose={() => setRejecting(null)}
        onConfirm={(note) =>
          rejecting &&
          review.mutate(
            { id: rejecting.id, action: 'reject', note },
            { onSuccess: () => setRejecting(null) },
          )
        }
      />
    </>
  )
}
