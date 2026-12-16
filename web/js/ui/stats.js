/* Statistiques (jour, semaine, mois, année) et relevé imprimable pour un nutritionniste. */
import { html, useState, useMemo, useRef, useLayoutEffect } from '../vendor/preact-htm.js'
import { Icon, IconBtn, C, tint, Bar, Segmented, Chip, Dialog, Switch, NutriScore, TopBar } from './kit.js'
import { ui } from '../app-state.js'
import { store } from '../store.js'
import { data } from '../data.js'
import { dayLabel, DateInput } from './journal.js'
import { Stats, Period, PERIODS, REFERENCES, Reports, MEALS, D, n0, n1, capitalize, GOAL, ACTIVITY, DIET, SEX, allergenLabel, EntryEdit } from '../core.js'

/** Ce qu'on sait d'une ligne du journal : recette (et sa cuisine), produit (Nutri-Score, NOVA), aliment Ciqual (famille). */
export function entryInfo() {
  const byCode = new Map(data.foods.map(f => [f.code, f]))
  const byName = new Map(data.foods.map(f => [f.name.toLowerCase(), f]))
  const products = new Map()
  return e => {
    const src = e.source || ''
    if (src.startsWith('recette:')) return { recipe: true, cuisine: data.get(src.slice(8))?.origins[0] ?? null }
    if (src.startsWith('produit:')) {
      if (!products.has(src)) products.set(src, store.product(src.slice(8)))
      const p = products.get(src); return { nutriScore: p?.ns ?? null, nova: p?.nova ?? null }
    }
    const f = byCode.get(src.replace(/^ciqual:/, '')) || byName.get(e.name.toLowerCase())
    return f ? { group: f.group, fruitVeg: Stats.isFruitVeg(f) } : {}
  }
}

const dm = d => D.fmt(d, { day: 'numeric', month: 'long' })
const dmy = d => D.fmt(d, { day: 'numeric', month: 'long', year: 'numeric' })
export function periodLabel(p, from, to) {
  if (p === 'DAY') return dayLabel(from)
  if (p === 'WEEK') {
    // Court pour tenir sur une ligne même sur téléphone : « 14 – 20 décembre », « 28 novembre – 4 décembre »
    if (from.slice(0, 4) !== to.slice(0, 4)) return `${dmy(from)} – ${dmy(to)}`
    const year = to.slice(0, 4) !== D.today().slice(0, 4) ? ' ' + to.slice(0, 4) : ''
    return (from.slice(0, 7) === to.slice(0, 7) ? `${Number(from.slice(8))} – ${dm(to)}` : `${dm(from)} – ${dm(to)}`) + year
  }
  if (p === 'MONTH') return capitalize(D.fmt(from, { month: 'long', year: 'numeric' }))
  return from.slice(0, 4)
}
const signPct = ch => { const pc = Math.round(ch * 100); return `${pc > 0 ? '+' : pc < 0 ? '−' : '±'}${Math.abs(pc)} %` }
const MACRO = [C.proteins, C.carbs, C.fat]

