import { useState } from 'react'
import {
  createPaginatedRowModel,
  createSortedRowModel,
  rowPaginationFeature,
  rowSortingFeature,
  sortFns,
  tableFeatures,
  useTable,
  type ColumnDef,
  type RowData,
  type SortingState,
} from '@tanstack/react-table'
import { ArrowUpDown, ChevronLeft, ChevronRight } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

// TanStack Table 9 chỉ nạp những tính năng được khai báo: ở đây là sắp xếp và phân trang
const features = tableFeatures({
  rowSortingFeature,
  rowPaginationFeature,
  sortedRowModel: createSortedRowModel(),
  paginatedRowModel: createPaginatedRowModel(),
  sortFns,
})

/** Định nghĩa cột cho `DataTable` */
// eslint-disable-next-line @typescript-eslint/no-explicit-any
export type DataTableColumn<TData extends RowData> = ColumnDef<typeof features, TData, any>

interface DataTableProps<TData extends RowData> {
  columns: DataTableColumn<TData>[]
  data: TData[]
  pageSize?: number
  emptyText?: string
}

/**
 * Bảng dữ liệu dùng chung (TanStack Table): sắp xếp + phân trang phía client.
 * Dành cho các màn quản lý sau này (đơn hàng, món ăn của quán, tài xế...).
 *
 * @example
 * const columns: DataTableColumn<Order>[] = [
 *   { accessorKey: 'code', header: 'Mã đơn' },
 *   { accessorKey: 'total', header: 'Tổng tiền', cell: ({ getValue }) => formatCurrency(getValue<number>()) },
 * ]
 * <DataTable columns={columns} data={orders} />
 */
export function DataTable<TData extends RowData>({
  columns,
  data,
  pageSize = 10,
  emptyText = 'Chưa có dữ liệu',
}: DataTableProps<TData>) {
  const [sorting, setSorting] = useState<SortingState>([])
  const table = useTable({
    features,
    data,
    columns,
    state: { sorting },
    onSortingChange: setSorting,
    initialState: { pagination: { pageIndex: 0, pageSize } },
  })

  return (
    <div className="space-y-3">
      <div className="overflow-x-auto rounded-2xl border">
        <table className="w-full text-left text-sm">
          <thead className="bg-muted/60 text-muted-foreground">
            {table.getHeaderGroups().map((group) => (
              <tr key={group.id}>
                {group.headers.map((header) => (
                  <th key={header.id} className="h-11 px-4 font-medium">
                    {header.isPlaceholder ? null : header.column.getCanSort() ? (
                      <button
                        type="button"
                        onClick={header.column.getToggleSortingHandler()}
                        className="inline-flex items-center gap-1.5 hover:text-foreground"
                      >
                        <table.FlexRender header={header} />
                        <ArrowUpDown className="size-3.5" aria-hidden />
                      </button>
                    ) : (
                      <table.FlexRender header={header} />
                    )}
                  </th>
                ))}
              </tr>
            ))}
          </thead>
          <tbody>
            {table.getRowModel().rows.length ? (
              table.getRowModel().rows.map((row) => (
                <tr key={row.id} className="border-t transition-colors hover:bg-muted/40">
                  {row.getAllCells().map((cell) => (
                    <td key={cell.id} className="px-4 py-3">
                      <table.FlexRender cell={cell} />
                    </td>
                  ))}
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={columns.length} className="h-24 text-center text-muted-foreground">
                  {emptyText}
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
      <div
        className={cn(
          'flex items-center justify-end gap-2 text-sm',
          table.getPageCount() <= 1 && 'hidden',
        )}
      >
        <span className="text-muted-foreground">
          Trang {table.state.pagination.pageIndex + 1} / {table.getPageCount()}
        </span>
        <Button
          variant="outline"
          size="icon"
          onClick={() => table.previousPage()}
          disabled={!table.getCanPreviousPage()}
        >
          <ChevronLeft />
          <span className="sr-only">Trang trước</span>
        </Button>
        <Button
          variant="outline"
          size="icon"
          onClick={() => table.nextPage()}
          disabled={!table.getCanNextPage()}
        >
          <ChevronRight />
          <span className="sr-only">Trang sau</span>
        </Button>
      </div>
    </div>
  )
}
