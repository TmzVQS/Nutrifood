/* Journal : repas du jour et objectifs, ajout d'un aliment (Ciqual, récents, produits), modification d'une ligne. */
import { html, useState, useMemo } from '../vendor/preact-htm.js'
import { Icon, IconBtn, C, tint, Badge, EmojiBadge, Ring, Bar, Hint, Dialog, NutriScore, Radio, Chip, ScreenTitle, TopBar } from './kit.js'
import { ui } from '../app-state.js'
import { store } from '../store.js'
import { data } from '../data.js'
import { Ciqual, MEALS, D, N, EntryEdit, Advice, Quantities } from '../core.js'

export function dayLabel(d) {
  const t = D.today()
  if (d === t) return "Aujourd'hui"
  if (d === D.add(t, -1)) return 'Hier'
  const s = D.fmt(d, { weekday: 'long', day: 'numeric', month: 'long' })
  return s.charAt(0).toUpperCase() + s.slice(1)
}

/** Choix d'une date (le calendrier du système), jamais dans le futur. */
export function DateInput({ value, onChange, max = D.today() }) {
  return html`<input type="date" value=${value} max=${max} aria-label="Choisir une date" onChange=${e => e.target.value && onChange(e.target.value > max ? max : e.target.value)} />`
}

const MEAL_LOOK = [['🥐', C.carbs], ['🍽️', C.primary], ['🌙', C.violet], ['🍎', C.berry]]