export function StatsScreen() {
  const [period, setPeriod] = useState('WEEK')
  const [anchor, setAnchor] = useState(ui.day < D.today() ? ui.day : D.today())
  const [report, setReport] = useState(false)
  const today = D.today()
  const goals = store.goals
  const [from, to] = Period.range(period, anchor)
  const d = useMemo(() => {
    const all = store.tables.journal; const weights = store.weights(); const info = entryInfo()
    const cur = Stats.compute(all, from, to, period, goals, today, info)
    const [pf, pt] = Period.range(period, Period.shift(period, anchor, -1))
    const prev = Stats.compute(all, pf, pt, period, goals, today, info)
    const logged = new Set(all.filter(e => (e.values.kcal ?? 0) > 0).map(e => e.day))
    const firstDay = all.reduce((m, e) => (m == null || e.day < m ? e.day : m), null)
    return { cur, prev, weights, streak: Stats.streak(logged, today), recap: Stats.recap(cur, prev, period, goals, weights), firstDay }
  }, [period, anchor, goals, store.revision])
  const s = d.cur; const p = d.prev
  const openJournal = () => { ui.day = period === 'DAY' ? from : (to < today ? to : today); ui.setTab('JOURNAL') }

  return html`<div class="page wide">
    <${TopBar} title="Statistiques" onBack=${() => ui.back()}>
      <${IconBtn} n="print" label="Relevé pour un nutritionniste" onClick=${() => setReport(true)} />
    </${TopBar}>
    <div class="stats-wrap">
      <div class="stats-head"><${Segmented} options=${Object.entries(PERIODS)} value=${period} onChange=${setPeriod} />
      <div class="daypick">
        <${IconBtn} n="left" label="Période précédente" onClick=${() => setAnchor(Period.shift(period, anchor, -1))} />
        <label class="mid">${periodLabel(period, from, to)}<${DateInput} value=${anchor} onChange=${setAnchor} /></label>
        <${IconBtn} n="right" label="Période suivante" disabled=${to >= today} onClick=${() => { const n = Period.shift(period, anchor, 1); setAnchor(n < today ? n : today) }} />
      </div></div>
      <div class="card stats-card"><div class="stats-title">Récapitulatif</div>
          <ul class="recap">${d.recap.map(l => html`<li>${l}</li>`)}</ul>
          ${s.loggedDays === 0 && d.firstDay && d.firstDay > to && html`<div class="small muted" style="margin-top:6px">Ton journal commence le ${dmy(d.firstDay)}.</div>`}
          ${(period === 'DAY' || s.loggedDays > 0) && html`<button class="btn text" style="padding-left:0;margin-top:6px" onClick=${openJournal}>${period === 'DAY' ? 'Voir ce jour dans le journal' : 'Ouvrir le journal'}</button>`}
        </div>
      ${s.loggedDays > 0 && html`
        <div class="card stats-card">
          <div class="row" style="align-items:flex-end"><span style="font-size:34px;font-weight:700">${n0(s.avg.kcal)}</span>
            <span class="muted" style="padding-bottom:6px">${period === 'DAY' ? ' kcal' : ' kcal / jour'}</span><span class="grow"></span>
            <${Delta} ch=${Stats.change(s.avg.kcal, p.avg.kcal)} vs=${Stats.previousLabel(period)} /></div>
          <div class="small muted" style="margin:2px 0 8px">${period === 'DAY' ? 'Par repas' : period === 'YEAR' ? `Moyenne par jour, mois par mois · trait : objectif ${goals.kcal} kcal` : `Jour par jour · trait : objectif ${goals.kcal} kcal`}</div>
          <${BarChart} bars=${s.bars} goal=${period === 'DAY' ? null : goals.kcal} period=${period}
            onOpen=${b => { if (!b.date) return; if (period === 'YEAR') { setPeriod('MONTH'); setAnchor(b.date) } else { setPeriod('DAY'); setAnchor(b.date) } }} />
        </div>
      <${Masonry}>
        <div class="card stats-card"><${Title} t="Protéines, glucides, lipides" sub=${period === 'DAY' ? null : 'moyenne par jour noté'} />
          <${MacroRow} name="Protéines" v=${s.avg.p} goal=${goals.proteins} prev=${p.avg.p} color=${MACRO[0]} />
          <${MacroRow} name="Glucides" v=${s.avg.g} goal=${goals.carbs} prev=${p.avg.g} color=${MACRO[1]} />
          <${MacroRow} name="Lipides" v=${s.avg.l} goal=${goals.fat} prev=${p.avg.l} color=${MACRO[2]} />
          ${(() => { const e = Reports.energy(s.avg); return e && html`<div class="small muted" style="margin:12px 0 6px">Part des calories</div>
            <div class="split">${[e.p, e.g, e.l].map((v, i) => html`<div style=${`flex:${v};background:${MACRO[i]}`}></div>`)}</div>
            <div class="row" style="justify-content:space-between;margin-top:8px;flex-wrap:wrap;gap:4px 8px">${['Protéines', 'Glucides', 'Lipides'].map((n, i) => html`<span class="row small nowrap" style="gap:5px"><span class="dot" style=${`background:${MACRO[i]}`}></span>${n} ${Math.round([e.p, e.g, e.l][i] * 100)} %</span>`)}</div>` })()}
        </div>
        <div class="card stats-card"><${Title} t="Repères" sub=${period === 'DAY' ? null : 'moyenne par jour noté'} />
          <${RefRow} name="Fruits et légumes" v=${s.fruitVegPerDay} refv=${REFERENCES.FRUIT_VEG_MIN} atLeast />
          <${RefRow} name="Fibres" v=${s.avg.f} refv=${REFERENCES.FIBER_MIN} atLeast prev=${p.avg.f} />
          <${RefRow} name="Sucres" v=${s.avg.s} refv=${REFERENCES.SUGARS_MAX} prev=${p.avg.s} />
          <${RefRow} name="Graisses saturées" v=${s.avg.ags} refv=${REFERENCES.SATURATED_MAX} prev=${p.avg.ags} />
          <${RefRow} name="Sel" v=${s.avg.sel} refv=${REFERENCES.SALT_MAX} prev=${p.avg.sel} decimals />
          <div class="xsmall muted" style="margin-top:8px">Repères pour un adulte (ANSES, OMS). Seuls les aliments notés comptent : fruits et légumes reconnus depuis la table Ciqual.</div>
        </div>
        <div class="card stats-card"><${Title} t="Comparatif" sub=${'avec ' + Stats.previousLabel(period)} />
          <table class="cmp"><thead><tr><th></th><th>${{ DAY: 'Ce jour', WEEK: 'Semaine', MONTH: 'Mois', YEAR: 'Année' }[period]}</th><th>Avant</th></tr></thead><tbody>
            ${[period !== 'DAY' && ['Jours notés', s.loggedDays, p.loggedDays], ['Calories', n0(s.avg.kcal), n0(p.avg.kcal)], ['Protéines (g)', n0(s.avg.p), n0(p.avg.p)],
              ['Glucides (g)', n0(s.avg.g), n0(p.avg.g)], ['Lipides (g)', n0(s.avg.l), n0(p.avg.l)], ['Fibres (g)', n0(s.avg.f), n0(p.avg.f)], ['Sucres (g)', n0(s.avg.s), n0(p.avg.s)],
              ['Sel (g)', n1(s.avg.sel), n1(p.avg.sel)], ['Fruits et légumes (g)', n0(s.fruitVegPerDay), n0(p.fruitVegPerDay)], ['Aliments différents', s.distinctFoods, p.distinctFoods],
              ['Recettes', s.recipes, p.recipes]].filter(Boolean).map(([n, a, b]) => html`<tr><td>${n}</td><td class="bold">${a}</td><td class="muted">${b}</td></tr>`)}
          </tbody></table>
          ${period !== 'DAY' && html`<div class="xsmall muted" style="margin-top:8px">Valeurs par jour noté.</div>`}
        </div>
        ${period !== 'DAY' && html`<div class="card stats-card"><${Title} t="Régularité" />
          <div class="big-stats"><${BigStat} v=${`${s.loggedDays}/${s.days}`} l="jours notés" /><${BigStat} v=${s.daysOnTarget} l="calories dans l'objectif" />
            <${BigStat} v=${s.proteinDays} l="protéines atteintes" /><${BigStat} v=${d.streak} l="jours d'affilée" /></div></div>`}
        <div class="card stats-card"><${Title} t="Répartition par repas" />
          ${(() => { const tot = s.kcalByMeal.reduce((a, b) => a + b, 0); return MEALS.map((n, i) => html`<${ShareRow} name=${n} share=${tot > 0 ? s.kcalByMeal[i] / tot : 0}
            value=${`${n0(s.kcalByMeal[i] / Math.max(1, s.loggedDays))} kcal${period === 'DAY' ? '' : ' / jour'}`} />`) })()}</div>
        <div class="card stats-card"><${Title} t="Découvertes" />
          <div class="big-stats"><${BigStat} v=${s.distinctFoods} l="aliments différents" /><${BigStat} v=${s.newFoods.length} l="nouveaux" />
            <${BigStat} v=${s.recipes} l="recettes" /><${BigStat} v=${s.cuisines.length} l="cuisines" /></div>
          ${s.newFoods.length > 0 && html`<div class="small muted" style="margin-top:10px">Nouveaux</div><div style="font-size:14px">${s.newFoods.slice(0, 12).join(' · ')}${s.newFoods.length > 12 ? ' · …' : ''}</div>`}
          ${s.cuisines.length > 0 && html`<div class="chips wrap" style="padding:8px 0 0">${s.cuisines.map(([k, n]) => html`<span class="chip">${capitalize(k)} · ${n}</span>`)}</div>`}
        </div>
        <div class="card stats-card"><${Title} t="Ce que tu manges le plus" />
          ${(() => { const max = Math.max(1, ...s.topByCount.map(x => x[1])); return s.topByCount.map(([n, k]) => html`<${ShareRow} name=${n} share=${k / max} value=${`${k} fois`} />`) })()}
          </div>
        <div class="card stats-card"><${Title} t="Ce qui apporte le plus de calories" />
          ${(() => { const tot = Math.max(1, s.topByKcal.reduce((a, x) => a + x[1], 0)); const barsTot = s.bars.reduce((a, b) => a + b.value, 0)
            const all = period !== 'DAY' && barsTot > 0 && period !== 'YEAR' ? barsTot : tot
            return s.topByKcal.map(([n, k]) => html`<${ShareRow} name=${n} share=${k / all} value=${`${n0(k)} kcal`} />`) })()}
        </div>
        ${s.groups.length > 1 && html`<div class="card stats-card"><${Title} t="D'où viennent les calories" sub="familles d'aliments" />
          ${s.groups.map(([g, sh]) => html`<${ShareRow} name=${g} share=${sh} value=${`${Math.round(sh * 100)} %`} />`)}</div>`}
        ${s.products > 0 && html`<div class="card stats-card"><${Title} t="Produits scannés mangés" sub=${`${s.products} fois`} />
          ${!Object.keys(s.nutriScores).length ? html`<div class="small muted">Nutri-Score inconnu pour ces produits.</div>`
            : html`<div class="row" style="justify-content:space-around;margin-top:4px">${'abcde'.split('').map(g => html`<div class="center"><${NutriScore} grade=${g} size=${30} /><div class="bold" style="margin-top:4px">${s.nutriScores[g] || 0}</div></div>`)}</div>`}
          ${s.ultraProcessed > 0 && html`<div style="font-size:14px;margin-top:8px">Dont ${s.ultraProcessed} ultra-transformés (NOVA 4).</div>`}</div>`}
        ${period !== 'DAY' && html`<${WeightCard} weights=${d.weights} from=${from} to=${to} />`}
      </${Masonry}>`}
    </div>
    ${report && html`<${ReportDialog} from=${from} to=${to} onClose=${() => setReport(false)} />`}
  </div>`
}

