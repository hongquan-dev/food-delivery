import { useId, useState, type FormEvent } from 'react'
import { LoaderCircle } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
} from '@/components/ui/sheet'
import { Textarea } from '@/components/ui/textarea'

export interface ReasonRequest {
  title: string
  description: string
  confirmLabel: string
  placeholder: string
}

/**
 * Ngăn kéo nhập lý do cho thao tác bắt buộc có lý do (từ chối, tạm ẩn). Lý do được gửi tới người bị ảnh hưởng,
 * nên ô nhập nói rõ điều đó. `request = null` là đóng.
 */
export function ReasonSheet({
  request,
  pending,
  onClose,
  onConfirm,
}: {
  request: ReasonRequest | null
  pending: boolean
  onClose: () => void
  onConfirm: (note: string) => void
}) {
  return (
    <Sheet open={request !== null} onOpenChange={(open) => !open && !pending && onClose()}>
      <SheetContent className="gap-0 p-0">
        {/* Mỗi lần mở là một form mới, không giữ lý do đã gõ cho quán trước */}
        {request && (
          <ReasonForm
            key={request.title + request.description}
            request={request}
            pending={pending}
            onConfirm={onConfirm}
            onCancel={onClose}
          />
        )}
      </SheetContent>
    </Sheet>
  )
}

function ReasonForm({
  request,
  pending,
  onConfirm,
  onCancel,
}: {
  request: ReasonRequest
  pending: boolean
  onConfirm: (note: string) => void
  onCancel: () => void
}) {
  const id = useId()
  const [note, setNote] = useState('')
  const [showError, setShowError] = useState(false)
  const empty = note.trim().length === 0

  const submit = (event: FormEvent) => {
    event.preventDefault()
    if (empty) {
      setShowError(true)
      return
    }
    onConfirm(note.trim())
  }

  return (
    <form onSubmit={submit} className="flex h-full flex-col">
      <SheetHeader className="pr-16">
        <SheetTitle>{request.title}</SheetTitle>
        <SheetDescription>{request.description}</SheetDescription>
      </SheetHeader>
      <div className="space-y-2 px-6 py-6">
        <Label htmlFor={id}>Lý do</Label>
        <Textarea
          id={id}
          rows={5}
          value={note}
          onChange={(e) => setNote(e.target.value)}
          placeholder={request.placeholder}
          aria-invalid={showError && empty}
          aria-describedby={`${id}-hint`}
          autoFocus
        />
        <p
          id={`${id}-hint`}
          className={
            showError && empty ? 'text-xs text-destructive' : 'text-xs text-muted-foreground'
          }
        >
          {showError && empty
            ? 'Nhập lý do để người nhận biết cần sửa gì.'
            : 'Người nhận sẽ thấy lý do này, viết rõ cần sửa gì.'}
        </p>
      </div>
      <SheetFooter className="flex-row justify-end">
        <Button type="button" variant="ghost" onClick={onCancel} disabled={pending}>
          Huỷ
        </Button>
        <Button type="submit" variant="destructive" disabled={pending}>
          {pending && <LoaderCircle className="animate-spin" aria-hidden />}
          {request.confirmLabel}
        </Button>
      </SheetFooter>
    </form>
  )
}
