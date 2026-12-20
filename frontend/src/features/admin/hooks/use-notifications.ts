import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
  type InfiniteData,
  type QueryClient,
} from '@tanstack/react-query'
import { toast } from 'sonner'
import { env } from '@/config/env'
import { adminApi } from '@/features/admin/api/admin.api'
import { adminErrorMessage, adminKeys } from '@/features/admin/hooks/use-admin'
import type { AdminNotification, NotificationPage } from '@/features/admin/types'

/*
 * Thông báo của admin: danh sách theo trang ("Xem thêm"), số chưa đọc, chi tiết theo ID, đổi trạng thái đọc. Với
 * backend thật, dữ liệu mới tới qua WebSocket (`use-notification-socket.ts`) nên không hỏi lại định kỳ; chế độ mock
 * không có socket nên hỏi lại mỗi 20 giây (D19).
 */

const POLL_MS = env.useMock ? 20_000 : false

export const notificationKeys = {
  all: () => [...adminKeys.all, 'notifications'] as const,
  lists: () => [...notificationKeys.all(), 'list'] as const,
  list: (unreadOnly: boolean) =>
    [...notificationKeys.lists(), unreadOnly ? 'UNREAD' : 'ALL'] as const,
  unreadCount: () => [...notificationKeys.all(), 'unread-count'] as const,
  details: () => [...notificationKeys.all(), 'detail'] as const,
  detail: (id: number) => [...notificationKeys.details(), id] as const,
}

type ListData = InfiniteData<NotificationPage, number | undefined>

/** Các trang đã tải nối thành một danh sách, mới nhất trước. */
export const notificationRows = (data: { pages: NotificationPage[] } | undefined) =>
  data?.pages.flatMap((page) => page.items) ?? []

/** Danh sách 20 cái mới nhất, trang sau qua `fetchNextPage` (cursor `before`). `unreadOnly` lọc ở backend. */
export const useNotificationList = (unreadOnly = false) =>
  useInfiniteQuery({
    queryKey: notificationKeys.list(unreadOnly),
    queryFn: ({ pageParam }) => adminApi.listNotifications({ before: pageParam, unreadOnly }),
    initialPageParam: undefined as number | undefined,
    getNextPageParam: (last) => last.nextCursor ?? undefined,
    refetchInterval: POLL_MS,
  })

export const useUnreadCount = () =>
  useQuery({
    queryKey: notificationKeys.unreadCount(),
    queryFn: adminApi.getUnreadCount,
    refetchInterval: POLL_MS,
  })

/**
 * Một thông báo theo ID, chỉ gọi khi `enabled` (trang chi tiết bật khi thông báo không có trong các trang đã tải, vd
 * mở từ link cũ). Không thuộc người gọi hay đã bị xoá -> lỗi 404 `NOTIFICATION_NOT_FOUND`, không thử lại.
 */
export const useNotification = (id: number | null, enabled: boolean) =>
  useQuery({
    queryKey: notificationKeys.detail(id ?? 0),
    queryFn: () => adminApi.getNotification(id!),
    enabled: id !== null && enabled,
  })

// Áp `patch` cho thông báo ở mọi nơi trong cache: các danh sách (cả lọc "Chưa đọc") và chi tiết
function patchCached(
  queryClient: QueryClient,
  patch: (notification: AdminNotification) => AdminNotification,
) {
  queryClient.setQueriesData<ListData>(
    { queryKey: notificationKeys.lists() },
    (data) =>
      data && {
        ...data,
        pages: data.pages.map((page) => ({ ...page, items: page.items.map(patch) })),
      },
  )
  queryClient.setQueriesData<AdminNotification>(
    { queryKey: notificationKeys.details() },
    (notification) => notification && patch(notification),
  )
}

// Bản đang có trong cache, để biết trạng thái đọc trước khi đổi; undefined nếu chưa tải
function findCached(queryClient: QueryClient, id: number) {
  for (const [, data] of queryClient.getQueriesData<ListData>({
    queryKey: notificationKeys.lists(),
  })) {
    const found = notificationRows(data).find((n) => n.id === id)
    if (found) return found
  }
  return queryClient.getQueryData<AdminNotification>(notificationKeys.detail(id))
}

/**
 * Chèn thông báo mới tới (WebSocket `NOTIFICATION_CREATED`) vào đầu trang đầu của danh sách và tăng số chưa đọc.
 * Đã có trong cache (vd vừa tải lại sau khi nối lại) thì không làm gì.
 *
 * @return `true` nếu thông báo chưa có trong cache
 */
export function insertNotification(queryClient: QueryClient, notification: AdminNotification) {
  if (findCached(queryClient, notification.id)) return false
  for (const unreadOnly of [false, true]) {
    if (unreadOnly && notification.readAt) continue
    queryClient.setQueryData<ListData>(notificationKeys.list(unreadOnly), (data) => {
      if (!data || data.pages.length === 0) return data
      const [first, ...rest] = data.pages
      return { ...data, pages: [{ ...first, items: [notification, ...first.items] }, ...rest] }
    })
  }
  if (!notification.readAt) {
    queryClient.setQueryData<number>(notificationKeys.unreadCount(), (count) =>
      count === undefined ? count : count + 1,
    )
  }
  return true
}

/**
 * Đổi trạng thái đọc ngay trong cache trước khi server trả lời để chấm "chưa đọc" và số trên chuông đổi tức thì; lỗi
 * thì trả lại như cũ. Xong thì tải lại từ server.
 */
function useOptimisticRead<TVars>(
  mutationFn: (vars: TVars) => Promise<unknown>,
  apply: (queryClient: QueryClient, vars: TVars) => void,
  success?: string,
) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn,
    onMutate: async (vars) => {
      await queryClient.cancelQueries({ queryKey: notificationKeys.all() })
      const previous = queryClient.getQueriesData({ queryKey: notificationKeys.all() })
      apply(queryClient, vars)
      return { previous }
    },
    onSuccess: () => {
      if (success) toast.success(success)
    },
    onError: (error, _vars, context) => {
      context?.previous.forEach(([key, data]) => queryClient.setQueryData(key, data))
      toast.error(adminErrorMessage(error))
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: notificationKeys.all() }),
  })
}

export const useSetNotificationRead = () =>
  useOptimisticRead(
    (vars: { id: number; read: boolean }) => adminApi.setNotificationRead(vars.id, vars.read),
    (queryClient, { id, read }) => {
      const before = findCached(queryClient, id)
      const now = new Date().toISOString()
      patchCached(queryClient, (n) =>
        n.id === id ? { ...n, readAt: read ? (n.readAt ?? now) : null } : n,
      )
      if (before && Boolean(before.readAt) !== read) {
        queryClient.setQueryData<number>(notificationKeys.unreadCount(), (count) =>
          count === undefined ? count : Math.max(0, count + (read ? -1 : 1)),
        )
      }
    },
  )

export const useMarkAllNotificationsRead = () =>
  useOptimisticRead(
    () => adminApi.markAllNotificationsRead(),
    (queryClient) => {
      const now = new Date().toISOString()
      patchCached(queryClient, (n) => (n.readAt ? n : { ...n, readAt: now }))
      queryClient.setQueryData<number>(notificationKeys.unreadCount(), 0)
    },
    'Đã đánh dấu đã đọc hết thông báo',
  )
