import { forwardRef } from 'react'

/* ─── Хувилбарууд ────────────────────────────────── */
const VARIANTS = {
  primary:   'btn',
  secondary: 'btn-ghost',
  danger:    'btn-danger',
}

const SIZES = {
  sm: 'btn-sm',
  md: '',
  lg: 'btn-lg',
}

/* ─── Spinner ────────────────────────────────────── */
function Spinner({ className = 'h-4 w-4' }) {
  return (
    <svg
      className={`animate-spin ${className}`}
      viewBox="0 0 24 24"
      fill="none"
      aria-hidden="true"
    >
      <circle cx="12" cy="12" r="10" stroke="currentColor" strokeOpacity=".25" strokeWidth="4" />
      <path d="M22 12a10 10 0 0 0-10-10" stroke="currentColor" strokeWidth="4" strokeLinecap="round" />
    </svg>
  )
}

/* ─── Button ─────────────────────────────────────── */
const Button = forwardRef(function Button(
  {
    variant = 'primary',
    size = 'md',
    type = 'button',
    loading = false,
    disabled = false,
    fullWidth = false,
    leftIcon = null,
    rightIcon = null,
    className = '',
    children,
    ...props
  },
  ref,
) {
  const variantClass = VARIANTS[variant] || VARIANTS.primary
  const sizeClass = SIZES[size] ?? SIZES.md
  const isDisabled = disabled || loading

  const classes = [
    variantClass,
    sizeClass,
    fullWidth && 'w-full',
    'disabled:cursor-not-allowed',
    className,
  ]
    .filter(Boolean)
    .join(' ')
    .trim()

  return (
    <button
      {...props}
      ref={ref}
      type={type}
      className={classes}
      disabled={isDisabled}
      aria-busy={loading || props['aria-busy'] || undefined}
      aria-disabled={isDisabled || undefined}
    >
      {loading ? (
        <Spinner />
      ) : (
        leftIcon && <span className="shrink-0" aria-hidden="true">{leftIcon}</span>
      )}

      {children}

      {!loading && rightIcon && (
        <span className="shrink-0" aria-hidden="true">{rightIcon}</span>
      )}
    </button>
  )
})

export default Button
