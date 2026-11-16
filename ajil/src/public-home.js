import { isAppRoute } from './utils/routes.js'

function openLegacyAppLink() {
  if (isAppRoute(location.hash)) {
    location.replace(`/app.html${location.search}${location.hash}`)
  }
}

openLegacyAppLink()
window.addEventListener('hashchange', openLegacyAppLink)
