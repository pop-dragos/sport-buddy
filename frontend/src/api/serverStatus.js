// Backend-ul gratuit (Render) adoarme după 15 minute și are nevoie de până la un minut ca să pornească.
// http.js anunță aici când o cerere durează prea mult, iar ServerWakeBanner afișează un mesaj.
export const SERVER_SLOW_MS = 6000
export const SERVER_STATUS = 'sb:server-status'

let slowPending = 0

function publish() {
  window.dispatchEvent(new CustomEvent(SERVER_STATUS, { detail: { waking: slowPending > 0 } }))
}

// Se apelează la începutul fiecărei cereri; funcția întoarsă se apelează când cererea s-a terminat (cu succes sau nu).
export function watchRequest() {
  let slow = false
  const timer = setTimeout(() => {
    slow = true
    slowPending += 1
    publish()
  }, SERVER_SLOW_MS)
  return () => {
    clearTimeout(timer)
    if (slow) {
      slowPending -= 1
      publish()
    }
  }
}
