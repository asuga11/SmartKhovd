import Icon from './Icon.jsx'

export default function Stat({ label, value, sub, tone = 'blue', icon = 'tasks', trend, loading = false, onClick, className = '' }) {
  const color = ({ green: 'teal', red: 'amber', slate: 'blue', violet: 'blue' })[tone] || tone
  const Wrapper = onClick ? 'button' : 'section'
  if (loading) return <div role="status" aria-label={`${label} ачаалж байна`} className={`dashboard-metric ${className}`}><span className="skeleton h-10 w-9" /><span className="skeleton h-4 w-24" /><span className="skeleton h-9 w-16" /></div>
  return <Wrapper type={onClick ? 'button' : undefined} onClick={onClick} aria-label={`${label}: ${value}`} className={`dashboard-metric ${color} ${className}`}>
    <span className="metric-icon"><Icon n={icon} /></span><span className="metric-label">{label}</span><strong>{value}</strong><span className="metric-sub">{sub}{trend && <span className="ml-2">{trend.dir === 'up' ? '↑' : '↓'} {trend.value}</span>}</span>
  </Wrapper>
}
