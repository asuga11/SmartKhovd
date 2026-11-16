import { useEffect, useRef, useState } from 'react'
import useAsyncAction from '../../hooks/useAsyncAction.js'

const fileName = file => file?.originalFileName || file?.originalFilename || file?.fileName || file?.name || 'Хавсаргасан файл'
const imageFile = file => {
  const mime = file?.type || file?.mimeType || file?.contentType || file?.mediaType || ''
  return /^image\//i.test(mime) || /\.(png|jpe?g|gif|webp|bmp|svg|avif)$/i.test(fileName(file))
}

export default function AttachmentPreview({ file, index = 0, onPreview, onDownload }) {
  const downloadAction = useAsyncAction()
  const [src, setSrc] = useState('')
  const [failed, setFailed] = useState(false)
  const previewRef = useRef(onPreview)
  previewRef.current = onPreview
  const name = fileName(file)
  const isImage = imageFile(file)

  useEffect(() => {
    if (!isImage) return undefined
    let active = true
    let objectUrl = ''
    setSrc('')
    setFailed(false)

    const load = async () => {
      try {
        let url = ''
        if (typeof Blob !== 'undefined' && file instanceof Blob) {
          url = URL.createObjectURL(file)
          objectUrl = url
        } else if (file?.id && previewRef.current) {
          url = await previewRef.current(file)
          objectUrl = url || ''
        } else {
          url = file?.previewUrl || file?.url || file?.fileUrl || ''
        }
        if (!active && objectUrl?.startsWith('blob:')) { URL.revokeObjectURL(objectUrl); objectUrl = '' }
        if (active && url) setSrc(url)
        else if (active) setFailed(true)
      } catch {
        if (active) setFailed(true)
      }
    }

    load()
    return () => {
      active = false
      if (objectUrl?.startsWith('blob:')) URL.revokeObjectURL(objectUrl)
    }
  }, [file, isImage])

  const download = onDownload && file?.id
    ? <span className="shrink-0"><button type="button" disabled={downloadAction.busy} aria-busy={downloadAction.busy} onClick={() => downloadAction.run(() => onDownload(file))} className="min-h-11 rounded-lg px-2.5 py-1.5 text-xs font-semibold text-brand hover:bg-blue-50">{downloadAction.busy ? 'Татаж байна…' : 'Татах'}</button>{downloadAction.error && <span role="alert" className="block max-w-40 text-xs text-danger">{downloadAction.error}</span>}</span>
    : null

  if (isImage) return <article className="overflow-hidden rounded-xl border border-divider bg-white">
    {src ? <a href={src} target="_blank" rel="noreferrer" aria-label={`${name} зургийг томоор нээх`} className="block bg-slate-100 p-2">
      <img src={src} alt={name} loading="lazy" className="mx-auto max-h-80 w-full rounded-lg object-contain" onError={() => { setFailed(true); setSrc('') }} />
    </a> : <div className="grid min-h-28 place-items-center bg-slate-50 px-4 text-center text-xs text-slate-500">{failed ? 'Зургийг харуулах боломжгүй байна.' : 'Зургийг ачаалж байна…'}</div>}
    <div className="flex items-center justify-between gap-2 px-3 py-2"><span className="min-w-0 truncate text-xs font-medium text-slate-700" title={name}>{name || `Зураг ${index + 1}`}</span>{download}</div>
  </article>

  return <div className="flex min-w-0 items-center gap-3 rounded-xl border border-divider bg-white px-3 py-2.5">
    <span aria-hidden className="grid h-9 w-9 shrink-0 place-items-center rounded-lg bg-slate-100 text-slate-500">📄</span>
    <span className="min-w-0 flex-1 truncate text-sm font-medium text-slate-700" title={name}>{name || `Файл ${index + 1}`}</span>{download}
  </div>
}
