import { Link } from 'react-router'
import { siteConfig } from '@/config/site'
import { paths } from '@/routes/paths'
import { cn } from '@/lib/utils'

interface LogoProps {
  className?: string
  /** `light` dùng trên nền tối */
  tone?: 'dark' | 'light'
}

export function Logo({ className, tone = 'dark' }: LogoProps) {
  return (
    <Link
      to={paths.home}
      aria-label={`${siteConfig.name} — trang chủ`}
      className={cn(
        'inline-flex items-center gap-2 rounded-lg focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden',
        className,
      )}
    >
      {/* Huy hiệu "hq" + chữ "food": đọc liền thành tên thương hiệu, tên đầy đủ nằm ở aria-label */}
      <svg viewBox="0 0 64 64" className="size-8 shrink-0" aria-hidden>
        <rect width="64" height="64" rx="18" className="fill-chili" />
        <text
          x="29"
          y="42"
          textAnchor="middle"
          fontSize="30"
          fontWeight="800"
          letterSpacing="-1"
          className="fill-white font-display"
        >
          hq
        </text>
        <circle cx="51" cy="40" r="4" className="fill-turmeric" />
      </svg>
      <span
        className={cn(
          'font-display text-[22px] leading-none font-extrabold tracking-tight',
          tone === 'dark' ? 'text-aubergine' : 'text-white',
        )}
      >
        food
      </span>
    </Link>
  )
}
