import { useId, useState } from 'react'

const nameOf = user => user.fullName || [user.lastName, user.name].filter(Boolean).join(' ') || user.username || 'Хэрэглэгч'

export default function AssigneeSelect({ users = [], value, onChange, disabled = false, required = false }) {
  const [query, setQuery] = useState('')
  const id = useId()
  const active = users.filter(user => user.isActive !== false)
  const term = query.trim().toLocaleLowerCase()
  const matches = active.filter(user => [nameOf(user), user.username, user.phone, user.email, user.position, user.departmentName]
    .some(text => String(text || '').toLocaleLowerCase().includes(term)))
  const selected = active.find(user => String(user.id) === String(value))
  const options = selected && !matches.includes(selected) ? [selected, ...matches] : matches
  return <div className="space-y-2">
    <label htmlFor={`${id}-search`} className="block text-xs text-slate-500">Гишүүн хайх</label>
    <input id={`${id}-search`} className="input" type="search" placeholder="Нэр, утас, хэлтэс, албан тушаал" value={query} disabled={disabled} onChange={event => setQuery(event.target.value)} />
    <label htmlFor={`${id}-member`} className="block text-xs text-slate-500">Хариуцах гишүүн сонгох</label>
    <select id={`${id}-member`} className="input" value={value} onChange={onChange} disabled={disabled} required={required}>
      <option value="">{required ? 'Нэг хариуцагч сонгоно уу' : 'Одоогоор томилоогүй'}</option>
      {options.map(user => <option key={user.id} value={user.id}>{[nameOf(user), user.departmentName, user.position].filter(Boolean).join(' · ')}</option>)}
    </select>
    {term && <p role="status" className="text-xs text-slate-500">{matches.length ? `${matches.length} гишүүн олдлоо` : 'Хайлтад тохирох гишүүн олдсонгүй.'}</p>}
  </div>
}
