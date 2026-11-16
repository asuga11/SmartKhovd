import { Avatar, userName } from '../ui/index.jsx'
import PasswordChangeForm from './PasswordChangeForm.jsx'
import { BRAND } from '../../utils/constants.js'
import brandIcon from '../../assets/icons/logo.png'

const text = value => value == null || String(value).trim() === '' ? '' : String(value).trim()
const firstValue = (...values) => values.map(text).find(Boolean) || ''
const dateValue = value => {
  if (!value) return ''
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? String(value) : new Intl.DateTimeFormat('mn-MN', { dateStyle: 'long' }).format(date)
}

function Detail({ label, value, href }) {
  return <div className="min-w-0 rounded-xl border border-slate-200 bg-white p-3.5">
    <dt className="text-xs font-semibold text-slate-500">{label}</dt>
    <dd className="mt-1.5 break-words text-sm font-semibold text-slate-800">
      {href && value ? <a className="text-brand hover:underline" href={href}>{value}</a> : value || <span className="font-normal text-slate-400">Мэдээлэл бүртгэгдээгүй</span>}
    </dd>
  </div>
}

function Group({ title, children }) {
  return <section className="space-y-3">
    <h3 className="flex items-center gap-2 text-sm font-bold text-slate-800"><span aria-hidden className="h-4 w-1 rounded-full bg-brand" />{title}</h3>
    <dl className="grid gap-2.5 sm:grid-cols-2">{children}</dl>
  </section>
}

export default function ProfileCard({ me, workspace, employment, onLogout, compact = false }) {
  const fullName = userName(me)
  const firstName = firstValue(me?.firstName, me?.givenName, me?.lastName ? me?.name : '')
  const lastName = firstValue(me?.lastName, me?.surname, me?.familyName)
  const email = firstValue(me?.email, me?.emailAddress)
  const phone = firstValue(me?.phone, me?.phoneNumber, me?.mobile)
  const username = firstValue(me?.username, me?.login, me?.userName)
  const department = Array.isArray(workspace?.moduleCodes) && !workspace.moduleCodes.includes('DEPARTMENTS') ? '' : employment ? firstValue(employment.data?.departmentName) : firstValue(me?.departmentName, me?.department?.name, me?.dept)
  const position = employment ? firstValue(employment.data?.position) : firstValue(me?.position, me?.jobTitle, me?.title)
  const isActive = me?.isActive ?? me?.active
  const status = typeof isActive === 'boolean' ? (isActive ? 'Идэвхтэй' : 'Идэвхгүй') : firstValue(me?.status)
  const fields = compact
    ? <Group title="Холбоо барих"><Detail label="Утас" value={phone} href={phone ? `tel:${phone.replace(/\s+/g, '')}` : undefined} /><Detail label="И-мэйл" value={email} href={email ? `mailto:${email}` : undefined} /></Group>
    : <div className="grid items-start gap-5 xl:grid-cols-2">
        <Group title="Хувийн мэдээлэл">
          {lastName && <Detail label="Овог" value={lastName} />}
          {firstName && <Detail label="Нэр" value={firstName} />}
          <Detail label="Бүтэн нэр" value={fullName} />
        </Group>
        <Group title="Холбоо барих">
          <Detail label="Нэвтрэх нэр" value={username} />
          <Detail label="Утас" value={phone} href={phone ? `tel:${phone.replace(/\s+/g, '')}` : undefined} />
          <Detail label="И-мэйл" value={email} href={email ? `mailto:${email}` : undefined} />
        </Group>
        <Group title="Ажил, харьяалал">
          <Detail label="Байгууллага / клуб" value={workspace?.name} />
          <Detail label="Албан тушаал" value={employment?.status === 'loading' ? 'Ачаалж байна…' : employment?.status === 'error' ? 'Мэдээлэл ачаалсангүй' : position} />
          {workspace?.type !== 'CLUB' && (!Array.isArray(workspace?.moduleCodes) || workspace.moduleCodes.includes('DEPARTMENTS')) && <Detail label="Харьяа хэлтэс" value={employment?.status === 'loading' ? 'Ачаалж байна…' : employment?.status === 'error' ? 'Мэдээлэл ачаалсангүй' : department} />}
          {status && <Detail label="Бүртгэлийн төлөв" value={status} />}
        </Group>
        <Group title="Бүртгэлийн мэдээлэл">
          <Detail label="Хэрэглэгчийн ID" value={me?.id == null ? '' : String(me.id)} />
          {(me?.createdAt || me?.createdDate) && <Detail label="Бүртгэсэн огноо" value={dateValue(me?.createdAt || me?.createdDate)} />}
          {(me?.updatedAt || me?.updatedDate) && <Detail label="Сүүлд шинэчилсэн" value={dateValue(me?.updatedAt || me?.updatedDate)} />}
        </Group>
      </div>

  return <section aria-label="Хэрэглэгчийн профайл" className={`card overflow-hidden p-0 ${compact ? '' : 'shadow-md'}`}>
    <div className="grid lg:grid-cols-[280px_minmax(0,1fr)]">
    <header className="relative overflow-hidden border-b border-divider bg-gradient-to-br from-blue-50 via-white to-white px-5 py-5 sm:px-6 lg:border-b-0 lg:border-r">
      <div aria-hidden className="absolute -right-8 -top-12 h-36 w-36 rounded-full bg-blue-100/60" />
      <div className="relative flex items-center gap-4 lg:flex-col lg:items-start">
        <div className="rounded-full bg-white p-1 shadow-sm ring-1 ring-slate-200"><Avatar u={me} size={compact ? 'h-12 w-12' : 'h-16 w-16'} /></div>
        <div className="min-w-0 flex-1">
          <span className="eyebrow inline-flex items-center gap-1.5"><img src={brandIcon} alt="" className="h-5 w-5 shrink-0 object-contain" />{BRAND.short} · Хэрэглэгчийн профайл</span>
          <h2 className="mt-1 truncate text-lg font-bold tracking-tight text-ink sm:text-xl">{fullName}</h2>
          <div className="mt-2 flex flex-wrap items-center gap-2">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-info/10 px-2.5 py-1 text-xs font-semibold text-info"><i aria-hidden className="h-1.5 w-1.5 rounded-full bg-current" />{employment?.status === 'loading' ? 'Ачаалж байна…' : employment?.status === 'error' ? 'Мэдээлэл ачаалсангүй' : position || 'Албан тушаал бүртгээгүй'}</span>
            {department && <span className="rounded-full border border-slate-200 bg-white/80 px-2.5 py-1 text-xs font-medium text-slate-600">{department}</span>}
          </div>
        </div>
      </div>
    </header>
    <div className={`p-4 sm:p-5 ${compact ? '' : 'space-y-5 sm:p-6'}`}>{fields}{employment?.status === 'error' && <button type="button" className="btn-ghost" onClick={employment.retry}>Мэдээллийг дахин ачаалах</button>}{!compact && onLogout && <PasswordChangeForm key={me?.id} />}</div>
    </div>
    {onLogout && <footer className="border-t border-divider bg-slate-50/70 px-4 py-4 sm:px-6">
      <button type="button" onClick={onLogout} className="btn-ghost w-full border-danger/20 text-danger hover:border-danger/30 hover:bg-danger/5 hover:text-danger sm:w-auto">Системээс гарах</button>
    </footer>}
  </section>
}
