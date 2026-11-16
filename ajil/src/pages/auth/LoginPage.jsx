import { useEffect, useRef, useState } from 'react'
import { authService } from '../../services/authService.js'
import { BRAND as APP_BRAND } from '../../utils/constants.js'
import brandIcon from '../../assets/icons/logo.png'

const AUTH_ERRORS = {
  ACCOUNT_LOCKED: 'Нууц үгийг олон удаа буруу оруулсан тул бүртгэл түр түгжигдсэн байна. 15 минутын түгжээ дууссаны дараа зөв нууц үгээр дахин нэвтэрнэ үү. Нууц үгээ мартсан бол системийн админтай холбогдоно уу.',
  INVALID_CREDENTIALS: 'Нэвтрэх нэр эсвэл нууц үг буруу байна. Мэдээллээ шалгаад дахин оролдоно уу.',
  ACCOUNT_INACTIVE: 'Энэ бүртгэл идэвхгүй байна. Системийн админтай холбогдоно уу.',
  EMAIL_ALREADY_REGISTERED: 'Энэ имэйл хаяг бүртгэлтэй байна. Нэвтрэх хэсгийг ашиглана уу.',
}

/* ─────────────────────────────────────────────
   Тогтмолууд
   ───────────────────────────────────────────── */
const BRAND = {
  name: APP_BRAND.name,
  short: APP_BRAND.short,
  faculty: 'Нэгжийн удирдлагын систем',
  tagline: 'Нэгжээ нэг орчинд удирдана',
  description: 'Хүмүүс, ажил, төсөл болон үйл ажиллагааг нэг платформоос зохицуулна.',
}

const FEATURES = [
  { icon: 'tasks', text: 'Ажлын урсгал бүрэн хяналтад' },
  { icon: 'chart', text: 'Бодит цагийн тайлан, статистик' },
  { icon: 'shield', text: 'Аюулгүй, эрхээр ялгасан хандалт' },
]

const ICONS = {
  tasks: 'M9 11l3 3 8-8M20 12v7a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h9',
  chart: ['M3 3v18h18', 'M7 14l4-4 3 3 5-6'],
  shield: ['M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z', 'm9 12 2 2 4-4'],
  user: ['M20 21v-1a5 5 0 0 0-5-5H9a5 5 0 0 0-5 5v1', 'M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8'],
  lock: ['M4 11h16v10H4z', 'M8 11V7a4 4 0 1 1 8 0v4'],
  arrowRight: ['M5 12h14', 'm12 5 7 7-7 7'],
  eye: ['M2 12s3-8 10-8 10 8 10 8-3 8-10 8-10-8-10-8Z', 'M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6'],
  eyeOff: ['M9.9 4.24A9.1 9.1 0 0 1 12 4c7 0 10 8 10 8a17.6 17.6 0 0 1-3.2 4.4M6.6 6.6A17.6 17.6 0 0 0 2 12s3 8 10 8a9.1 9.1 0 0 0 4.1-.9', 'M14.1 14.1a3 3 0 1 1-4.2-4.2', 'm2 2 20 20'],
  alert: ['M12 2 2 22h20z', 'M12 9v4', 'M12 17h.01'],
}

/* ─────────────────────────────────────────────
   Icon
   ───────────────────────────────────────────── */
function Ico({ name, className = 'h-4 w-4' }) {
  const paths = ICONS[name]
  if (!paths) return null
  return (
    <svg
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.9"
      strokeLinecap="round"
      strokeLinejoin="round"
      className={className}
      aria-hidden="true"
    >
      {Array.isArray(paths) ? paths.map((d, i) => <path key={i} d={d} />) : <path d={paths} />}
    </svg>
  )
}

/* ─────────────────────────────────────────────
   Caps Lock hook
   ───────────────────────────────────────────── */
