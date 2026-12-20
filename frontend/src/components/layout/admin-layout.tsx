import { useState } from 'react'
import { NavLink, Outlet } from 'react-router'
import {
  Bell,
  Bike,
  LayoutDashboard,
  LoaderCircle,
  LogOut,
  Menu,
  ReceiptText,
  Store,
  TicketPercent,
  Users,
  type LucideIcon,
} from 'lucide-react'
import { toast } from 'sonner'
import { Logo } from '@/components/common/logo'
import { Button } from '@/components/ui/button'
import { Sheet, SheetContent, SheetTitle } from '@/components/ui/sheet'
import { useLogout } from '@/features/auth/hooks/use-auth'
import { useAuthStore } from '@/features/auth/store/auth.store'
import { NotificationBell } from '@/features/admin/components/notification-bell'
import { useAdminOverview } from '@/features/admin/hooks/use-admin'
import { useNotificationSocket } from '@/features/admin/hooks/use-notification-socket'
import type { AdminOverview } from '@/features/admin/types'
import { paths } from '@/routes/paths'
import { cn } from '@/lib/utils'

interface NavItem {
  to: string
  label: string
  icon: LucideIcon
  /** Số việc đang chờ, lấy từ trang tổng quan */
  pending?: keyof AdminOverview
}

const NAV: NavItem[] = [
  { to: paths.admin, label: 'Tổng quan', icon: LayoutDashboard },
  {
    to: paths.adminRestaurants,
    label: 'Duyệt quán',
    icon: Store,
    pending: 'pendingRestaurants',
  },
  { to: paths.adminDrivers, label: 'Hồ sơ tài xế', icon: Bike, pending: 'pendingDrivers' },
  { to: paths.adminUsers, label: 'Tài khoản', icon: Users },
  { to: paths.adminOrders, label: 'Đơn hàng', icon: ReceiptText },
  { to: paths.adminPromotions, label: 'Khuyến mãi', icon: TicketPercent },
  // Số chưa đọc nằm trên chuông, không lặp lại ở đây
  { to: paths.adminNotifications, label: 'Thông báo', icon: Bell },
]

type Tone = 'dark' | 'light'

/**
 * Khung trang quản trị: menu bên trái nền cà tím từ `lg`, dưới `lg` là thanh trên có nút mở menu dạng ngăn kéo.
 * Chuông thông báo ở đầu menu trái và trên thanh trên di động. Thông báo mới tới qua `useNotificationSocket`, mở
 * trong lúc khung này còn hiện.
 */
export function AdminLayout() {
  const [menuOpen, setMenuOpen] = useState(false)
  useNotificationSocket()

  return (
    <div className="min-h-dvh lg:grid lg:grid-cols-[16rem_minmax(0,1fr)]">
      <aside className="sticky top-0 hidden h-dvh flex-col bg-aubergine px-4 py-6 text-white lg:flex">
        <div className="flex items-start justify-between gap-2 pl-2">
          <div>
            <Logo tone="light" />
            <p className="mt-3 text-sm font-semibold text-white/60">Trang quản trị</p>
          </div>
          <NotificationBell tone="dark" align="start" />
        </div>
        <AdminNav tone="dark" className="mt-8" />
        <AccountBox tone="dark" className="mt-auto" />
      </aside>

      <div className="sticky top-0 z-30 flex items-center justify-between gap-3 border-b bg-background/95 px-4 py-3 backdrop-blur lg:hidden">
        <div className="flex items-center gap-3">
          <Logo />
          <span className="border-l pl-3 text-sm font-semibold text-muted-foreground">
            Quản trị
          </span>
        </div>
        <div className="flex items-center gap-2">
          <NotificationBell tone="light" />
          <Button variant="outline" size="icon" onClick={() => setMenuOpen(true)}>
            <Menu aria-hidden />
            <span className="sr-only">Mở menu</span>
          </Button>
        </div>
      </div>
      <Sheet open={menuOpen} onOpenChange={setMenuOpen}>
        <SheetContent side="left" className="gap-0 px-4 py-6">
          <SheetTitle className="px-2">Trang quản trị</SheetTitle>
          <AdminNav tone="light" className="mt-6" onNavigate={() => setMenuOpen(false)} />
          <AccountBox tone="light" className="mt-auto" />
        </SheetContent>
      </Sheet>

      <main className="min-w-0 px-4 pt-8 pb-16 md:px-8 lg:px-10 lg:pt-10">
        <div className="mx-auto max-w-6xl">
          <Outlet />
        </div>
      </main>
    </div>
  )
}

function AdminNav({
  tone,
  className,
  onNavigate,
}: {
  tone: Tone
  className?: string
  /** Gọi khi bấm một mục, để ngăn kéo menu trên di động tự đóng */
  onNavigate?: () => void
}) {
  const overview = useAdminOverview()

  return (
    <nav aria-label="Trang quản trị" className={className}>
      <ul className="space-y-1">
        {NAV.map((item) => {
          const count = item.pending ? (overview.data?.[item.pending] ?? 0) : 0
          return (
            <li key={item.to}>
              <NavLink
                to={item.to}
                // Tổng quan chỉ sáng đúng ở /admin; Thông báo sáng cả khi đang xem chi tiết /admin/notifications/:id
                end={item.to === paths.admin}
                onClick={onNavigate}
                className={({ isActive }) =>
                  cn(
                    'flex h-11 items-center gap-3 rounded-xl px-3 text-sm font-medium transition-colors focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden',
                    tone === 'dark'
                      ? isActive
                        ? 'bg-aubergine-soft text-white'
                        : 'text-white/70 hover:bg-aubergine-soft/60 hover:text-white'
                      : isActive
                        ? 'bg-secondary font-semibold'
                        : 'text-muted-foreground hover:bg-secondary hover:text-foreground',
                  )
                }
              >
                <item.icon className="size-4" aria-hidden />
                {item.label}
                {count > 0 && (
                  <span className="ml-auto rounded-md bg-turmeric px-1.5 text-xs font-bold text-aubergine tabular-nums">
                    {count}
                    <span className="sr-only"> đang chờ</span>
                  </span>
                )}
              </NavLink>
            </li>
          )
        })}
      </ul>
    </nav>
  )
}

function AccountBox({ tone, className }: { tone: Tone; className?: string }) {
  const user = useAuthStore((s) => s.user)
  const logout = useLogout()
  const signOut = () => logout.mutate(undefined, { onSuccess: () => toast.success('Đã đăng xuất') })

  return (
    <div
      className={cn(
        'flex items-center justify-between gap-3 border-t px-2 pt-4',
        tone === 'dark' && 'border-white/10',
        className,
      )}
    >
      <p className="min-w-0 text-sm">
        <span className="block truncate font-semibold">{user?.username}</span>
        <span
          className={cn(
            'block text-xs',
            tone === 'dark' ? 'text-white/60' : 'text-muted-foreground',
          )}
        >
          Quản trị viên
        </span>
      </p>
      <Button
        variant="ghost"
        size="icon"
        onClick={signOut}
        disabled={logout.isPending}
        className={cn(tone === 'dark' && 'text-white hover:bg-aubergine-soft hover:text-white')}
      >
        {logout.isPending ? (
          <LoaderCircle className="animate-spin" aria-hidden />
        ) : (
          <LogOut aria-hidden />
        )}
        <span className="sr-only">Đăng xuất</span>
      </Button>
    </div>
  )
}
