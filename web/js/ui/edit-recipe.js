/* Ajouter ou modifier une recette : une question par page, un ingrédient ou une étape à la fois, sans rien à savoir d'avance. */
import { html, useState, useEffect, useRef } from '../vendor/preact-htm.js'
import { Icon, IconBtn, Chip, Dialog, Stepper, TopBar } from './kit.js'
import { ui } from '../app-state.js'
import { store } from '../store.js'
import { data } from '../data.js'
import { KINDS, kindLook, Quantities, Text } from '../core.js'
import { RecipeForm, UNITS } from '../recipe-form.js'

/** Recette commencée, gardée sur cet appareil : on peut s'arrêter et revenir. */
export const draft = {
  key: id => 'nutrifood-brouillon' + (id ? ':' + id : ''),
  get(id = null) { try { return JSON.parse(localStorage.getItem(this.key(id))) } catch { return null } },
  set(id, v) { try { v ? localStorage.setItem(this.key(id), JSON.stringify(v)) : localStorage.removeItem(this.key(id)) } catch { /* navigation privée */ } },
}

const PAGES = ['Le plat', 'Ingrédients', 'Préparation', 'Vérifier']
const STARTS = ['Couper', 'Mélanger', 'Ajouter', 'Faire cuire', 'Mettre au four', 'Laisser reposer', 'Servir']
const TIMES = [5, 10, 15, 20, 30, 45, 60]
/** Ferme le clavier : la suite de la fenêtre se voit. */
const hideKeys = () => { if (matchMedia('(pointer: coarse)').matches) document.activeElement?.blur?.() }
const time = m => Quantities.formatDuration(m * 60)