export function JournalScreen() {
  const day = ui.day
  const setDay = d => { ui.day = d; ui.redraw() }
  const entries = store.entries(day)
  const goals = store.goals
  const total = N.sum(entries.map(e => e.values))
  const week = store.totalsByDay(D.add(day, -6), day)
  const [editing, setEditing] = useState(null)
  const kcal = total.kcal ?? 0
  const over = kcal > goals.kcal * 1.1
  const left = goals.kcal - Math.round(kcal)
  const prev = store.totalsByDay(D.add(day, -7), D.add(day, -1))
  const gap = Advice.week([...prev.values()], goals)
  const protLeft = goals.proteins - (total.p ?? 0)

  return html`<div class="page wide">
    <${ScreenTitle} title="Journal" />
    <div class="daypick" style="max-width:720px">
      <${IconBtn} n="left" label="Jour précédent" onClick=${() => setDay(D.add(day, -1))} />
      <label class="mid"><span class="primary" style="display:flex"><${Icon} n="calendar" size=${18} /></span>${dayLabel(day)}<${DateInput} value=${day} onChange=${setDay} /></label>
      <${IconBtn} n="right" label="Jour suivant" disabled=${day >= D.today()} onClick=${() => setDay(D.add(day, 1))} />
    </div>
    <div class="journal-grid" style="margin-top:12px">
      <div class="cards">
        <div class="card">
          <div class="row" style="gap:18px">
            <${Ring} progress=${kcal / goals.kcal} color=${over ? C.error : C.primary}>
              <div style="font-size:30px;font-weight:700">${Math.round(kcal)}</div><div class="xsmall muted">sur ${goals.kcal} kcal</div></${Ring}>
            <div class="grow col">
              <div style=${`font-size:18px;font-weight:600;${left < 0 ? 'color:var(--error)' : ''}`}>${left >= 0 ? `Encore ${left} kcal` : `${-left} kcal de plus`}</div>
              <${Macro} label="Protéines" v=${total.p} goal=${goals.proteins} color=${C.proteins} />
              <${Macro} label="Glucides" v=${total.g} goal=${goals.carbs} color=${C.carbs} />
              <${Macro} label="Lipides" v=${total.l} goal=${goals.fat} color=${C.fat} />
            </div>
          </div>
          <div class="week">${[6, 5, 4, 3, 2, 1, 0].map(i => {
            const d = D.add(day, -i); const v = week.get(d)?.kcal ?? 0
            const col = v > goals.kcal * 1.1 ? C.error : v >= goals.kcal * 0.9 ? C.primary : C.carbs
            const h = Math.max(4, 42 * Math.min(Math.max(v / goals.kcal, 0), 1.3) / 1.3)
            return html`<div class=${'d' + (d === day ? ' on' : '')} onClick=${() => setDay(d)} title=${dayLabel(d)}>
              <div class="b" style=${`height:${h}px;background:${v <= 0 ? 'var(--c-highest)' : d === day ? col : tint(col, 45)}`}></div>
              <div class="l">${D.fmt(d, { weekday: 'narrow' })}</div></div>`
          })}</div>
          <button class="btn text" style="margin-top:6px" onClick=${() => ui.push({ name: 'stats' })}><${Icon} n="chart" size=${18} />Voir mes statistiques</button>
        </div>
        <div class="card secondary-c click" onClick=${() => ui.push({ name: 'advice' })}>
          <div class="row"><${Badge} n="bulb" color=${C.secondary} />
            <div class="grow"><div class="bold">Conseils pour mon objectif</div>
              <div class="small">${gap && gap.days >= 3 && gap.p < -0.15 ? `Cette semaine : il te manque ${Math.round(-gap.p * 100)} % de protéines en moyenne`
                : protLeft > 15 && day === D.today() ? `Encore ${Math.round(protLeft)} g de protéines aujourd'hui : voir des idées de repas`
                : 'Idées de repas, aliments à privilégier, bilan de la semaine'}</div></div>
            <${Icon} n="right" /></div>
        </div>
      </div>
      <div class="cards">
        ${MEALS.map((name, meal) => {
          const list = entries.filter(e => e.meal === meal)
          const [emoji, color] = MEAL_LOOK[meal]
          return html`<div class="card" style="padding:12px">
            <div class="row"><${EmojiBadge} emoji=${emoji} color=${color} />
              <div class="grow"><div style="font-size:17px;font-weight:600">${name}</div>
                <div class="small muted">${list.length ? `${Math.round(list.reduce((s, e) => s + (e.values.kcal ?? 0), 0))} kcal · ${list.length} aliment${list.length > 1 ? 's' : ''}` : "Rien pour l'instant"}</div></div>
              <button class="icon-btn" style=${`background:${tint(color)};color:${color}`} aria-label=${'Ajouter au ' + name} onClick=${() => ui.push({ name: 'addFood', day, meal })}><${Icon} n="plus" /></button>
            </div>
            ${list.map(e => html`<div class="entry" onClick=${() => setEditing(e)} title="Modifier">
              <div class="grow" style="padding:6px 0"><div class="clip">${e.name}</div>
                <div class="small muted">${[e.grams > 0 && `${Math.round(e.grams)} g`, e.values.kcal != null && `${Math.round(e.values.kcal)} kcal`].filter(Boolean).join(' · ')}</div></div>
              <${IconBtn} n="close" cls="muted" label="Retirer" onClick=${ev => { ev.stopPropagation(); ui.deleteEntry(e) }} />
            </div>`)}
          </div>`
        })}
      </div>
    </div>
    ${editing && html`<${EditEntryDialog} e=${editing} onClose=${() => setEditing(null)}
      onSave=${x => { store.updateEntry(x); setEditing(null) }} onDelete=${() => { setEditing(null); ui.deleteEntry(editing) }} />`}
  </div>`
}

function Macro({ label, v, goal, color }) {
  return html`<div><div class="row" style="gap:6px;font-size:12.5px"><span class="grow clip" style=${`color:${color};font-weight:500`}>${label}</span>
    <span class="muted">${Math.round(v ?? 0)} / ${goal} g</span></div><${Bar} progress=${(v ?? 0) / goal} color=${color} height=${7} style="margin-top:3px" /></div>`
}

const nutriText = v => [v.kcal != null && `${Math.round(v.kcal)} kcal`, v.p != null && `protéines ${Math.round(v.p)} g`, v.g != null && `glucides ${Math.round(v.g)} g`, v.l != null && `lipides ${Math.round(v.l)} g`].filter(Boolean).join(' · ')
const decimal = s => s.split('').filter(ch => /\d/.test(ch) || ch === ',' || ch === '.').join('').slice(0, 6)

// ---------------------------------------------------------------------------------------------- ajouter un aliment

export function AddFoodScreen({ day, meal }) {
  const [tab, setTab] = useState(0)
  const [picked, setPicked] = useState(null) // { name, per100, grams, source }
  return html`<div class="page">
    <${TopBar} title=${`${MEALS[meal]} · ${dayLabel(day)}`} onBack=${() => ui.back()} />
    <div class="tabs">${['Aliments', 'Récents', 'Produits'].map((l, i) => html`<button class=${tab === i ? 'on' : ''} onClick=${() => setTab(i)}>${l}</button>`)}</div>
    ${tab === 0 && html`<${FoodSearch} onPick=${f => setPicked({ name: f.name, per100: f.per100, grams: null, source: 'ciqual:' + f.code })} />`}
    ${tab === 1 && html`<${Recent} onPick=${e => { ui.addFood(day, meal, e.name, e.grams > 0 ? e.grams : 100, e.grams > 0 ? N.times(e.values, 100 / e.grams) : N.times(e.values, 100), e.source); ui.back() }} />`}
    ${tab === 2 && html`<${Products} onPick=${p => setPicked({ name: p.name, per100: p.n, grams: p.serv, source: 'produit:' + p.b })} />`}
    <p class="small muted pad20" style="margin-top:16px">La reconnaissance d'un plat en photo n'existe que dans l'appli Android (elle se fait sur le téléphone).</p>
    ${picked && html`<${QuantityDialog} name=${picked.name} per100=${picked.per100} proposed=${picked.grams} onClose=${() => setPicked(null)}
      onDone=${g => { ui.addFood(day, meal, picked.name, g, picked.per100, picked.source); setPicked(null); ui.back() }} />`}
  </div>`
}

function FoodSearch({ onPick }) {
  const [q, setQ] = useState('')
  const results = useMemo(() => (q.trim().length < 2 ? [] : Ciqual.search(data.foods, q)), [q])
  return html`<div>
    <div class="pad" style="padding-top:16px;padding-bottom:8px"><div class="search"><${Icon} n="search" />
      <input value=${q} onInput=${e => setQ(e.target.value)} placeholder="Pomme, riz cuit, yaourt…" aria-label="Chercher un aliment" enterkeyhint="search" /></div></div>
    ${q.trim().length < 2 ? html`<${Hint}>Plus de 2 000 aliments de la table Ciqual (ANSES), utilisables sans Internet.</${Hint}>`
      : !results.length ? html`<${Hint}>Aucun aliment ne correspond. Essaie un mot plus simple.</${Hint}>`
      : results.map(f => html`<div class="list-row" onClick=${() => onPick(f)}><div class="grow"><div class="clamp2">${f.name}</div>
          <div class="small muted">${f.per100.kcal != null ? Math.round(f.per100.kcal) : '?'} kcal pour 100 g</div></div></div>`)}
  </div>`
}

function Recent({ onPick }) {
  const recent = store.recentFoods()
  if (!recent.length) return html`<${Hint}>Ce que tu ajoutes au journal apparaîtra ici pour le rajouter en un geste.</${Hint}>`
  return html`<div>${recent.map(e => html`<div class="list-row" onClick=${() => onPick(e)}><div class="grow"><div class="clip">${e.name}</div>
    <div class="small muted">${[e.grams > 0 && `${Math.round(e.grams)} g`, e.values.kcal != null && `${Math.round(e.values.kcal)} kcal`].filter(Boolean).join(' · ')}</div></div><${Icon} n="plus" /></div>`)}</div>`
}

function Products({ onPick }) {
  const products = store.products(true)
  if (!products.length) return html`<${Hint}>Les produits que tu scannes apparaîtront ici.</${Hint}>`
  return html`<div>${products.map(([p]) => html`<div class="list-row" onClick=${() => onPick(p)}><div class="grow"><div class="clip">${p.name}</div>
    <div class="small muted">${[p.brand, p.n?.kcal != null && `${Math.round(p.n.kcal)} kcal/100 g`].filter(Boolean).join(' · ')}</div></div><${NutriScore} grade=${p.ns} size=${26} /></div>`)}</div>`
}

export function QuantityDialog({ name, per100, proposed, onClose, onDone, meals = false }) {
  const [grams, setGrams] = useState(String(Math.round(proposed ?? 100)))
  const [meal, setMeal] = useState(null)
  const g = Number(grams.replace(',', '.'))
  // Une faute de frappe (« 10000 » pour « 100 ») fausserait le journal et les bilans : 5 kg au plus
  const ok = grams && !Number.isNaN(g) && g > 0 && g <= 5000
  return html`<${Dialog} title=${name} onClose=${onClose} actions=${html`<button class="btn text" onClick=${onClose}>Annuler</button><button class="btn text" disabled=${!ok} onClick=${() => onDone(g, meal)}>Ajouter</button>`}>
    <label class="field"><span class="lab">Quantité (g)</span><input inputmode="decimal" value=${grams} onInput=${e => { const v = decimal(e.target.value); setGrams(v); e.target.value = v }} /></label>
    ${ok ? html`<p class="small" style="margin:8px 0 0">${nutriText(N.times(per100, g))}</p>` : grams && html`<p class="small err" style="margin:8px 0 0">Entre 1 g et 5 kg.</p>`}
  </${Dialog}>`
}

/** Modifier une ligne du journal : nom, repas, quantité (grammes, ou portions pour une recette). */
function EditEntryDialog({ e, onClose, onSave, onDelete }) {
  const inGrams = e.grams > 0
  const [name, setName] = useState(EntryEdit.baseName(e))
  const [meal, setMeal] = useState(e.meal)
  const [amount, setAmount] = useState(inGrams ? String(Math.round(EntryEdit.amount(e))) : Quantities.format(EntryEdit.amount(e)))
  const parsed = Number(amount.replace(',', '.'))
  const a = amount && !Number.isNaN(parsed) && parsed > 0 && parsed <= (inGrams ? 5000 : 50) ? parsed : null
  return html`<${Dialog} title="Modifier" onClose=${onClose} actions=${html`<button class="btn text" onClick=${onClose}>Annuler</button>
    <button class="btn text" disabled=${a == null} onClick=${() => onSave(EntryEdit.apply(e, name, meal, a))}>Enregistrer</button>`}>
    <label class="field"><span class="lab">Nom</span><input value=${name} maxlength="120" onInput=${ev => setName(ev.target.value)} /></label>
    <label class=${'field' + (a == null ? ' error' : '')} style="margin-top:8px"><span class="lab">${inGrams ? 'Quantité (g)' : 'Portions'}</span>
      <input inputmode="decimal" value=${amount} onInput=${ev => { const v = decimal(ev.target.value); setAmount(v); ev.target.value = v }} /></label>
    ${!inGrams && html`<div class="chips wrap" style="padding:6px 0 0">${[0.5, 1, 1.5, 2].map(p => html`<${Chip} on=${a === p} onClick=${() => setAmount(Quantities.format(p))}>×${Quantities.format(p)}</${Chip}>`)}</div>`}
    ${a != null && html`<p class="small" style="margin:8px 0 0">${nutriText(EntryEdit.apply(e, name, meal, a).values)}</p>`}
    <div class="bold" style="margin:12px 0 4px">Repas</div>
    ${MEALS.map((n, i) => html`<${Radio} name="m" checked=${meal === i} onChange=${() => setMeal(i)}>${n}</${Radio}>`)}
    <button class="btn text" style="color:var(--error);margin-top:4px" onClick=${onDelete}><${Icon} n="trash" size=${18} />Retirer du journal</button>
  </${Dialog}>`
}