/** Cartes en deux colonnes sans trous : chaque carte va dans la colonne la plus courte, sur autant de rangées de 4 px que sa hauteur (CSS .stats-cols). */
function Masonry({ children }) {
  const ref = useRef(null)
  useLayoutEffect(() => {
    const box = ref.current; if (!box) return
    const place = () => {
      const grid = getComputedStyle(box).display === 'grid'
      const cols = [0, 0]
      for (const c of box.children) {
        if (!grid) { c.style.gridArea = ''; continue }
        const n = Math.ceil((c.getBoundingClientRect().height + 16) / 4); const k = cols[1] < cols[0] ? 1 : 0
        c.style.gridArea = `${cols[k] + 1} / ${k + 1} / span ${n} / auto`; cols[k] += n
      }
    }
    place()
    const ro = new ResizeObserver(place); ro.observe(box); for (const c of box.children) ro.observe(c)
    return () => ro.disconnect()
  })
  return html`<div class="stats-cols" ref=${ref}>${children}</div>`
}

const Title = ({ t, sub }) => html`<div class="stats-title">${t}${sub && html`<span class="small muted">${sub}</span>`}</div>`
const Delta = ({ ch, vs }) => ch == null ? null : html`<div style="text-align:right"><div class="bold" style=${`color:${ch > 0.03 ? C.carbs : ch < -0.03 ? C.teal : 'inherit'}`}>${signPct(ch)}</div><div class="xsmall muted">vs ${vs}</div></div>`
const BigStat = ({ v, l }) => html`<div class="big-stat"><div class="v">${v}</div><div class="l">${l}</div></div>`
const ShareRow = ({ name, share, value }) => html`<div class="stat-row"><div class="row small"><span class="grow clip" title=${name}>${name}</span><span class="muted nowrap">${value}</span></div>
  <${Bar} progress=${share} color=${C.primary} height=${6} style="margin-top:5px" /></div>`

