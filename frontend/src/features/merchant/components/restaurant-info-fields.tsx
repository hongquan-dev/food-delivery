import type { Control } from 'react-hook-form'
import {
  FormControl,
  FormDescription,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
} from '@/components/ui/form'
import { Input } from '@/components/ui/input'
import { Textarea } from '@/components/ui/textarea'
import type {
  CreateRestaurantFormInput,
  CreateRestaurantFormValues,
} from '@/features/merchant/schemas'

/** Bốn ô thông tin quán, dùng chung cho form tạo quán và form gửi duyệt lại. */
export function RestaurantInfoFields({
  control,
}: {
  control: Control<CreateRestaurantFormInput, unknown, CreateRestaurantFormValues>
}) {
  return (
    <>
      <FormField
        control={control}
        name="name"
        render={({ field }) => (
          <FormItem>
            <FormLabel>Tên quán</FormLabel>
            <FormControl>
              <Input autoComplete="organization" placeholder="vd: Phở Bát Đàn" {...field} />
            </FormControl>
            <FormMessage />
          </FormItem>
        )}
      />

      <FormField
        control={control}
        name="address"
        render={({ field }) => (
          <FormItem>
            <FormLabel>Địa chỉ</FormLabel>
            <FormControl>
              <Input
                autoComplete="street-address"
                placeholder="Số nhà, đường, phường, quận"
                {...field}
              />
            </FormControl>
            <FormMessage />
          </FormItem>
        )}
      />

      <FormField
        control={control}
        name="phoneNumber"
        render={({ field }) => (
          <FormItem>
            <FormLabel>Số điện thoại của quán</FormLabel>
            <FormControl>
              <Input
                type="tel"
                inputMode="tel"
                autoComplete="tel"
                placeholder="0912 345 678"
                {...field}
              />
            </FormControl>
            <FormDescription>Ăn Gì và tài xế gọi số này khi cần xác nhận đơn.</FormDescription>
            <FormMessage />
          </FormItem>
        )}
      />

      <FormField
        control={control}
        name="description"
        render={({ field }) => (
          <FormItem>
            <FormLabel>Giới thiệu quán</FormLabel>
            <FormControl>
              <Textarea
                rows={4}
                placeholder="Món nổi bật, giờ mở cửa, điều làm quán bạn khác biệt"
                {...field}
              />
            </FormControl>
            <FormDescription>Không bắt buộc, tối đa 1.000 ký tự.</FormDescription>
            <FormMessage />
          </FormItem>
        )}
      />
    </>
  )
}
