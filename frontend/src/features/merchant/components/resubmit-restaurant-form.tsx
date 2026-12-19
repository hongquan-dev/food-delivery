import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { LoaderCircle } from 'lucide-react'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Form } from '@/components/ui/form'
import { FormAlert } from '@/features/auth/components/form-alert'
import { useAuthStore } from '@/features/auth/store/auth.store'
import { RestaurantInfoFields } from '@/features/merchant/components/restaurant-info-fields'
import { restaurantKeys, useResubmitRestaurant } from '@/features/merchant/hooks/use-restaurant'
import {
  createRestaurantSchema,
  type CreateRestaurantFormInput,
  type CreateRestaurantFormValues,
} from '@/features/merchant/schemas'
import type { RestaurantDto } from '@/features/merchant/types'
import { ApiError } from '@/lib/api-error'
import { applyApiErrors } from '@/lib/form'
import { formatPhone } from '@/lib/format'

// Câu hiển thị thay cho message tiếng Anh của backend
const ERROR_MESSAGES: Record<string, string> = {
  INVALID_STATUS_TRANSITION: 'Quán không còn ở trạng thái bị từ chối. Đang tải lại trạng thái mới.',
  RESTAURANT_NOT_FOUND: 'Không tìm thấy quán của tài khoản này. Đang tải lại trang.',
  ACCESS_DENIED: 'Chỉ tài khoản chủ quán mới gửi duyệt được.',
}

/**
 * Quán bị từ chối: form điền sẵn thông tin hiện tại. Nút "Gửi duyệt lại" chỉ bấm được khi chủ quán đã sửa ít nhất
 * một ô, để quán không bị gửi lại y nguyên điều admin vừa từ chối.
 */
export function ResubmitRestaurantForm({ restaurant }: { restaurant: RestaurantDto }) {
  const resubmit = useResubmitRestaurant()
  const queryClient = useQueryClient()
  const userId = useAuthStore((s) => s.user?.id)
  const [formError, setFormError] = useState<string | null>(null)

  const form = useForm<CreateRestaurantFormInput, unknown, CreateRestaurantFormValues>({
    resolver: zodResolver(createRestaurantSchema),
    mode: 'onTouched',
    defaultValues: {
      name: restaurant.name,
      address: restaurant.address,
      phoneNumber: formatPhone(restaurant.phoneNumber),
      description: restaurant.description ?? '',
    },
  })
  const edited = form.formState.isDirty

  const onSubmit = form.handleSubmit(async ({ description, ...body }) => {
    setFormError(null)
    try {
      const updated = await resubmit.mutateAsync({ ...body, description: description || null })
      toast.success('Đã gửi duyệt lại', { description: `${updated.name} đang chờ Ăn Gì duyệt.` })
    } catch (error) {
      setFormError(applyApiErrors(form, error, ERROR_MESSAGES))
      // Trạng thái đã đổi ở nơi khác (admin vừa quyết định, tab khác đã gửi): tải lại để trang hiện đúng
      const code = ApiError.from(error).code
      if (code === 'INVALID_STATUS_TRANSITION' || code === 'RESTAURANT_NOT_FOUND') {
        void queryClient.invalidateQueries({ queryKey: restaurantKeys.mine(userId) })
      }
    }
  })

  return (
    <Form {...form}>
      <form onSubmit={onSubmit} noValidate className="space-y-4">
        <FormAlert message={formError} />

        <RestaurantInfoFields control={form.control} />

        <div className="space-y-2">
          <Button
            type="submit"
            size="lg"
            className="w-full"
            disabled={!edited || resubmit.isPending}
          >
            {resubmit.isPending && <LoaderCircle className="animate-spin" aria-hidden />}
            {resubmit.isPending ? 'Đang gửi duyệt lại…' : 'Gửi duyệt lại'}
          </Button>
          {!edited && (
            <p className="text-center text-[13px] text-muted-foreground">
              Sửa thông tin theo lý do ở trên để gửi duyệt lại.
            </p>
          )}
        </div>
      </form>
    </Form>
  )
}
