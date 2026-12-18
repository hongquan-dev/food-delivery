import type { ReactNode } from 'react'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { cn } from '@/lib/utils'

/** Tiêu đề trang quản trị: H1 + một dòng nói trang này để làm gì, nút hành động (nếu có) bên phải. */
export function AdminPageHeader({
  title,
  description,
  children,
}: {
  title: string
  description: string
  children?: ReactNode
}) {
  return (
    <header className="flex flex-wrap items-end justify-between gap-4">
      <div>
        <h1 className="text-3xl font-extrabold sm:text-4xl">{title}</h1>
        <p className="mt-2 max-w-xl text-sm text-muted-foreground">{description}</p>
      </div>
      {children}
    </header>
  )
}

export interface FilterOption<T extends string> {
  value: T
  label: string
  count?: number
}

/** Hàng chip lọc một lựa chọn (trạng thái, vai trò...). Cùng kiểu chip lọc của trang chủ. */
export function FilterChips<T extends string>({
  label,
  options,
  value,
  onChange,
}: {
  label: string
  options: FilterOption<T>[]
  value: T
  onChange: (value: T) => void
}) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-2">
      {options.map((option) => {
        const active = option.value === value
        return (
          <button
            key={option.value}
            type="button"
            aria-pressed={active}
            onClick={() => onChange(option.value)}
            className={cn(
              'inline-flex h-9 items-center gap-1.5 rounded-full border px-3.5 text-[13px] font-medium transition-colors focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden',
              active
                ? 'border-primary bg-accent text-accent-foreground'
                : 'hover:border-foreground/30',
            )}
          >
            {option.label}
            {option.count !== undefined && (
              <span className={cn('tabular-nums', !active && 'text-muted-foreground')}>
                {option.count}
              </span>
            )}
          </button>
        )
      })}
    </div>
  )
}

/** Khung chờ cùng hình dạng bảng: hàng tiêu đề rồi các dòng. */
export function TableSkeleton({ label, rows = 6 }: { label: string; rows?: number }) {
  return (
    <div role="status" aria-label={label} className="overflow-hidden rounded-2xl border">
      <Skeleton className="h-11 rounded-none" />
      {Array.from({ length: rows }, (_, i) => (
        <div key={i} className="flex items-center gap-4 border-t px-4 py-3.5">
          <Skeleton className="h-4 w-1/4" />
          <Skeleton className="h-4 w-1/3" />
          <Skeleton className="ml-auto h-6 w-20" />
        </div>
      ))}
    </div>
  )
}

/** Khối lỗi tải theo `ui-guide.md`: "Chưa tải được ..." + nút thử lại. */
export function LoadError({
  what,
  onRetry,
  retrying,
}: {
  what: string
  onRetry: () => void
  retrying?: boolean
}) {
  return (
    <div className="rounded-3xl border border-dashed px-6 py-14 text-center">
      <h2 className="font-display text-lg font-bold">Chưa tải được {what}</h2>
      <p className="mt-1 text-sm text-muted-foreground">Kiểm tra kết nối mạng rồi thử lại.</p>
      <Button variant="outline" className="mt-5" onClick={onRetry} disabled={retrying}>
        Thử lại
      </Button>
    </div>
  )
}

/** Hai dòng trong một ô bảng: chính đậm, phụ nhỏ xám. */
export function CellStack({ primary, secondary }: { primary: ReactNode; secondary?: ReactNode }) {
  return (
    <div className="min-w-0">
      <p className="truncate font-semibold">{primary}</p>
      {secondary && <p className="truncate text-[13px] text-muted-foreground">{secondary}</p>}
    </div>
  )
}
