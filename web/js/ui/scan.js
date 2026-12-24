/* Scanner : code-barres par la caméra (ou tapé), fiche Open Food Facts, produits mieux notés. */
import { html, useState, useEffect, useRef } from '../vendor/preact-htm.js'
import { Icon, IconBtn, C, Hint, Dialog, NutriScore, TipRow, Spinner, Radio, ScreenTitle, TopBar, Img, LinkBtn } from './kit.js'
import { ui } from '../app-state.js'
import { QuickGrams } from './journal.js'
import { store } from '../store.js'
import { productFromOff, Levels, Advice, GOAL, MEALS, mealNow, D, fr1 } from '../core.js'

// ---------------------------------------------------------------------------------------------- Open Food Facts

const FIELDS = 'product_name,product_name_fr,generic_name,generic_name_fr,brands,quantity,image_front_url,image_url,nutriscore_grade,' +
  'nova_group,nutriments,ingredients_text,ingredients_text_fr,allergens_tags,additives_tags,categories_tags,serving_quantity,traces_tags,ecoscore_grade,environmental_score_grade,ingredients_analysis_tags'

async function getJson(url) {
  let r
  try { r = await fetch(url, { headers: { Accept: 'application/json' } }) } catch { throw new Error('pas de connexion à Internet') }
  if (r.status === 404) return { status: 0 }
  if (!r.ok) throw new Error(`Open Food Facts ne répond pas (${r.status}).`)
  return r.json()
}

const OFF = {
  async product(barcode) { return productFromOff(barcode, await getJson(`https://world.openfoodfacts.org/api/v2/product/${barcode}.json?fields=${FIELDS}`)) },
  /** Produits mieux notés de la même catégorie, vendus en France (la catégorie la plus étroite qui en a assez). */
  async better(p) {
    const grades = 'abcde'.split(p.ns || 'f')[0].split('')
    if (!grades.length) return []
    let best = null
    for (const cat of [...(p.cat || [])].reverse().slice(0, 4)) {
      const q = `categories:"${cat}" AND nutriscore_grade:(${grades.join(' OR ')}) AND countries:"en:france"`
      const json = await getJson('https://search.openfoodfacts.org/search?q=' + encodeURIComponent(q) + '&page_size=20&sort_by=-unique_scans_n&fields=code,product_name,brands,nutriscore_grade,image_front_url,quantity')
      const out = new Map()
      for (const h of json.hits || []) {
        const code = String(h.code || ''); const name = String(h.product_name || '').trim()
        if (code === p.b || !name || out.has(code)) continue
        const brand = (Array.isArray(h.brands) ? h.brands[0] : h.brands)?.split(':').pop()?.trim()
        const ns = String(h.nutriscore_grade || '').toLowerCase()
        out.set(code, { b: code, name, brand: brand || undefined, ns: 'abcde'.includes(ns) && ns.length === 1 ? ns : undefined })
      }
      const count = json.count ?? Infinity
      if (out.size >= 3 && count >= 15 && (!best || count < best[0])) best = [count, [...out.values()].sort((a, b) => (a.ns || 'z').localeCompare(b.ns || 'z'))]
    }
    return best ? best[1] : []
  },
}

// ---------------------------------------------------------------------------------------------- lecture du code

let zxing = null
function loadZxing() {
  if (zxing) return zxing
  zxing = new Promise((resolve, reject) => {
    const s = document.createElement('script'); s.src = 'js/vendor/zxing.min.js'
    s.onload = () => resolve(window.ZXing); s.onerror = () => { zxing = null; reject(new Error('Lecteur de codes-barres introuvable')) }
    document.head.appendChild(s)
  })
  return zxing
}

