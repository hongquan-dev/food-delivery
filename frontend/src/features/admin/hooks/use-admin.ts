import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { adminApi } from '@/features/admin/api/admin.api'
import type {
  AdminNotification,
  AdminRestaurantStatus,
  DriverReviewAction,
  RestaurantReviewAction,
} from '@/features/admin/types'
import { ApiError } from '@/lib/api-error'

export const adminKeys = {
  all: ['admin'] as const,
  overview: () => [...adminKeys.all, 'overview'] as const,
  restaurants: (status?: AdminRestaurantStatus) =>
    [...adminKeys.all, 'restaurants', status ?? 'ALL'] as const,
  users: () => [...adminKeys.all, 'users'] as const,
  drivers: () => [...adminKeys.all, 'drivers'] as const,
  orders: () => [...adminKeys.all, 'orders'] as const,
  promotions: () => [...adminKeys.all, 'promotions'] as const,
  notifications: () => [...adminKeys.all, 'notifications'] as const,
}

/** Câu báo lỗi cho thao tác quản trị: nói rõ chuyện gì xảy ra theo mã lỗi của backend. */
export function adminErrorMessage(error: unknown) {
  const apiError = ApiError.from(error)
  switch (apiError.code) {
    case 'INVALID_STATUS_TRANSITION':
      return 'Trạng thái đã thay đổi trước đó. Tải lại danh sách để xem trạng thái mới.'
    case 'RESTAURANT_NOT_FOUND':
      return 'Không còn tìm thấy quán này. Tải lại danh sách để xem dữ liệu mới.'
    case 'INVALID_REVIEW_NOTE':
      return 'Lý do cần có nội dung và tối đa 1.000 ký tự.'
    case 'ACCESS_DENIED':
      return 'Tài khoản này không có quyền quản trị.'
    case 'CANNOT_LOCK_ADMIN':
      return 'Không khoá được tài khoản quản trị viên.'
    case 'NOTIFICATION_NOT_FOUND':
      return 'Không còn tìm thấy thông báo này. Tải lại trang để xem dữ liệu mới.'
    case 'NETWORK_ERROR':
      return apiError.message
    default:
      return 'Chưa lưu được thay đổi. Thử lại sau ít phút.'
  }
}

// Mọi thao tác đều có thể đổi số liệu ở trang tổng quan, nên làm mới cả nhóm `admin`
function useAdminMutation<TVars, TData>(
  mutationFn: (vars: TVars) => Promise<TData>,
  success: (data: TData, vars: TVars) => string,
) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn,
    onSuccess: (data, vars) => {
      toast.success(success(data, vars))
      return queryClient.invalidateQueries({ queryKey: adminKeys.all })
    },
    onError: (error) => toast.error(adminErrorMessage(error)),
  })
}

export const useAdminOverview = () =>
  useQuery({ queryKey: adminKeys.overview(), queryFn: adminApi.getOverview })

export const useAdminRestaurants = (status?: AdminRestaurantStatus) =>
  useQuery({
    queryKey: adminKeys.restaurants(status),
    queryFn: () => adminApi.listRestaurants(status),
  })

const RESTAURANT_DONE: Record<RestaurantReviewAction, string> = {
  approve: 'Đã duyệt',
  reject: 'Đã từ chối',
  suspend: 'Đã tạm ẩn',
  reactivate: 'Đã mở lại',
}

export const useReviewRestaurant = () =>
  useAdminMutation(
    (vars: { id: number; action: RestaurantReviewAction; note?: string }) =>
      adminApi.reviewRestaurant(vars.id, vars.action, vars.note),
    (restaurant, vars) => `${RESTAURANT_DONE[vars.action]} ${restaurant.name}`,
  )

export const useAdminUsers = () =>
  useQuery({ queryKey: adminKeys.users(), queryFn: adminApi.listUsers })

export const useSetUserActive = () =>
  useAdminMutation(
    (vars: { id: number; active: boolean }) => adminApi.setUserActive(vars.id, vars.active),
    (user) => `${user.active ? 'Đã mở khoá' : 'Đã khoá'} ${user.username}`,
  )

export const useDriverProfiles = () =>
  useQuery({ queryKey: adminKeys.drivers(), queryFn: adminApi.listDrivers })

export const useReviewDriver = () =>
  useAdminMutation(
    (vars: { id: number; action: DriverReviewAction; note?: string }) =>
      adminApi.reviewDriver(vars.id, vars.action, vars.note),
    (driver, vars) => `${vars.action === 'approve' ? 'Đã duyệt' : 'Đã từ chối'} ${driver.fullName}`,
  )

export const useAdminOrders = () =>
  useQuery({ queryKey: adminKeys.orders(), queryFn: adminApi.listOrders })

export const useAdminPromotions = () =>
  useQuery({ queryKey: adminKeys.promotions(), queryFn: adminApi.listPromotions })

export const useSetPromotionActive = () =>
  useAdminMutation(
    (vars: { id: number; active: boolean }) => adminApi.setPromotionActive(vars.id, vars.active),
    (promotion) => `${promotion.active ? 'Đã bật' : 'Đã tắt'} mã ${promotion.code}`,
  )

// Hỏi lại định kỳ để thông báo mới tự hiện; khi backend có kênh đẩy (SSE, WebSocket) thì thay bằng kênh đó
const NOTIFICATION_POLL_MS = 20_000

/** Thông báo của admin, mới nhất trước. Trang chi tiết cũng lấy từ danh sách này. */
export const useAdminNotifications = () =>
  useQuery({
    queryKey: adminKeys.notifications(),
    queryFn: adminApi.listNotifications,
    refetchInterval: NOTIFICATION_POLL_MS,
  })

/**
 * Đổi trạng thái đọc ngay trong cache trước khi server trả lời để chấm "chưa đọc" và số trên chuông đổi tức thì;
 * lỗi thì trả lại như cũ.
 */
function useOptimisticNotifications<TVars>(
  mutationFn: (vars: TVars) => Promise<unknown>,
  patch: (rows: AdminNotification[], vars: TVars) => AdminNotification[],
  success?: string,
) {
  const queryClient = useQueryClient()
  const key = adminKeys.notifications()
  return useMutation({
    mutationFn,
    onMutate: async (vars) => {
      await queryClient.cancelQueries({ queryKey: key })
      const previous = queryClient.getQueryData<AdminNotification[]>(key)
      if (previous) queryClient.setQueryData(key, patch(previous, vars))
      return { previous }
    },
    onSuccess: () => {
      if (success) toast.success(success)
    },
    onError: (error, _vars, context) => {
      if (context?.previous) queryClient.setQueryData(key, context.previous)
      toast.error(adminErrorMessage(error))
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: key }),
  })
}

export const useSetNotificationRead = () =>
  useOptimisticNotifications(
    (vars: { id: number; read: boolean }) => adminApi.setNotificationRead(vars.id, vars.read),
    (rows, { id, read }) =>
      rows.map((n) =>
        n.id === id ? { ...n, readAt: read ? (n.readAt ?? new Date().toISOString()) : null } : n,
      ),
  )

export const useMarkAllNotificationsRead = () =>
  useOptimisticNotifications(
    () => adminApi.markAllNotificationsRead(),
    (rows) => {
      const now = new Date().toISOString()
      return rows.map((n) => (n.readAt ? n : { ...n, readAt: now }))
    },
    'Đã đánh dấu đã đọc hết thông báo',
  )
