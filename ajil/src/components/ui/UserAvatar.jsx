import { useState } from 'react'

/* ─── userName ───────────────────────────────────── */
export const userName = (user) =>
  user?.fullName ||
  [user?.lastName, user?.firstName].filter(Boolean).join(' ') ||
  [user?.lastName, user?.name].filter(Boolean).join(' ') ||
  user?.firstName ||
  user?.name ||
  'Хэрэглэгч'

/* ─── Хэмжээ ─────────────────────────────────────── */
const SIZES = {
  xs: { box: 'h-6 w-6',   text: 'text-[10px]', dot: 'h-2 w-2 -right-0 -bottom-0' },
  sm: { box: 'h-8 w-8',   text: 'text-xs',     dot: 'h-2 w-2 -right-0 -bottom-0' },
  md: { box: 'h-10 w-10', text: 'text-sm',     dot: 'h-2.5 w-2.5 -right-0 -bottom-0' },
  lg: { box: 'h-14 w-14', text: 'text-lg',     dot: 'h-3 w-3 -right-0.5 -bottom-0.5' },
  xl: { box: 'h-20 w-20', text: 'text-2xl',    dot: 'h-4 w-4 -right-0.5 -bottom-0.5' },
}

/* ─── Нэрээс өнгө үүсгэх (deterministic) ─────────── */
const PALETTE = [
  'from-blue-500 to-blue-600',
  'from-emerald-500 to-emerald-600',
  'from-violet-500 to-violet-600',
  'from-amber-500 to-amber-600',
  'from-rose-500 to-rose-600',
  'from-cyan-500 to-cyan-600',
  'from-indigo-500 to-indigo-600',
  'from-pink-500 to-pink-600',
]

function hashCode(str) {
  let h = 0
  for (let i = 0; i < str.length; i++) {
    h = (h << 5) - h + str.charCodeAt(i)
    h |= 0
  }
  return Math.abs(h)
}

function pickGradient(name) {
  return PALETTE[hashCode(name) % PALETTE.length]
}

/* ─── Initials ───────────────────────────────────── */
function getInitials(user) {
  const name = userName(user).trim()
  if (!name) return '?'

  // Кирилл + латин үсгийг л тооцно
  const parts = name.split(/\s+/).filter((p) => /[\p{L}\p{N}]/u.test(p))

  // "Хэрэглэгч" гэх default утга — нэг л үг
  if (!parts.length) return '?'
  if (parts.length === 1) {
    const word = parts[0]
    // Монгол овог ихэвчлэн 1 үсэг + нэр — "Б.Бат"
    if (word.length === 1) return word.toUpperCase()
    return word.slice(0, 2).toUpperCase()
  }

  // Овог + нэр — 2 үсэг
  const first = parts[0][0]
  const last = parts[parts.length - 1][0]
  return (first + last).toUpperCase()
}

/* ─── Статус ─────────────────────────────────────── */
const STATUS = {
  online:  'bg-success',
  offline: 'bg-slate-400',
  busy:    'bg-danger',
  away:    'bg-warning',
}

/**
 * UserAvatar — хэрэглэгчийн профайл зураг эсвэл эхний үсэг.
 *
 * @param {object}  u                - Хэрэглэгчийн объект
 * @param {string}  [size='md']      - 'xs' | 'sm' | 'md' | 'lg' | 'xl'
 * @param {string}  [src]            - Зургийн URL (me.avatar-с автоматаар авна)
 * @param {string}  [status]         - 'online' | 'offline' | 'busy' | 'away'
 * @param {boolean} [ring=false]     - Цагаан цагираг (бүлэгтэй газар)
 * @param {boolean} [gradient=true]  - Өнгөт градиент эсэх
 * @param {string}  [className]      - Нэмэлт класс
 */
export default function UserAvatar({
  u,
  size = 'md',
  src,
  status,
  ring = false,
  gradient = true,
  className = '',
}) {
  const s = SIZES[size] || { ...SIZES.md, box: size || SIZES.md.box }
  const name = userName(u)
  const initials = getInitials(u)
  const imageUrl = src || u?.avatar || u?.photoUrl || u?.image
  const [failedSrc, setFailedSrc] = useState('')
  const showImage = !!imageUrl && failedSrc !== imageUrl

  const baseClasses = [
    s.box,
    'relative inline-grid shrink-0 place-items-center overflow-hidden rounded-full',
    'font-semibold uppercase tracking-wide select-none',
    ring && 'ring-2 ring-white shadow-sm',
    className,
  ]
    .filter(Boolean)
    .join(' ')

  return (
    <span
      role="img"
      aria-label={name}
      title={name}
      className={baseClasses}
    >
      {showImage ? (
        <img
          src={imageUrl}
          alt=""
          loading="lazy"
          decoding="async"
          className="h-full w-full object-cover"
          onError={() => setFailedSrc(imageUrl)}
        />
      ) : null}

      {/* Initials fallback (зураг байхгүй эсвэл алдаа гарвал) */}
      {!showImage && <span
        aria-hidden="true"
        className={`absolute inset-0 grid place-items-center ${s.text} ${
          gradient
            ? `bg-gradient-to-br ${pickGradient(name)} text-white`
            : 'bg-brand-soft text-brand'
        }`}
      >
        {initials}
      </span>}

      {/* Status цэг */}
      {status && STATUS[status] && (
        <span
          aria-hidden="true"
          className={`absolute rounded-full ring-2 ring-white ${s.dot} ${STATUS[status]}`}
        />
      )}
    </span>
  )
}
