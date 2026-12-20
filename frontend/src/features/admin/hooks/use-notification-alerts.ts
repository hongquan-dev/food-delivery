import { useEffect, useRef } from 'react'
import { useNavigate } from 'react-router'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { adminKeys, useAdminNotifications } from '@/features/admin/hooks/use-admin'
import { adminNotificationPath } from '@/features/admin/notifications'
import { paths } from '@/routes/paths'

/**
 * Báo thông báo mới tới trong lúc admin đang mở trang: toast có nút "Xem", và làm mới các số liệu admin khác vì
 * thông báo mới thường đi kèm dữ liệu mới (quán gửi duyệt -> số quán chờ duyệt tăng). Gọi một lần trong `AdminLayout`.
 * Lần tải đầu chỉ ghi nhớ thông báo đã có, không báo.
 */
export function useNotificationAlerts() {
  const { data } = useAdminNotifications()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const seen = useRef<Set<number> | null>(null)

  useEffect(() => {
    if (!data) return
    if (seen.current === null) {
      seen.current = new Set(data.map((n) => n.id))
      return
    }
    const known = seen.current
    const fresh = data.filter((n) => !known.has(n.id))
    if (fresh.length === 0) return
    fresh.forEach((n) => known.add(n.id))

    const unread = fresh.filter((n) => !n.readAt)
    if (unread.length === 1) {
      const [notification] = unread
      toast(notification.title, {
        description: notification.summary,
        action: { label: 'Xem', onClick: () => navigate(adminNotificationPath(notification.id)) },
      })
    } else if (unread.length > 1) {
      toast(`Có ${unread.length} thông báo mới`, {
        action: { label: 'Xem', onClick: () => navigate(paths.adminNotifications) },
      })
    }
    void queryClient.invalidateQueries({
      queryKey: adminKeys.all,
      predicate: (query) => query.queryKey[1] !== 'notifications',
    })
  }, [data, navigate, queryClient])
}
