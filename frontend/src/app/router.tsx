import { createBrowserRouter } from 'react-router'
import { AdminLayout } from '@/components/layout/admin-layout'
import { AuthLayout } from '@/components/layout/auth-layout'
import { MainLayout } from '@/components/layout/main-layout'
import { RouteError } from '@/app/route-error'
import { PageLoader } from '@/components/common/page-loader'
import { GuestRoute, ProtectedRoute, RoleHomeRedirect, RoleRoute } from '@/routes/guards'
import { paths } from '@/routes/paths'

// Mỗi trang tách thành chunk riêng (lazy) để tải lần đầu nhẹ hơn
const page = (load: () => Promise<{ default: React.ComponentType }>) => async () => ({
  Component: (await load()).default,
})

export const router = createBrowserRouter([
  {
    errorElement: <RouteError />,
    // Hiện trong lúc tải chunk của trang đầu tiên
    hydrateFallbackElement: <PageLoader />,
    children: [
      {
        // Trang chủ là trang kiểm tra phiên với backend thật, nên cần đăng nhập. Chủ quán được chuyển sang /merchant
        element: <ProtectedRoute />,
        children: [
          {
            element: <RoleHomeRedirect />,
            children: [
              {
                path: paths.home,
                lazy: page(() => import('@/pages/session-test/session-test-page')),
              },
            ],
          },
        ],
      },
      {
        // Kênh nhà hàng: chỉ tài khoản chủ quán
        element: <RoleRoute roles={['RESTAURANT_OWNER']} />,
        children: [
          {
            path: paths.merchant,
            lazy: page(() => import('@/pages/merchant/merchant-home-page')),
          },
        ],
      },
      {
        // Trang quản trị: chỉ tài khoản admin. Duyệt quán gọi backend thật, các trang khác còn dữ liệu giả
        element: <RoleRoute roles={['ADMIN']} />,
        children: [
          {
            element: <AdminLayout />,
            children: [
              { path: paths.admin, lazy: page(() => import('@/pages/admin/admin-overview-page')) },
              {
                path: paths.adminRestaurants,
                lazy: page(() => import('@/pages/admin/admin-restaurants-page')),
              },
              {
                path: paths.adminDrivers,
                lazy: page(() => import('@/pages/admin/admin-drivers-page')),
              },
              {
                path: paths.adminUsers,
                lazy: page(() => import('@/pages/admin/admin-users-page')),
              },
              {
                path: paths.adminOrders,
                lazy: page(() => import('@/pages/admin/admin-orders-page')),
              },
              {
                path: paths.adminPromotions,
                lazy: page(() => import('@/pages/admin/admin-promotions-page')),
              },
              {
                // Một route cho cả danh sách và chi tiết để trang không dựng lại khi chọn thông báo khác
                path: `${paths.adminNotifications}/:id?`,
                lazy: page(() => import('@/pages/admin/admin-notifications-page')),
              },
            ],
          },
        ],
      },
      {
        element: <MainLayout />,
        children: [{ path: '*', lazy: page(() => import('@/pages/not-found-page')) }],
      },
      {
        element: <GuestRoute />,
        children: [
          {
            element: <AuthLayout />,
            children: [
              { path: paths.login, lazy: page(() => import('@/pages/auth/login-page')) },
              { path: paths.register, lazy: page(() => import('@/pages/auth/register-page')) },
            ],
          },
        ],
      },
    ],
  },
])
