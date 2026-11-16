import { useState } from 'react'
import useAsyncAction from '../../hooks/useAsyncAction.js'

export default function CancelJobAction({ task, onCancel }) {
  const [confirming, setConfirming] = useState(false)
  const [reason, setReason] = useState('')
  const action = useAsyncAction()
  if (!confirming) return <button type="button" className="btn-danger btn-sm shrink-0" onClick={() => setConfirming(true)}>Ажил цуцлах</button>
  return <form className="w-full space-y-3 rounded-xl border border-red-200 bg-red-50 p-4" onSubmit={event => {
    event.preventDefault()
    if (!reason.trim()) return
    action.run(async () => {
      const updated = await onCancel(task, reason.trim())
      if (!updated) throw new Error('Ажил цуцлагдсангүй. Дахин оролдоно уу.')
      setConfirming(false); setReason('')
    })
  }}>
    <p className="text-sm font-semibold text-red-800">“{task.title}” ажлыг цуцлах уу?</p>
    <p className="text-xs text-red-700">Ажил болон түүх хадгалагдана. Цуцалсан ажлыг дахин эхлүүлэх боломжгүй.</p>
    <label className="block text-sm text-slate-700">Цуцлах шалтгаан<textarea className="input mt-1 min-h-20" required maxLength={1000} value={reason} disabled={action.busy} onChange={event => setReason(event.target.value)} /></label>
    <div className="flex flex-wrap gap-2"><button type="submit" className="btn-danger btn-sm" disabled={action.busy || !reason.trim()}>{action.busy ? 'Цуцалж байна…' : 'Цуцлахыг батлах'}</button><button type="button" className="btn-ghost btn-sm" disabled={action.busy} onClick={() => { setConfirming(false); setReason('') }}>Болих</button></div>
    {action.error && <p role="alert" className="text-sm text-red-700">{action.error}</p>}
  </form>
}
