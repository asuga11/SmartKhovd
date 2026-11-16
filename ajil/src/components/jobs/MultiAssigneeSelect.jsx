import { useState } from 'react'

const userName = user => user.fullName || user.username || user.email || 'Гишүүн'
const normalized = value => String(value || '').trim().toLocaleLowerCase()

export function assignmentRecipients(users, selectedUserIds, selectedDepartmentIds) {
  const direct = new Set(selectedUserIds.map(String))
  const departments = new Set(selectedDepartmentIds.map(String))
  return users.filter(user => user.isActive !== false && (direct.has(String(user.id)) || departments.has(String(user.departmentId))))
}

export default function MultiAssigneeSelect({ users = [], departments = [], selectedUserIds = [], selectedDepartmentIds = [], onUsersChange, onDepartmentsChange, disabled = false, labels = {} }) {
  const [query, setQuery] = useState('')
  const active = users.filter(user => user.isActive !== false)
  const direct = new Set(selectedUserIds.map(String))
  const selectedDepartments = new Set(selectedDepartmentIds.map(String))
  const recipients = assignmentRecipients(active, selectedUserIds, selectedDepartmentIds)
  const needle = normalized(query)
  const matches = active.filter(user => [userName(user), user.username, user.phone, user.email, user.departmentName, user.position].some(value => normalized(value).includes(needle)))
  const toggle = (values, id, callback) => callback(values.some(value => String(value) === String(id)) ? values.filter(value => String(value) !== String(id)) : [...values, id])

  return <fieldset disabled={disabled} className="min-w-0 space-y-4">
    <legend className="text-sm font-semibold text-ink">{labels.legend ?? 'Хариуцах хэлтэс, гишүүд'}</legend>
    <p className="text-xs leading-5 text-slate-500">{labels.description ?? 'Хэлтсээр сонговол одоо байгаа идэвхтэй гишүүдэд нь хариуцуулна. Гишүүн бүр өөрийн явц, дуусалттай тусдаа ажил авна.'}</p>
    {departments.length > 0 && <div className="space-y-2">
      <h4 className="text-xs font-semibold text-slate-600">Хэлтсээр сонгох</h4>
      <div className="max-h-48 space-y-1 overflow-y-auto rounded-xl border border-divider bg-white p-2">
        {departments.filter(department => department.isActive !== false).map(department => {
          const count = active.filter(user => String(user.departmentId) === String(department.id)).length
          return <label key={department.id} className={`flex items-center gap-2 rounded-lg p-2 text-sm ${count ? 'cursor-pointer hover:bg-slate-50' : 'text-slate-400'}`}>
            <input type="checkbox" disabled={!count} checked={selectedDepartments.has(String(department.id))} onChange={() => toggle(selectedDepartmentIds, department.id, onDepartmentsChange)} />
            <span className="min-w-0 flex-1 break-words">{department.name}</span><span className="shrink-0 text-xs text-slate-500">{count} гишүүн</span>
          </label>
        })}
      </div>
    </div>}
    <label className="block text-xs font-semibold text-slate-600">Гишүүн хайх
      <input className="input mt-1" type="search" value={query} onChange={event => setQuery(event.target.value)} placeholder={labels.searchPlaceholder ?? 'Нэр, утас, хэлтэс, албан тушаал'} />
    </label>
    <div className="max-h-64 space-y-1 overflow-y-auto rounded-xl border border-divider bg-white p-2">
      {matches.map(user => {
        const fromDepartment = selectedDepartments.has(String(user.departmentId))
        return <label key={user.id} className="flex cursor-pointer items-start gap-2 rounded-lg p-2 text-sm hover:bg-slate-50">
          <input className="mt-1" type="checkbox" checked={fromDepartment || direct.has(String(user.id))} disabled={fromDepartment} onChange={() => toggle(selectedUserIds, user.id, onUsersChange)} />
          <span className="min-w-0"><span className="block break-words font-medium">{userName(user)}</span><span className="block break-words text-xs text-slate-500">{[user.departmentName, user.position, user.phone].filter(Boolean).join(' · ')}{fromDepartment ? ' · Хэлтсээр сонгосон' : ''}</span></span>
        </label>
      })}
      {!matches.length && <p className="p-2 text-sm text-slate-500">Хайлтад тохирох гишүүн олдсонгүй.</p>}
    </div>
    <div role="status" className="rounded-xl bg-blue-50 p-3 text-sm text-blue-800">
      <p className="font-semibold">{labels.total?.(recipients.length) ?? `Нийт ${recipients.length} гишүүнд хариуцуулна`}</p>
      <p className="mt-1 break-words text-xs">{recipients.map(userName).join(', ') || 'Хэлтэс эсвэл гишүүдээ сонгоно уу.'}</p>
    </div>
    {(selectedUserIds.length > 0 || selectedDepartmentIds.length > 0) && <button type="button" className="text-sm font-medium text-brand hover:underline" onClick={() => { onUsersChange([]); onDepartmentsChange([]) }}>Сонголтыг цэвэрлэх</button>}
  </fieldset>
}