function MacroRow({ name, v, goal, prev, color }) {
  const ch = Stats.change(v, prev)
  return html`<div class="stat-row"><div class="row"><span class="grow" style=${`color:${color};font-weight:500`}>${name}</span>
    <span style="font-weight:500">${n0(v)} / ${goal} g</span>${ch != null && html`<span class="small muted">  ${signPct(ch)}</span>`}</div>
    <${Bar} progress=${(v ?? 0) / goal} color=${color} style="margin-top:6px" /></div>`
}

function RefRow({ name, v, refv, atLeast = false, prev, decimals = false }) {
  const ok = v == null ? null : atLeast ? v >= refv : v <= refv
  const col = ok == null ? 'var(--on-variant)' : ok ? C.primary : atLeast ? C.carbs : C.error
  const ch = Stats.change(v, prev)
  return html`<div class="stat-row"><div class="row"><span class="grow">${name}</span>
    <span style=${`font-weight:600;color:${col}`}>${decimals ? n1(v) : n0(v)} g</span><span class="xsmall muted" style="width:96px;text-align:right">${atLeast ? 'au moins' : 'au plus'} ${n0(refv)} g</span></div>
    <div class="row" style="gap:8px;margin-top:5px"><${Bar} progress=${(v ?? 0) / refv} color=${col} height=${6} style="flex:1" /><span class="xsmall muted" style="width:44px;text-align:right">${ch != null ? signPct(ch) : ''}</span></div></div>`
}