/** Décodeur : celui du navigateur s'il sait lire les codes-barres (Chrome, Android), sinon ZXing (iPhone, Firefox). */
async function makeDecoder() {
  if ('BarcodeDetector' in window) {
    try {
      const formats = await window.BarcodeDetector.getSupportedFormats()
      if (formats.includes('ean_13')) {
        const det = new window.BarcodeDetector({ formats: ['ean_13', 'ean_8', 'upc_a', 'upc_e'].filter(f => formats.includes(f)) })
        return async canvas => (await det.detect(canvas))[0]?.rawValue || null
      }
    } catch { /* on passe à ZXing */ }
  }
  const Z = await loadZxing()
  const reader = new Z.MultiFormatReader()
  const hints = new Map()
  hints.set(Z.DecodeHintType.POSSIBLE_FORMATS, [Z.BarcodeFormat.EAN_13, Z.BarcodeFormat.EAN_8, Z.BarcodeFormat.UPC_A, Z.BarcodeFormat.UPC_E])
  hints.set(Z.DecodeHintType.TRY_HARDER, true)
  reader.setHints(hints)
  return async canvas => {
    try { return reader.decode(new Z.BinaryBitmap(new Z.HybridBinarizer(new Z.HTMLCanvasElementLuminanceSource(canvas)))).getText() } catch { return null }
  }
}

function Camera({ onCode, torch, onTorchAvailable }) {
  const video = useRef(); const [error, setError] = useState(null)
  const track = useRef(null)
  useEffect(() => {
    let stop = false; let stream = null; let timer = null
    const canvas = document.createElement('canvas'); const ctx = canvas.getContext('2d', { willReadFrequently: true })
    let last = null; let count = 0
    ;(async () => {
      try {
        stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 720 } }, audio: false })
        if (stop) { stream.getTracks().forEach(t => t.stop()); return }
        track.current = stream.getVideoTracks()[0]
        try { onTorchAvailable(!!track.current.getCapabilities?.().torch) } catch { /* pas de lampe */ }
        video.current.srcObject = stream
        await video.current.play()
        const decode = await makeDecoder()
        const loop = async () => {
          if (stop) return
          const v = video.current
          if (v && v.videoWidth) {
            // Le centre de l'image (le cadre de visée) : plus rapide et plus fiable
            const w = v.videoWidth; const h = v.videoHeight
            const cw = Math.round(w * 0.8); const ch = Math.round(h * 0.5)
            canvas.width = cw; canvas.height = ch
            ctx.drawImage(v, (w - cw) / 2, (h - ch) / 2, cw, ch, 0, 0, cw, ch)
            const text = await decode(canvas)
            // Un code lu deux fois de suite à l'identique est validé
            if (text) { if (text === last) { if (++count === 2) { navigator.vibrate?.(60); onCode(text); count = 0 } } else { last = text; count = 1 } }
          }
          timer = setTimeout(loop, 120)
        }
        loop()
      } catch (e) {
        setError(e?.name === 'NotAllowedError' ? 'Autorise la caméra pour lire les codes-barres (les images restent sur ton appareil). Tu peux aussi taper les chiffres.'
          : location.protocol !== 'https:' && location.hostname !== 'localhost' ? 'La caméra demande une adresse sécurisée (https).'
          : 'Caméra indisponible : ' + (e?.message || e))
      }
    })()
    return () => { stop = true; clearTimeout(timer); stream?.getTracks().forEach(t => t.stop()) }
  }, [])
  useEffect(() => { try { track.current?.applyConstraints({ advanced: [{ torch }] }) } catch { /* pas de lampe */ } }, [torch])
  return html`<div class="camera">
    <video ref=${video} playsinline muted autoplay></video>
    ${error ? html`<div class="msg">${error}</div>` : html`<div class="aim"></div>`}
  </div>`
}

/** Scanner pour remplir un repas : le jour et le repas choisis dans le journal sont gardés jusqu'à l'ajout. */
export function ScanForMealScreen({ day, meal }) { return html`<${ScanScreen} target=${{ day, meal }} />` }

