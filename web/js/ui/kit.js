/* Les petites briques visuelles de Nutrifood (ui/Kit.kt) : icônes, cartes, pastilles, anneau, barres, fenêtres. */
import { html, useState, useEffect, useRef } from '../vendor/preact-htm.js'
import { imageUrl, imageFallback, kindLook } from '../core.js'
import { community } from '../community.js'
import { ui } from '../app-state.js'

export { html }

// ---------------------------------------------------------------------------------------------- icônes

const P = {
  search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-4.3-4.3"/>',
  close: '<path d="M18 6 6 18M6 6l12 12"/>',
  back: '<path d="M19 12H5M12 19l-7-7 7-7"/>',
  left: '<path d="m15 18-6-6 6-6"/>',
  right: '<path d="m9 18 6-6-6-6"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  minus: '<path d="M5 12h14"/>',
  heart: '<path d="M19 14c1.5-1.5 3-3.2 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.8 0-3 .5-4.5 2-1.5-1.5-2.7-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4 3 5.5l7 7Z"/>',
  cart: '<circle cx="8" cy="21" r="1"/><circle cx="19" cy="21" r="1"/><path d="M2 2h2l2.7 12.4a2 2 0 0 0 2 1.6h9.7a2 2 0 0 0 2-1.6L22 7H5.1"/>',
  cartplus: '<circle cx="8" cy="21" r="1"/><circle cx="19" cy="21" r="1"/><path d="M2 2h2l2.7 12.4a2 2 0 0 0 2 1.6h9.7a2 2 0 0 0 2-1.6L22 7H5.1"/><path d="M13 9.5h4M15 7.5v4"/>',
  calendar: '<rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/>',
  today: '<rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18M8 15h3v3H8z"/>',
  share: '<path d="M4 12v8a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-8M16 6l-4-4-4 4M12 2v13"/>',
  edit: '<path d="M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4Z"/>',
  trash: '<path d="M3 6h18M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2M10 11v6M14 11v6"/>',
  help: '<circle cx="12" cy="12" r="9"/><path d="M9.6 9.2a2.5 2.5 0 1 1 3.4 2.3c-.6.3-1 .8-1 1.5v.6"/><path d="M12 17.2v.1"/>',
  person: '<circle cx="12" cy="8" r="4"/><path d="M4 21v-1a6 6 0 0 1 6-6h4a6 6 0 0 1 6 6v1"/>',
  book: '<path d="M2 4h6a4 4 0 0 1 4 4v13a3 3 0 0 0-3-3H2zM22 4h-6a4 4 0 0 0-4 4v13a3 3 0 0 1 3-3h7z"/>',
  scan: '<path d="M3 7V5a2 2 0 0 1 2-2h2M17 3h2a2 2 0 0 1 2 2v2M21 17v2a2 2 0 0 1-2 2h-2M7 21H5a2 2 0 0 1-2-2v-2M7 8v8M10.5 8v8M14 8v8M17 8v8"/>',
  more: '<circle cx="5" cy="12" r="1.6" fill="currentColor"/><circle cx="12" cy="12" r="1.6" fill="currentColor"/><circle cx="19" cy="12" r="1.6" fill="currentColor"/>',
  chart: '<path d="M3 3v18h18M8 17v-5M13 17V8M18 17v-8"/>',
  flag: '<path d="M4 22V4M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1"/>',
  bulb: '<path d="M9 18h6M10 22h4M12 2a7 7 0 0 0-4 12.7c.6.5 1 1.3 1 2.3h6c0-1 .4-1.8 1-2.3A7 7 0 0 0 12 2z"/>',
  pantry: '<rect x="5" y="2" width="14" height="20" rx="2"/><path d="M5 10h14M9 5v2M9 13v4"/>',
  timer: '<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2 2M10 2h4"/>',
  camera: '<path d="M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3z"/><circle cx="12" cy="13" r="3"/>',
  image: '<rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="9" cy="9" r="2"/><path d="m21 15-3.1-3.1a2 2 0 0 0-2.8 0L6 21"/>',
  flash: '<path d="M13 2 3 14h9l-1 8 10-12h-9l1-8z"/>',
  refresh: '<path d="M21 12a9 9 0 1 1-3-6.7L21 8M21 3v5h-5"/>',
  ok: '<circle cx="12" cy="12" r="10"/><path d="m8 12 3 3 5-6"/>',
  info: '<circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/>',
  warning: '<path d="M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0zM12 9v4M12 17h.01"/>',
  upload: '<path d="M20 16.6A5 5 0 0 0 18 7h-1.3A8 8 0 1 0 4 15.3"/><path d="M12 12v9M8 16l4-4 4 4"/>',
  users: '<circle cx="9" cy="7" r="4"/><path d="M3 21v-2a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4v2M16 3.1a4 4 0 0 1 0 7.8M21 21v-2a4 4 0 0 0-3-3.9"/>',
  download: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4M7 10l5 5 5-5M12 15V3"/>',
  file: '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6M8 13h8M8 17h5"/>',
  store: '<path d="M3 9 4.5 4h15L21 9M3 9h18a3 3 0 0 1-6 0 3 3 0 0 1-6 0 3 3 0 0 1-6 0M5 12v9h14v-9M10 21v-5h4v5"/>',
  locate: '<circle cx="12" cy="12" r="7"/><circle cx="12" cy="12" r="2.5"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3"/>',
  link: '<path d="M10 13a5 5 0 0 0 7.5.5l3-3a5 5 0 0 0-7-7l-1.7 1.7M14 11a5 5 0 0 0-7.5-.5l-3 3a5 5 0 0 0 7 7l1.7-1.7"/>',
  home: '<path d="M3 10.5 12 3l9 7.5V21H3z"/>',
  logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9"/>',
  lock: '<rect x="4" y="11" width="16" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>',
  print: '<path d="M6 9V2h12v7M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2"/><rect x="6" y="14" width="12" height="8"/>',
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/>',
}