export function EditRecipeScreen({ id }) {
  const old = id ? data.get(id) : null
  const blank = () => ({ title: old?.title ?? '', kind: old?.kinds[0] ?? null, servings: old?.servings ?? 4, lines: old?.lines ?? [], steps: old?.steps ?? [], page: old ? 3 : 0 })
  const [resumed, setResumed] = useState(() => !!draft.get(id))
  const [f, setF] = useState(() => ({ ...blank(), ...draft.get(id) }))
  const [review, setReview] = useState(!!old)     // venu de « Vérifier » : on y retourne
  const [error, setError] = useState(null)
  const [sheet, setSheet] = useState(null)        // { type, index } ; index null : nouveau
  const half = useRef({})                         // fenêtre fermée avant « Ajouter » : ce qui était écrit
  const state = useRef({ dirty: resumed, saved: false }); state.current.f = f
  // Le brouillon est écrit tout de suite : la page peut être fermée juste après
  const change = patch => {
    const s = state.current; s.f = { ...s.f, ...patch }
    if (s.dirty && !s.saved) draft.set(id, s.f.title || s.f.lines.length || s.f.steps.length ? s.f : null)
    setF(s.f)
  }
  const set = patch => { setError(null); state.current.dirty = true; change(patch) }

  useEffect(() => () => {
    const s = state.current
    if (s.dirty && !s.saved && (s.f.title || s.f.lines.length || s.f.steps.length)) setTimeout(() => ui.say(old ? 'Pas encore enregistré : touche « Modifier » pour finir' : 'Recette gardée : tu pourras la finir dans « Mes recettes »'))
  }, [])
  const go = page => { setError(null); change({ page }); window.scrollTo(0, 0) }
  const missing = p => (p === 0 && !f.title.trim() ? "Écris d'abord le nom de ta recette."
    : p === 1 && !f.lines.some(l => !l.header) ? "Ajoute d'abord au moins un ingrédient."
    : p === 2 && !f.steps.some(l => !l.header) ? "Ajoute d'abord au moins une étape." : null)
  const next = () => { const m = missing(f.page); if (m) setError(m); else go(review ? 3 : f.page + 1) }
  const edit = p => { setReview(true); go(p) }
  const back = () => { if (f.page === 3 ? old : f.page === 0 && !review) ui.back(); else go(review && f.page !== 3 ? 3 : f.page - 1) }
  const restart = () => { draft.set(id, null); state.current.dirty = false; half.current = {}; setResumed(false); setReview(!!old); setError(null); setF(blank()); window.scrollTo(0, 0) }
  const save = () => {
    for (const p of [0, 1, 2]) { const m = missing(p); if (m) { setReview(true); go(p); setError(m); return } }
    const r = {
      id: old?.id ?? ('ma-' + Text.slug(f.title) + '-' + Date.now().toString(36)), title: f.title.trim(), kinds: f.kind ? [f.kind, ...(old?.kinds.slice(1) ?? [])] : [],
      lines: f.lines, steps: f.steps, servings: f.servings, description: old?.description ?? null, image: old?.image ?? null, tips: old?.tips ?? [],
      source: old?.source ?? null, own: true, tags: old?.tags ?? [], origins: old?.origins ?? [], minutes: old?.minutes ?? null, altTitle: old?.altTitle ?? null,
    }
    state.current.saved = true; draft.set(id, null)
    store.saveOwn([r]); data.refresh(); ui.say('Recette enregistrée')
    if (old) ui.back(); else ui.replace({ name: 'recipe', id: r.id })
  }

  /** Range ce qui vient d'une fenêtre : [items] remplace la ligne ouverte, ou s'ajoute à la fin. */
  const put = (type, index, items) => {
    const list = [...f[type]]
    if (index == null) { list.push(...items); half.current[type] = null } else list.splice(index, 1, ...items)
    set({ [type]: list }); setSheet(null)
    if (index == null) requestAnimationFrame(() => document.querySelector('.add-line')?.scrollIntoView({ block: 'center', behavior: 'smooth' }))
  }
  const move = (type, i, d) => { const list = [...f[type]]; [list[i], list[i + d]] = [list[i + d], list[i]]; set({ [type]: list }); setSheet({ type, index: i + d }) }
  const close = left => { if (sheet.index == null) half.current[sheet.type] = left; setSheet(null) }

  const rows = type => {
    let n = 0
    return html`<div class="card steps edit-rows">${f[type].map((l, i) => {
      const s = type === 'steps' && !l.header ? RecipeForm.readStep(l.text) : null
      const rings = s ? (s.minutes ? [s.minutes * 60] : Quantities.durations(l.text)) : []
      return html`<button class=${'step' + (l.header ? ' part' : '')} key=${i} onClick=${() => setSheet({ type, index: i })}>
        ${!l.header && (s ? html`<span class="num">${++n}</span>` : html`<span class="dot-in"></span>`)}
        <span class="txt">${s ? s.text : l.text}${rings.length > 0 && html`<span class="rings">${rings.map(d => html`<span class="tag timer"><${Icon} n="timer" size=${15} weight=${2.2} />${Quantities.formatDuration(d)}</span>`)}</span>`}</span>
        <span class="pen"><${Icon} n="edit" size=${17} /><span class="hidden">Modifier</span></span></button>`
    })}</div>`
  }
  const listPage = (type, add, addMore) => html`
    ${f[type].length > 0 && html`${rows(type)}<p class="footnote">Touche une ligne pour la changer, la déplacer ou l'enlever.</p>`}
    <button class="btn tonal block big add-line" onClick=${() => { setError(null); setSheet({ type, index: null }) }}><${Icon} n="plus" size=${20} weight=${2.4} />${f[type].length ? addMore : add}</button>
    <div class="extra-row">
      ${f[type].length > 1 && html`<button class="btn text" onClick=${() => setSheet({ type, index: null, title: true })}>Ajouter un titre (pâte, sauce…)</button>`}
      ${!f[type].length && html`<button class="btn text" onClick=${() => setSheet({ type, index: null, paste: true })}>J'ai déjà la liste : la coller</button>`}
    </div>`

  const p = f.page
  const heads = [['Quel plat veux-tu ajouter ?', "On te guide : une question à la fois. Tu pourras tout changer après."],
    ['Que faut-il acheter ou sortir du placard ?', 'Ajoute les ingrédients un par un.'],
    ['Comment le prépare-t-on ?', "Raconte dans l'ordre, une action à la fois. Pour une cuisson ou une attente, tu peux mettre un minuteur."],
    [old ? 'Que veux-tu changer ?' : 'Tout est bon ?', old ? null : 'Relis ta recette, puis enregistre-la.']]
  const block = (title, page, body) => html`<div class="group-h"><h2>${title}</h2><button class="btn tonal small-btn" onClick=${() => edit(page)}><${Icon} n="edit" size=${15} />Modifier</button></div>${missing(page) ? html`<p class="err" style="margin:0 4px">${missing(page)}</p>` : body}`
  const plain = type => { let n = 0; return html`<div class="card steps">${f[type].map(l => (l.header ? html`<div class="subhead">${l.text}</div>`
    : html`<div class="step">${type === 'steps' ? html`<div class="num">${++n}</div>` : html`<span class="dot-in"></span>`}<div class="txt">${l.text}</div></div>`))}</div>` }

  return html`<div class="page full guided">
    <${TopBar} title=${old ? 'Modifier la recette' : 'Nouvelle recette'} onBack=${back} />
    <div class="pad">
      ${!old && html`<div class="guide-bar" role="img" aria-label=${`Page ${p + 1} sur 4 : ${PAGES[p]}`}>${PAGES.map((t, i) => html`<div class=${i <= p ? 'on' : ''}><i></i><span>${t}</span></div>`)}</div>`}
      <h1 class="ask">${heads[p][0]}</h1>
      ${heads[p][1] && html`<p class="ask-sub">${heads[p][1]}</p>`}
      ${resumed && html`<div class="card resume"><span class="grow">${old ? 'Tes changements pas encore enregistrés sont là.' : "On reprend là où tu t'étais arrêté."}</span><button class="btn tonal small-btn" onClick=${restart}>${old ? 'Les oublier' : 'Repartir de zéro'}</button></div>`}

      ${p === 0 && html`<div class="col">
        <label class="field"><span class="lab">Nom du plat</span><input value=${f.title} maxlength="120" enterkeyhint="next" placeholder="Ex. : Gâteau au yaourt de mamie" onInput=${e => set({ title: e.target.value })} onKeyDown=${e => e.key === 'Enter' && e.target.blur()} /></label>
        <div><div class="lab-q">C'est plutôt… <span class="muted">(si tu veux)</span></div>
          <div class="chips wrap" style="padding:0">${KINDS.map(k => html`<${Chip} on=${f.kind === k} onClick=${() => set({ kind: f.kind === k ? null : k })}><span aria-hidden="true">${kindLook(k)[1]}</span> ${k}</${Chip}>`)}</div></div>
        <div><div class="lab-q">Pour combien de personnes ?</div>
          <div class="cell"><span class="grow">Personnes</span><${Stepper} value=${f.servings} minus="Une personne de moins" plus="Une personne de plus" disabled=${f.servings <= 1}
            onMinus=${() => set({ servings: Math.max(1, f.servings - 1) })} onPlus=${() => set({ servings: Math.min(100, f.servings + 1) })} /></div>
          <p class="footnote">Si tu cuisines un jour pour plus de monde, les quantités se calculeront toutes seules.</p></div></div>`}
      ${p === 1 && listPage('lines', 'Ajouter un ingrédient', 'Ajouter un autre ingrédient')}
      ${p === 2 && listPage('steps', 'Ajouter la première étape', "Ajouter l'étape suivante")}
      ${p === 3 && html`<div>
        ${block('Le plat', 0, html`<div class="card"><div class="bold">${f.title}</div><div class="small muted">${[f.kind, `pour ${f.servings} personne${f.servings > 1 ? 's' : ''}`].filter(Boolean).join(' · ')}</div></div>`)}
        ${block('Ingrédients', 1, plain('lines'))}
        ${block('Préparation', 2, plain('steps'))}</div>`}
      ${error && html`<p class="guide-error" role="alert"><${Icon} n="info" size=${20} />${error}</p>`}
    </div>
    <div class="bottom-actions"><div>
      ${p === 3 ? html`<button class="btn" onClick=${save}>Enregistrer ${old ? 'les changements' : 'ma recette'}</button>`
        : html`<button class="btn" onClick=${next}>${review ? "C'est bon" : 'Continuer'}</button>`}
    </div></div>
    ${sheet && (sheet.paste ? html`<${PasteSheet} type=${sheet.type} onClose=${() => setSheet(null)} onDone=${items => put(sheet.type, null, items)} />`
      : sheet.title || f[sheet.type][sheet.index]?.header ? html`<${PartSheet} key=${'t' + (sheet.index == null)} ...${ends(f, sheet)} text=${f[sheet.type][sheet.index]?.text} onClose=${() => setSheet(null)} onDone=${x => put(sheet.type, sheet.index, x)} onMove=${d => move(sheet.type, sheet.index, d)} />`
      : html`<${sheet.type === 'lines' ? IngredientSheet : StepSheet} key=${sheet.type + (sheet.index == null)} ...${ends(f, sheet)} line=${f[sheet.type][sheet.index]} left=${sheet.index == null ? half.current[sheet.type] : null}
          number=${f.steps.slice(0, sheet.index ?? f.steps.length).filter(x => !x.header).length + 1} onClose=${close} onDone=${x => put(sheet.type, sheet.index, x)} onMove=${d => move(sheet.type, sheet.index, d)} />`)}
  </div>`
}

const ends = (f, s) => ({ index: s.index, first: s.index === 0, last: s.index === f[s.type].length - 1 })

/** Déplacer ou enlever la ligne ouverte. */
function LineTools({ first, last, onMove, onDelete, what }) {
  return html`<div class="line-tools">
    <button class="btn tonal small-btn" disabled=${first} onClick=${() => onMove(-1)}>↑ Monter</button>
    <button class="btn tonal small-btn" disabled=${last} onClick=${() => onMove(1)}>↓ Descendre</button>
    <button class="btn danger small-btn" onClick=${onDelete}>${what}</button></div>`
}

function IngredientSheet({ line, left, index, first, last, onClose, onDone, onMove }) {
  const [v, setV] = useState(() => left || (line ? RecipeForm.readIngredient(line.text) : { qty: '', unit: '', name: '' }))
  const [picked, setPicked] = useState(!!line)
  const [error, setError] = useState(false)
  const set = p => { setError(false); setV(o => ({ ...o, ...p })) }
  const text = RecipeForm.ingredient(v.qty, v.unit, v.name)
  const q = Text.norm(v.name)
  const ideas = picked || q.length < 2 ? [] : data.vocabulary.filter(x => { const n = Text.norm(x); return n.startsWith(q) && n !== q }).slice(0, 5)
  const done = () => (text ? onDone([line?.text === text ? line : { text, keys: [], header: false }]) : setError(true))
  const unit = u => { hideKeys(); set({ unit: u, qty: !v.qty && u && !['g', 'kg', 'ml', 'cl'].includes(u) ? '1' : v.qty }) }
  return html`<${Dialog} title=${index == null ? 'Un ingrédient' : "Changer l'ingrédient"} onClose=${() => onClose(v.name || v.qty ? v : null)} actions=${html`<button class="btn" onClick=${done}>${index == null ? 'Ajouter' : "C'est bon"}</button>`}>
    <label class=${'field' + (error ? ' error' : '')}><span class="lab">Quel ingrédient ?</span><input value=${v.name} autocapitalize="none" autocomplete="off" enterkeyhint="done" placeholder="Ex. : farine" onInput=${e => { setPicked(false); set({ name: e.target.value }) }}
      onKeyDown=${e => e.key === 'Enter' && e.target.blur()} />${error && html`<span class="help err">Écris le nom de l'ingrédient.</span>`}</label>
    ${ideas.length > 0 && html`<div class="chips wrap" style="padding:10px 0 0">${ideas.map(x => html`<button class="chip" onClick=${() => { setPicked(true); set({ name: x }) }}>${x}</button>`)}</div>`}
    <div class="lab-q">Quelle quantité ? <span class="muted">(vide si tu ne sais pas)</span></div>
    <div class="qty"><button class="icon-btn add" aria-label="Moins" disabled=${!v.qty} onClick=${() => { hideKeys(); set({ qty: RecipeForm.bump(v.qty, v.unit, -1) }) }}><${Icon} n="minus" weight=${2.4} /></button>
      <div class="field grow"><input class="center" aria-label="Quantité" inputmode="decimal" autocomplete="off" value=${v.qty} placeholder="—" onInput=${e => { const x = e.target.value.replace(/[^\d.,/ ½¼¾⅓⅔]/g, '').slice(0, 7); e.target.value = x; set({ qty: x }) }} /></div>
      <button class="icon-btn add" aria-label="Plus" onClick=${() => { hideKeys(); set({ qty: RecipeForm.bump(v.qty, v.unit, 1) }) }}><${Icon} n="plus" weight=${2.4} /></button></div>
    <div class="chips wrap" style="padding:12px 0 0">${UNITS.map(([u, label]) => html`<${Chip} on=${v.unit === u} onClick=${() => unit(u)}>${label}</${Chip}>`)}</div>
    ${text && html`<p class="written">Ce sera écrit : <b>${text}</b></p>`}
    ${index != null && html`<${LineTools} first=${first} last=${last} onMove=${onMove} onDelete=${() => onDone([])} what="Enlever" />`}
  </${Dialog}>`
}

function StepSheet({ line, left, index, number, first, last, onClose, onDone, onMove }) {
  const [v, setV] = useState(() => left || (line ? RecipeForm.readStep(line.text) : { text: '', minutes: 0 }))
  const [error, setError] = useState(false)
  const box = useRef()
  const set = p => { setError(false); setV(o => ({ ...o, ...p })) }
  const said = Quantities.durations(v.text)
  const several = index == null ? RecipeForm.pasted(v.text) : []
  const done = () => {
    if (!v.text.trim()) { setError(true); return }
    if (several.length > 1) onDone(several.map((s, i) => (s.header || i < several.length - 1 ? s : { ...s, text: RecipeForm.step(s.text, v.minutes) })))
    else { const text = RecipeForm.step(v.text, v.minutes); onDone([line?.text === text ? line : { text, header: false }]) }
  }
  const start = s => { set({ text: s + ' ' }); const t = box.current; t.focus(); requestAnimationFrame(() => t.setSelectionRange(t.value.length, t.value.length)) }
  return html`<${Dialog} title=${`Étape ${number}`} onClose=${() => onClose(v.text.trim() || v.minutes ? v : null)} actions=${html`<button class="btn" onClick=${done}>${index != null ? "C'est bon" : several.length > 1 ? `Ajouter ces ${several.length} étapes` : 'Ajouter cette étape'}</button>`}>
    <label class=${'field' + (error ? ' error' : '')}><span class="lab">Que faut-il faire ?</span><textarea ref=${box} style="min-height:96px" value=${v.text} placeholder="Ex. : Couper les oignons en petits morceaux" onInput=${e => set({ text: e.target.value })}></textarea>
      ${error && html`<span class="help err">Écris ce qu'il faut faire.</span>`}</label>
    ${!v.text.trim() && html`<div class="small muted" style="margin:10px 4px 6px">Pour commencer ta phrase :</div><div class="chips wrap" style="padding:0">${STARTS.map(s => html`<button class="chip" onClick=${() => start(s)}>${s}…</button>`)}</div>`}
    <div class="lab-q"><${Icon} n="timer" size=${20} weight=${2} /> Faut-il un minuteur ?</div>
    ${said.length > 0 && !v.minutes ? html`<div class="card timer-ok"><${Icon} n="ok" size=${22} /><span>C'est déjà prêt : tu as écrit ${said.map(Quantities.formatDuration).join(' et ')}, le minuteur sera proposé pendant la cuisine.</span></div>`
      : html`<div class="chips wrap" style="padding:0"><${Chip} on=${!v.minutes} onClick=${() => { hideKeys(); set({ minutes: 0 }) }}>Non</${Chip}>${TIMES.map(m => html`<${Chip} on=${v.minutes === m} onClick=${() => { hideKeys(); set({ minutes: m }) }}>${time(m)}</${Chip}>`)}</div>
        ${v.minutes > 0 && html`<div class="cell" style="margin-top:12px"><span class="grow">Durée exacte</span><${Stepper} value=${time(v.minutes)} minus="Moins longtemps" plus="Plus longtemps" disabled=${v.minutes <= 1}
          onMinus=${() => set({ minutes: RecipeForm.bumpMinutes(v.minutes, -1) })} onPlus=${() => set({ minutes: RecipeForm.bumpMinutes(v.minutes, 1) })} /></div>
        <p class="footnote">Pendant la cuisine, un bouton lancera ce minuteur, et ça sonnera à la fin.</p>`}`}
    ${index != null && html`<${LineTools} first=${first} last=${last} onMove=${onMove} onDelete=${() => onDone([])} what="Enlever" />`}
  </${Dialog}>`
}

/** Titre d'une partie : « Pour la pâte ». */
function PartSheet({ text: old, index, first, last, onClose, onDone, onMove }) {
  const [text, setText] = useState(old ?? '')
  return html`<${Dialog} title="Titre d'une partie" onClose=${onClose} actions=${html`<button class="btn" disabled=${!text.trim()} onClick=${() => onDone([{ text: text.trim(), keys: [], header: true }])}>${index == null ? 'Ajouter' : "C'est bon"}</button>`}>
    <label class="field"><span class="lab">Titre</span><input value=${text} maxlength="80" placeholder="Ex. : Pour la pâte" onInput=${e => setText(e.target.value)} /><span class="help">Ce que tu ajoutes ensuite se range en dessous.</span></label>
    ${index != null && html`<${LineTools} first=${first} last=${last} onMove=${onMove} onDelete=${() => onDone([])} what="Enlever" />`}
  </${Dialog}>`
}

/** Liste déjà écrite ailleurs (message, note, page) : une ligne par ingrédient ou par étape. */
function PasteSheet({ type, onClose, onDone }) {
  const [text, setText] = useState('')
  const list = RecipeForm.pasted(text)
  const word = type === 'lines' ? 'ingrédient' : 'étape'
  return html`<${Dialog} title="Coller une liste" onClose=${onClose} actions=${html`<button class="btn" disabled=${!list.length} onClick=${() => onDone(list.map(l => (type === 'lines' ? { ...l, keys: [] } : l)))}>${list.length ? `Ajouter ${list.length} ligne${list.length > 1 ? 's' : ''}` : 'Ajouter'}</button>`}>
    <label class="field"><span class="lab">${type === 'lines' ? 'Un ingrédient' : 'Une étape'} par ligne</span><textarea style="min-height:200px" value=${text} placeholder=${type === 'lines' ? '200 g de farine\n3 œufs\n1 pincée de sel' : 'Mélanger la farine et les œufs\nCuire 30 minutes'} onInput=${e => setText(e.target.value)}></textarea>
      <span class="help">Tu pourras ensuite changer chaque ${word}.</span></label></${Dialog}>`
}