function useCapsLock() {
  const [on, setOn] = useState(false)
  useEffect(() => {
    const h = (e) => {
      if (typeof e.getModifierState === 'function') setOn(e.getModifierState('CapsLock'))
    }
    window.addEventListener('keydown', h)
    window.addEventListener('keyup', h)
    return () => {
      window.removeEventListener('keydown', h)
      window.removeEventListener('keyup', h)
    }
  }, [])
  return on
}

/* ─────────────────────────────────────────────
   Field
   ───────────────────────────────────────────── */
function Field({ label, htmlFor, hint, children }) {
  return (
    <div className="space-y-1.5">
      <label htmlFor={htmlFor} className="block text-sm font-medium text-slate-700">
        {label}
      </label>
      {children}
      {hint && <p className="text-xs leading-5 text-amber-600">{hint}</p>}
    </div>
  )
}

function InputIcon({ children }) {
  return (
    <span
      aria-hidden
      className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400 transition-colors peer-focus:text-brand peer-disabled:text-slate-300"
    >
      {children}
    </span>
  )
}

/* ─────────────────────────────────────────────
   PasswordInput
   ───────────────────────────────────────────── */
function PasswordInput({
  id,
  name,
  value,
  onChange,
  placeholder = '••••••••',
  autoComplete = 'current-password',
  disabled,
  invalid,
}) {
  const [visible, setVisible] = useState(false)

  return (
    <div className="relative">
      <InputIcon>
        <Ico name="lock" />
      </InputIcon>
      <input
        id={id}
        name={name}
        type={visible ? 'text' : 'password'}
        className="input has-leading-icon peer pr-11"
        placeholder={placeholder}
        required
        minLength={autoComplete === 'new-password' ? 8 : undefined}
        autoComplete={autoComplete}
        disabled={disabled}
        value={value}
        onChange={onChange}
        aria-invalid={invalid || undefined}
      />
      <button
        type="button"
        onClick={() => setVisible((s) => !s)}
        aria-label={visible ? 'Нууц үгийг нуух' : 'Нууц үгийг харуулах'}
        aria-pressed={visible}
        disabled={disabled}
        className="absolute inset-y-0 right-0 grid w-11 place-items-center rounded-r-xl text-slate-400 outline-none transition-colors hover:text-slate-600 focus-visible:text-brand focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-brand/40 disabled:opacity-50"
      >
        <Ico name={visible ? 'eyeOff' : 'eye'} />
      </button>
    </div>
  )
}

/* ─────────────────────────────────────────────
   Brand panel
   ───────────────────────────────────────────── */
function BrandPanel({ platform }) {
  return (
    <aside className="login-brand relative hidden overflow-hidden lg:flex lg:flex-col">
      <div aria-hidden className="pointer-events-none absolute inset-0">
        <div className="absolute -left-24 -top-24 h-80 w-80 rounded-full bg-blue-500/30 blur-3xl" />
        <div className="absolute -bottom-32 -right-24 h-96 w-96 rounded-full bg-blue-400/20 blur-3xl" />
        <div className="absolute left-1/3 top-1/3 h-64 w-64 rounded-full bg-indigo-500/20 blur-3xl" />
        <div
          className="absolute inset-0 opacity-[0.06]"
          style={{
            backgroundImage:
              'linear-gradient(rgba(255,255,255,.6) 1px, transparent 1px), linear-gradient(90deg, rgba(255,255,255,.6) 1px, transparent 1px)',
            backgroundSize: '48px 48px',
          }}
        />
      </div>

      <div className="relative z-10 flex h-full flex-col p-10 xl:p-14">
        <div className="flex items-center gap-3">
          <img src={brandIcon} alt="" className="h-12 w-12 shrink-0 rounded-xl bg-white object-contain shadow-sm" />
          <div className="min-w-0">
            <p className="truncate text-sm font-bold text-white">{BRAND.short}</p>
            <p className="truncate text-xs text-white/70">{BRAND.faculty}</p>
          </div>
        </div>

        <div className="my-auto max-w-md">
          <h2 className="text-3xl font-bold leading-tight tracking-tight text-white xl:text-4xl">
            {platform ? 'ERP үйлчилгээний удирдлага' : BRAND.tagline}
          </h2>
          <p className="mt-3 text-base leading-7 text-white/70">{platform ? 'Үйлчилгээ ашиглах байгууллагууд болон нэвтрэх бүртгэлийг нэг дор удирдана.' : BRAND.description}</p>

          <ul className="mt-8 space-y-3">
            {(platform ? [{ icon: 'tasks', text: 'Байгууллагын бүртгэл' }, { icon: 'user', text: 'ERP хэрэглэгчийн бүртгэл' }, { icon: 'shield', text: 'Платформын тусдаа удирдлага' }] : FEATURES).map((f) => (
              <li key={f.text} className="flex items-center gap-3 text-sm text-white/85">
                <span className="grid h-8 w-8 shrink-0 place-items-center rounded-lg bg-white/10 text-blue-200 ring-1 ring-white/10">
                  <Ico name={f.icon} />
                </span>
                <span>{f.text}</span>
              </li>
            ))}
          </ul>
        </div>

        <p className="text-xs text-white/50">
          © {new Date().getFullYear()} {BRAND.short}. Бүх эрх хамгаалагдсан.
        </p>
      </div>
    </aside>
  )
}