export function Icon({ n, size = 24, fill = false, style = '' }) {
  return html`<svg width=${size} height=${size} viewBox="0 0 24 24" fill=${fill ? 'currentColor' : 'none'} stroke="currentColor" stroke-width="2"
    stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" style=${style} dangerouslySetInnerHTML=${{ __html: P[n] || '' }}></svg>`
}

/** La pomme de l'icône de l'appli. */
export function Logo({ size = 36 }) {
  return html`<svg width=${size} height=${size} viewBox="0 0 108 108" aria-hidden="true"><rect width="108" height="108" rx="26" fill="#2E9E5B"/>
    <path fill="#fff" d="M54,42 C47,36 34,37 32,50 C30,63 39,78 47,78 C50,78 51,76 54,76 C57,76 58,78 61,78 C69,78 78,63 76,50 C74,37 61,36 54,42 Z"/>
    <path fill="#fff" d="M55,41 C55,36 57,32 60,30 L62,32 C59,34 58,37 58,41 Z"/><path fill="#B8F0C9" d="M60,36 C62,29 69,27 73,29 C71,35 65,38 60,36 Z"/></svg>`
}

export function IconBtn({ n, label, onClick, cls = '', disabled = false, fill = false, size = 24 }) {
  return html`<button class=${'icon-btn ' + cls} onClick=${onClick} aria-label=${label} title=${label} disabled=${disabled}><${Icon} n=${n} fill=${fill} size=${size} /></button>`
}

// ---------------------------------------------------------------------------------------------- couleurs

export const C = {
  primary: 'var(--primary)', secondary: 'var(--secondary)', tertiary: 'var(--tertiary)', error: 'var(--error)',
  proteins: 'var(--proteins)', carbs: 'var(--carbs)', fat: 'var(--fat)', fiber: 'var(--fiber)', violet: 'var(--violet)', teal: 'var(--teal)',
  berry: 'var(--tertiary)', variant: 'var(--on-variant)',
}
/** Teinte transparente d'une couleur (pastilles, étiquettes). */
export const tint = (c, a = 16) => `color-mix(in srgb, ${c} ${a}%, transparent)`

// ---------------------------------------------------------------------------------------------- briques

export function Badge({ n, color, size = 42 }) {
  return html`<div class="badge" style=${`width:${size}px;height:${size}px;background:${tint(color)};color:${color}`}><${Icon} n=${n} size=${Math.round(size * 0.52)} /></div>`
}
export function EmojiBadge({ emoji, color, size = 42 }) {
  return html`<div class="badge" style=${`width:${size}px;height:${size}px;background:${tint(color)};font-size:${size * 0.45}px`}>${emoji}</div>`
}

/** Titre d'un onglet ; à droite, ses boutons puis, partout au même endroit, le bouton du compte. */
export function ScreenTitle({ title, children }) {
  return html`<div class="screen-title"><h1>${title}</h1><div class="head-actions">${children}<${IconBtn} n="help" cls="help-btn" label="Aide : comment ça marche" onClick=${() => ui.push({ name: 'help' })} /><${AccountButton} /></div></div>`
}

