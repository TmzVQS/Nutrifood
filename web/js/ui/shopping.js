/* Courses : la liste, et « Où faire mes courses ? » (magasins proches et disponibilité habituelle des articles). */
import { html, useState, useEffect, useMemo } from '../vendor/preact-htm.js'
import { Icon, IconBtn, C, Badge, EmojiBadge, Bar, Dialog, ScreenTitle, TopBar, Spinner, HeadBtn } from './kit.js'
import { ui } from '../app-state.js'
import { store } from '../store.js'
import { Chains, itemNameOf, distanceKm, fr1 } from '../core.js'

export function ShoppingScreen() {
  const items = store.shopping()
  const [text, setText] = useState('')
  const [clearing, setClearing] = useState(false)
  const todo = items.filter(i => !i.checked); const done = items.filter(i => i.checked)
  const add = () => { if (text.trim()) { store.addShopping([text.trim()], null); setText('') } }
  const share = async () => {
    const t = 'Liste de courses :\n' + todo.map(i => '• ' + i.text).join('\n')
    try { if (navigator.share) await navigator.share({ text: t }); else { await navigator.clipboard.writeText(t); ui.say('Liste copiée') } } catch { /* annulé */ }
  }
  const groups = new Map()
  for (const i of todo) { const k = i.recipe ?? null; if (!groups.has(k)) groups.set(k, []); groups.get(k).push(i) }
  const ordered = [...groups].sort((a, b) => (a[0] == null) - (b[0] == null))
  return html`<div class="page">
    <${ScreenTitle} title="Courses">${items.length > 0 && html`<${HeadBtn} n="share" label="Partager" onClick=${share} />`}</${ScreenTitle}>
    <div class="col pad">
      <div class="row">
        <div class="search grow"><span class="primary" style="display:flex"><${Icon} n="cartplus" /></span>
          <input value=${text} placeholder="Ajouter un article" aria-label="Ajouter un article" enterkeyhint="done" onInput=${e => setText(e.target.value)} onKeyDown=${e => e.key === 'Enter' && add()} /></div>
        <button class="icon-btn filled" style="width:52px;height:52px" aria-label="Ajouter" onClick=${add}><${Icon} n="plus" /></button>
      </div>
      ${!items.length ? html`<div class="card low"><div class="row"><${EmojiBadge} emoji="🛒" color=${C.primary} />
          <span class="small muted">Ta liste est vide. Ajoute un article ci-dessus, ou les ingrédients d'une recette (« Ajouter aux courses »), ou ceux de toute ta semaine.</span></div>
          <button class="btn tonal block" style="margin-top:12px" onClick=${() => ui.push({ name: 'week' })}><${Icon} n="calendar" size=${18} />Prévoir ma semaine</button></div>`
        : html`<div class="card">
          <div class="row"><span class="grow" style="font-size:16px;font-weight:600">${todo.length ? `${todo.length} article${todo.length > 1 ? 's' : ''} à acheter` : 'Tout est dans le panier !'}</span>
            ${done.length > 0 && html`<span class="small primary">${done.length} dans le panier</span>`}</div>
          <${Bar} progress=${done.length / items.length} color=${C.primary} style="margin-top:8px" />
          ${todo.length > 0 && html`<div class="row secondary-c click" style="margin-top:12px;border-radius:14px;padding:10px" onClick=${() => ui.push({ name: 'stores' })}>
            <${Badge} n="store" color=${C.secondary} size=${36} />
            <div class="grow"><div class="bold">Où faire mes courses ?</div><div class="xsmall">Les magasins près de chez toi qui ont tout, d'habitude</div></div><${Icon} n="right" /></div>`}
        </div>`}
      ${ordered.map(([recipe, list]) => html`<div class="card" style="padding:6px">
        <div class="row" style="padding:8px 10px 2px"><span>${recipe ? '🍲' : '📝'}</span>
          <span class="bold small" style=${`color:${recipe ? C.tertiary : C.primary}`}>${recipe || 'Mes articles'}</span></div>
        ${list.map(i => html`<${ShopRow} key=${i.id} i=${i} />`)}</div>`)}
      ${done.length > 0 && html`<div class="card low" style="padding:6px"><div class="bold small muted" style="padding:8px 10px 0">Dans le panier</div>
        ${done.map(i => html`<${ShopRow} key=${i.id} i=${i} />`)}</div>`}
      ${items.length > 0 && html`<div class="row" style="gap:8px">
        <button class="btn tonal grow" disabled=${!done.length} onClick=${() => store.clearChecked()}>Retirer les cochés</button>
        <button class="btn danger grow" onClick=${() => setClearing(true)}><${Icon} n="trash" size=${18} />Tout vider</button></div>`}
    </div>
    ${clearing && html`<${Dialog} title="Vider la liste ?" onClose=${() => setClearing(false)} actions=${html`<button class="btn text" onClick=${() => setClearing(false)}>Annuler</button>
      <button class="btn text" style="color:var(--error)" onClick=${() => { store.clearShopping(); setClearing(false) }}>Vider</button>`}><p>Tous les articles seront retirés.</p></${Dialog}>`}
  </div>`
}

