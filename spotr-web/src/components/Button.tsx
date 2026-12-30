import { LoaderCircle } from 'lucide-react'
import type { ButtonHTMLAttributes } from 'react'

type Props = ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: 'primary' | 'secondary' | 'ghost' | 'danger'
  loading?: boolean
}

const VARIANTS = {
  // One lime primary per screen (THEME.md §2).
  primary: 'bg-fr text-on-fr font-semibold shadow-fr hover:brightness-95',
  secondary: 'bg-surface-2 text-text font-medium border border-transparent shadow-border hover:shadow-border-hover',
  ghost: 'text-text-muted font-medium hover:bg-surface-2 hover:text-text',
  // destructive actions (archive): red text, no fill (THEME.md §9)
  danger: 'text-danger font-medium hover:bg-surface-2',
}

/** A 44px-tall button. While {@code loading}, it shows a spinner and ignores clicks. */
export default function Button({ variant = 'primary', loading = false, className = '', children, disabled, ...rest }: Props) {
  return (
    <button
      type="button"
      {...rest}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={`inline-flex min-h-11 items-center justify-center gap-2 rounded-md px-4 text-base [-webkit-tap-highlight-color:transparent] transition-[filter,background-color,box-shadow] duration-[120ms] ease-(--ease-enter) disabled:cursor-not-allowed disabled:opacity-60 ${VARIANTS[variant]} ${className}`}
    >
      {loading ? <LoaderCircle className="size-5 animate-spin" aria-hidden="true" /> : null}
      {children}
    </button>
  )
}