export function ScanScreen({ target = null }) {
  const [manual, setManual] = useState(false)
  const [torch, setTorch] = useState(false)
  const [hasTorch, setHasTorch] = useState(false)
  const [slow, setSlow] = useState(false)
  const [on, setOn] = useState(() => localStorage.getItem('nutrifood-camera') === '1')
  useEffect(() => { if (!on) return; setSlow(false); const t = setTimeout(() => setSlow(true), 10000); return () => clearTimeout(t) }, [on])
  const history = store.products(true)
  const start = () => { localStorage.setItem('nutrifood-camera', '1'); setOn(true) }
  const lamp = on && hasTorch && html`<${IconBtn} n="flash" label=${torch ? 'Éteindre la lampe' : 'Allumer la lampe'} fill=${torch} onClick=${() => setTorch(!torch)} />`
  return html`<div class="page wide">
    ${target ? html`<${TopBar} title=${`Scanner · ${MEALS[target.meal]}`} onBack=${() => ui.back()}>${lamp}</${TopBar}>` : html`<${ScreenTitle} title="Scanner">${lamp}</${ScreenTitle}>`}
    ${on && (target ? ui.current?.name === 'scan' : !ui.current) ? html`<${Camera} torch=${torch} onTorchAvailable=${setHasTorch} onCode=${c => ui.onBarcode(c, target)} />`
      : html`<div class="camera"><div class="msg">Nutrifood a besoin de la caméra pour lire les codes-barres. Les images restent sur ton appareil.
        <div style="margin-top:12px"><button class="btn" onClick=${start}><${Icon} n="camera" size=${18} />Allumer la caméra</button></div></div></div>`}
    <p class=${'small pad20 ' + (slow ? 'primary' : 'muted')} style="margin:0">${slow
      ? "Rien de lu pour l'instant : approche le code (10 à 20 cm), tiens-le bien droit dans le cadre, et allume la lampe s'il fait sombre. Tu peux aussi taper les chiffres."
      : "Vise le code-barres d'un produit : sa fiche s'ouvre toute seule."}</p>
    <div class="pad20" style="padding-top:10px"><button class="btn outline" onClick=${() => setManual(true)}><${Icon} n="edit" size=${18} />Taper les chiffres du code-barres</button></div>
    ${history.length > 0 && html`<div class="section">Déjà scannés</div>
      <div class="rlist grid">${history.map(([p, fav]) => html`<${ProductRow} key=${p.b} p=${p} fav=${fav} target=${target} />`)}</div>`}
    ${manual && html`<${ManualDialog} target=${target} onClose=${() => setManual(false)} />`}
  </div>`
}

