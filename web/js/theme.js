/* Thème clair ou sombre : celui du système, ou choisi (gardé dans le navigateur). */
const KEY = 'nutrifood-theme'
const media = matchMedia('(prefers-color-scheme: dark)')
export const theme = () => localStorage.getItem(KEY) || 'auto'
export function applyTheme() {
  const t = theme()
  const dark = t === 'dark' || (t === 'auto' && media.matches)
  document.documentElement.dataset.theme = dark ? 'dark' : 'light'
  document.querySelector('meta[name=theme-color]')?.setAttribute('content', dark ? '#000000' : '#F2F2F7')
}
export function setTheme(t) { if (t === 'auto') localStorage.removeItem(KEY); else localStorage.setItem(KEY, t); applyTheme() }
media.addEventListener?.('change', applyTheme)
