import { useEffect, useRef, useState } from 'react'
import { Avatar, Icon, userName } from '../ui/index.jsx'
import { BRAND } from '../../utils/constants.js'
import { isPlatformAccount, visibleNavigation } from '../../utils/navigation.js'
import { hasFeature } from '../../utils/workspaceFeatures.js'
import NotificationBell from './NotificationBell.jsx'
import brandIcon from '../../assets/icons/logo.png'
import brandWordmark from '../../assets/icons/logo_text.png'

export default function AppLayout({ me, employment, nav, tab, go, title, toast, onLogout, workspaces = [], activeWorkspaceId = '', children }) {
  const platform = isPlatformAccount(me)
  const menu = visibleNavigation(me, Array.isArray(nav) ? nav : [])
  const workspace = workspaces.find(item => String(item.id) === String(activeWorkspaceId))
  const position = employment?.status === 'loading' ? 'Ачаалж байна…' : employment?.status === 'error' ? 'Мэдээлэл ачаалсангүй' : String((employment ? employment.data?.position : me?.position) || '').trim() || 'Албан тушаал бүртгээгүй'
  const [menuOpen, setMenuOpen] = useState(false)
  const [search, setSearch] = useState('')
  const dialog = useRef(null)
  const searchBox = useRef(null)
  const previousTab = useRef(tab)
  const profile = platform ? 'admin-profile' : 'me'
  const home = platform ? 'admin-home' : 'home'
  const navigate = key => { setSearch(''); setMenuOpen(false); go(key) }
  useEffect(() => { setMenuOpen(false); setSearch('') }, [tab])
  useEffect(() => {
    if (previousTab.current === tab) return
    previousTab.current = tab
    const frame = requestAnimationFrame(() => {
      document.getElementById('main')?.focus({ preventScroll: true })
      window.scrollTo({ top: 0, behavior: 'instant' })
    })
    return () => cancelAnimationFrame(frame)
  }, [tab])
  useEffect(() => {
    if (!menuOpen) return
    const previous = document.activeElement
    const overflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    dialog.current.showModal()
    const desktop = window.matchMedia('(min-width: 1024px)')
    const close = () => { if (desktop.matches) setMenuOpen(false) }
    desktop.addEventListener('change', close)
    return () => {
      desktop.removeEventListener('change', close)
      dialog.current?.close()
      document.body.style.overflow = overflow
      if (previous?.isConnected) previous.focus()
    }
  }, [menuOpen])
  useEffect(() => {
    const close = event => { if (!searchBox.current?.contains(event.target)) setSearch('') }
    document.addEventListener('pointerdown', close)
    return () => document.removeEventListener('pointerdown', close)
  }, [])
  const labels = { home: !platform && !hasFeature(workspace?.moduleCodes, 'REPORTS') ? 'Эхлэл' : 'Хяналтын самбар', tasks: 'Ажлууд', req: 'Хүсэлтүүд' }
  const matches = menu.filter(([key, label]) => `${labels[key] || ''} ${label}`.toLocaleLowerCase().includes(search.trim().toLocaleLowerCase()))
  const links = menu.map(([key, label, icon]) => <button key={key} type="button" aria-current={tab === key ? 'page' : undefined} className={`workspace-link ${tab === key ? 'is-active' : ''}`} onClick={() => navigate(key)}><Icon n={icon} /><span>{labels[key] || label}</span></button>)
  const brand = (
    <button type="button" className="workspace-brand" onClick={() => navigate(menu.some(([key]) => key === home) ? home : menu[0]?.[0])} aria-label="Нүүр хуудас">
      <img className="workspace-brand-icon" src={workspace?.logoUrl || brandIcon} alt="" />
      <span>
        <img className="workspace-brand-wordmark" src={brandWordmark} alt={BRAND.short} />
        {workspace?.name && <small>{workspace.name}</small>}
      </span>
    </button>
  )
  return <div className="workspace-shell">
    <a href="#main" className="skip-link" onClick={event => { event.preventDefault(); document.getElementById('main')?.focus() }}>Үндсэн агуулга руу шилжих</a>
    <aside className="workspace-sidebar">
      {brand}
      <nav aria-label="Хажуугийн цэс" className="workspace-nav">{links}</nav>
      <div className="workspace-sidebar-footer">
        {!platform && hasFeature(workspace?.moduleCodes, 'DEPARTMENTS') && <div className="workspace-department"><span>Харьяа хэлтэс</span><strong>{employment?.status === 'loading' ? 'Ачаалж байна…' : employment?.status === 'error' ? 'Мэдээлэл ачаалсангүй' : employment?.data?.departmentName || 'Хэлтэс оноогоогүй'}</strong>{employment?.status === 'error' && <button type="button" onClick={employment.retry}>Дахин ачаалах</button>}</div>}
        <button type="button" className="workspace-link" onClick={onLogout}><Icon n="logout" /><span>Гарах</span></button>
      </div>
    </aside>
    <div className="workspace-content">
      <header className="workspace-header">
        <button type="button" className="workspace-menu-toggle" aria-label="Бүх цэсийг нээх" aria-haspopup="dialog" aria-expanded={menuOpen} onClick={() => setMenuOpen(true)}><Icon n="menu" /></button>
        <h1>{tab === 'home' ? 'Хяналтын самбар' : title}</h1>
        <div className="workspace-header-actions">
          {!platform && activeWorkspaceId && nav.some(([key]) => key === 'notifications') && <NotificationBell key={activeWorkspaceId} onOpen={() => navigate('notifications')} />}
          <div className="workspace-search" ref={searchBox}>
            <Icon n="search" size="sm" /><input aria-label="Цэс хайх" placeholder="Цэс хайх..." value={search} onChange={event => setSearch(event.target.value)} onKeyDown={event => { if (event.key === 'Escape') setSearch('') }} />
            {search.trim() && <div className="workspace-search-results">{matches.length ? matches.map(([key, label, icon]) => <button key={key} type="button" onClick={() => navigate(key)}><Icon n={icon} size="sm" />{labels[key] || label}</button>) : <p>Тохирох цэс олдсонгүй.</p>}</div>}
          </div>
          <button type="button" className="workspace-profile" onClick={() => navigate(profile)} aria-label="Миний профайл"><Avatar u={me} size="sm" /><span className="workspace-profile-name"><strong>{userName(me)}</strong><small>{position}</small></span><Icon n="chevron" size="sm" /></button>
        </div>
      </header>
      <main id="main" tabIndex={-1} className="workspace-main">
        {children}
      </main>
    </div>
    <dialog ref={dialog} aria-labelledby="workspace-menu-title" className="workspace-mobile-dialog" onCancel={() => setMenuOpen(false)} onClose={() => setMenuOpen(false)} onClick={event => { if (event.target === event.currentTarget) setMenuOpen(false) }}>
      <div className="workspace-mobile-header"><h2 id="workspace-menu-title">Үндсэн цэс</h2><button type="button" className="btn-ghost btn-icon" aria-label="Цэсийг хаах" onClick={() => setMenuOpen(false)}><Icon n="close" /></button></div>
      {brand}<nav aria-label="Бүх хуудас" className="workspace-nav">{links}</nav><button type="button" className="workspace-link" onClick={onLogout}><Icon n="logout" />Гарах</button>
    </dialog>
    {toast && <div role="status" aria-live="polite" className={`workspace-toast ${toast.bad ? 'is-error' : ''}`}><Icon n={toast.bad ? 'alert' : 'check'} size="sm" />{toast.m}</div>}
  </div>
}
