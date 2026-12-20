import { useCallback, useEffect, useRef } from 'react'
import { useNavigate } from 'react-router'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { env } from '@/config/env'
import { authApi } from '@/features/auth/api/auth.api'
import { adminKeys } from '@/features/admin/hooks/use-admin'
import {
  insertNotification,
  notificationKeys,
  notificationRows,
  useNotificationList,
} from '@/features/admin/hooks/use-notifications'
import { adminNotificationPath, notificationText } from '@/features/admin/notifications'
import type { AdminNotification } from '@/features/admin/types'
import { paths } from '@/routes/paths'

/*
 * Hợp đồng với fd-notification-service (frontend/ARCHITECTURE.md mục 6): server chỉ gửi xuống hai loại tin, mọi thao
 * tác đi REST; close code 4001 = kết nối hết thời gian sống (theo hạn access token), 1008 = user mở quá nhiều kết nối.
 */
const EXPIRED = 4001
const TOO_MANY_CONNECTIONS = 1008
const MAX_RETRY_DELAY_MS = 30_000
// Đóng sớm hơn mốc này sau khi mở thì coi như chưa nối được: gateway nâng cấp kết nối trước rồi mới nối tới
// notification, nên handshake bị notification từ chối tới đây thành "mở rồi đóng 1002"; không có mốc này thì sẽ nối
// lại mỗi giây mãi
const STABLE_MS = 5_000

type SocketMessage =
  { type: 'NOTIFICATION_CREATED'; notification: AdminNotification } | { type: 'READ_STATE_CHANGED' }

/**
 * `ws(s)://.../notification/ws` dựng từ `VITE_API_BASE_URL`: giá trị tương đối (`/api`, cả Vite :5173 lẫn nginx
 * :8000) ghép với host của trang, `wss` khi trang là `https`; URL đầy đủ thì đổi `http` thành `ws`.
 */
export function notificationSocketUrl(
  apiBaseUrl: string,
  location: Pick<Location, 'protocol' | 'host'> = window.location,
) {
  const base = apiBaseUrl.replace(/\/+$/, '')
  if (/^https?:\/\//i.test(base)) return `${base.replace(/^http/i, 'ws')}/notification/ws`
  const scheme = location.protocol === 'https:' ? 'wss' : 'ws'
  const path = base.startsWith('/') ? base : `/${base}`
  return `${scheme}://${location.host}${path}/notification/ws`
}

// Tin không đọc được hoặc loại lạ (backend mới hơn) -> null, bỏ qua
function parseMessage(raw: unknown): SocketMessage | null {
  if (typeof raw !== 'string') return null
  try {
    const message = JSON.parse(raw) as Partial<SocketMessage> | null
    if (message?.type === 'READ_STATE_CHANGED') return { type: 'READ_STATE_CHANGED' }
    if (message?.type === 'NOTIFICATION_CREATED' && 'notification' in message) {
      return message.notification ? (message as SocketMessage) : null
    }
  } catch {
    // Không phải JSON: bỏ qua như loại lạ
  }
  return null
}

/**
 * Báo thông báo mới tới: toast có nút "Xem" (một cái) hoặc "Có N thông báo mới", và làm mới các số liệu admin khác vì
 * thông báo mới đi kèm dữ liệu mới (quán gửi duyệt -> số quán chờ duyệt tăng).
 */
function useAnnounce() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  return useCallback(
    (fresh: AdminNotification[]) => {
      const unread = fresh.filter((n) => !n.readAt)
      if (unread.length === 1) {
        const [notification] = unread
        const text = notificationText(notification)
        toast(text.title, {
          description: text.summary,
          action: { label: 'Xem', onClick: () => navigate(adminNotificationPath(notification.id)) },
        })
      } else if (unread.length > 1) {
        toast(`Có ${unread.length} thông báo mới`, {
          action: { label: 'Xem', onClick: () => navigate(paths.adminNotifications) },
        })
      }
      if (fresh.length > 0) {
        void queryClient.invalidateQueries({
          queryKey: adminKeys.all,
          predicate: (query) => query.queryKey[1] !== 'notifications',
        })
      }
    },
    [navigate, queryClient],
  )
}