function ShopRow({ i }) {
  return html`<div class=${'shop-row' + (i.checked ? ' done' : '')}>
    <label class="grow row"><input type="checkbox" class="check round" checked=${!!i.checked} onChange=${() => store.toggleShopping(i.id)} /><span class="txt">${i.text}</span></label>
    <${IconBtn} n="close" cls="muted" label="Retirer" onClick=${() => store.deleteShopping(i.id)} /></div>`
}

// ---------------------------------------------------------------------------------------------- magasins

const OVERPASS = ['https://overpass-api.de/api/interpreter', 'https://maps.mail.ru/osm/tools/overpass/api/interpreter', 'https://overpass.private.coffee/api/interpreter']
const round2 = x => Math.round(x * 100) / 100
const shops = () => store.shops

async function overpass(q) {
  let last = null
  for (const s of OVERPASS) {
    try {
      const r = await fetch(s + '?data=' + encodeURIComponent(q))
      const body = await r.text()
      if (r.ok && !body.trimStart().startsWith('<')) return body
      last = new Error('HTTP ' + r.status)
    } catch (e) { last = e }
  }
  throw last || new Error('OpenStreetMap injoignable')
}

async function nearby() {
  const s = shops(); if (!s.place) return []
  if (s.list) return s.list
  const [lat, lon] = s.place
  const around = `around:5000,${lat},${lon}`
  const text = await overpass(`[out:csv(::lat,::lon,brand,name;false;"|")][timeout:40];(nwr["shop"="supermarket"](${around});nwr["shop"="convenience"]["brand"](${around}););out center;`)
  const out = []
  for (const line of text.split('\n')) {
    const f = line.split('|'); if (f.length < 4) continue
    const la = Number(f[0]); const lo = Number(f[1]); if (!f[0] || !f[1] || Number.isNaN(la) || Number.isNaN(lo)) continue
    const chain = Chains.of(f[2] || null) || Chains.of(f[3]); if (!chain) continue
    out.push({ c: chain, n: f[3] || Chains.byId(chain)?.label || chain, km: distanceKm(lat, lon, la, lo) })
  }
  out.sort((a, b) => a.km - b.km)
  store.shops = { ...store.shops, list: out }; store.changed('shops')
  return out
}

const seen = () => (store.shops.seen ||= {})
let lastSearch = 0
let fetching = null
/** Cherche sur Open Food Facts chez quelles enseignes les articles inconnus (ou vieux d'un mois) sont vus (10 recherches par minute au plus). */
function fetchItems(items, progress) {
  if (fetching) return fetching
  fetching = (async () => {
    const month = 30 * 86400000
    const todo = [...new Set(items.map(i => itemNameOf(i).toLowerCase()))].filter(k => { const s = seen()[k]; return !s || Date.now() - s.t > month })
    for (let i = 0; i < todo.length; i++) {
      progress(i, todo.length)
      const wait = lastSearch + 6500 - Date.now()
      if (wait > 0) await new Promise(r => setTimeout(r, wait))
      lastSearch = Date.now()
      try {
        const url = 'https://fr.openfoodfacts.org/cgi/search.pl?search_simple=1&json=1&page_size=50&fields=stores_tags&search_terms=' + encodeURIComponent(todo[i]) +
          '&tagtype_0=countries&tag_contains_0=contains&tag_0=france'
        const ps = (await (await fetch(url)).json()).products || []
        const count = {}
        for (const p of ps) for (const c of new Set((p.stores_tags || []).map(t => Chains.of(t.replace(/-/g, ' '))).filter(Boolean))) count[c] = (count[c] || 0) + 1
        seen()[todo[i]] = { c: count, p: ps.length, t: Date.now() }
        store.changed('shops')
      } catch { /* on réessaiera plus tard */ }
    }
    progress(todo.length, todo.length)
  })().finally(() => { fetching = null })
  return fetching
}

