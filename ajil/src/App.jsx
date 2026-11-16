import AppRouter from './routes/AppRouter.jsx'
import { isAllowedDeploymentHost, PRODUCTION_HOST } from './utils/deployment.js'

export default function App() {
  const allowedHost = import.meta.env.VITE_ALLOWED_HOST || PRODUCTION_HOST
  if (!isAllowedDeploymentHost(window.location.hostname, import.meta.env.PROD, allowedHost)) {
    return <main className="grid min-h-dvh place-items-center bg-app p-6"><section role="alert" className="card max-w-lg text-center"><h1 className="text-xl font-semibold text-ink">Хандах боломжгүй</h1><p className="mt-3 break-words text-sm text-slate-600">Энэ хувилбар зөвхөн {allowedHost} серверийн хаягаар ажиллана.</p></section></main>
  }
  return <AppRouter />
}
