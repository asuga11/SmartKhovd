import { useId } from 'react'
import { connectFieldControl, findFieldControl } from '../../utils/fieldControls.js'

/**
 * Field — label + input-ийг зөв холбосон боодол.
 *
 * @param {string}  label       - Талбарын шошго
 * @param {string}  [htmlFor]   - input-ийн id (өгөөгүй бол автомат үүснэ)
 * @param {string}  [hint]      - Туслах текст (input-ийн доор)
 * @param {string}  [error]     - Алдааны мессеж
 * @param {boolean} [required]  - Заавал бөглөх эсэх
 * @param {boolean} [disabled]  - Идэвхгүй төлөв
 * @param {node}    children    - Input элемент
 */
export default function Field({
  label,
  htmlFor,
  hint,
  error,
  required = false,
  disabled = false,
  className = '',
  children,
}) {
  const autoId = useId()
  const id = findFieldControl(children)?.props.id || htmlFor || autoId
  const hintId = hint && !error ? `${id}-hint` : undefined
  const errorId = error ? `${id}-error` : undefined
  const describedBy = [hintId, errorId].filter(Boolean).join(' ') || undefined

  /* Input-д id, aria-* автоматаар нэмнэ */
  const child = connectFieldControl(children, {
    id,
    required,
    disabled,
    'aria-invalid': error ? 'true' : undefined,
    'aria-describedby': describedBy,
    'aria-required': required || undefined,
  })

  return (
    <div className={`block text-sm ${className}`}>
      <label
        htmlFor={id}
        className={`mb-1.5 flex items-center gap-1 font-semibold ${
          disabled ? 'text-slate-400' : 'text-slate-700'
        }`}
      >
        <span>{label}</span>
        {required && (
          <span aria-hidden className="text-danger">
            *
          </span>
        )}
      </label>

      {child}

      {hint && !error && (
        <p id={hintId} className="mt-1.5 text-xs leading-5 text-slate-500">
          {hint}
        </p>
      )}

      {error && (
        <p
          id={errorId}
          role="alert"
          aria-live="polite"
          className="mt-1.5 flex items-start gap-1.5 text-xs leading-5 text-danger"
        >
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="2"
            strokeLinecap="round"
            strokeLinejoin="round"
            className="mt-0.5 h-3.5 w-3.5 shrink-0"
            aria-hidden="true"
          >
            <circle cx="12" cy="12" r="10" />
            <path d="M12 8v4M12 16h.01" />
          </svg>
          <span>{error}</span>
        </p>
      )}
    </div>
  )
}
