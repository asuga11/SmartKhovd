import { STATUS } from '../../utils/constants.js'

/**
 * Төлвийн badge — жижиг өнгийн цэг + шошго.
 *
 * @param {string} s - Төлвийн түлхүүр (STATUS-с)
 * @param {string} [size='md'] - 'sm' | 'md'
 * @param {boolean} [dot=true] - Зүүн талын өнгийн цэг харуулах эсэх
 * @param {string} [className] - Нэмэлт класс
 */
export default function Badge({ s, size = 'md', dot = true, className = '' }) {
  const [label, style] = STATUS?.[s] || ['Тодорхойгүй', 'bg-slate-100 text-slate-600']

  const sizeCls =
    size === 'sm'
      ? 'px-2 py-0.5 text-[10px] gap-1'
      : 'px-2.5 py-0.5 text-xs gap-1.5'

  const dotCls = size === 'sm' ? 'h-1 w-1' : 'h-1.5 w-1.5'

  return (
    <span
      className={`inline-flex items-center whitespace-nowrap rounded-full font-medium ring-1 ring-inset ring-black/[.04] ${sizeCls} ${style} ${className}`}
    >
      {dot && (
        <i
          aria-hidden
          className={`shrink-0 rounded-full bg-current ${dotCls}`}
        />
      )}
      <span className="truncate">{label}</span>
    </span>
  )
}