/** Bouton écrit en toutes lettres (icône + mot), plus clair qu'une icône seule. */
export function HeadBtn({ n, label, onClick }) {
  return html`<button class="head-btn" onClick=${onClick}><${Icon} n=${n} size=${20} /><span>${label}</span></button>`
}

/** « Se connecter » ou « Mon compte » : toujours en haut à droite des onglets. */
export function AccountButton() {
  if (!community.available) return null
  const a = community.account
  return html`<button class=${'head-btn account-btn' + (a ? ' on' : '')} onClick=${() => ui.push({ name: 'account' })} title=${a ? 'Mon compte (' + a.pseudo + ')' : 'Se connecter ou créer un compte (facultatif)'}>
    <${Icon} n="person" size=${20} /><span>${a ? 'Mon compte' : 'Se connecter'}</span></button>`
}

export function TopBar({ title, onBack, children }) {
  return html`<div class="topbar"><${IconBtn} n="back" label="Retour" onClick=${onBack} /><h2>${title}</h2>${children}</div>`
}

export function MenuRow({ n, color, title, subtitle, onClick }) {
  return html`<div class="menu-row" onClick=${onClick} role="button" tabindex="0" onKeyDown=${e => e.key === 'Enter' && onClick()}>
    <${Badge} n=${n} color=${color} />
    <div class="grow"><div class="t">${title}</div>${subtitle && html`<div class="s clamp2">${subtitle}</div>`}</div>
    <span class="muted"><${Icon} n="right" /></span>
  </div>`
}

export function Tag({ text, color = C.primary }) {
  return html`<span class="tag" style=${`color:${color};background:${tint(color, 14)}`}>${text}</span>`
}

export function Bar({ progress, color, height = 8, style = '' }) {
  const p = Math.max(0, Math.min(1, progress || 0))
  return html`<div class="bar" style=${`height:${height}px;background:${tint(color, 18)};${style}`}><div style=${`width:${p * 100}%;background:${color}`}></div></div>`
}

export function Ring({ progress, color, size = 132, stroke = 12, children }) {
  const r = (size - stroke) / 2; const c = 2 * Math.PI * r
  const p = Math.max(0, Math.min(1, progress || 0))
  return html`<div class="ring" style=${`width:${size}px;height:${size}px`}>
    <svg width=${size} height=${size}><circle cx=${size / 2} cy=${size / 2} r=${r} fill="none" stroke="var(--c-highest)" stroke-width=${stroke} />
      ${p > 0 && html`<circle cx=${size / 2} cy=${size / 2} r=${r} fill="none" stroke=${color} stroke-width=${stroke} stroke-linecap="round"
        stroke-dasharray=${`${c * p} ${c}`} />`}</svg>
    <div class="in">${children}</div></div>`
}

export function Segmented({ options, value, onChange, style = '' }) {
  return html`<div class="segmented" role="tablist" style=${style}>${options.map(([v, label]) =>
    html`<button class=${v === value ? 'on' : ''} role="tab" aria-selected=${v === value} onClick=${() => onChange(v)}>${label}</button>`)}</div>`
}

export function Chip({ on, onClick, children, icon }) {
  return html`<button class=${'chip' + (on ? ' on' : '')} onClick=${onClick} aria-pressed=${on}>${icon && html`<${Icon} n=${icon} size=${16} fill=${icon === 'heart' && on} />`}${children}</button>`
}

export function Spinner({ size = 28 }) { return html`<div class="spinner" style=${`width:${size}px;height:${size}px`}></div>` }

export function Hint({ children }) { return html`<p class="hint">${children}</p>` }

export function Switch({ checked, onChange, title, subtitle }) {
  return html`<label class="switch"><div class="grow"><div>${title}</div>${subtitle && html`<div class="xsmall muted">${subtitle}</div>`}</div>
    <input type="checkbox" checked=${checked} onChange=${e => onChange(e.target.checked)} /></label>`
}

export function Radio({ checked, onChange, children, name }) {
  return html`<label class="radio"><input type="radio" name=${name} checked=${checked} onChange=${onChange} /><div>${children}</div></label>`
}

const NS_COLORS = { a: '#038141', b: '#85BB2F', c: '#FECB02', d: '#EE8100', e: '#E63E11' }
export function NutriScore({ grade, size = 34 }) {
  if (!grade) return null
  return html`<div class="ns" style=${`width:${size}px;height:${size}px;background:${NS_COLORS[grade] || 'gray'};font-size:${size / 2}px`}>${grade.toUpperCase()}</div>`
}

