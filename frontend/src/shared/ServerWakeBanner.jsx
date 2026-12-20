import { useEffect, useState } from 'react'
import { SERVER_STATUS } from '../api/serverStatus'
import { useT } from './i18n/useI18n'

// Apare când o cerere către server durează peste câteva secunde (serverul gratuit pornește după somn).
export default function ServerWakeBanner() {
  const t = useT()
  const [waking, setWaking] = useState(false)

  useEffect(() => {
    const onStatus = (e) => setWaking(e.detail.waking)
    window.addEventListener(SERVER_STATUS, onStatus)
    return () => window.removeEventListener(SERVER_STATUS, onStatus)
  }, [])

  if (!waking) return null
  return (
    <div className="server-wake" role="status">
      {t('Serverul se pornește. Prima încărcare poate dura până la un minut.')}
    </div>
  )
}
