/* Journal : repas du jour et objectifs, ajout d'un aliment (Ciqual, récents, produits), modification d'une ligne. */
import { html, useState, useMemo, useRef } from '../vendor/preact-htm.js'
import { Icon, IconBtn, C, Badge, EmojiBadge, Ring, Bar, Hint, Dialog, NutriScore, RecipeThumb, Radio, Chip, ScreenTitle, TopBar, Stepper } from './kit.js'
import { ui } from '../app-state.js'
import { store } from '../store.js'
import { data } from '../data.js'
import { looksLikeMeal, parseMeal, mealSearchText, writtenGrams } from '../phrase.js'
import { Ciqual, MEALS, D, N, EntryEdit, Advice, Quantities, RecipeSearch, Text } from '../core.js'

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
const upperDay = d => D.fmt(d, { weekday: 'long', day: 'numeric', month: 'long' })

export function JournalScreen() {
  const day = ui.day
  const setDay = d => { ui.day = d; ui.redraw() }
  const entries = store.entries(day)
  const goals = store.goals
  const total = N.sum(entries.map(e => e.values))
  const planned = store.plan(day, day)
  const [editing, setEditing] = useState(null)
  const kcal = total.kcal ?? 0
  const over = kcal > goals.kcal * 1.1
  const left = goals.kcal - Math.round(kcal)
  const prev = store.totalsByDay(D.add(day, -7), D.add(day, -1))
  const gap = Advice.week([...prev.values()], goals)
  const protLeft = goals.proteins - (total.p ?? 0)

  return html`<div class="page wide">
    <${ScreenTitle} title=${day === D.today() || day === D.add(D.today(), -1) ? dayLabel(day) : 'Journal'} eyebrow=${upperDay(day)}>
      ${day !== D.today() && html`<button class="btn text" onClick=${() => setDay(D.today())}>Aujourd'hui</button>`}
      <label class="icon-btn glass datebtn" title="Choisir une date"><${Icon} n="calendar" size=${21} /><${DateInput} value=${day} onChange=${setDay} /></label>
    </${ScreenTitle}>
    <${WeekStrip} day=${day} setDay=${setDay} goals=${goals} />
    <div class="journal-grid">
      <div class="cards j-day">
        <div class="card summary">
          <${Ring} progress=${kcal / goals.kcal} color=${over ? C.error : C.primary} size=${148} stroke=${17}>
            <div class="num">${left >= 0 ? left : -left}</div><div class="cap">${left >= 0 ? 'kcal restantes' : 'kcal de plus'}</div></${Ring}>
          <div class="grow macros">
            <${Macro} label="Protéines" v=${total.p} goal=${goals.proteins} color=${C.proteins} />
            <${Macro} label="Glucides" v=${total.g} goal=${goals.carbs} color=${C.carbs} />
            <${Macro} label="Lipides" v=${total.l} goal=${goals.fat} color=${C.fat} />
          </div>
          <button class="card-link" onClick=${() => ui.push({ name: 'stats' })}><span class="grow"><b>${Math.round(kcal)}</b> sur ${goals.kcal} kcal</span>Statistiques<${Icon} n="right" size=${16} weight=${2.4} /></button>
        </div>
      </div>
      <div class="cards j-meals">
        ${MEALS.map((name, meal) => {
          const list = entries.filter(e => e.meal === meal)
          const [emoji, color] = MEAL_LOOK[meal]
          return html`<div class="card meal">
            <div class="meal-h"><${EmojiBadge} emoji=${emoji} color=${color} />
              <div class="grow"><h3>${name}</h3>
                <div class="small muted">${list.length ? `${Math.round(list.reduce((s, e) => s + (e.values.kcal ?? 0), 0))} kcal · ${list.length} aliment${list.length > 1 ? 's' : ''}` : "Rien pour l'instant"}</div></div>
              <button class="icon-btn add" aria-label=${'Ajouter au ' + name} title="Ajouter" onClick=${() => ui.push({ name: 'addFood', day, meal })}><${Icon} n="plus" size=${20} weight=${2.4} /></button>
            </div>
            ${!list.length && planned.filter(p => p.meal === meal).map(p => { const x = data.get(p.recipe); if (!x) return null
              const k = data.facts.get(x.id)?.kcal
              return html`<button key=${p.id} class="btn text wrap planned" onClick=${() => ui.ateRecipe(x, day, meal, 1)} title="Noter une part dans le journal"><${Icon} n="ok" size=${18} />
                <span>Prévu : ${x.title}${k != null ? ` · ${Math.round(k)} kcal` : ''}</span></button>` })}
            ${list.map(e => html`<div class="entry" onClick=${() => setEditing(e)} title="Modifier">
              <div class="grow" style="padding:6px 0"><div class="clip">${e.name}</div>
                <div class="small muted">${[e.grams > 0 && `${Math.round(e.grams)} g`, e.values.kcal != null && `${Math.round(e.values.kcal)} kcal`].filter(Boolean).join(' · ')}</div></div>
              <${IconBtn} n="close" cls="soft" size=${15} label="Retirer" onClick=${ev => { ev.stopPropagation(); ui.deleteEntry(e) }} />
            </div>`)}
          </div>`
        })}
      </div>
      <div class="cards j-more">
        <div class="card"><div class="menu-row" role="button" tabindex="0" onClick=${() => ui.push({ name: 'advice' })} onKeyDown=${e => e.key === 'Enter' && ui.push({ name: 'advice' })}>
          <${Badge} n="bulb" color=${C.secondary} />
            <div class="grow"><div class="t">Conseils</div>
              <div class="s">${gap && gap.days >= 3 && gap.p < -0.15 ? `Cette semaine : il te manque ${Math.round(-gap.p * 100)} % de protéines en moyenne`
                : protLeft > 15 && day === D.today() ? `Encore ${Math.round(protLeft)} g de protéines aujourd'hui : voir des idées de repas`
                : 'Idées de repas, aliments à privilégier, bilan de la semaine'}</div></div>
            <span class="chev"><${Icon} n="right" size=${18} weight=${2.4} /></span></div>
        </div>
      </div>
    </div>
    ${editing && html`<${EditEntryDialog} e=${editing} onClose=${() => setEditing(null)}
      onSave=${x => { store.updateEntry(x); setEditing(null) }} onDelete=${() => { setEditing(null); ui.deleteEntry(editing) }} />`}
  </div>`
}

/** La semaine en un coup d'œil : un petit anneau de calories par jour, touché pour y aller. */
function WeekStrip({ day, setDay, goals }) {
  const start = D.monday(day); const today = D.today()
  const week = store.totalsByDay(start, D.add(start, 6))
  const swipe = useRef(null)
  const go = n => { const d = D.add(day, n); setDay(d > today ? today : d) }
  return html`<div class="weekstrip" onTouchStart=${e => { swipe.current = e.touches[0].clientX }} onTouchEnd=${e => {
      const dx = e.changedTouches[0].clientX - (swipe.current ?? e.changedTouches[0].clientX); swipe.current = null
      if (Math.abs(dx) > 60 && (dx > 0 || start < D.monday(today))) go(dx > 0 ? -7 : 7)
    }}>
    <${IconBtn} n="left" size=${20} cls="muted" label="Semaine précédente" onClick=${() => go(-7)} />
    ${[0, 1, 2, 3, 4, 5, 6].map(i => {
      const d = D.add(start, i); const v = week.get(d)?.kcal ?? 0
      return html`<button key=${d} class=${'day' + (d === day ? ' on' : '')} disabled=${d > today} aria-current=${d === day ? 'date' : null} aria-label=${`${dayLabel(d)}, ${Math.round(v)} kcal`} onClick=${() => setDay(d)}>
        <span class="l">${D.fmt(d, { weekday: 'narrow' })}</span>
        <${Ring} progress=${v / goals.kcal} color=${v > goals.kcal * 1.1 ? C.error : C.primary} size=${36} stroke=${4}><span class="n">${Number(d.slice(8))}</span></${Ring}></button>`
    })}
    <${IconBtn} n="right" size=${20} cls="muted" label="Semaine suivante" disabled=${start >= D.monday(today)} onClick=${() => go(7)} />
  </div>`
}

function Macro({ label, v, goal, color }) {
  return html`<div class="macro"><div class="row"><span class="grow clip">${label}</span>
    <span class="muted"><b>${Math.round(v ?? 0)}</b> / ${goal} g</span></div><${Bar} progress=${(v ?? 0) / goal} color=${color} height=${7} /></div>`
}

const nutriText = v => [v.kcal != null && `${Math.round(v.kcal)} kcal`, v.p != null && `protéines ${Math.round(v.p)} g`, v.g != null && `glucides ${Math.round(v.g)} g`, v.l != null && `lipides ${Math.round(v.l)} g`].filter(Boolean).join(' · ')
const decimal = s => s.split('').filter(ch => /\d/.test(ch) || ch === ',' || ch === '.').join('').slice(0, 6)

// ---------------------------------------------------------------------------------------------- ajouter un aliment

/** Un seul écran : sans rien taper, ce qu'on mange d'habitude ; en tapant, produits, aliments et recettes ensemble. */
export function AddFoodScreen({ day, meal }) {
  const [q, setQ] = useState('')
  const [picked, setPicked] = useState(null) // { name, per100, grams, source }
  const [recipe, setRecipe] = useState(null)
  const [all, setAll] = useState(false)
  const typed = q.trim().length >= 2
  const products = store.products(true)
  const found = useMemo(() => {
    if (!typed) return null
    const words = Text.norm(q).split(' ').filter(Boolean)
    return {
      products: products.filter(([p]) => { const w = Text.norm(`${p.name} ${p.brand || ''}`).split(' '); return words.every(x => w.some(y => y.startsWith(x))) }).slice(0, 8),
      foods: Ciqual.search(data.foods, q),
      meal: looksLikeMeal(q) ? parseMeal(q, data.ciqual).filter(l => l.state !== 'not').length : 0,
      recipes: RecipeSearch.byName(data.index, q).filter(r => r.own || data.facts.get(r.id)?.kcal != null)
        .sort((a, b) => (b.own || store.isFavorite(b.id)) - (a.own || store.isFavorite(a.id))).slice(0, 5),
    }
  }, [q, store.revision])
  const habits = store.habits().sort((a, b) => (b.meal === meal) - (a.meal === meal))
  const recent = store.recentFoods(15)
  const pickProduct = p => setPicked({ name: p.name, per100: p.n || {}, grams: p.serv, source: 'produit:' + p.b })
  const again = e => { ui.addFood(day, meal, e.name, e.grams > 0 ? e.grams : 100, e.grams > 0 ? N.times(e.values, 100 / e.grams) : N.times(e.values, 100), e.source); ui.back() }
  const productRow = ([p]) => html`<${FoodRow} key=${'p' + p.b} name=${p.name} sub=${[p.brand, p.n?.kcal != null && `${Math.round(p.n.kcal)} kcal/100 g`]} onClick=${() => pickProduct(p)}><${NutriScore} grade=${p.ns} size=${26} /></${FoodRow}>`
  const foodRow = f => html`<${FoodRow} key=${'c' + f.code} name=${f.name} sub=${[`${f.per100.kcal != null ? Math.round(f.per100.kcal) : '?'} kcal pour 100 g`]}
    onClick=${() => setPicked({ name: f.name, per100: f.per100, grams: null, source: 'ciqual:' + f.code })} />`
  // Les premiers aliments, puis les recettes : une longue liste d'aliments ne doit pas les cacher
  const short = found && !all && found.foods.length > 10 ? found.foods.slice(0, 8) : found?.foods
  return html`<div class="page">
    <${TopBar} title=${`${MEALS[meal]} · ${dayLabel(day)}`} onBack=${() => ui.back()} />
    <div class="col pad" style="padding-top:8px;gap:10px">
      <div class="search"><${Icon} n="search" />
        <input value=${q} onInput=${e => { setQ(e.target.value); setAll(false) }} placeholder="Pomme, ou « 2 oeufs et un café »" aria-label="Chercher un aliment, un produit ou une recette" enterkeyhint="search" />
        ${q && html`<${IconBtn} n="close" label="Effacer" onClick=${() => setQ('')} />`}</div>
      <div><button class="btn text" onClick=${() => ui.push({ name: 'scan', day, meal })}><${Icon} n="scan" size=${18} />Scanner un produit</button></div>
    </div>
    ${found ? html`
      ${found.meal > 0 && html`<div class="pad" style="padding-top:12px"><button class="link-row" style="width:100%;text-align:left" onClick=${() => ui.push({ name: 'mealCheck', day, meal, text: q })}>
        <${Badge} n="edit" color=${C.primary} size=${38} /><span class="grow"><b>${found.meal === 1 ? 'Noter cette quantité' : `Noter ces ${found.meal} aliments d'un coup`}</b><br /><span class="small muted">Tu vérifies tout avant l'ajout</span></span><${Icon} n="right" /></button></div>`}
      ${!found.meal && !found.products.length && !found.foods.length && !found.recipes.length && html`<${Hint}>Rien ne correspond. Essaie un mot plus simple, ou scanne le code-barres.</${Hint}>`}
      ${found.products.length > 0 && html`<div class="section">Mes produits</div>${found.products.map(productRow)}`}
      ${short.length > 0 && html`<div class="section">Aliments</div>${short.map(foodRow)}`}
      ${short.length < found.foods.length && html`<div class="pad" style="padding-top:12px"><button class="btn text" onClick=${() => setAll(true)}><${Icon} n="plus" size=${18} />Voir ${found.foods.length - short.length} autres aliments</button></div>`}
      ${found.recipes.length > 0 && html`<${RecipeHits} list=${found.recipes} onPick=${setRecipe} />`}`
    : html`
      ${habits.length > 0 && html`<div class="section">Mes repas habituels</div>${habits.map(h => html`<${FoodRow} key=${'h' + h.id} name=${h.name}
        sub=${[MEALS[h.meal], `${Math.round(h.items.reduce((t, i) => t + (i.v?.kcal ?? 0), 0))} kcal`, h.items.map(i => i.n).join(', ')]} onClick=${() => { ui.useHabit(h, day, meal); ui.back() }}><${Icon} n="plus" /></${FoodRow}>`)}`}
      ${recent.length > 0 && html`<div class="section">Ajoutés récemment</div>${recent.map(e => html`<${FoodRow} key=${'r' + e.id} name=${e.name}
        sub=${[e.grams > 0 && `${Math.round(e.grams)} g`, e.values.kcal != null && `${Math.round(e.values.kcal)} kcal`]} onClick=${() => again(e)}><${Icon} n="plus" /></${FoodRow}>`)}`}
      ${products.length > 0 && html`<div class="section">Produits déjà scannés</div>${products.map(productRow)}`}
      ${!habits.length && !recent.length && !products.length && html`<${Hint}>Tape ce que tu as mangé, même tout un repas : « 2 oeufs, une tranche de pain et un café ». Plus de 2 000 aliments, et toutes les recettes de Nutrifood. Ce que tu ajoutes sera proposé ici la prochaine fois.</${Hint}>`}`}
    ${picked && html`<${QuantityDialog} name=${picked.name} per100=${picked.per100} proposed=${picked.grams} onClose=${() => setPicked(null)}
      onDone=${g => { ui.addFood(day, meal, picked.name, g, picked.per100, picked.source); setPicked(null); ui.back() }} />`}
    ${recipe && html`<${PortionDialog} r=${recipe} onClose=${() => setRecipe(null)} onDone=${n => { ui.ateRecipe(recipe, day, meal, n); setRecipe(null); ui.back() }} />`}
  </div>`
}

const mealDrafts = new Map() // phrase → lignes déjà corrigées (gardées si l'écran se redessine)

/** Repas écrit en une phrase : chaque ligne se corrige, se remplace ou se retire. Rien n'est noté avant « Ajouter ». */
export function MealCheckScreen({ day, meal, text }) {
  const draft = day + '|' + meal + '|' + text
  const [lines, setLines] = useState(() => mealDrafts.get(draft) || parseMeal(text, data.ciqual))
  const [weigh, setWeigh] = useState(null)
  const [choose, setChoose] = useState(null)
  const update = l => { mealDrafts.clear(); mealDrafts.set(draft, l); setLines(l) }
  const change = (i, patch) => update(lines.map((l, k) => (k === i ? { ...l, ...patch } : l)))
  const ready = lines.filter(l => l.state === 'ok')
  const todo = lines.filter(l => l.state === 'quantity' || l.state === 'unknown').length
  const total = N.sum(ready.map(l => N.times(l.food.per100, l.grams)))
  const add = () => {
    ready.forEach(l => store.addEntry(day, meal, l.food.name, l.grams, N.times(l.food.per100, l.grams), 'ciqual:' + l.food.code))
    mealDrafts.clear()
    ui.say(ready.length === 1 ? 'Ajouté au journal' : `${ready.length} aliments ajoutés au journal`)
    history.go(-2)
  }
  return html`<div class="page">
    <${TopBar} title="Vérifier le repas" onBack=${() => ui.back()} />
    <div class="col pad" style="padding-top:8px;gap:10px">
      <div class="small muted">${MEALS[meal]} · ${dayLabel(day)}. Les poids viennent de portions courantes : ajuste-les si besoin.</div>
      ${!lines.length && html`<${Hint}>Plus aucun aliment. Reviens en arrière pour écrire autre chose.</${Hint}>`}
      ${lines.map((l, i) => html`<div class="card" style="padding:12px" key=${i + l.text}>
        <div class="row"><div class="grow" style="min-width:0">
          <div class="small muted">« ${l.text} »</div>
          <div class=${'bold' + (l.state === 'unknown' ? ' err' : '')}>${l.food ? l.food.name : l.state === 'not' ? 'Pas mangé : pas compté' : 'Aliment pas reconnu'}</div>
          ${l.food && html`<div class=${l.grams == null ? 'err' : ''}>${l.grams == null ? 'Quantité à donner' : [l.portion, (l.grams < 10 ? Quantities.format(l.grams) : Math.round(l.grams)) + ' g', l.food.per100.kcal != null && Math.round(l.food.per100.kcal * l.grams / 100) + ' kcal'].filter(Boolean).join(' · ')}</div>`}
          ${l.food && l.note && html`<div class="small muted">${l.note}</div>`}</div>
          <${IconBtn} n="close" label=${'Retirer ' + l.text} onClick=${() => update(lines.filter((_, k) => k !== i))} /></div>
        ${l.state !== 'not' && html`<div class="row" style="gap:8px;flex-wrap:wrap;margin-top:8px">
          ${l.food && html`<button class="btn text" onClick=${() => setWeigh(i)}>${l.grams == null ? 'Donner la quantité' : 'Quantité'}</button>`}
          <button class="btn text" onClick=${() => setChoose(i)}>${l.food ? "Changer d'aliment" : "Choisir l'aliment"}</button></div>`}
      </div>`)}
      ${lines.length > 0 && html`<div class="card primary-c">
        <div class="bold" style="font-size:18px">Total : ${Math.round(total.kcal || 0)} kcal</div><div class="small">protéines ${Math.round(total.p || 0)} g · glucides ${Math.round(total.g || 0)} g · lipides ${Math.round(total.l || 0)} g</div>
        ${todo > 0 && html`<div class="small bold" style="margin-top:4px">${todo === 1 ? "1 ligne à compléter : elle n'est pas comptée." : `${todo} lignes à compléter : elles ne sont pas comptées.`}</div>`}
        <button class="btn block" style="margin-top:10px" disabled=${!ready.length} onClick=${add}>${todo ? `Ajouter ${ready.length} sur ${ready.length + todo}` : ready.length > 1 ? `Ajouter les ${ready.length} aliments` : 'Ajouter au journal'}</button>
      </div>`}
    </div>
    ${weigh != null && lines[weigh]?.food && html`<${QuantityDialog} name=${lines[weigh].food.name} per100=${lines[weigh].food.per100} proposed=${lines[weigh].grams} confirm="Valider" onClose=${() => setWeigh(null)}
      onDone=${g => { change(weigh, { grams: g, portion: null, state: 'ok' }); setWeigh(null) }} />`}
    ${choose != null && lines[choose] && html`<${FoodDialog} initial=${lines[choose].food ? '' : mealSearchText(lines[choose].text)} onClose=${() => setChoose(null)} onPick=${f => {
      // Un poids écrit (« 200 g ») vaut pour le nouvel aliment ; une portion (« 1 tranche »), non
      const l = lines[choose], g = (l.food && !l.portion && l.grams) || writtenGrams(l.text, f)
      change(choose, { food: f, grams: g, portion: null, note: null, state: g ? 'ok' : 'quantity' })
      if (!g) setWeigh(choose)
      setChoose(null)
    }} />`}
  </div>`
}

/** Choisir un aliment de la table Ciqual. */
function FoodDialog({ initial, onClose, onPick }) {
  const [q, setQ] = useState(initial)
  const list = useMemo(() => (q.trim().length < 2 ? null : Ciqual.search(data.foods, q)), [q])
  return html`<${Dialog} title="Quel aliment ?" onClose=${onClose}>
    <div class="search"><${Icon} n="search" /><input value=${q} onInput=${e => setQ(e.target.value)} placeholder="Chercher un aliment" aria-label="Chercher un aliment" /></div>
    ${list && !list.length && html`<${Hint}>Rien trouvé. Essaie un mot plus simple.</${Hint}>`}
    <div style="max-height:320px;overflow:auto;margin-top:8px">${(list || []).map(f => html`<${FoodRow} key=${f.code} name=${f.name} sub=${[`${f.per100.kcal != null ? Math.round(f.per100.kcal) : '?'} kcal pour 100 g`]} onClick=${() => onPick(f)} />`)}</div>
  </${Dialog}>`
}

function FoodRow({ name, sub, onClick, children }) {
  return html`<div class="list-row" role="button" tabindex="0" onClick=${onClick} onKeyDown=${e => e.key === 'Enter' && onClick()}><div class="grow" style="min-width:0"><div class="clamp2">${name}</div>
    <div class="small muted clip">${sub.filter(Boolean).join(' · ')}</div></div>${children}</div>`
}

function RecipeHits({ list, onPick }) {
  return html`<div class="section">Recettes</div>${list.map(r => html`<div class="list-row" key=${r.id} role="button" tabindex="0" onClick=${() => onPick(r)} onKeyDown=${e => e.key === 'Enter' && onPick(r)}>
    <${RecipeThumb} r=${r} size=${44} /><div class="grow" style="min-width:0"><div class="clamp2">${r.title}</div>
    <div class="small muted">${[data.facts.get(r.id)?.kcal != null && `${Math.round(data.facts.get(r.id).kcal)} kcal par part`, r.own && 'ma recette'].filter(Boolean).join(' · ')}</div></div></div>`)}`
}

/** Combien de parts d'une recette (jour et repas déjà choisis). */
function PortionDialog({ r, onClose, onDone }) {
  const [n, setN] = useState(1)
  const v = useMemo(() => ui.nutrition(r).perServing, [r])
  return html`<${Dialog} title=${r.title} onClose=${onClose} actions=${html`<button class="btn text" onClick=${() => onDone(n)}>Ajouter</button>`}>
    <div class="cell"><span class="grow">Parts</span>
      <${Stepper} value=${Quantities.format(n)} disabled=${n <= 0.5} onMinus=${() => setN(n - 0.5)} onPlus=${() => setN(n + 0.5)} /></div>
    <p class="small" style="margin:8px 0 0">${nutriText(N.times(v, 100 * n))}</p>
  </${Dialog}>`
}

/** Quantités courantes d'un geste, et la portion de l'emballage si on la connaît. */
export function QuickGrams({ value, serving, onPick }) {
  const s = serving > 0 ? Math.round(serving) : null
  return html`<div class="chips wrap" style="padding:10px 0 0">
    ${s && html`<${Chip} on=${value === s} onClick=${() => onPick(s)}>1 portion (${s} g)</${Chip}>`}
    ${[30, 50, 100, 150, 200, 300].filter(x => x !== s).map(x => html`<${Chip} key=${x} on=${value === x} onClick=${() => onPick(x)}>${x} g</${Chip}>`)}</div>`
}

export function QuantityDialog({ name, per100, proposed, onClose, onDone, meals = false, confirm = 'Ajouter' }) {
  const [grams, setGrams] = useState(String(Math.round(proposed ?? 100)))
  const [meal, setMeal] = useState(null)
  const g = Number(grams.replace(',', '.'))
  // Une faute de frappe (« 10000 » pour « 100 ») fausserait le journal et les bilans : 5 kg au plus
  const ok = grams && !Number.isNaN(g) && g > 0 && g <= 5000
  return html`<${Dialog} title=${name} onClose=${onClose} actions=${html`<button class="btn text" disabled=${!ok} onClick=${() => onDone(g, meal)}>${confirm}</button>`}>
    <label class="field"><span class="lab">Quantité (g)</span><input inputmode="decimal" value=${grams} onInput=${e => { const v = decimal(e.target.value); setGrams(v); e.target.value = v }} /></label>
    <${QuickGrams} value=${g} serving=${proposed} onPick=${x => setGrams(String(x))} />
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
  return html`<${Dialog} title="Modifier" onClose=${onClose} actions=${html`<button class="btn text" disabled=${a == null} onClick=${() => onSave(EntryEdit.apply(e, name, meal, a))}>Enregistrer</button>`}>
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