/**
 * Backend thật: một WebSocket tới fd-notification-service trong lúc trang admin mở. Lần mở đầu tải lại danh sách và số
 * chưa đọc qua REST; mỗi lần nối lại tải lại mọi dữ liệu admin (cả danh sách quán chờ duyệt), nên tin bị lỡ lúc mất
 * kết nối không làm sai dữ liệu.
 *
 * <p>Nối lại khi kết nối đóng:
 * <ul>
 *   <li>`4001`: nối lại ngay (access token có thể đã hết hạn: lần nối đó bị 401, rơi vào trường hợp dưới).</li>
 *   <li>Chưa từng mở được (401, máy chủ tắt): gọi `authApi.me()` để axios tự refresh phiên, rồi nối lại sau 1s, 2s,
 *       4s... tối đa 30s. Refresh hỏng thì `http` đăng xuất, trang admin đóng lại và socket đóng theo.</li>
 *   <li>`1008` (tab này là kết nối cũ nhất của user): nối lại khi tab được xem lại, để các tab không đẩy nhau ra.</li>
 *   <li>Còn lại (mất mạng, server khởi động lại): nối lại sau 1s, tăng dần nếu cứ đóng ngay sau khi mở.</li>
 * </ul>
 */
function useLiveNotifications() {
  const queryClient = useQueryClient()
  const announce = useAnnounce()
  const announceRef = useRef(announce)
  useEffect(() => {
    announceRef.current = announce
  }, [announce])

  useEffect(() => {
    const url = notificationSocketUrl(env.apiBaseUrl)
    let socket: WebSocket | null = null
    let timer: number | undefined
    let attempt = 0
    let disposed = false
    let openedBefore = false

    const reload = () => void queryClient.invalidateQueries({ queryKey: notificationKeys.all() })
    // Tin bị lỡ lúc mất kết nối cũng làm cũ các dữ liệu admin khác (vd. số quán chờ duyệt), không chỉ thông báo
    const reloadAll = () => void queryClient.invalidateQueries({ queryKey: adminKeys.all })
    const retryLater = () => {
      timer = window.setTimeout(connect, Math.min(1000 * 2 ** attempt++, MAX_RETRY_DELAY_MS))
    }
    const connectWhenVisible = () => {
      if (document.hidden) return
      document.removeEventListener('visibilitychange', connectWhenVisible)
      attempt = 0
      connect()
    }

    function connect() {
      if (disposed) return
      const ws = new WebSocket(url)
      let openedAt: number | null = null
      socket = ws

      ws.onopen = () => {
        openedAt = Date.now()
        if (openedBefore) reloadAll()
        else reload()
        openedBefore = true
      }
      ws.onmessage = (event) => {
        const message = parseMessage(event.data)
        if (message?.type === 'NOTIFICATION_CREATED') {
          if (insertNotification(queryClient, message.notification)) {
            announceRef.current([message.notification])
          }
        } else if (message?.type === 'READ_STATE_CHANGED') {
          reload()
        }
      }
      ws.onclose = (event) => {
        socket = null
        if (disposed) return
        if (event.code === EXPIRED) {
          attempt = 0
          connect()
        } else if (event.code === TOO_MANY_CONNECTIONS && document.hidden) {
          document.addEventListener('visibilitychange', connectWhenVisible)
        } else if (openedAt === null) {
          void authApi
            .me()
            .catch(() => undefined)
            .finally(retryLater)
        } else {
          if (Date.now() - openedAt >= STABLE_MS) attempt = 0
          retryLater()
        }
      }
    }

    connect()
    return () => {
      disposed = true
      window.clearTimeout(timer)
      document.removeEventListener('visibilitychange', connectWhenVisible)
      if (socket?.readyState === WebSocket.CONNECTING) {
        // Đóng lúc chưa mở xong thì trình duyệt báo lỗi trong console; chờ mở xong rồi đóng
        const pending = socket
        pending.onopen = () => pending.close(1000)
      } else {
        socket?.close(1000)
      }
    }
  }, [queryClient])
}

/** Chế độ mock (D19): không có socket, danh sách tự hỏi lại mỗi 20 giây; thông báo mới thấy ở lần hỏi lại thì báo. */
function usePolledNotifications() {
  const { data } = useNotificationList(false)
  const announce = useAnnounce()
  const seen = useRef<Set<number> | null>(null)

  useEffect(() => {
    if (!data) return
    const rows = notificationRows(data)
    // Lần tải đầu chỉ ghi nhớ thông báo đã có, không báo
    if (seen.current === null) {
      seen.current = new Set(rows.map((n) => n.id))
      return
    }
    const known = seen.current
    const fresh = rows.filter((n) => !known.has(n.id))
    fresh.forEach((n) => known.add(n.id))
    announce(fresh)
  }, [data, announce])
}

/**
 * Nhận thông báo mới và thay đổi trạng thái đọc trong lúc admin mở trang; gọi một lần trong `AdminLayout`, rời trang
 * admin hoặc đăng xuất thì đóng. Backend thật: WebSocket; mock: hỏi lại định kỳ. Chọn một lần khi nạp module vì
 * `env.useMock` không đổi lúc chạy.
 */
export const useNotificationSocket = env.useMock ? usePolledNotifications : useLiveNotifications