function BarChart({ bars, goal, period, onOpen }) {
  const [sel, setSel] = useState(null)
  const max = Math.max(1, goal ?? 0, ...bars.map(b => b.value)) * 1.08
  const b = sel != null ? bars[sel] : null
  const label = b ? (b.date ? (period === 'YEAR' ? capitalize(D.fmt(b.date, { month: 'long', year: 'numeric' })) : dayLabel(b.date)) : b.label) : null
  const every = bars.length > 20 ? 5 : 1
  return html`<div>
    ${b ? html`<div class="row small" style="min-height:32px"><span class="grow"><b>${label}</b> : ${n0(b.value)} kcal${period === 'YEAR' ? ' / jour' : ''}</span>
      ${b.date && period !== 'DAY' && html`<button class="btn text" onClick=${() => onOpen(b)}>${period === 'YEAR' ? 'Voir ce mois' : 'Voir ce jour'}</button>`}</div>`
      : html`<div class="small muted" style="min-height:32px;display:flex;align-items:center">${matchMedia('(hover: hover)').matches ? 'Clique sur' : 'Touche'} une barre pour voir sa valeur</div>`}
    <div class="chart" style="position:relative">
      ${goal && html`<div class="goal" style=${`bottom:${goal / max * 100}%`}></div>`}
      ${bars.map((x, i) => {
        const over = goal && x.value > goal * 1.1; const col = !x.logged ? 'var(--c-highest)' : over ? C.error : goal && x.value >= goal * 0.9 ? C.primary : C.carbs
        return html`<div class=${'c' + (sel === i ? ' on' : '')} onClick=${() => setSel(sel === i ? null : i)} title=${x.label}>
          <div class="b" style=${`height:${Math.max(x.logged ? 3 : 1.5, x.value / max * 100)}%;background:${sel == null || sel === i ? col : tint(col, 45)}`}></div>
          <div class="lab">${i % every === 0 || i === bars.length - 1 ? x.label : ''}</div></div>`
      })}
    </div></div>`
}

