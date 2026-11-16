import { useEffect, useRef, useState } from 'react'
import { jobService } from '../services/jobService.js'
import { requestService } from '../services/requestService.js'
import { departmentService } from '../services/departmentService.js'
import { fileService } from '../services/fileService.js'
import { workspaceService } from '../services/workspaceService.js'

const belongsToActiveWorkspace = value => {
  const activeId = workspaceService.activeId()
  if (!activeId || !value || typeof value !== 'object') return true
  const candidates = [
    value.workspaceId,
    value.workspace?.id,
    value.tenantId,
    value.organizationId,
    ...(Array.isArray(value.workspaceIds) ? value.workspaceIds : []),
    ...(Array.isArray(value.workspaces) ? value.workspaces.map(workspace => workspace?.id ?? workspace?.workspaceId) : []),
  ].filter(item => item !== undefined && item !== null && item !== '')
  if (!candidates.length) return true
  return candidates.some(item => String(item) === String(activeId))
}

// Бүх өгөгдөл ачаалах, өөрчлөх үйлдэл нэг дор
export default function useAppData() {
  const dataGeneration = useRef(0)
  const jobMutationVersion = useRef(0)
  const jobsRefreshSequence = useRef(0)
  const enabledServices = useRef(null)
  const enabled = code => !Array.isArray(enabledServices.current) || enabledServices.current.includes(code)
  const [assignees, setAssignees] = useState([])
  const [assignmentDepartments, setAssignmentDepartments] = useState([])
  const [tasks, setTasks] = useState([]); const [requests, setRequests] = useState([]); const [departments, setDepartments] = useState([])
  const [toast, setToast] = useState(null)
  const [loading, setLoading] = useState(false)
  const [loadError, setLoadError] = useState('')
  const toastTimer = useRef(null)
  useEffect(() => () => clearTimeout(toastTimer.current), [])
  const flash = (m, bad) => {
    clearTimeout(toastTimer.current)
    setToast({ m, bad })
    toastTimer.current = setTimeout(() => setToast(null), 3000)
  }
  const currentScope = () => {
    const generation = dataGeneration.current
    const workspaceId = workspaceService.activeId()
    return () => generation === dataGeneration.current && workspaceId === workspaceService.activeId()
  }
  const run = async (fn, ok) => {
    const isCurrent = currentScope()
    try {
      const result = await fn()
      if (!isCurrent()) return null
      if (ok) flash(ok)
      return result
    } catch (e) {
      if (isCurrent()) flash(e.message || 'Алдаа гарлаа', true)
      return null
    }
  }
  const load = async (role, userId, moduleCodes = null) => {
    if (role === 'admin') return []
    enabledServices.current = moduleCodes
    const generation = ++dataGeneration.current
    const jobVersion = jobMutationVersion.current
    const workspaceId = workspaceService.activeId()
    if (!workspaceId) return []
    setLoading(true)
    setLoadError('')
    const isManager = ['director', 'supporter'].includes(role)
    const reportPromise = enabled('REPORTS') && (!enabled('JOBS') || !enabled('REQUESTS')) ? workspaceService.reportData() : null
    const jobsPromise = !enabled('JOBS') ? reportPromise ? reportPromise.then(data => isManager ? data.jobs : { mine: data.jobs, all: [] }) : Promise.resolve(isManager ? [] : { mine: [], all: [] }) : isManager
      ? jobService.list(false)
      : jobService.list(true).then(mine => ({ mine, all: [] }))
    const results = await Promise.allSettled([
      jobsPromise,
      enabled('REQUESTS') ? requestService.list() : reportPromise ? reportPromise.then(data => data.requests) : Promise.resolve([]),
      enabled('JOBS') ? departmentService.list() : Promise.resolve([]),
      isManager && enabled('JOBS') ? jobService.assignees() : Promise.resolve([]),
    ])
    if (generation !== dataGeneration.current || workspaceId !== workspaceService.activeId()) return []
    const labels = ['Ажлууд', 'Хүсэлтүүд', 'Ангилал', 'Хариуцах гишүүд']
    const failed = results.flatMap((result, index) => result.status === 'rejected' ? [labels[index]] : [])
    setLoadError(failed.length ? `${failed.join(', ')}: мэдээлэл ачаалсангүй. Серверийн холболтоо шалгаад дахин оролдоно уу.` : '')
    setLoading(false)
    const [jobData, r, depts, members] = results.map(result => result.status === 'fulfilled' ? result.value : [])
    const allJobs = isManager ? jobData : jobData.all || []
    const myJobs = isManager ? [] : jobData.mine || []
    const assignedToUser = allJobs.filter(job => String(job.assignedTo ?? job.assignee ?? '') === String(userId))
    const t = isManager ? allJobs : [...new Map([...myJobs, ...assignedToUser].map(job => [String(job.id), job])).values()]
    const scopedRequests = r.filter(belongsToActiveWorkspace)
    const scopedDepartments = depts.filter(belongsToActiveWorkspace)
    const scopedJobs = t.filter(belongsToActiveWorkspace)
    if (results[0].status === 'fulfilled' && jobVersion === jobMutationVersion.current) setTasks(scopedJobs)
    if (results[1].status === 'fulfilled') setRequests(scopedRequests)
    if (results[2].status === 'fulfilled') setDepartments(scopedDepartments)
    if (results[3].status === 'fulfilled') setAssignees(members)
    return scopedJobs
  }
  const loadJob = async id => {
    const generation = dataGeneration.current
    const jobVersion = jobMutationVersion.current
    const workspaceId = workspaceService.activeId()
    if (!workspaceId || !enabled('JOBS')) return null
    const job = await run(() => jobService.get(id), null)
    if (generation !== dataGeneration.current || workspaceId !== workspaceService.activeId() || jobVersion !== jobMutationVersion.current) return null
    const scopedJob = job && belongsToActiveWorkspace(job) ? job : null
    if (scopedJob) setTasks(current => [...new Map([...current, scopedJob].map(task => [String(task.id), task])).values()])
    return scopedJob
  }
  const refreshJobs = async () => {
    const generation = dataGeneration.current
    const jobVersion = jobMutationVersion.current
    const sequence = ++jobsRefreshSequence.current
    const workspaceId = workspaceService.activeId()
    if (!workspaceId || !enabled('JOBS')) return []
    const jobs = await jobService.list(false)
    if (generation !== dataGeneration.current || workspaceId !== workspaceService.activeId()) return []
    if (jobVersion !== jobMutationVersion.current || sequence !== jobsRefreshSequence.current) return null
    const scopedJobs = jobs.filter(belongsToActiveWorkspace)
    setTasks(scopedJobs)
    return scopedJobs
  }
  const loadAssignees = async () => {
    const generation = dataGeneration.current
    const workspaceId = workspaceService.activeId()
    if (!workspaceId || !enabled('JOBS')) return null
    const result = await run(async () => {
      const [people, groups] = await Promise.allSettled([jobService.assignees(), enabled('DEPARTMENTS') ? workspaceService.departments(workspaceId) : Promise.resolve([])])
      if (people.status === 'rejected') throw people.reason
      return { members: people.value, departments: groups.status === 'fulfilled' ? groups.value : [], departmentError: groups.status === 'rejected' }
    }, null)
    if (result === null || generation !== dataGeneration.current || workspaceId !== workspaceService.activeId()) return null
    setAssignees(result.members); setAssignmentDepartments(result.departments)
    if (result.departmentError) flash('Хэлтсүүд ачаалсангүй. Гишүүдийг тус тусад нь сонгож болно.', true)
    return result.members
  }
  const reset = () => { dataGeneration.current += 1; clearTimeout(toastTimer.current); setToast(null); setLoading(false); setLoadError(''); setTasks([]); setRequests([]); setDepartments([]); setAssignees([]); setAssignmentDepartments([]) }
  const swap = s => { jobMutationVersion.current++; setTasks(ts => ts.map(x => x.id === s.id ? s : x)) }
  const replaceTask = (s, previous) => {
    if (!s) return s
    const merged = { ...previous, ...Object.fromEntries(Object.entries(s).filter(([, value]) => value !== '' && value != null)) }
    swap(merged)
    return merged
  }
  const accept = async t => {
    const s = await run(() => jobService.accept(t.id), 'Ажил хүлээн авлаа')
    return s && replaceTask({ ...s, accepted: true, status: s.status === 'new' ? 'progress' : s.status }, t)
  }
  const updateStatus = async (t, status) => {
    const s = await run(() => jobService.updateStatus(t.id, status), 'Ажлын төлөв шинэчлэгдлээ')
    return s && replaceTask({ ...s, status }, t)
  }
  const confirm = async t => {
    const s = await run(() => jobService.confirm(t.id), 'Ажил баталгаажлаа')
    return s && replaceTask({ ...s, confirmed: true }, t)
  }
  const cancel = async (task, reason) => {
    const updated = await run(() => jobService.cancel(task.id, reason), 'Ажил цуцлагдлаа')
    return updated && replaceTask(updated, task)
  }
  const upload = async (t, file) => { const s = await run(() => fileService.uploadToJob(t.id, file), 'Файл хавсаргалаа'); s && swap({ ...t, ...s }); return s && { ...t, ...s } }
  const commentJob = async (task, text) => (await run(() => jobService.comment(task.id, text), 'Сэтгэгдэл нэмлээ')) === true
  const assign = async (task, userId) => {
    const updated = await run(() => jobService.assign(task.id, Number(userId)), 'Ажлыг гишүүнд хариуцууллаа')
    if (updated) swap(updated)
    return updated
  }
  const createBulk = async form => {
    const isCurrent = currentScope()
    const created = await run(() => jobService.createBulk(form), null)
    if (!created || !created.length) return null
    const saved = [...created]
    let uploaded = 0, uploadFailed = false
    for (let index = 0; index < saved.length && !uploadFailed; index++) {
      for (const file of form.files || []) {
        if (!isCurrent()) return null
        const updated = await run(() => fileService.uploadToJob(saved[index].id, file), null)
        if (!updated) { uploadFailed = true; break }
        saved[index] = { ...saved[index], ...updated }
        uploaded++
      }
    }
    if (!isCurrent()) return null
    jobMutationVersion.current++
    setTasks(tasks => [...saved, ...tasks])
    const expected = saved.length * (form.files || []).length
    flash(uploadFailed
      ? `${saved.length} гишүүнд ажил үүслээ. ${uploaded}/${expected} хавсралт хадгалагдсан; үлдсэн файлыг ажлын дэлгэрэнгүйгээс нэмнэ үү.`
      : `${saved.length} гишүүнд тус бүр ажил үүсгэлээ.${expected ? ` ${uploaded} хавсралт хадгаллаа.` : ''}`, uploadFailed)
    return saved
  }
  const create = async f => {
    if (f.assignmentMode === 'multiple') return createBulk(f)
    const isCurrent = currentScope()
    const s = await run(() => jobService.create(f), 'Ажил үүслээ')
    if (!s) return null
    let latest = s
    const assignedUser = assignees.find(x => String(x.id) === String(f.assignedTo))
    let uploadedFiles = 0
    for (const file of f.files || []) {
      if (!isCurrent()) return null
      const updated = await run(() => fileService.uploadToJob(s.id, file), null)
      if (!updated) break
      latest = { ...latest, ...updated }
      uploadedFiles += 1
    }
    if (!isCurrent()) return null
    if (uploadedFiles < (f.files || []).length) flash(`Ажил үүслээ. ${uploadedFiles}/${f.files.length} файл хавсаргасан; үлдсэн файлыг ажлын дэлгэрэнгүйгээс дахин хавсаргана уу.`, true)
    else if (uploadedFiles > 0) flash(`${uploadedFiles} файл хавсаргалаа`)
    const saved = {
      ...latest,
      code: latest.code,
      departmentName: departments.find(x => String(x.id) === String(f.departmentId))?.name || s.departmentName,
      assignedTo: latest.assignedTo,
      assignedToName: latest.assignedToName || assignedUser?.fullName || '',
      due: s.due || f.dueDate || '',
      requestId: s.requestId ?? (f.requestId ? Number(f.requestId) : null),
    }
    jobMutationVersion.current++
    setTasks(ts => [saved, ...ts])
    return saved
  }
  const loadJobExtras = async id => {
    const [files, logs] = await Promise.allSettled([fileService.listForJob(id), jobService.logs(id)])
    const failed = [files.status === 'rejected' && 'Хавсралт', logs.status === 'rejected' && 'Үйлдлийн түүх'].filter(Boolean)
    return {
      files: files.status === 'fulfilled' && Array.isArray(files.value) ? files.value : [],
      logs: logs.status === 'fulfilled' && Array.isArray(logs.value) ? logs.value : [],
      filesError: files.status === 'rejected', logsError: logs.status === 'rejected',
      error: failed.length ? `${failed.join(', ')}: мэдээлэл ачаалсангүй. Дахин оролдоно уу.` : '',
    }
  }
  const downloadFile = file => run(() => fileService.download(file.id, file.originalFileName || file.originalFilename || file.fileName || file.name), 'Файл татаж эхэллээ')
  const previewFile = file => fileService.preview(file.id)
  const actions = {
    send: async f => {
      const isCurrent = currentScope()
      const created = await run(() => requestService.create(f), null)
      if (!created) return false
      let saved = { ...created, files: created.files || [] }
      let uploaded = 0
      for (const file of f.files || []) {
        if (!isCurrent()) return false
        const updated = await run(() => fileService.uploadToRequest(saved.id, file), null)
        if (!updated) break
        saved = updated
        uploaded += 1
      }
      if (!isCurrent()) return false
      setRequests(rs => [saved, ...rs])
      if (uploaded === (f.files || []).length) flash(uploaded ? `Хүсэлт илгээж, ${uploaded} файл хавсаргалаа.` : 'Хүсэлт илгээлээ.')
      else flash(`Хүсэлт үүслээ. ${uploaded}/${f.files.length} файл хавсаргасан; үлдсэн файлыг дахин хавсаргана уу.`, true)
      return true
    },
    comment: async (id, text) => {
      const ok = await run(() => requestService.comment(id, text.trim()), 'Сэтгэгдэл нэмлээ')
      if (ok !== null) { setRequests(rs => rs.map(x => x.id === id ? { ...x, comments: [...x.comments, text.trim()] } : x)); return true }
      return false
    },
    approve: async (request, assignedTo) => {
      if (!enabled('JOBS')) {
        const result = await run(() => requestService.accept(request.id), 'Хүсэлтийг зөвшөөрлөө')
        if (result) setRequests(items => items.map(item => item.id === request.id ? result : item))
        return Boolean(result)
      }
      if (!Number.isSafeInteger(Number(assignedTo)) || Number(assignedTo) < 1) {
        flash('Ажлыг хариуцах ажилтныг сонгоно уу.', true)
        return false
      }
      const requestId = request.id
      const r = await run(() => requestService.accept(requestId, {
        assignedTo: Number(assignedTo), ...(request.dueDate ? { dueDate: request.dueDate } : {}),
        ...(request.jobDescription ? { jobDescription: request.jobDescription } : {}),
      }), 'Хүсэлтийг зөвшөөрч, хариуцсан ажилтанд ажил үүсгэлээ')
      if (r) {
        setRequests(rs => rs.map(x => x.id === requestId ? r : x))
        if (r.linkedJob) {
          jobMutationVersion.current++
          setTasks(items => [r.linkedJob, ...items.filter(item => String(item.id) !== String(r.linkedJob.id))])
        }
      }
      return Boolean(r)
    },
    reject: async id => { const r = await run(() => requestService.reject(id), 'Хүсэлтээс татгалзлаа'); if (r) setRequests(rs => rs.map(x => x.id === id ? r : x)) },
    download: file => run(() => fileService.download(file.id, file.originalFileName || file.originalFilename || file.fileName || file.name), 'Файл татаж эхэллээ'),
    preview: file => fileService.preview(file.id),
    filesForRequest: id => fileService.listForRequest(id),
  }
  const saveDepartment = async (id, body) => {
    const d = await run(() => id ? departmentService.update(id, body) : departmentService.create(body), id ? 'Ангиллын мэдээлэл хадгаллаа' : 'Ангилал нэмлээ')
    if (d) setDepartments(ds => id ? ds.map(x => x.id === id ? { ...x, ...d } : x) : [...ds, d])
    return !!d
  }
  const deleteDepartment = async id => { const ok = await run(() => departmentService.remove(id), 'Ангилал устгалаа'); if (ok !== null) setDepartments(ds => ds.filter(x => x.id !== id)); return ok !== null }
  return { assignees, assignmentDepartments, loadAssignees, assign, tasks, requests, departments, toast, loading, loadError, load, loadJob, refreshJobs, notify: message => flash(message), reset, accept, updateStatus, confirm, cancel, upload, commentJob, create, loadJobExtras, downloadFile, previewFile, actions, saveDepartment, deleteDepartment }
}