export function StoresScreen() {
  const items = store.shopping().filter(i => !i.checked).map(i => i.text)
  const [list, setList] = useState(null)
  const [problem, setProblem] = useState(null)
  const [locating, setLocating] = useState(false)
  const [askCity, setAskCity] = useState(false)
  const [progress, setProgress] = useState(null)
  const [retry, setRetry] = useState(0)
  const place = store.shops.place
  useEffect(() => {
    if (!place) return
    setProblem(null)
    nearby().then(setList, () => setProblem("Les magasins proches n'ont pas pu être chargés : OpenStreetMap est peut-être saturé, ou pas de réseau."))
  }, [place?.[0], place?.[1], retry])
  useEffect(() => { fetchItems(items, (d, t) => setProgress(d < t ? [d, t] : null)) }, [items.join('\n')])

  const setPlace = (lat, lon, name) => { store.shops = { ...store.shops, place: [round2(lat), round2(lon), name], list: null }; store.changed('shops'); setList(null) }
  const locate = () => {
    if (!navigator.geolocation) { setProblem('Position indisponible : tape plutôt ta ville.'); return }
    setLocating(true); setProblem(null)
    navigator.geolocation.getCurrentPosition(p => { setLocating(false); setPlace(p.coords.latitude, p.coords.longitude, 'ma position') },
      () => { setLocating(false); setProblem('Sans la permission, tape plutôt ta ville ou ton code postal.') }, { enableHighAccuracy: false, timeout: 15000, maximumAge: 600000 })
  }
  const geocode = async q => {
    setAskCity(false)
    try {
      const a = await (await fetch('https://nominatim.openstreetmap.org/search?format=json&limit=1&countrycodes=fr&q=' + encodeURIComponent(q))).json()
      if (!a[0]) throw new Error()
      setPlace(Number(a[0].lat), Number(a[0].lon), a[0].display_name.split(',').slice(0, 2).join(',').trim())
    } catch { setProblem(`« ${q} » introuvable. Essaie un code postal.`) }
  }

  const known = Object.fromEntries(items.map(i => [i, seen()[itemNameOf(i).toLowerCase()] || null]))
  const withInfo = items.filter(i => known[i] && Object.keys(known[i].c).length)
  const byChain = useMemo(() => {
    if (!list) return []
    const best = new Map(); for (const s of list) if (!best.has(s.c) || best.get(s.c).km > s.km) best.set(s.c, s)
    return [...best.values()].map(s => [s, withInfo.filter(i => known[i].c[s.c]).length]).sort((a, b) => b[1] - a[1] || a[0].km - b[0].km)
  }, [list, progress, withInfo.length])
  const noInfo = items.filter(i => known[i] && !Object.keys(known[i].c).length)

  return html`<div class="page">
    <${TopBar} title="Où faire mes courses ?" onBack=${() => ui.back()} />
    <div class="col pad">
      <p class="small muted" style="margin:0">Pour chaque magasin près de chez toi : combien d'articles de ta liste on y trouve d'habitude. D'après les produits signalés sur Open Food Facts, sans garantie de stock.</p>
      <div class="card">
        ${!place ? html`<div style="font-size:16px;font-weight:600">Où es-tu ?</div>
          <div class="small muted">Ta position approximative (à 1 km près) est envoyée à OpenStreetMap pour trouver les magasins, et gardée sur cet appareil.</div>`
          : html`<div style="font-size:15px;font-weight:500">Autour de : ${place[2]}</div>`}
        <div class="row wrap" style="margin-top:10px;gap:8px">
          <button class="btn" disabled=${locating} onClick=${locate}>${locating ? html`<${Spinner} size=${18} />` : html`<${Icon} n="locate" size=${18} />`}Ma position</button>
          <button class="btn outline" onClick=${() => setAskCity(true)}>Taper une ville</button>
        </div>
        ${problem && html`<p class="err small">${problem}</p>`}
        ${problem && place && html`<button class="btn text" onClick=${() => { setProblem(null); setList(null); setRetry(retry + 1) }}>Réessayer</button>`}
      </div>
      ${!items.length && html`<p class="muted">Ta liste de courses est vide.</p>`}
      ${progress && html`<div class="small muted">Recherche des articles chez les enseignes : ${progress[0]} / ${progress[1]} (environ ${Math.ceil((progress[1] - progress[0]) * 7 / 60)} min)</div>
        <div class="progress"><div style=${`width:${100 * progress[0] / progress[1]}%`}></div></div>`}
      ${place && !list && !problem && html`<div class="row"><${Spinner} size=${18} /><span>Recherche des magasins proches…</span></div>`}
      ${list && items.length > 0 && html`
        ${!byChain.length && html`<p class="muted">Aucun supermarché connu à moins de 5 km.</p>`}
        <div class="grid2">${byChain.map(([s, n]) => html`<${ChainCard} key=${s.c} shop=${s} n=${n} withInfo=${withInfo} items=${items} known=${known} />`)}</div>
        ${noInfo.length > 0 && html`<p class="small muted">Pas d'information pour : ${noInfo.map(itemNameOf).join(', ')} (produits peu signalés, ou vendus partout en vrac).</p>`}`}
    </div>
    ${askCity && html`<${CityDialog} onClose=${() => setAskCity(false)} onOk=${geocode} />`}
  </div>`
}

