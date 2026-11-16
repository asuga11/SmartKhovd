/* ─── Icon path-ууд (single эсвэл массив) ─────────── */
const ICONS = {
  menu: ['M4 6h16', 'M4 12h16', 'M4 18h16'],
  chevron: 'm8 10 4 4 4-4',
  calendar: ['M8 2v4M16 2v4M3 10h18', 'M5 4h14a2 2 0 0 1 2 2v14H3V6a2 2 0 0 1 2-2Z'],
  alert: ['M12 8v5M12 16h.01', 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18'],
  bell: ['M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9', 'M10 21h4'],
  play: 'm8 4 12 8-12 8Z',
  logout: ['M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4', 'm16 17 5-5-5-5M21 12H9'],
  home:  'M3 10.5 12 3l9 7.5V21h-6v-6H9v6H3z',
  tasks: ['M9 11l3 3 8-8', 'M20 12v7a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h9'],
  req:   'M4 4h16v12H7l-3 3z',
  users: [
    'M16 19v-1a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v1',
    'M9.5 10a3 3 0 1 0 0-6 3 3 0 0 0 0 6',
    'M21 19v-1a4 4 0 0 0-3-3.8',
  ],
  catalog: [
    'M4 19V7.5A2.5 2.5 0 0 1 6.5 5H20v14H6.5A2.5 2.5 0 0 0 4 19Z',
    'M20 5v14',
    'M8 9h8',
    'M8 13h8',
  ],
  hist: [
    'M3 12a9 9 0 1 0 3-6.7L3 8',
    'M3 3v5h5',
    'M12 7v5l3 2',
  ],
  me: [
    'M20 21v-1a5 5 0 0 0-5-5H9a5 5 0 0 0-5 5v1',
    'M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8',
  ],
  dl:   ['M12 3v12', 'm8 15 4 4 4-4', 'M4 21h16'],
  plus: ['M12 5v14', 'M5 12h14'],
  search: ['M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16', 'm21 21-4.35-4.35'],
  close: ['m6 6 12 12', 'm18 6-12 12'],
  check: 'M20 6 9 17l-5-5',
  edit: ['M12 20h9', 'M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4Z'],
  trash: ['M3 6h18', 'M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2', 'M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6'],
}

/* ─── Хэмжээ ─────────────────────────────────────── */
const SIZES = {
  xs: 'h-3.5 w-3.5',
  sm: 'h-4 w-4',
  md: 'h-5 w-5',
  lg: 'h-6 w-6',
  xl: 'h-8 w-8',
}

/**
 * Icon — SVG icon component.
 *
 * @param {string}  n              - Icon-ийн нэр (ICONS-с)
 * @param {string}  [size='md']    - 'xs' | 'sm' | 'md' | 'lg' | 'xl'
 * @param {string}  [c]            - Нэмэлт класс (size-г дарж болно)
 * @param {string}  [title]        - Утгатай icon үед гарчиг (a11y)
 * @param {number}  [strokeWidth]  - Зузаан (default: 1.8)
 * @param {string}  [className]    - Нэмэлт класс
 */
export default function Icon({
  n,
  size = 'md',
  c,
  title,
  strokeWidth = 1.8,
  className = '',
}) {
  const paths = ICONS[n]
  const sizeCls = c || SIZES[size] || SIZES.md
  const classes = [sizeCls, 'shrink-0', className].filter(Boolean).join(' ')

  if (!paths) {
    if (import.meta.env?.DEV) {
      console.warn(`[Icon] "${n}" олдсонгүй.`)
    }
    return null
  }

  const isDecorative = !title

  return (
    <svg
      viewBox="0 0 24 24"
      className={classes}
      fill="none"
      stroke="currentColor"
      strokeWidth={strokeWidth}
      strokeLinecap="round"
      strokeLinejoin="round"
      role={isDecorative ? undefined : 'img'}
      aria-hidden={isDecorative ? 'true' : undefined}
      aria-label={isDecorative ? undefined : title}
      focusable="false"
    >
      {title && <title>{title}</title>}
      {Array.isArray(paths) ? (
        paths.map((d, i) => <path key={i} d={d} />)
      ) : (
        <path d={paths} />
      )}
    </svg>
  )
}
