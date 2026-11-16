import { useRef, useState } from 'react'
import { api } from '../../services/apiClient.js'
import { Button, Field } from '../ui/index.jsx'
import useAsyncAction from '../../hooks/useAsyncAction.js'

export default function PasswordChangeForm() {
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [success, setSuccess] = useState(false)
  const generation = useRef(0)
  const action = useAsyncAction()
  const matches = confirmation === newPassword
  const valid = !!currentPassword && newPassword.trim().length > 0 && newPassword.length >= 8 &&
    new TextEncoder().encode(newPassword).length <= 72 && matches
  const change = setter => event => { generation.current++; setter(event.target.value); setSuccess(false) }
  const submit = event => {
    event.preventDefault()
    if (!valid || action.busy) return
    const submittedGeneration = generation.current
    action.run(async () => {
      await api.changePassword(currentPassword, newPassword)
      if (generation.current !== submittedGeneration) return
      setCurrentPassword(''); setNewPassword(''); setConfirmation(''); setSuccess(true)
    })
  }
  return <section className="space-y-3 border-t border-divider pt-5" aria-label="Нууц үг солих">
    <h3 className="text-sm font-bold text-slate-800">Нууц үг солих</h3>
    <p className="text-sm text-slate-500">Шинэ нууц үг дор хаяж 8 тэмдэгт байна. Солиход бусад төхөөрөмжийн нэвтрэх сесс хаагдана.</p>
    <form className="max-w-xl space-y-3" onSubmit={submit}>
      <fieldset disabled={action.busy} className="space-y-3">
        <Field label="Одоогийн нууц үг" required><input className="input" type="password" autoComplete="current-password" value={currentPassword} onChange={change(setCurrentPassword)} required maxLength={72} /></Field>
        <Field label="Шинэ нууц үг" required hint="Дор хаяж 8 тэмдэгт; UTF-8 кодчиллоор 72 байтаас уртгүй."><input className="input" type="password" autoComplete="new-password" value={newPassword} onChange={change(setNewPassword)} required minLength={8} maxLength={72} /></Field>
        <Field label="Шинэ нууц үг давтах" required error={confirmation && !matches ? 'Шинэ нууц үг таарахгүй байна.' : undefined}><input className="input" type="password" autoComplete="new-password" value={confirmation} onChange={change(setConfirmation)} required minLength={8} maxLength={72} /></Field>
        <Button type="submit" disabled={!valid || action.busy} loading={action.busy}>Нууц үг солих</Button>
      </fieldset>
      {action.error && <p role="alert" className="rounded-xl bg-red-50 p-3 text-sm text-red-700">{action.error}</p>}
      {success && <p role="status" className="rounded-xl bg-green-50 p-3 text-sm text-green-700">Нууц үг амжилттай солигдлоо.</p>}
    </form>
  </section>
}