/* ─────────────────────────────────────────────
   LoginPage
   ───────────────────────────────────────────── */
export default function LoginPage({ onLogin, platform = false, meetingCheckIn = false }) {
  const [registering, setRegistering] = useState(false)
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [username, setUsername] = useState('')
  const [pw, setPw] = useState('')
  const [err, setErr] = useState('')
  const [busy, setBusy] = useState(false)
  const [terms, setTerms] = useState(false)

  const userRef = useRef(null)
  const nameRef = useRef(null)
  const capsLock = useCapsLock()

  const canSubmit = registering
    ? !!fullName.trim() && !!email.trim() && pw.length >= 8 && confirmPassword === pw && terms && !busy
    : !!username.trim() && !!pw && !busy
  const hasError = !!err

  /* AutoFocus (desktop) */
  useEffect(() => {
    const isTouch = window.matchMedia?.('(hover: none)').matches
    if (!isTouch) (registering ? nameRef : userRef).current?.focus()
  }, [registering])

  const submit = async (e) => {
    e?.preventDefault()
    if (!canSubmit) return
    setBusy(true)
    setErr('')
    try {
      const result = registering
        ? await authService.register({ fullName: fullName.trim(), email: email.trim(), password: pw })
        : await (platform ? authService.loginAdmin : authService.loginErp)(username.trim(), pw)
      await onLogin?.(result)
    } catch (e) {
      setErr(AUTH_ERRORS[e?.message] || e?.message || (registering ? 'Бүртгэл үүсгэж чадсангүй.' : 'Нэвтрэх нэр эсвэл нууц үг буруу байна.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="auth-shell grid min-h-dvh bg-app lg:grid-cols-[1.05fr_1fr] xl:grid-cols-2">
      <BrandPanel platform={platform} />

      <main className="relative flex items-center justify-center overflow-hidden p-4 sm:p-8">
        {/* Чимэглэлийн дэвсгэр */}
        <div
          aria-hidden
          className="pointer-events-none absolute inset-0 -z-10 bg-[radial-gradient(65%_55%_at_50%_0%,rgba(37,99,235,.10),transparent_70%)]"
        />
        <div
          aria-hidden
          className="pointer-events-none absolute -top-24 right-1/4 -z-10 h-72 w-72 rounded-full bg-blue-200/40 blur-3xl"
        />

        <div className="w-full max-w-md">
          {/* Mobile лого */}
          <div className="mb-6 flex flex-col items-center text-center lg:hidden">
            <img src={brandIcon} alt="" className="h-16 w-16 rounded-2xl bg-white object-contain shadow-lg shadow-blue-300/50" />
            <p className="mt-3 text-base font-bold tracking-tight text-ink sm:text-lg">
              {BRAND.name}
            </p>
          </div>

          <form
            onSubmit={submit}
            aria-busy={busy}
            className="login-card rounded-3xl border border-divider bg-white p-6 shadow-card sm:p-9"
          >
            <header>
              <p className="mb-2 text-xs font-bold uppercase tracking-wide text-brand">{platform ? 'Платформын админ' : 'Байгууллагын ERP'}</p>
              <h1 className="text-2xl font-bold tracking-tight text-ink">{registering ? 'Шинэ бүртгэл үүсгэх' : platform ? 'Админ нэвтрэх' : 'ERP нэвтрэх'}</h1>
              <p className="mt-1.5 text-sm text-slate-500">
                {registering ? 'ERP хэрэглэгчийн бүртгэл үүсгэнэ үү.' : platform ? 'Байгууллага, клуб үүсгэж, бүртгэлүүдийг харна.' : meetingCheckIn ? 'Хурлын ирцээ баталгаажуулахын тулд ERP-д нэвтэрнэ үү.' : 'Өөрийн ажлын орчинд нэвтэрнэ.'}
              </p>
            </header>

            <div className="mt-6 space-y-4 lg:mt-7">
              {registering && <>
                <Field label="Овог нэр" htmlFor="register-fullname"><input ref={nameRef} id="register-fullname" className="input" maxLength={150} autoComplete="name" required disabled={busy} value={fullName} onChange={e => setFullName(e.target.value)} /></Field>
                <Field label="Имэйл" htmlFor="register-email"><input id="register-email" className="input" type="email" maxLength={100} autoComplete="email" required disabled={busy} value={email} onChange={e => setEmail(e.target.value)} /></Field>
              </>}
              {/* Нэвтрэх нэр */}
              {!registering && <Field label="Имэйл эсвэл нэвтрэх нэр" htmlFor="login-username">
                <div className="relative">
                  <InputIcon>
                    <Ico name="user" />
                  </InputIcon>
                  <input
                    ref={userRef}
                    id="login-username"
                    name="username"
                    className="input has-leading-icon peer"
                    placeholder="Имэйл эсвэл хэрэглэгчийн нэр"
                    autoComplete="username"
                    autoCapitalize="none"
                    autoCorrect="off"
                    spellCheck={false}
                    disabled={busy}
                    value={username}
                    onChange={(e) => {
                      setUsername(e.target.value)
                      if (err) setErr('')
                    }}
                    aria-invalid={hasError || undefined}
                  />
                </div>
              </Field>}

              {/* Нууц үг */}
              <Field
                label="Нууц үг"
                htmlFor="login-password"
                hint={capsLock ? '⚠ Caps Lock асаалттай байна.' : undefined}
              >
                <PasswordInput
                  id="login-password"
                  name="password"
                  value={pw}
                  onChange={(e) => {
                    setPw(e.target.value)
                    if (err) setErr('')
                  }}
                  autoComplete={registering ? 'new-password' : 'current-password'}
                  disabled={busy}
                  invalid={hasError}
                />
              </Field>
              {registering && <Field label="Нууц үг давтах" htmlFor="register-confirm" hint={confirmPassword.length > 0 && confirmPassword !== pw ? 'Нууц үг таарахгүй байна.' : undefined}><PasswordInput id="register-confirm" name="confirmPassword" value={confirmPassword} onChange={e => setConfirmPassword(e.target.value)} autoComplete="new-password" disabled={busy} invalid={confirmPassword.length > 0 && confirmPassword !== pw} /></Field>}

              {!registering && <p className="text-xs text-slate-500">Нэвтрэх төлөв энэ цонхыг хаах хүртэл хадгалагдана.</p>}
              {registering && <label className="flex items-start gap-2 text-xs text-slate-600">
                <input type="checkbox" className="mt-0.5" checked={terms} onChange={e => setTerms(e.target.checked)} />
                <span>Үйлчилгээний нөхцөл болон нууцлалын бодлогыг зөвшөөрч байна.</span>
              </label>}
              {registering && <p className="text-xs text-slate-500">Нууц үг дор хаяж 8 тэмдэгт байна.</p>}

              {/* Алдаа */}
              {err && (
                <div
                  role="alert"
                  aria-live="assertive"
                  className="flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50 px-3.5 py-3 text-sm leading-5 text-red-700 animate-[shake_.35s_ease]"
                >
                  <Ico name="alert" className="mt-0.5 h-4 w-4 shrink-0" />
                  <span>{err}</span>
                </div>
              )}

              {/* Submit */}
              <button
                type="submit"
                className="btn group relative w-full overflow-hidden"
                disabled={!canSubmit}
                aria-busy={busy}
              >
                {!busy && canSubmit && (
                  <span
                    aria-hidden
                    className="pointer-events-none absolute inset-0 -translate-x-full bg-gradient-to-r from-transparent via-white/25 to-transparent transition-transform duration-700 group-hover:translate-x-full"
                  />
                )}
                <span className="relative inline-flex items-center justify-center gap-2">
                  {busy ? (
                    <>
                      <svg className="h-4 w-4 animate-spin" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                        <circle cx="12" cy="12" r="10" stroke="currentColor" strokeOpacity=".25" strokeWidth="4" />
                        <path d="M22 12a10 10 0 0 0-10-10" stroke="currentColor" strokeWidth="4" strokeLinecap="round" />
                      </svg>
                      {registering ? 'Бүртгэж байна…' : 'Нэвтэрч байна…'}
                    </>
                  ) : (
                    <>
                      {registering ? 'Бүртгүүлэх' : 'Нэвтрэх'}
                      <Ico name="arrowRight" className="transition-transform group-hover:translate-x-0.5" />
                    </>
                  )}
                </span>
              </button>
            </div>

            {/* Доод тусламж */}
            {!platform && <button type="button" onClick={() => { setRegistering(v => !v); setErr(''); setPw(''); setConfirmPassword('') }} className="mt-5 w-full text-center text-sm font-semibold text-brand hover:underline">
              {registering ? 'Бүртгэлтэй юу? Нэвтрэх' : 'Шинэ хэрэглэгч үү? Бүртгүүлэх'}
            </button>}
            <a className="mt-4 block text-center text-xs text-slate-500 hover:text-brand" href={platform ? '#erp/login' : '#admin/login'}>{platform ? 'Байгууллагын ERP нэвтрэх' : 'Платформын админ нэвтрэх'}</a>
            <a className="mt-4 block text-center text-xs text-slate-500 hover:text-brand" href="/">Нүүр хуудас</a>
            {!registering && <div className="mt-4 rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-3 text-center text-xs leading-5 text-slate-500">
              Нэвтрэх нэр эсвэл нууц үгээ мартсан бол{' '}
              <span className="font-semibold text-brand">
                системийн админтай холбогдоно уу
              </span>
              .
            </div>}
          </form>

          {/* Mobile footer */}
          <p className="mt-6 text-center text-xs text-slate-500 lg:hidden">
            © {new Date().getFullYear()} {BRAND.short}
          </p>
        </div>
      </main>

      {/* ── Локал стиль ─────────────────────────── */}
      <style>{`
        @keyframes shake {
          0%, 100% { transform: translateX(0); }
          20%      { transform: translateX(-4px); }
          40%      { transform: translateX(4px); }
          60%      { transform: translateX(-3px); }
          80%      { transform: translateX(3px); }
        }
        @media (prefers-reduced-motion: reduce) {
          *[class*="animate-"] { animation: none !important; }
        }
      `}</style>
    </div>
  )
}