function ChainCard({ shop, n, withInfo, items, known }) {
  const [open, setOpen] = useState(false)
  const chain = Chains.byId(shop.c)
  const missing = withInfo.filter(i => !known[i]?.c[shop.c])
  const link = i => html`<a class="link-row" href=${Chains.searchUrl(shop.c, itemNameOf(i))} target="_blank" rel="noopener"><${Icon} n="link" size=${16} />${itemNameOf(i)}</a>`
  return html`<div class="card click" onClick=${e => { if (!e.target.closest('a')) setOpen(!open) }}>
    <div class="row"><span class="grow" style="font-size:17px;font-weight:600">${shop.n}</span><span class="small muted">${fr1(shop.km)} km</span></div>
    ${!withInfo.length ? html`<div class="small muted">Recherche en cours…</div>`
      : html`<div style="margin-top:2px">D'habitude : ${n} article${n > 1 ? 's' : ''} sur ${withInfo.length}</div><${Bar} progress=${n / withInfo.length} color=${C.primary} style="margin-top:6px" />`}
    ${open ? html`
      ${missing.length > 0 && html`<div class="small muted" style="margin-top:8px">Pas vus chez ${chain?.label ?? shop.n} : chercher sur leur site</div>${missing.map(link)}`}
      <div class="small muted" style="margin-top:8px">Vérifier un prix sur leur site</div>${items.filter(i => !missing.includes(i)).slice(0, 30).map(link)}`
      : missing.length > 0 && html`<div class="small muted" style="margin-top:6px">Pas vus chez eux : ${missing.length}</div>`}
    <button class="btn text" style="margin-top:10px" onClick=${e => { e.stopPropagation(); setOpen(!open) }}>${open ? 'Masquer le détail' : 'Voir le détail et les prix'}</button>
  </div>`
}

function CityDialog({ onClose, onOk }) {
  const [t, setT] = useState('')
  return html`<${Dialog} title="Ta ville" onClose=${onClose} actions=${html`<button class="btn text" onClick=${onClose}>Annuler</button><button class="btn text" disabled=${!t.trim()} onClick=${() => onOk(t.trim())}>OK</button>`}>
    <label class="field"><input placeholder="Ville ou code postal" value=${t} onInput=${e => setT(e.target.value)} onKeyDown=${e => e.key === 'Enter' && t.trim() && onOk(t.trim())} /></label></${Dialog}>`
}
