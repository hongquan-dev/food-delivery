import { useState } from 'react'
import { LoaderCircle, Search } from 'lucide-react'
import { DataTable, type DataTableColumn } from '@/components/common/data-table'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import {
  AdminPageHeader,
  CellStack,
  FilterChips,
  LoadError,
  TableSkeleton,
} from '@/features/admin/components/admin-ui'
import { useAdminUsers, useSetUserActive } from '@/features/admin/hooks/use-admin'
import type { AdminUser } from '@/features/admin/types'
import type { UserRole } from '@/features/auth/types'
import { formatDate, formatPhone } from '@/lib/format'

const ROLE_LABEL: Record<UserRole, string> = {
  CUSTOMER: 'Khách hàng',
  RESTAURANT_OWNER: 'Chủ quán',
  DRIVER: 'Tài xế',
  ADMIN: 'Quản trị viên',
}
type Filter = UserRole | 'ALL'

/** `/admin/users`: tìm tài khoản, khoá tài khoản vi phạm và mở khoá lại. */
export default function AdminUsersPage() {
  const users = useAdminUsers()
  const setActive = useSetUserActive()
  const [role, setRole] = useState<Filter>('ALL')
  const [query, setQuery] = useState('')

  const rows = users.data ?? []
  const keyword = query.trim().toLowerCase()
  const visible = rows.filter(
    (u) =>
      (role === 'ALL' || u.role === role) &&
      (!keyword ||
        [u.username, u.email, u.phoneNumber, formatPhone(u.phoneNumber)].some((v) =>
          v.toLowerCase().includes(keyword),
        )),
  )
  const busyId = setActive.isPending ? setActive.variables.id : null

  const columns: DataTableColumn<AdminUser>[] = [
    {
      accessorKey: 'username',
      header: 'Tài khoản',
      cell: ({ row }) => (
        <CellStack primary={row.original.username} secondary={row.original.email} />
      ),
    },
    {
      accessorKey: 'phoneNumber',
      header: 'Số điện thoại',
      enableSorting: false,
      cell: ({ row }) => (
        <span className="whitespace-nowrap tabular-nums">
          {formatPhone(row.original.phoneNumber)}
        </span>
      ),
    },
    {
      accessorKey: 'role',
      header: 'Vai trò',
      cell: ({ row }) => ROLE_LABEL[row.original.role],
    },
    {
      accessorKey: 'createdAt',
      header: 'Ngày tạo',
      cell: ({ row }) => formatDate(row.original.createdAt),
    },
    {
      accessorKey: 'active',
      header: 'Trạng thái',
      cell: ({ row }) =>
        row.original.active ? (
          <Badge variant="freeship">Đang hoạt động</Badge>
        ) : (
          <Badge variant="secondary">Đã khoá</Badge>
        ),
    },
    {
      id: 'actions',
      header: () => <span className="sr-only">Thao tác</span>,
      enableSorting: false,
      cell: ({ row }) => {
        const user = row.original
        if (user.role === 'ADMIN') return null
        const busy = busyId === user.id
        return (
          <div className="flex justify-end">
            <Button
              size="sm"
              variant="outline"
              disabled={busy}
              onClick={() => setActive.mutate({ id: user.id, active: !user.active })}
            >
              {busy && <LoaderCircle className="animate-spin" aria-hidden />}
              {user.active ? 'Khoá' : 'Mở khoá'}
            </Button>
          </div>
        )
      },
    },
  ]

  return (
    <div>
      <AdminPageHeader
        title="Tài khoản"
        description="Tìm tài khoản theo tên, email hoặc số điện thoại. Tài khoản bị khoá không đăng nhập được."
      />
      <div className="mt-8 flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
        <FilterChips
          label="Lọc theo vai trò"
          value={role}
          onChange={setRole}
          options={[
            { value: 'ALL', label: 'Tất cả' },
            ...(Object.keys(ROLE_LABEL) as UserRole[]).map((value) => ({
              value,
              label: ROLE_LABEL[value],
            })),
          ]}
        />
        <div className="relative lg:w-80">
          <label htmlFor="user-search" className="sr-only">
            Tìm tài khoản
          </label>
          <Search
            className="pointer-events-none absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden
          />
          <Input
            id="user-search"
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Tên, email hoặc số điện thoại"
            className="pl-10"
          />
        </div>
      </div>
      <div className="mt-5">
        {users.isPending ? (
          <TableSkeleton label="Đang tải danh sách tài khoản" />
        ) : users.isError ? (
          <LoadError
            what="danh sách tài khoản"
            onRetry={() => void users.refetch()}
            retrying={users.isFetching}
          />
        ) : visible.length === 0 ? (
          <div className="rounded-3xl bg-secondary px-6 py-14 text-center">
            <h2 className="font-display text-lg font-bold">Không thấy tài khoản nào khớp</h2>
            <p className="mt-1 text-sm text-muted-foreground">
              Bỏ bớt bộ lọc hoặc thử tên, số điện thoại khác.
            </p>
          </div>
        ) : (
          <DataTable columns={columns} data={visible} />
        )}
      </div>
    </div>
  )
}
