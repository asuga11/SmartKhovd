import { useEffect, useState } from 'react'
import { api } from '../services/apiClient.js'

export default function useWorkspaceEmployment(userId, workspaceId) {
  const [state, setState] = useState(null)
  const [version, setVersion] = useState(0)
  const key = `${userId || ''}:${workspaceId || ''}`
  const retry = () => setVersion(value => value + 1)

  useEffect(() => {
    window.addEventListener('member-employment-updated', retry)
    return () => window.removeEventListener('member-employment-updated', retry)
  }, [])

  useEffect(() => {
    let active = true
    if (!userId || !workspaceId) return
    setState({ key, status: 'loading' })
    api.myEmployment(workspaceId).then(data => {
      if (active) setState({ key, status: 'ready', data })
    }).catch(() => {
      if (active) setState({ key, status: 'error' })
    })
    return () => { active = false }
  }, [userId, workspaceId, version])

  return {
    data: state?.key === key ? state.data : null,
    status: !userId || !workspaceId ? 'idle' : state?.key === key ? state.status : 'loading',
    retry,
  }
}
