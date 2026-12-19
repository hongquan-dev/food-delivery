const vnd = new Intl.NumberFormat('vi-VN', {
  style: 'currency',
  currency: 'VND',
  maximumFractionDigits: 0,
})

export const formatCurrency = (value: number) => vnd.format(value)

/** 1200 -> "1,2 km", 850 -> "850 m" */
export const formatDistance = (meters: number) =>
  meters < 1000
    ? `${Math.round(meters)} m`
    : `${(meters / 1000).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} km`

const clock = new Intl.DateTimeFormat('vi-VN', {
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
})

/** Giờ địa phương có giây: "2026-11-13T03:18:08Z" -> "10:18:08" */
export const formatClock = (value: string | number | Date) => clock.format(new Date(value))

const time = new Intl.DateTimeFormat('vi-VN', {
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
})

/** Giờ phút địa phương, kiểu 24 giờ: "2026-11-13T14:05:00Z" -> "21:05" */
export const formatTime = (value: string | number | Date) => time.format(new Date(value))

const day = new Intl.DateTimeFormat('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' })

/** Ngày địa phương: "2026-11-26T15:53:46" -> "26/11/2026" */
export const formatDate = (value: string | number | Date) => day.format(new Date(value))

const dateTime = new Intl.DateTimeFormat('vi-VN', {
  hour: '2-digit',
  minute: '2-digit',
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
})

/** Giờ và ngày địa phương: "2026-11-26T15:53:46Z" -> "22:53 26/11/2026" */
export const formatDateTime = (value: string | number | Date) => dateTime.format(new Date(value))

const relative = new Intl.RelativeTimeFormat('vi-VN', { numeric: 'auto' })

/** Khoảng cách tới bây giờ: "5 phút trước", "hôm qua"; quá 30 ngày thì về formatDate */
export const formatRelative = (value: string | number | Date, now: Date = new Date()) => {
  const seconds = Math.round((new Date(value).getTime() - now.getTime()) / 1000)
  const abs = Math.abs(seconds)
  if (abs < 60) return 'vừa xong'
  if (abs < 3600) return relative.format(Math.round(seconds / 60), 'minute')
  if (abs < 86400) return relative.format(Math.round(seconds / 3600), 'hour')
  if (abs < 30 * 86400) return relative.format(Math.round(seconds / 86400), 'day')
  return formatDate(value)
}

/** Số di động dạng backend lưu sang dạng quen đọc: "+84912345678" -> "0912 345 678". Dạng khác giữ nguyên */
export const formatPhone = (value: string) => {
  const match = /^\+84(\d{3})(\d{3})(\d{3})$/.exec(value)
  return match ? `0${match[1]} ${match[2]} ${match[3]}` : value
}

/** 12400 -> "12,4k", 530 -> "530" (kiểu viết quen thuộc trên app đồ ăn) */
export const formatCompact = (value: number) =>
  value < 1000
    ? String(value)
    : `${(value / 1000).toLocaleString('vi-VN', { maximumFractionDigits: 1 })}k`