function ManualDialog({ onClose, target }) {
  const [code, setCode] = useState('')
  const bad = code.length >= 8 && !Levels.validBarcode(code)
  const ok = Levels.validBarcode(code)
  const go = () => { onClose(); ui.onBarcode(code, target) }
  return html`<${Dialog} title="Code-barres" onClose=${onClose} actions=${html`<button class="btn text" onClick=${onClose}>Annuler</button><button class="btn text" disabled=${!ok} onClick=${go}>Voir le produit</button>`}>
    <label class=${'field' + (bad ? ' error' : '')}><span class="lab">8 ou 13 chiffres sous le code</span>
      <input inputmode="numeric" value=${code} onInput=${e => { const v = e.target.value.replace(/\D/g, '').slice(0, 13); setCode(v); e.target.value = v }} onKeyDown=${e => e.key === 'Enter' && ok && go()} />
      ${bad && html`<span class="help err">Ce code n'est pas valable : vérifie les chiffres</span>`}</label>
  </${Dialog}>`
}

function ProductRow({ p, fav, target }) {
  return html`<div class="rrow" onClick=${() => ui.push({ name: 'product', barcode: p.b, ...(target || {}) })}>
    <div class="thumb" style="width:52px;height:52px;background:var(--c-high)"><${Img} src=${p.img} /></div>
    <div class="grow"><div class="clip" style="font-size:16px">${p.name}</div>
      <div class="small muted clip">${[p.brand, p.qty, p.n?.kcal != null && `${Math.round(p.n.kcal)} kcal/100 g`].filter(Boolean).join(' · ')}</div></div>
    ${fav && html`<span class="primary" style="display:flex"><${Icon} n="heart" size=${18} fill=${true} /></span>`}
    <${NutriScore} grade=${p.ns} size=${30} /><span style="width:8px"></span>
  </div>`
}

// ---------------------------------------------------------------------------------------------- fiche produit

/** « day » et « meal » : présents quand on vient d'un repas du journal (l'ajout y revient). */
export function ProductScreen({ barcode, day = null, meal = null }) {
  const [state, setState] = useState({ loading: true })
  const [refresh, setRefresh] = useState(0)
  const [dialog, setDialog] = useState(null)
  useEffect(() => {
    let alive = true
    const cached = store.product(barcode)
    if (cached && refresh === 0) { setState({ p: cached }); return }
    setState({ loading: true })
    OFF.product(barcode).then(p => {
      if (!alive) return
      if (p) store.saveProduct(p)
      setState({ p: p || cached, unknown: !p && !cached })
    }).catch(e => alive && setState(cached ? { p: cached } : { error: e.message }))
    return () => { alive = false }
  }, [barcode, refresh])
  const p = state.p
  const fav = store.tables.product.find(x => x.barcode === barcode)?.fav === 1
  return html`<div class="page">
    <${TopBar} title="Produit" onBack=${() => ui.back()}>
      ${p && html`<${IconBtn} n="heart" cls=${fav ? 'fav' : ''} fill=${fav} label=${fav ? 'Retirer des favoris' : 'Favori'} onClick=${() => store.setProductFavorite(barcode, !fav)} />
        <${IconBtn} n="refresh" label="Mettre à jour la fiche" onClick=${() => setRefresh(refresh + 1)} />
        <${IconBtn} n="trash" label="Retirer de l'historique" onClick=${() => setDialog('delete')} />`}
    </${TopBar}>
    ${state.loading ? html`<div class="center" style="padding:48px;display:grid;place-items:center"><${Spinner} /></div>`
      : state.error ? html`<div style="padding:24px"><p>Impossible de lire la fiche : ${state.error}</p><button class="btn" onClick=${() => setRefresh(refresh + 1)}>Réessayer</button></div>`
      : state.unknown ? html`<div style="padding:24px"><h2 style="font-size:20px;font-weight:600">Produit inconnu (code ${barcode})</h2>
          <p>Open Food Facts ne connaît pas encore ce produit. Tu peux l'ajouter sur leur site (ou avec l'appli Android de Nutrifood) : il sera ensuite disponible pour tout le monde.</p>
          <a class="btn" href=${`https://world.openfoodfacts.org/cgi/product.pl?type=add&code=${barcode}`} target="_blank" rel="noopener">Ajouter ce produit sur Open Food Facts</a></div>`
      : html`<${ProductDetails} p=${p} day=${day} meal=${meal} onAdd=${() => setDialog('add')} />`}
    ${dialog === 'add' && p && html`<${AddProductDialog} p=${p} start=${meal} onClose=${() => setDialog(null)} onDone=${(m, g) => {
      setDialog(null); if (day) ui.setTab('JOURNAL')
      ui.addFood(day || D.today(), m, p.name + (p.brand ? ` (${p.brand})` : ''), g, p.n, 'produit:' + p.b)
    }} />`}
    ${dialog === 'delete' && html`<${Dialog} title="Retirer de l'historique ?" onClose=${() => setDialog(null)} actions=${html`<button class="btn text" onClick=${() => setDialog(null)}>Annuler</button>
      <button class="btn text" onClick=${() => { store.deleteProduct(barcode); setDialog(null); ui.back() }}>Retirer</button>`}></${Dialog}>`}
  </div>`
}

const NS_TEXT = { a: 'Très bonne qualité nutritionnelle', b: 'Bonne qualité nutritionnelle', c: 'Qualité moyenne', d: 'Qualité médiocre : à limiter', e: 'Mauvaise qualité nutritionnelle : à limiter' }
const NOVA_TEXT = { 1: 'aliment brut ou peu transformé', 2: 'ingrédient culinaire', 3: 'aliment transformé', 4: 'ultra-transformé' }

function ProductDetails({ p, onAdd, day, meal }) {
  const profile = store.profile
  const tips = Advice.product(p, profile)
  const n = p.n || {}
  const extra = [p.eco && `Green-Score ${p.eco.replace('-plus', '+').toUpperCase()} (impact environnemental)`,
    p.palm != null && (p.palm ? "Contient de l'huile de palme" : 'Sans huile de palme'),
    p.vegan === true ? 'Végétalien' : p.veg === true ? 'Végétarien' : p.veg === false ? 'Non végétarien' : null].filter(Boolean)
  return html`<div class="pad20" style="max-width:720px;margin:0 auto">
    <div class="row" style="gap:16px">
      <div class="thumb" style="width:96px;height:96px;border-radius:14px;background:var(--c-high)"><${Img} src=${p.img} /></div>
      <div class="grow"><div style="font-size:20px;font-weight:600">${p.name}</div>
        <div class="muted">${[p.brand, p.qty].filter(Boolean).join(' · ')}</div><div class="xsmall muted">${p.b}</div></div>
    </div>
    <div class="row" style="margin-top:16px">${p.ns ? html`<${NutriScore} grade=${p.ns} size=${44} /><div class="grow"><div class="bold">Nutri-Score ${p.ns.toUpperCase()}</div><div class="small muted">${NS_TEXT[p.ns]}</div></div>`
      : html`<span class="muted">Nutri-Score non calculé pour ce produit</span>`}</div>
    ${p.nova && html`<p style=${`font-size:14px;margin:8px 0 0;${p.nova === 4 ? 'color:var(--error)' : ''}`}>NOVA ${p.nova} · ${NOVA_TEXT[p.nova]}</p>`}
    ${extra.length > 0 && html`<p class="muted" style="font-size:14px;margin:6px 0 0">${extra.join(' · ')}</p>`}
    ${tips.length > 0 && html`<div class="card high" style="margin-top:12px;padding:12px"><div class="small muted">Pour toi (${GOAL[profile.goal].toLowerCase()})</div>${tips.map(t => html`<${TipRow} tip=${t} />`)}</div>`}
    <button class="btn block" style="margin-top:16px" onClick=${onAdd}>${day ? `Ajouter · ${MEALS[meal]}` : 'Ajouter au journal'}</button>
    <div class="section-label" style="padding-left:0;padding-right:0">Pour 100 g</div>
    <${NLine} label="Énergie" v=${n.kcal} unit="kcal" />
    <${NLine} label="Matières grasses" v=${n.l} unit="g" level=${n.l != null && Levels.fat(n.l)} />
    <${NLine} label="dont saturées" indent v=${n.ags} unit="g" level=${n.ags != null && Levels.saturated(n.ags)} />
    <${NLine} label="Glucides" v=${n.g} unit="g" />
    <${NLine} label="dont sucres" indent v=${n.s} unit="g" level=${n.s != null && Levels.sugars(n.s)} />
    <${NLine} label="Fibres" v=${n.f} unit="g" />
    <${NLine} label="Protéines" v=${n.p} unit="g" />
    <${NLine} label="Sel" v=${n.sel} unit="g" level=${n.sel != null && Levels.salt(n.sel)} />
    <div style="margin-top:12px"><${LinkBtn} n="edit" href=${`https://world.openfoodfacts.org/product/${p.b}`}>Valeurs fausses ? Corriger sur Open Food Facts</${LinkBtn}></div>
    <p class="xsmall muted" style="margin:6px 0 0">Ouvre la fiche de ce produit sur Open Food Facts, l'encyclopédie libre des aliments d'où viennent ces valeurs.</p>
    ${p.all?.length > 0 && html`<div class="section-label" style="padding-left:0">Allergènes</div><p class="err" style="margin:0">${p.all.join(', ').replace(/^./, c => c.toUpperCase())}</p>`}
    ${p.add?.length > 0 && html`<div class="section-label" style="padding-left:0">Additifs (${p.add.length})</div><p style="margin:0">${p.add.join(', ')}</p>`}
    ${p.ing && html`<div class="section-label" style="padding-left:0">Ingrédients</div><p style="font-size:14px;margin:0">${p.ing}</p>`}
    <${Better} p=${p} day=${day} meal=${meal} />
    <p class="xsmall muted" style="padding:20px 0">Données : Open Food Facts (licence ODbL), complétées par ses contributeurs.</p>
  </div>`
}

const LEVEL = { LOW: ['var(--good)', 'faible'], MEDIUM: ['var(--warn)', 'modéré'], HIGH: ['var(--bad)', 'élevé'] }
function NLine({ label, v, unit, level, indent }) {
  const [color, word] = level ? LEVEL[level] : ['transparent', '']
  return html`<div class="nline"><span class="dot" style=${`background:${color}`}></span>
    <span class="grow" style=${indent ? 'padding-left:14px' : ''}>${label}</span>
    <span style="font-weight:500">${v == null ? '—' : (v < 10 ? fr1(v) : Math.round(v)) + ' ' + unit}</span>
    <span class="xsmall" style=${`width:56px;color:${color}`}>${word}</span></div>`
}

function Better({ p, day, meal }) {
  const [asked, setAsked] = useState(false)
  const [res, setRes] = useState(null)
  useEffect(() => { setAsked(false); setRes(null) }, [p.b])
  useEffect(() => { if (asked) OFF.better(p).then(list => setRes({ list }), e => setRes({ error: e.message })) }, [asked])
  if (!p.ns || p.ns === 'a' || !p.cat?.length) return null
  if (!asked) return html`<button class="btn outline block" style="margin-top:16px" onClick=${() => setAsked(true)}>Voir des produits similaires mieux notés</button>`
  return html`<div><div class="section-label" style="padding-left:0">Mieux notés dans la même catégorie</div>
    ${!res ? html`<${Spinner} />` : res.error ? html`<p class="muted">Recherche indisponible pour l'instant : ${res.error}</p>`
      : !res.list.length ? html`<p class="muted">Aucun produit mieux noté dans cette catégorie.</p>`
      : res.list.slice(0, 10).map(b => html`<button class="link-row" style="width:100%;cursor:pointer;text-align:left" onClick=${() => ui.push({ name: 'product', barcode: b.b, ...(day ? { day, meal } : {}) })}>
          <${NutriScore} grade=${b.ns} size=${28} /><span class="clip grow">${b.name}${b.brand ? ' · ' + b.brand : ''}</span><${Icon} n="right" size=${18} /></button>`)}</div>`
}

/** Quantité mangée d'un produit (portion indiquée sur l'emballage proposée). */
function AddProductDialog({ p, start = null, onClose, onDone }) {
  const [meal, setMeal] = useState(start ?? mealNow())
  const [grams, setGrams] = useState(String(Math.round(p.serv ?? 100)))
  const g = Number(grams.replace(',', '.'))
  const ok = grams && !Number.isNaN(g) && g > 0 && g <= 5000
  return html`<${Dialog} title="Ajouter au journal" onClose=${onClose} actions=${html`<button class="btn text" onClick=${onClose}>Annuler</button><button class="btn text" disabled=${!ok} onClick=${() => onDone(meal, g)}>Ajouter</button>`}>
    <label class="field"><span class="lab">Quantité (g ou ml)</span><input inputmode="decimal" value=${grams} onInput=${e => setGrams(e.target.value.replace(/[^\d.,]/g, '').slice(0, 6))} />
      <span class="help">${[p.serv && `Portion : ${Math.round(p.serv)} g`, ok && p.n?.kcal != null && `≈ ${Math.round(p.n.kcal * g / 100)} kcal`].filter(Boolean).join(' · ')}</span></label>
    <${QuickGrams} value=${g} serving=${p.serv} onPick=${x => setGrams(String(x))} />
    <div style="margin-top:8px">${MEALS.map((n, i) => html`<${Radio} name="pm" checked=${meal === i} onChange=${() => setMeal(i)}>${n}</${Radio}>`)}</div>
  </${Dialog}>`
}
