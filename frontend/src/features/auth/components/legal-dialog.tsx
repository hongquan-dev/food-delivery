import { useState } from 'react'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogBody,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { LEGAL_DOCS, LEGAL_EFFECTIVE_DATE, type LegalDoc } from '@/features/auth/legal'
import { cn } from '@/lib/utils'

const DOCS = Object.keys(LEGAL_DOCS) as LegalDoc[]

interface LegalDialogProps {
  /** Văn bản đang mở; `null` = đóng */
  doc: LegalDoc | null
  onDocChange: (doc: LegalDoc | null) => void
  /** Bấm "Tôi đồng ý": đánh dấu ô điều khoản rồi đóng */
  onAccept: () => void
}

/** Hộp thoại Điều khoản sử dụng / Chính sách bảo mật ở trang đăng ký */
export function LegalDialog({ doc, onDocChange, onAccept }: LegalDialogProps) {
  // Nhớ văn bản vừa xem để lúc chạy hiệu ứng đóng (doc = null) nội dung không nhảy sang văn bản khác
  const [lastDoc, setLastDoc] = useState<LegalDoc>('terms')
  if (doc && doc !== lastDoc) setLastDoc(doc)
  const current = doc ?? lastDoc
  const { sections } = LEGAL_DOCS[current]

  return (
    <Dialog open={doc !== null} onOpenChange={(open) => !open && onDocChange(null)}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Điều khoản và chính sách</DialogTitle>
          <DialogDescription>Áp dụng từ ngày {LEGAL_EFFECTIVE_DATE}</DialogDescription>
        </DialogHeader>

        {/* Thanh chọn hai nửa, ngoài DialogHeader để không bị khoảng chừa cho nút đóng làm hẹp.
            Di động giãn hết chiều ngang, từ sm co theo chữ và nằm giữa */}
        <div className="mt-4 px-6 sm:px-8">
          <div
            className="mx-auto grid grid-cols-2 rounded-full bg-secondary p-1 sm:w-max"
            role="group"
            aria-label="Chọn văn bản"
          >
            {DOCS.map((key) => (
              <button
                key={key}
                type="button"
                aria-pressed={key === current}
                onClick={() => onDocChange(key)}
                className={cn(
                  'h-9 rounded-full px-2 text-[13px] font-medium whitespace-nowrap transition-colors focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden sm:px-5 sm:text-sm',
                  key === current
                    ? 'bg-aubergine text-white'
                    : 'text-muted-foreground hover:text-foreground',
                )}
              >
                {LEGAL_DOCS[key].label}
              </button>
            ))}
          </div>
        </div>

        {/* key: đổi văn bản thì cuộn về đầu */}
        <DialogBody key={current} className="mt-5 pb-6">
          <div className="space-y-6">
            {sections.map((section) => (
              <section key={section.heading} className="space-y-2">
                <h3 className="font-sans text-base font-semibold tracking-normal">
                  {section.heading}
                </h3>
                {section.paragraphs?.map((text) => (
                  <p key={text} className="text-sm leading-relaxed text-muted-foreground">
                    {text}
                  </p>
                ))}
                {section.bullets && (
                  <ul className="list-disc space-y-1.5 pl-5 text-sm leading-relaxed text-muted-foreground marker:text-primary">
                    {section.bullets.map((text) => (
                      <li key={text}>{text}</li>
                    ))}
                  </ul>
                )}
              </section>
            ))}
          </div>
        </DialogBody>

        <DialogFooter>
          <DialogClose asChild>
            <Button variant="outline" size="lg" className="sm:min-w-28">
              Đóng
            </Button>
          </DialogClose>
          <Button size="lg" className="sm:min-w-36" onClick={onAccept}>
            Tôi đồng ý
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