function WeightCard({ weights, from, to }) {
  const w = weights.filter(x => x.day >= from && x.day <= to)
  const before = weights.filter(x => x.day < from).pop()
  const pts = [...(before ? [before] : []), ...w]
  let body
  if (pts.length >= 2) {
    const dl = pts[pts.length - 1].kg - pts[0].kg
    const min = Math.min(...pts.map(x => x.kg)); const max = Math.max(...pts.map(x => x.kg)); const span = Math.max(0.5, max - min)
    const total = Math.max(1, D.diff(from, to))
    const xy = x => [Math.max(0, Math.min(1, D.diff(from, x.day) / total)) * 300, 90 - (x.kg - min) / span * 80]
    body = html`<div style="font-size:17px;font-weight:600">${n1(pts[0].kg)} → ${n1(pts[pts.length - 1].kg)} kg (${dl > 0 ? '+' : dl < 0 ? '−' : ''}${n1(Math.abs(dl))} kg)</div>
      <svg viewBox="-6 0 312 100" style="width:100%;height:140px;margin-top:10px;overflow:visible" preserveAspectRatio="none">
        <polyline fill="none" stroke="var(--teal)" stroke-width="2.5" vector-effect="non-scaling-stroke" points=${pts.map(x => xy(x).join(',')).join(' ')} />
        ${pts.map(x => { const [a, b] = xy(x); return html`<line x1=${a} y1=${b} x2=${a} y2=${b} stroke="var(--teal)" stroke-width="7" stroke-linecap="round" vector-effect="non-scaling-stroke" />` })}</svg>
      <div class="xsmall muted">${n1(min)} – ${n1(max)} kg</div>`
  } else body = html`<div class="small muted">${pts.length === 1 ? `Une seule pesée (${n1(pts[0].kg)} kg le ${dm(pts[0].day)}) : il en faut deux pour voir l'évolution.`
    : 'Note ton poids dans Plus › Mes objectifs : chaque changement est gardé ici.'}</div>`
  return html`<div class="card stats-card"><${Title} t="Poids" sub=${pts.length ? `${pts.length} pesée${pts.length > 1 ? 's' : ''}` : null} />${body}</div>`
}

// ---------------------------------------------------------------------------------------------- relevé

const SPANS = { SHOWN: 'Période affichée', WEEK: '7 derniers jours', MONTH: '30 derniers jours', CUSTOM: 'Choisir les dates' }

export function ReportDialog({ from: shownFrom, to: shownTo, onClose }) {
  const today = D.today()
  const [span, setSpan] = useState(shownFrom ? 'SHOWN' : 'WEEK')
  const [custom, setCustom] = useState([D.add(today, -6), today])
  const [name, setName] = useState(''); const [notes, setNotes] = useState(''); const [detail, setDetail] = useState(true)
  const [from, to] = span === 'SHOWN' ? [shownFrom, shownTo < today ? shownTo : today] : span === 'WEEK' ? [D.add(today, -6), today] : span === 'MONTH' ? [D.add(today, -29), today] : custom
  const days = to >= from ? D.diff(from, to) + 1 : 0
  return html`<${Dialog} title="Relevé pour un nutritionniste" onClose=${onClose} actions=${html`<button class="btn text" onClick=${onClose}>Annuler</button>
    <button class="btn text" disabled=${!days} onClick=${() => { onClose(); ui.push({ name: 'report', from, to, who: name, notes, detail }) }}>Voir le relevé</button>`}>
    <p class="small muted" style="margin-top:0">Ce que tu as mangé, les calories, protéines, glucides, lipides, fibres et sel, tes moyennes et ton poids. À imprimer, ou à enregistrer en PDF (Imprimer › Enregistrer en PDF) pour l'envoyer.</p>
    <div class="chips wrap" style="padding:0">${Object.entries(SPANS).filter(([k]) => k !== 'SHOWN' || shownFrom).map(([k, l]) => html`<${Chip} on=${span === k} onClick=${() => setSpan(k)}>${l}</${Chip}>`)}</div>
    ${span === 'CUSTOM' && html`<div class="row" style="gap:8px;margin-top:8px"><label class="field grow"><span class="lab">Du</span><input type="date" max=${today} value=${custom[0]} onChange=${e => e.target.value && setCustom([e.target.value, custom[1] < e.target.value ? e.target.value : custom[1]])} /></label>
      <label class="field grow"><span class="lab">Au</span><input type="date" max=${today} value=${custom[1]} onChange=${e => e.target.value && setCustom([custom[0] > e.target.value ? e.target.value : custom[0], e.target.value])} /></label></div>`}
    <div class="small primary" style="margin:8px 0">Du ${dmy(from)} au ${dmy(to)}${days ? ` · ${days} jour${days > 1 ? 's' : ''}` : ''}</div>
    <${Switch} checked=${detail} onChange=${setDetail} title="Détail des repas" subtitle="Chaque aliment, jour par jour, avec sa quantité" />
    <label class="field" style="margin-top:8px"><span class="lab">Nom sur le relevé (facultatif)</span><input value=${name} onInput=${e => setName(e.target.value)} /></label>
    <label class="field" style="margin-top:8px"><span class="lab">Remarques (facultatif)</span><textarea placeholder="Sport, sommeil, digestion, questions à poser…" value=${notes} onInput=${e => setNotes(e.target.value)}></textarea></label>
  </${Dialog}>`
}

export function ReportScreen({ from, to, who, notes, detail }) {
  const r = useMemo(() => Reports.build(store.tables.journal, store.weights(), from, to, D.today(), store.profile, store.goals, entryInfo(), who, notes, detail), [from, to])
  const s = r.stats; const pr = r.profile; const g = r.goals
  const pct = v => Math.round(v * 100) + ' %'
  const profileLine = [pr.sex && SEX[pr.sex], pr.age && `${pr.age} ans`, pr.h && `${pr.h} cm`, pr.w && `${n1(pr.w)} kg`, ACTIVITY[pr.act]?.[0] && 'activité : ' + ACTIVITY[pr.act][0].toLowerCase()].filter(Boolean).join(' · ')
  return html`<div class="page">
    <div class="no-print"><${TopBar} title="Relevé" onBack=${() => ui.back()}><button class="btn" onClick=${() => window.print()}><${Icon} n="print" size=${18} />Imprimer ou PDF</button></${TopBar}></div>
    <article class="report">
      <header><h1>Relevé alimentaire${r.name ? ' de ' + r.name : ''}</h1>
        <div>Du ${dmy(r.from)} au ${dmy(r.to)} · fait le ${dmy(r.made)} avec Nutrifood</div></header>
      <section><h2>Profil et objectifs</h2>
        ${profileLine && html`<p>${profileLine}</p>`}
        <p>Objectif : ${GOAL[pr.goal].toLowerCase()}${pr.diet !== 'ALL' ? ' · régime ' + DIET[pr.diet].toLowerCase() : ''}${pr.all.length ? ' · allergies : ' + pr.all.map(a => allergenLabel(a).toLowerCase()).join(', ') : ''}</p>
        <p>Objectifs du jour : ${g.kcal} kcal · protéines ${g.proteins} g · glucides ${g.carbs} g · lipides ${g.fat} g</p>
        ${r.notes && html`<p><b>Remarques :</b> ${r.notes}</p>`}</section>
      <section><h2>Moyennes par jour noté</h2>
        ${s.loggedDays === 0 ? html`<p>Aucun repas noté sur cette période.</p>` : html`
        <p>${s.loggedDays} jour${s.loggedDays > 1 ? 's' : ''} noté${s.loggedDays > 1 ? 's' : ''} sur ${s.days}.</p>
        <table><tbody>
          <tr><td>Énergie</td><td>${n0(s.avg.kcal)} kcal</td><td>objectif ${g.kcal}</td></tr>
          <tr><td>Protéines</td><td>${n0(s.avg.p)} g</td><td>${r.energy ? pct(r.energy.p) + ' de l\'énergie (repère 10–20 %)' : ''}</td></tr>
          <tr><td>Glucides</td><td>${n0(s.avg.g)} g</td><td>${r.energy ? pct(r.energy.g) + ' (repère 40–55 %)' : ''}</td></tr>
          <tr><td>dont sucres</td><td>${n0(s.avg.s)} g</td><td>au plus 50 g</td></tr>
          <tr><td>Lipides</td><td>${n0(s.avg.l)} g</td><td>${r.energy ? pct(r.energy.l) + ' (repère 35–40 %)' : ''}</td></tr>
          <tr><td>dont saturés</td><td>${n0(s.avg.ags)} g</td><td>au plus 20 g</td></tr>
          <tr><td>Fibres</td><td>${n0(s.avg.f)} g</td><td>au moins 30 g</td></tr>
          <tr><td>Sel</td><td>${n1(s.avg.sel)} g</td><td>au plus 5 g</td></tr>
          <tr><td>Fruits et légumes</td><td>${n0(s.fruitVegPerDay)} g</td><td>au moins 400 g</td></tr>
        </tbody></table>`}</section>
      ${(r.weights.length > 0 || r.weightBefore) && html`<section><h2>Poids</h2><p>${[...(r.weightBefore ? [r.weightBefore] : []), ...r.weights].map(w => `${D.fmt(w.day, { day: 'numeric', month: 'short' })} : ${n1(w.kg)} kg`).join(' · ')}</p></section>`}
      ${r.foods.length > 0 && html`<section><h2>Aliments les plus fréquents</h2><table><thead><tr><th>Aliment</th><th>Fois</th><th>kcal en tout</th></tr></thead><tbody>
        ${r.foods.slice(0, 20).map(f => html`<tr><td>${f.name}</td><td>${f.times}</td><td>${n0(f.kcal)}</td></tr>`)}</tbody></table></section>`}
      ${r.detail && html`<section><h2>Jour par jour</h2>${r.days.map(day => html`<div class="rday">
        <h3>${capitalize(D.fmt(day.day, { weekday: 'long', day: 'numeric', month: 'long' }))}<span>${day.total.kcal != null ? `${n0(day.total.kcal)} kcal · P ${n0(day.total.p)} g · G ${n0(day.total.g)} g · L ${n0(day.total.l)} g` : 'rien de noté'}</span></h3>
        ${day.meals.map(([m, list]) => html`<div class="rmeal"><b>${MEALS[m]}</b> : ${list.map(e => `${EntryEdit.baseName(e).trim()} (${Reports.amount(e)}${e.values.kcal != null ? ', ' + n0(e.values.kcal) + ' kcal' : ''})`).join(' ; ')}</div>`)}
      </div>`)}</section>`}
      <footer>Valeurs calculées d'après la table Ciqual (ANSES) et Open Food Facts, à partir de ce qui a été noté : ce sont des estimations.</footer>
    </article>
  </div>`
}
