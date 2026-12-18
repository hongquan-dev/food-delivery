import { Badge } from '@/components/ui/badge'
import type { BadgeStyle } from '@/features/admin/status'

export function StatusBadge({ style }: { style: BadgeStyle }) {
  return <Badge variant={style.variant}>{style.label}</Badge>
}