export function TipRow({ tip }) {
  const col = tip.level === 'GOOD' ? C.primary : tip.level === 'WARN' ? C.carbs : C.error
  return html`<div class="tip" style=${`background:${tint(col, 12)}`}><span style=${`color:${col};display:flex`}><${Icon} n=${tip.level === 'GOOD' ? 'ok' : tip.level === 'WARN' ? 'info' : 'warning'} size=${22} /></span>
    <span style=${tip.level === 'BAD' ? 'font-weight:600' : ''}>${tip.text}</span></div>`
}

/** Lien vers un autre site, présenté comme un bouton (l'icône montre qu'il s'ouvre à part). */
export function LinkBtn({ href, children, n = 'link' }) {
  return html`<a class="btn text wrap" href=${href} target="_blank" rel="noopener"><${Icon} n=${n} size=${18} />${children}</a>`
}

/** Photo d'une recette, ou son émoji sur la couleur de son type. */
export function RecipeThumb({ r, size = 56, width = 200 }) {
  const [bg, emoji] = kindLook(r.kinds[0])
  const url = imageUrl(r, width)
  return html`<div class="thumb" style=${`width:${size}px;height:${size}px;background:${tint(bg, 45)}`}>
    <span class="emo" style=${`font-size:${size / 2.4}px`}>${emoji}</span>
    <${Img} src=${url} /></div>`
}

export function Img({ src, cls = '', alt = '' }) {
  const [tried, setTried] = useState(0)   // 0 : adresse directe, 1 : deuxième essai, 2 : pas de photo
  useEffect(() => setTried(0), [src])
  const url = tried === 0 ? src : tried === 1 ? imageFallback(src) : null
  if (!url) return null
  return html`<img class=${cls} src=${url} alt=${alt} loading="lazy" decoding="async" onError=${() => setTried(tried + 1)} />`
}

// ---------------------------------------------------------------------------------------------- fenêtres

export function Dialog({ title, onClose, children, actions, wide = false }) {
  const ref = useRef()
  useEffect(() => {
    const k = e => { if (e.key === 'Escape') onClose() }
    document.addEventListener('keydown', k)
    const prev = document.activeElement
    ref.current?.querySelector('input:not([type=radio]):not([type=checkbox]),textarea')?.focus?.({ preventScroll: true })
    return () => { document.removeEventListener('keydown', k); prev?.focus?.({ preventScroll: true }) }
  }, [])
  return html`<div class="scrim" onClick=${e => e.target === e.currentTarget && onClose()}>
    <div class="dialog" role="dialog" aria-modal="true" aria-label=${title} ref=${ref} style=${wide ? 'max-width:720px' : ''}>
      ${title && html`<h3>${title}</h3>`}
      <div class="content">${children}</div>
      ${actions && html`<div class="actions">${actions}</div>`}
    </div></div>`
}

/** Liste qui s'allonge au défilement (des milliers de recettes sans tout dessiner d'un coup). */
export function Lazy({ items, render, step = 60, cls = '', resetKey }) {
  const [n, setN] = useState(step)
  const end = useRef()
  useEffect(() => setN(step), [resetKey])
  useEffect(() => {
    if (!end.current) return
    const io = new IntersectionObserver(es => { if (es.some(e => e.isIntersecting)) setN(x => x + step) }, { rootMargin: '800px' })
    io.observe(end.current)
    return () => io.disconnect()
  }, [items, n])
  return html`<div class=${cls}>${items.slice(0, n).map(render)}</div>${n < items.length && html`<div ref=${end} style="height:1px"></div>`}`
}

/** Champ numérique : la valeur tapée est gardée telle quelle (« 72, » en cours de saisie). */
export function NumberField({ label, value, onChange, decimal = false, style = '' }) {
  const [t, setT] = useState(value ?? '')
  useEffect(() => { if (Number(String(t).replace(',', '.')) !== Number(value) || value == null) setT(value ?? '') }, [value])
  return html`<label class="field" style=${style}><span class="lab">${label}</span>
    <input inputmode=${decimal ? 'decimal' : 'numeric'} value=${t} onInput=${e => {
      const v = e.target.value.split('').filter(ch => /\d/.test(ch) || (decimal && (ch === ',' || ch === '.'))).join('').slice(0, 6)
      setT(v); e.target.value = v
      const x = Number(v.replace(',', '.')); onChange(v === '' || Number.isNaN(x) ? null : x)
    }} /></label>`
}
