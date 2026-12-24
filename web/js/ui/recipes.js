/* Recettes : accueil, recherche par nom ou par ingrédients, une recette, mode cuisine, mes recettes. */
import { html, useState, useMemo, useEffect, useRef } from '../vendor/preact-htm.js'
import { Icon, IconBtn, C, tint, Badge, Chip, Segmented, Hint, Tag, Lazy, Dialog, RecipeThumb, Img, TipRow, Spinner, Radio, Switch, ScreenTitle, LinkBtn } from './kit.js'
import { SharedPanel, useSharedRecipe } from './community.js'
import { ui, ideasSeed } from '../app-state.js'
import { store } from '../store.js'
import { data } from '../data.js'
import { community } from '../community.js'
import {
  RecipeSearch, RecipeNutrition, Text, Quantities, Advice, Dietary, KINDS, kindLook, imageUrl, imagePage, sourceUrl, ingredientsOf, capitalize, allergenLabel,
  profileComplete, recipeFacts, GOAL, DIET, MEALS, mealNow, D, N, encodeRecipe, parseRecipeFile,
} from '../core.js'
import { searchPhrase, phraseWarnings } from '../phrase.js'

// ---------------------------------------------------------------------------------------------- liste

const saved = { byIngredients: false, onlyMine: false, oneMissing: false, query: '', wanted: [], kind: null, veg: false, favOnly: false, cuisine: null, showAll: false, removed: [] }

export function RecipesScreen() {
  const [s, setS] = useState(saved)
  const set = patch => setS(old => { const n = { ...old, ...patch }; Object.assign(saved, n); return n })
  const [pickCuisine, setPickCuisine] = useState(false)
  const profile = store.profile
  const favorites = store.prefs.favorites

  // « Que cuisiner avec mon placard ? »
  useEffect(() => {
    if (ui.pantrySearch) { set({ byIngredients: true, onlyMine: true, wanted: ui.pantrySearch, query: '' }); ui.pantrySearch = null }
  }, [ui.pantrySearch])

  const filtering = s.kind != null || s.veg || s.favOnly || s.cuisine != null
  const home = !s.byIngredients && !s.query.trim() && !filtering && !s.showAll
  const clearAll = () => set({ kind: null, veg: false, favOnly: false, cuisine: null, showAll: false, query: '', removed: [] })
  const addWanted = v => {
    const t = v.trim().replace(/,$/, '')
    if (t && !s.wanted.some(w => Text.norm(w) === Text.norm(t))) set({ wanted: [...s.wanted, t], query: '' })
    else set({ query: '' })
  }

  // Une phrase se lit entière : pas de calcul à chaque lettre
  const [query, setQuery] = useState(s.query)
  useEffect(() => {
    if (s.byIngredients || !s.query.trim().includes(' ')) { setQuery(s.query); return }
    const t = setTimeout(() => setQuery(s.query), 200)
    return () => clearTimeout(t)
  }, [s.query, s.byIngredients])
  const hiding = profile.hide && (profile.all.length > 0 || profile.diet !== 'ALL')
  const results = useMemo(() => {
    if (home) return null
    const keep = r => (s.kind == null || r.kinds.includes(s.kind)) && (!s.veg || (data.facts.get(r.id)?.veg ?? Dietary.fits(r, 'VEGETARIAN'))) && (!s.favOnly || favorites.includes(r.id)) &&
      (s.cuisine == null || r.origins[0] === s.cuisine) && (!hiding || (() => {
        const f = data.facts.get(r.id); if (!f) return true
        return !f.allergens.some(a => profile.all.includes(a)) && (profile.diet === 'ALL' || (profile.diet === 'VEGETARIAN' ? f.veg : f.vegan))
      })())
    const ix = data.index.filter(x => keep(x.recipe))
    if (s.byIngredients && s.onlyMine) return { hits: RecipeSearch.onlyWith(ix, s.wanted, s.oneMissing ? 1 : 0), list: null }
    if (s.byIngredients) return { hits: RecipeSearch.byIngredients(ix, s.wanted), list: null }
    return { hits: [], found: searchPhrase(ix, s.query.trim() ? query : '', data.lexicon, r => data.facts.get(r.id) || recipeFacts(r, data.ciqual), s.removed) }
  }, [home, s.byIngredients, s.onlyMine, s.oneMissing, s.byIngredients ? s.wanted : query, !s.query.trim(), s.kind, s.veg, s.favOnly, s.cuisine, s.removed, favorites, data.all, hiding && profile])

  const suggestions = useMemo(() => {
    if (!s.byIngredients || s.query.length < 2) return []
    const q = Text.norm(s.query)
    return data.vocabulary.filter(v => { const n = Text.norm(v); return n.startsWith(q) || n.includes(' ' + q) }).slice(0, 8)
  }, [s.query, s.byIngredients])

  const pantry = store.pantry()
  const resetKey = JSON.stringify([s.byIngredients, s.onlyMine, s.oneMissing, s.byIngredients ? s.query : query, s.wanted, s.kind, s.veg, s.favOnly, s.cuisine, s.removed])
  useEffect(() => { if (!home) window.scrollTo(0, 0) }, [resetKey])

  return html`<div class="page wide">
    <${ScreenTitle} title="Recettes" />
    <div class="pad" style="padding-top:10px;padding-bottom:10px;max-width:720px">
      <${Segmented} options=${[[false, 'Par nom'], [true, 'Avec mes ingrédients']]} value=${s.byIngredients} onChange=${v => set({ byIngredients: v, query: '' })} />
    </div>
    <div class="pad" style="max-width:720px">
      <div class="search">
        <${Icon} n="search" />
        <input value=${s.query} enterkeyhint=${s.byIngredients ? 'done' : 'search'} aria-label=${s.byIngredients ? 'Un ingrédient' : "Nom d'une recette, ou phrase"}
          placeholder=${s.byIngredients ? 'Un ingrédient (banane, poulet…)' : 'Un nom, ou « rapide et sans four »'}
          onFocus=${() => !s.byIngredients && data.warm()}
          onInput=${e => { const v = e.target.value; if (s.byIngredients && v.endsWith(',')) addWanted(v); else set(v.trim() ? { query: v } : { query: v, removed: [] }) }}
          onKeyDown=${e => { if (e.key === 'Enter') { if (s.byIngredients) addWanted(s.query); else e.target.blur() } }} />
        ${s.query ? html`<${IconBtn} n="close" label="Effacer" onClick=${() => set({ query: '', removed: [] })} />`
          : s.byIngredients && pantry.length > 0 && html`<${IconBtn} n="pantry" label="Ajouter mon placard"
            onClick=${() => set({ wanted: [...s.wanted, ...pantry].filter((w, i, a) => a.findIndex(x => Text.norm(x) === Text.norm(w)) === i), onlyMine: true })} />`}
      </div>
    </div>
    ${home && html`<${CookingShortcuts} />`}
    ${s.byIngredients && html`
      ${suggestions.length > 0 && html`<div class="chips" style="padding-top:8px">${suggestions.map(v => html`<button class="chip" onClick=${() => addWanted(v)}>${v}</button>`)}</div>`}
      ${s.wanted.length > 0 && html`<div class="chips wrap" style="padding-top:8px">
        ${s.wanted.map(w => html`<button class="chip input" onClick=${() => set({ wanted: s.wanted.filter(x => x !== w) })} aria-label=${'Retirer ' + w}>${w}<${Icon} n="close" size=${16} /></button>`)}
        <button class="btn text" onClick=${() => set({ wanted: [] })}>Tout retirer</button></div>`}
      <div class="chips" style="padding-top:8px">
        <${Chip} on=${s.onlyMine} onClick=${() => set({ onlyMine: !s.onlyMine })}>Uniquement ce que j'ai</${Chip}>
        ${s.onlyMine && html`<${Chip} on=${s.oneMissing} onClick=${() => set({ oneMissing: !s.oneMissing })}>Il peut manquer 1 ingrédient</${Chip}>`}
      </div>`}
    ${!home && html`<div class="chips" style="padding-top:8px">
      ${!s.byIngredients && (filtering || s.showAll) && html`<button class="chip" onClick=${clearAll}><${Icon} n="back" size=${16} />Accueil</button>`}
      <${Chip} on=${s.favOnly} icon="heart" onClick=${() => set({ favOnly: !s.favOnly })}>Favoris</${Chip}>
      <${Chip} on=${s.cuisine != null} onClick=${() => (s.cuisine != null ? set({ cuisine: null }) : setPickCuisine(true))}>${s.cuisine ? 'Cuisine ' + s.cuisine : 'Cuisine du monde'}${s.cuisine && html`<${Icon} n="close" size=${16} />`}</${Chip}>
      <${Chip} on=${s.veg} onClick=${() => set({ veg: !s.veg })}>Végétarien</${Chip}>
      ${KINDS.map(k => html`<${Chip} on=${s.kind === k} onClick=${() => set({ kind: s.kind === k ? null : k })}>${k}</${Chip}>`)}
    </div>`}
    ${pickCuisine && html`<${CuisineDialog} onClose=${() => setPickCuisine(false)} onPick=${c => { set({ cuisine: c }); setPickCuisine(false) }} />`}
    ${home ? html`<${RecipesHome} onKind=${k => set({ kind: k })} onVeg=${() => set({ veg: true })} onFav=${() => set({ favOnly: true })}
        onCuisine=${c => set({ cuisine: c })} onPickCuisine=${() => setPickCuisine(true)} onAll=${() => set({ showAll: true })} />`
      : html`<${Results} s=${s} r=${results} resetKey=${resetKey} set=${set} />`}
  </div>`
}

/** Ce qu'on cherche le plus souvent en cuisine, à portée de pouce : semaine, mes recettes, placard, communauté. */
function CookingShortcuts() {
  const items = [['week', 'calendar', C.violet, 'Ma semaine'], ['myRecipes', 'book', C.berry, 'Mes recettes'], ['pantry', 'pantry', C.primary, 'Mon placard'],
    ...(community.available ? [['community', 'users', C.teal, 'Communauté']] : [])]
  return html`<div class="quick pad">${items.map(([name, icon, color, label]) => html`<button key=${name} onClick=${() => ui.push({ name })}>
    <${Badge} n=${icon} color=${color} /><span>${label}</span></button>`)}</div>`
}

function Results({ s, r, resetKey, set }) {
  if (s.byIngredients && !s.wanted.length) return html`<${Hint}>Ajoute un ou plusieurs ingrédients : les recettes qui les ont tous s'affichent en premier, puis celles qui en ont une partie.</${Hint}>`
  if (s.byIngredients && s.onlyMine) {
    if (!r.hits.length) return html`<${Hint}>Aucune recette faisable seulement avec ça (sel, poivre, eau et huile comptent comme toujours disponibles).${s.oneMissing ? '' : ' Essaie « Il peut manquer 1 ingrédient », ou ajoute d\'autres aliments à ton placard.'}</${Hint}>`
    const ready = r.hits.filter(h => !h.missing.length); const almost = r.hits.filter(h => h.missing.length)
    return html`<div>
      ${ready.length > 0 && html`<div class="section">Faisables avec ce que tu as (${ready.length})</div>`}
      <${Lazy} cls="rlist grid" items=${ready} resetKey=${resetKey} render=${h => html`<${RecipeRow} key=${'r' + h.recipe.id} r=${h.recipe} note=${'Avec ' + h.matched.join(', ')} />`} />
      ${almost.length > 0 && html`<div class="section">Il manque un ingrédient (${almost.length})</div>
        <${Lazy} cls="rlist grid" items=${almost} resetKey=${resetKey} render=${h => html`<${RecipeRow} key=${'a' + h.recipe.id} r=${h.recipe} note=${'Il manque : ' + h.missing.join(', ')} />`} />`}
    </div>`
  }
  if (s.byIngredients) {
    if (!r.hits.length) return html`<${Hint}>Aucune recette avec ces ingrédients. Essaie un nom plus simple (« poulet » plutôt que « blanc de poulet »).</${Hint}>`
    const complete = r.hits.filter(h => !h.missing.length); const partial = r.hits.filter(h => h.missing.length)
    return html`<div>
      ${s.wanted.length > 1 && html`<div class="section">${complete.length ? `Avec tous tes ingrédients (${complete.length})` : 'Aucune recette avec tout'}</div>`}
      <${Lazy} cls="rlist grid" items=${complete} resetKey=${resetKey} render=${h => html`<${RecipeRow} key=${'c' + h.recipe.id} r=${h.recipe} />`} />
      ${partial.length > 0 && html`<div class="section">Avec une partie (${partial.length})</div>
        <${Lazy} cls="rlist grid" items=${partial} resetKey=${resetKey} render=${h => html`<${RecipeRow} key=${'p' + h.recipe.id} r=${h.recipe} note=${'Avec ' + h.matched.join(', ') + ' · sans ' + h.missing.join(', ')} />`} />`}
    </div>`
  }
  const p = r.found
  if (p.phrase) return html`<${PhraseResults} s=${s} p=${p} resetKey=${resetKey} set=${set} />`
  if (!p.named.length) return html`<${Hint}>Aucune recette ne correspond.</${Hint}>`
  return html`<div>
    <div class="small muted" style="padding:6px 20px">${p.named.length} recette${p.named.length > 1 ? 's' : ''}</div>
    <${Lazy} cls="rlist grid" items=${p.named} resetKey=${resetKey} render=${x => html`<${RecipeRow} key=${x.id} r=${x} />`} />
  </div>`
}

export function RecipeRow({ r, note }) {
  const fav = store.isFavorite(r.id)
  const stop = f => e => { e.stopPropagation(); f() }
  return html`<div class="rrow" onClick=${() => ui.push({ name: 'recipe', id: r.id })} role="link" tabindex="0" onKeyDown=${e => e.key === 'Enter' && ui.push({ name: 'recipe', id: r.id })}>
    <${RecipeThumb} r=${r} size=${56} />
    <div class="grow">
      <div class="t clamp2">${r.title}</div>
      ${r.altTitle && html`<div class="alt clip">≈ ${r.altTitle}</div>`}
      <div class=${'s clamp2' + (note ? ' note' : '')}>${note || [r.kinds[0], r.origins[0] && capitalize(r.origins[0]), `${ingredientsOf(r).length} ingrédients`, r.own && 'ma recette'].filter(Boolean).join(' · ')}</div>
    </div>
    <${IconBtn} n="cartplus" cls="muted" label="Ajouter les ingrédients aux courses" onClick=${stop(() => ui.addToShopping(r, ingredientsOf(r).map(l => l.text), 1))} />
    <${IconBtn} n="heart" cls=${fav ? 'fav' : 'muted'} fill=${fav} label=${fav ? 'Retirer des favoris' : 'Ajouter aux favoris'} onClick=${stop(() => store.toggleFavorite(r.id))} />
  </div>`
}

/** Recherche par phrase : ce qui a été compris (chaque demande se retire d'une croix), puis noms, recettes qui conviennent, à vérifier. */
function PhraseResults({ s, p, resetKey, set }) {
  const applied = c => c.type !== 'IGNORED' && c.type !== 'UNKNOWN'
  const used = p.criteria.filter(applied), lost = p.criteria.filter(c => !applied(c))
  const rows = (list, k) => html`<${Lazy} cls="rlist grid" items=${list} resetKey=${resetKey} render=${x => html`<${RecipeRow} key=${k + x.id} r=${x} note=${p.notes[x.id]} />`} />`
  return html`<div>
    <div style="padding-top:8px">
      ${used.length > 0 && html`<div class="small muted" style="padding:0 20px">Compris (touche pour retirer) :</div>`}
      <div class="chips wrap" style="padding-top:6px">
        ${used.map(c => html`<button class="chip input" key=${c.id} onClick=${() => set({ removed: [...s.removed, c.id] })} aria-label=${'Retirer ' + c.label}>${c.label}<${Icon} n="close" size=${16} /></button>`)}
        ${p.reduced && html`<button class="btn text" onClick=${() => set({ removed: [] })}>Tout remettre</button>`}</div>
      ${lost.length > 0 && html`<div class="small muted" style="padding:6px 20px 0">Pas pris en compte : ${lost.map(c => c.label).join(', ')}</div>`}
      ${phraseWarnings(p.criteria).map(w => html`<div class="pad" style="padding-top:8px"><div class="small phrase-warn"><span>⚠️</span><span>${w}</span></div></div>`)}
    </div>
    ${p.named.length > 0 && html`<div class="section">Avec ces mots dans le nom (${p.named.length})</div>${rows(p.named, 'n')}`}
    ${p.sure.length > 0 && html`<div class="section">Ce qui correspond (${p.sure.length})</div>${rows(p.sure, 's')}`}
    ${p.unsure.length > 0 && html`<div class="section">À vérifier (${p.unsure.length})</div>
      <div class="small muted" style="padding:0 20px 6px">Le reste correspond, mais la recette ne précise pas tout.</div>${rows(p.unsure, 'u')}`}
    ${!p.named.length && !p.sure.length && !p.unsure.length && html`<${Hint}>${used.length ? 'Aucune recette ne réunit tout ça. Retire une des demandes ci-dessus.' : 'Plus rien à chercher : remets ce que tu as retiré, ou écris autre chose.'}</${Hint}>`}
  </div>`
}

function CuisineDialog({ onClose, onPick }) {
  const [filter, setFilter] = useState('')
  const counts = useMemo(() => {
    const m = new Map(); for (const r of data.all) { const o = r.origins[0]; if (o) m.set(o, (m.get(o) || 0) + 1) }
    return [...m].sort((a, b) => (Text.norm(a[0]) < Text.norm(b[0]) ? -1 : 1))
  }, [])
  const list = counts.filter(([k]) => !filter.trim() || Text.norm(k).includes(Text.norm(filter)))
  return html`<${Dialog} title="Cuisine du monde" onClose=${onClose} actions=${html`<button class="btn text" onClick=${onClose}>Annuler</button>`}>
    <label class="field"><input placeholder="Chercher (indienne, japonaise…)" value=${filter} onInput=${e => setFilter(e.target.value)} /></label>
    <div style="margin-top:8px">${list.map(([k, n]) => html`<div class="list-row" style="padding:12px 4px" onClick=${() => onPick(k)}><span class="grow">${capitalize(k)}</span><span class="muted">${n}</span></div>`)}</div>
  </${Dialog}>`
}

/** Accueil : mon objectif, idées pour aujourd'hui, catégories à parcourir. */
function RecipesHome({ onKind, onVeg, onFav, onCuisine, onPickCuisine, onAll }) {
  const profile = store.profile; const goals = store.goals
  const today = N.sum(store.entries(D.today()).map(e => e.values))
  const kcalLeft = goals.kcal - (today.kcal ?? 0); const protLeft = goals.proteins - (today.p ?? 0)
  const ideas = useMemo(() => Advice.recipes(data.all, data.facts, profile, kcalLeft, protLeft, D.today(), ideasSeed(), 12).map(x => x[0]),
    [data.all, profile, D.today(), Math.trunc(kcalLeft / 50), Math.trunc(protLeft / 10)])
  const cuisines = useMemo(() => {
    const m = new Map(); for (const r of data.all) { const o = r.origins[0]; if (o) m.set(o, (m.get(o) || 0) + 1) }
    return [...m].sort((a, b) => b[1] - a[1]).slice(0, 12).map(x => x[0])
  }, [data.all])
  const favs = store.prefs.favorites.length
  const complete = profileComplete(profile)
  return html`<div style="padding-top:6px">
    <div class="pad" style="max-width:720px"><div class="card primary-c click" onClick=${() => ui.push({ name: complete ? 'advice' : 'profile' })}>
      <div class="row"><${Badge} n="flag" color=${C.primary} />
        <div class="grow"><div class="bold">${complete ? 'Objectif : ' + GOAL[profile.goal].toLowerCase() : 'Règle ton objectif'}</div>
          <div class="small">${!complete ? 'Poids, taille, objectif, allergies : pour des idées et des conseils adaptés'
            : "Aujourd'hui : " + (kcalLeft >= 0 ? `encore ${Math.trunc(kcalLeft)} kcal` : `${Math.trunc(-kcalLeft)} kcal de plus`) + (protLeft > 0 ? ` et ${Math.trunc(protLeft)} g de protéines` : ', protéines atteintes')}</div></div>
        <${Icon} n="right" /></div></div></div>
    <div class="section">${profile.goal === 'MAINTAIN' ? "Idées pour aujourd'hui" : 'Idées pour ' + GOAL[profile.goal].charAt(0).toLowerCase() + GOAL[profile.goal].slice(1)}</div>
    ${ideas.length > 0 && html`<div class="small muted pad20" style="margin-bottom:8px">De nouvelles idées chaque jour, choisies pour toi.</div>`}
    ${ideas.length ? html`<div class="hscroll">${ideas.map(r => html`<${RecipeCard} key=${r.id} r=${r} kcal=${data.facts.get(r.id)?.kcal} />`)}</div>`
      : html`<div class="small muted pad20">Pas d'idée qui tienne dans ce qu'il reste aujourd'hui.</div>`}
    <div class="section">Parcourir</div>
    <div class="chips wrap">
      ${favs > 0 && html`<button class="tile" onClick=${onFav}>❤️ Favoris (${favs})</button>`}
      <button class="tile" onClick=${onVeg}>🥕 Végétarien</button>
      ${KINDS.map(k => html`<button class="tile" onClick=${() => onKind(k)}>${kindLook(k)[1]} ${k}</button>`)}
    </div>
    <div class="section">Cuisines du monde</div>
    <div class="chips wrap">
      ${cuisines.map(k => html`<button class="chip" onClick=${() => onCuisine(k)}>${capitalize(k)}</button>`)}
      <button class="chip" onClick=${onPickCuisine}><${Icon} n="search" size=${16} />Toutes les cuisines…</button>
    </div>
    <div style="padding:16px"><button class="btn text" onClick=${onAll}><${Icon} n="book" size=${18} />Voir toutes les recettes (${data.all.length})</button></div>
  </div>`
}

function RecipeCard({ r, kcal }) {
  const [bg, emoji] = kindLook(r.kinds[0])
  return html`<div class="rcard" onClick=${() => ui.push({ name: 'recipe', id: r.id })} role="link" tabindex="0">
    <div class="img" style=${`background:${tint(bg, 45)}`}><span style="font-size:40px">${emoji}</span><${Img} src=${imageUrl(r, 400)} /></div>
    <div class="t clamp2">${r.altTitle || r.title}</div>
    ${kcal != null && html`<div style="margin-top:4px"><${Tag} text=${`≈ ${Math.trunc(kcal)} kcal / part`} /></div>`}
  </div>`
}

// ---------------------------------------------------------------------------------------------- une recette

export function RecipeScreen({ id }) {
  const loading = useSharedRecipe(id)
  const r = data.get(id)
  const estimate = useMemo(() => (r ? ui.nutrition(r) : null), [r])
  // Les quantités de la recette sont pour [base] parts ; [chosen] : ce que la personne a choisi avec − / +
  const base = useMemo(() => (r ? RecipeNutrition.base(r, estimate) : { count: 4, word: 'personne' }), [r, estimate])
  const [chosen, setServings] = useState(null)
  const servings = chosen ?? base.count
  const many = n => `${n} ${base.word}${n > 1 ? 's' : ''}`
  const [checked, setChecked] = useState(new Set())
  const [dialog, setDialog] = useState(null)
  if (!r && loading === 'loading') return html`<div class="page"><${TopBarBack} title="" /><div style="display:grid;place-items:center;padding:40px"><${Spinner} /></div></div>`
  if (!r) return html`<div class="page"><${TopBarBack} title="" /><${Hint}>Cette recette n'existe plus.</${Hint}></div>`
  const factor = servings / base.count
  const fav = store.isFavorite(r.id)
  const profile = store.profile
  const mine = [...Dietary.allergensOf(r)].filter(a => profile.all.includes(a))
  const dietOk = Dietary.fits(r, profile.diet)
  const toggle = i => setChecked(old => { const n = new Set(old); n.has(i) ? n.delete(i) : n.add(i); return n })

  const share = async () => {
    let text = `${r.title}\n\nIngrédients (pour ${many(servings)}) :\n`
    r.lines.forEach(l => { text += l.header ? `\n${l.text} :\n` : `• ${Quantities.scale(l.text, factor)}\n` })
    text += '\nPréparation :\n'
    let n = 0; r.steps.forEach(s => { text += s.header ? `\n${s.text} :\n` : `${++n}. ${s.text}\n` })
    const src = sourceUrl(r); if (src) text += `\n${src}\n`
    try { if (navigator.share) await navigator.share({ title: r.title, text }); else { await navigator.clipboard.writeText(text); ui.say('Recette copiée') } } catch { /* annulé */ }
  }

  const meta = [r.kinds[0], r.origins[0] && 'Cuisine ' + r.origins[0] + (r.origins[1] ? ` (${r.origins[1]})` : ''), r.minutes && Quantities.formatDuration(r.minutes * 60), ...Dietary.shownTags(r)].filter(Boolean)
  const e = estimate?.reliable ? estimate : null
  let stepNo = 0
  const src = sourceUrl(r)
  const srcText = r.own ? 'Source : ' + src
    : r.id.startsWith('en-') ? "Recette du Cookbook de Wikibooks (licence CC BY-SA), traduite automatiquement de l'anglais."
    : r.id.startsWith('es-') ? "Recette de Wikilibros (licence CC BY-SA), traduite automatiquement de l'espagnol."
    : r.id.startsWith('it-') ? "Recette de Wikibooks en italien (licence CC BY-SA), traduite automatiquement."
    : r.id.startsWith('de-') ? "Recette du Kochbuch de Wikibooks (licence CC BY-SA), traduite automatiquement de l'allemand."
    : "Recette de Wikilivres (licence CC BY-SA)."

  return html`<div class="page wide full">
    <div class="topbar"><${IconBtn} n="back" label="Retour" onClick=${() => ui.back()} /><h2></h2>
      <${IconBtn} n="heart" cls=${fav ? 'fav' : ''} fill=${fav} label=${fav ? 'Retirer des favoris' : 'Ajouter aux favoris'} onClick=${() => store.toggleFavorite(r.id)} />
      ${r.own && community.available && html`<${IconBtn} n="upload" label=${community.publishedId(r.id) ? 'Mettre à jour sur la communauté' : 'Publier pour la communauté'} onClick=${() => setDialog('publish')} />`}
      ${r.own && html`<${IconBtn} n="edit" label="Modifier" onClick=${() => ui.push({ name: 'editRecipe', id: r.id })} />`}
      ${r.own && html`<${IconBtn} n="trash" label="Supprimer" onClick=${() => setDialog('delete')} />`}
    </div>
    <div class="recipe-cols pad">
      <div class="sticky">
        <${Img} src=${imageUrl(r, 900)} cls="hero" />
        ${imagePage(r) && html`<div class="photo-note"><span>${r.similar ? "Photo d'un plat semblable" : 'Photo : Wikimedia Commons'}</span>
          <a class="mini-btn" href=${imagePage(r)} target="_blank" rel="noopener"><${Icon} n="image" size=${16} />Auteur de la photo</a></div>`}
        <div class="recipe-head">
          <h1>${r.title}</h1>
          ${r.altTitle && html`<div class="muted" style="font-style:italic;font-size:14px">≈ ${r.altTitle} (traduction automatique du nom)</div>`}
          ${meta.length > 0 && html`<div class="muted" style="font-size:14px">${meta.join(' · ')}</div>`}
          ${r.description && html`<p style="font-size:15px;margin:8px 0 0">${r.description}</p>`}
          <div class="actions-row">
            <button class="mini-btn" onClick=${() => setDialog('plan')}><${Icon} n="calendar" size=${16} />Prévoir un jour</button>
            <button class="mini-btn" onClick=${share}><${Icon} n="share" size=${16} />Partager</button>
            ${!r.own && community.available && html`<button class="mini-btn" onClick=${() => ui.push({ name: 'suggest', id: r.id })}><${Icon} n="edit" size=${16} />Proposer une correction</button>`}
          </div>
        </div>
        ${mine.length > 0 && html`<${TipRow} tip=${{ level: 'BAD', text: 'Contient : ' + mine.map(a => allergenLabel(a).toLowerCase()).join(', ') + ' (tes allergies)' }} />`}
        ${!dietOk && html`<${TipRow} tip=${{ level: 'WARN', text: `Pas ${DIET[profile.diet].toLowerCase()} d'après ses ingrédients` }} />`}
        ${e && html`<div class="nutri-box">
          <div class="center small bold primary" style="margin-bottom:6px">Pour ${many(servings)}</div>
          <div class="cells">${[['kcal', e.perServing.kcal, ''], ['protéines', e.perServing.p, 'g'], ['glucides', e.perServing.g, 'g'], ['lipides', e.perServing.l, 'g']].map(([l, v, u]) =>
            html`<div class="cell"><div class="v">${v == null ? '—' : Math.round(v * servings) + u}</div><div class="l">${l}</div></div>`)}</div>
        </div>
        <div class="xsmall muted" style="margin-top:4px">${servings > 1 && e.perServing.kcal != null ? `Soit ${Math.round(e.perServing.kcal)} kcal par ${base.word}. ` : ''}Estimé à partir de ${e.known} ingrédient${e.known > 1 ? 's' : ''} sur ${e.total} (table Ciqual).</div>`}

        <div class="row" style="margin-top:16px"><h2 class="grow" style="font-size:20px;font-weight:600">Ingrédients</h2>
          <${IconBtn} n="minus" label=${`Moins de ${base.word}s`} onClick=${() => servings > 1 && setServings(servings - 1)} />
          <span style="font-weight:500">${base.word === 'part' ? many(servings) : servings + ' pers.'}</span>
          <${IconBtn} n="plus" label=${`Plus de ${base.word}s`} onClick=${() => servings < 100 && setServings(servings + 1)} /></div>
        ${base.note && html`<div class="xsmall muted">${base.note}</div>`}
        ${r.lines.map((l, i) => (l.header ? html`<div class="subhead">${l.text}</div>`
          : html`<label class=${'ing' + (checked.has(i) ? ' done' : '')}><input type="checkbox" class="check" checked=${checked.has(i)} onChange=${() => toggle(i)} /><span>${Quantities.scale(l.text, factor)}</span></label>`))}
        <div style="margin-top:8px"><button class="btn tonal" onClick=${() => ui.addToShopping(r, r.lines.filter((l, i) => !l.header && !checked.has(i)).map(l => l.text), factor)}>
          <${Icon} n="cart" size=${18} />${checked.size ? 'Ajouter ce qui manque' : 'Ajouter aux courses'}</button></div>
        ${checked.size > 0 && html`<div class="xsmall muted" style="margin-top:4px">Coche ce que tu as déjà : seul le reste part dans les courses.</div>`}
      </div>
      <div>
        <h2 style="font-size:20px;font-weight:600;margin:20px 0 4px">Préparation</h2>
        ${r.steps.map(s => (s.header ? html`<div class="subhead">${s.text}</div>`
          : html`<div class="step"><div class="num">${++stepNo}</div><div class="txt">${s.text}</div></div>`))}
        ${r.tips.length > 0 && html`<h2 style="font-size:20px;font-weight:600;margin:16px 0 4px">Conseils</h2>${r.tips.map(t => html`<p style="margin:4px 0;font-size:15px">• ${t}</p>`)}`}
        ${src && !r.shared && html`<div style="margin-top:20px"><p class="xsmall muted" style="margin:0 0 8px">${srcText}</p>
          <${LinkBtn} href=${src}>${r.own ? "Ouvrir la page d'origine" : "Voir la recette d'origine"}</${LinkBtn}></div>`}
        ${r.shared && html`<${SharedPanel} r=${r} key=${r.shared.id} />`}
        ${r.corrected && html`<p class="xsmall muted" style="margin-top:12px">Recette corrigée grâce aux propositions de la communauté.
          ${community.staff && html` <button class="btn text" style="margin-top:6px" onClick=${() => community.resetOverride(r.id).then(async () => { data.applyOverrides(await community.overrides()); data.refresh(); ui.say("Recette remise à l'origine"); ui.redraw() }, e => ui.say(e.message))}>Annuler les corrections</button>`}</p>`}
        <div style="height:100px"></div>
      </div>
    </div>
    <div class="bottom-actions"><div>
      <button class="btn outline" onClick=${() => setDialog('eat')}>J'en ai mangé</button>
      <button class="btn" onClick=${() => ui.push({ name: 'cook', id: r.id, servings, base: base.count, word: base.word })}>Cuisiner</button>
    </div></div>
    ${dialog === 'eat' && html`<${EatDialog} onClose=${() => setDialog(null)} onDone=${(day, meal, p) => { ui.ateRecipe(r, day, meal, p); setDialog(null) }} />`}
    ${dialog === 'plan' && html`<${PlanDialog} base=${servings} word=${base.word} onClose=${() => setDialog(null)} onDone=${(day, meal, n) => { store.addPlan(day, meal, r.id, n); ui.say('Ajouté à la semaine'); setDialog(null) }} />`}
    ${dialog === 'publish' && html`<${PublishDialog} r=${r} onClose=${() => setDialog(null)} />`}
    ${dialog === 'delete' && html`<${Dialog} title=${`Supprimer « ${r.title} » ?`} onClose=${() => setDialog(null)} actions=${html`
      <button class="btn text" onClick=${() => setDialog(null)}>Annuler</button>
      <button class="btn text" style="color:var(--error)" onClick=${() => { setDialog(null); store.deleteOwn(r.id); data.refresh(); ui.back() }}>Supprimer</button>`}>
      <p>Cette recette sera retirée de Nutrifood.</p></${Dialog}>`}
  </div>`
}

function TopBarBack({ title }) { return html`<div class="topbar"><${IconBtn} n="back" label="Retour" onClick=${() => ui.back()} /><h2>${title}</h2></div>` }

/** « J'en ai mangé » : quel repas, combien de parts. */
export function EatDialog({ onClose, onDone }) {
  const [meal, setMeal] = useState(mealNow())
  const [portions, setPortions] = useState(1)
  return html`<${Dialog} title="Ajouter au journal" onClose=${onClose} actions=${html`<button class="btn text" onClick=${onClose}>Annuler</button><button class="btn text" onClick=${() => onDone(D.today(), meal, portions)}>Ajouter</button>`}>
    ${MEALS.map((n, i) => html`<${Radio} name="meal" checked=${meal === i} onChange=${() => setMeal(i)}>${n}</${Radio}>`)}
    <div class="row" style="margin-top:8px"><span class="grow">Parts</span>
      <${IconBtn} n="minus" label="Moins" onClick=${() => portions > 0.5 && setPortions(portions - 0.5)} />
      <span style="font-size:18px">${Quantities.format(portions)}</span>
      <${IconBtn} n="plus" label="Plus" onClick=${() => setPortions(portions + 0.5)} /></div>
  </${Dialog}>`
}

/** Prévoir la recette un jour (aujourd'hui et les 13 jours suivants). */
function PlanDialog({ base, word, onClose, onDone }) {
  const days = useMemo(() => Array.from({ length: 14 }, (_, i) => D.add(D.today(), i)), [])
  const [day, setDay] = useState(days[0]); const [meal, setMeal] = useState(2); const [n, setN] = useState(base)
  return html`<${Dialog} title="Prévoir cette recette" onClose=${onClose} actions=${html`<button class="btn text" onClick=${onClose}>Annuler</button><button class="btn text" onClick=${() => onDone(day, meal, n)}>Prévoir</button>`}>
    <div class="chips wrap" style="padding:0">${days.map(d => html`<${Chip} on=${day === d} onClick=${() => setDay(d)}>${d === days[0] ? "Aujourd'hui" : D.fmt(d, { weekday: 'short', day: 'numeric', month: 'short' })}</${Chip}>`)}</div>
    <div class="chips wrap" style="padding:8px 0 0">${[1, 2].map(i => html`<${Chip} on=${meal === i} onClick=${() => setMeal(i)}>${MEALS[i]}</${Chip}>`)}</div>
    <div class="row" style="margin-top:8px"><span class="grow">${word === 'part' ? 'Parts' : 'Personnes'}</span>
      <${IconBtn} n="minus" label="Moins" onClick=${() => n > 1 && setN(n - 1)} /><span style="font-size:18px">${n}</span><${IconBtn} n="plus" label="Plus" onClick=${() => setN(n + 1)} /></div>
  </${Dialog}>`
}

// ---------------------------------------------------------------------------------------------- mode cuisine

export function CookScreen({ id, servings: asked, base: from, word }) {
  const r = data.get(id)
  // Page rouverte sans ces informations (rechargement) : on les recalcule
  const known = useMemo(() => (r && !(from > 0) ? RecipeNutrition.base(r, ui.nutrition(r)) : { count: from, word: word ?? 'personne' }), [r, from])
  const servings = asked > 0 ? asked : known.count ?? 4
  const [page, setPage] = useState(0)
  const [timers, setTimers] = useState([])
  const [, tick] = useState(0)
  const swipe = useRef(null)
  // Écran toujours allumé pendant la cuisine (si le navigateur le permet)
  useEffect(() => {
    let lock = null
    const take = async () => { try { lock = await navigator.wakeLock?.request('screen') } catch { /* refusé */ } }
    take()
    const vis = () => { if (document.visibilityState === 'visible') take() }
    document.addEventListener('visibilitychange', vis)
    return () => { document.removeEventListener('visibilitychange', vis); try { lock?.release() } catch { /* déjà relâché */ } }
  }, [])
  useEffect(() => {
    if (!timers.length) return
    const t = setInterval(() => {
      tick(x => x + 1)
      setTimers(list => list.map(tm => {
        if (!tm.rang && Date.now() - tm.start >= tm.seconds * 1000) { ring(); return { ...tm, rang: true } }
        return tm
      }))
    }, 250)
    return () => clearInterval(t)
  }, [timers.length])
  useEffect(() => { window.scrollTo(0, 0) }, [page])
  if (!r) return null
  const factor = servings / (known.count ?? 4)
  const pages = []
  let header = null
  r.steps.forEach(s => { if (s.header) header = s.text; else { pages.push([header, s.text]); header = null } })
  const total = pages.length
  const go = p => setPage(Math.max(0, Math.min(total, p)))
  const onTouchStart = e => { swipe.current = e.touches[0].clientX }
  const onTouchEnd = e => {
    if (swipe.current == null) return
    const dx = e.changedTouches[0].clientX - swipe.current; swipe.current = null
    if (Math.abs(dx) > 60) go(page + (dx < 0 ? 1 : -1))
  }
  return html`<div class="cook" onTouchStart=${onTouchStart} onTouchEnd=${onTouchEnd}>
    <${TopBarBack} title=${r.title} />
    ${timers.length > 0 && html`<div class="chips wrap">${timers.map(t => {
      const left = Math.round(t.seconds - (Date.now() - t.start) / 1000)
      return html`<button class="chip" style=${left <= 0 ? 'color:var(--error);font-weight:700' : ''} onClick=${() => setTimers(timers.filter(x => x !== t))}>
        <${Icon} n="timer" size=${18} />${left > 0 ? `${t.label} · ${Quantities.formatDuration(left)}` : `${t.label} · terminé !`} ✕</button>`
    })}</div>`}
    <div class="body">
      ${page === 0 ? html`<h2 style="font-size:24px">Ingrédients pour ${servings} ${known.word}${servings > 1 ? 's' : ''}</h2>
        ${r.lines.map(l => html`<div class="ingl" style=${l.header ? 'font-weight:600' : ''}>${l.header ? l.text : '• ' + Quantities.scale(l.text, factor)}</div>`)}`
      : html`<div class="primary">Étape ${page} sur ${total}</div>
        ${pages[page - 1][0] && html`<div style="font-size:18px;font-weight:600;margin-top:4px">${pages[page - 1][0]}</div>`}
        <p class="big" style="margin-top:12px">${pages[page - 1][1]}</p>
        <div class="chips wrap" style="padding:16px 0 0">${Quantities.durations(pages[page - 1][1]).map(d => html`<button class="chip" onClick=${() => { unlockAudio(); setTimers([...timers, { label: `Étape ${page}`, seconds: d, start: Date.now() }]) }}>
          <${Icon} n="timer" size=${18} />Minuteur ${Quantities.formatDuration(d)}</button>`)}</div>`}
    </div>
    <div class="dots">${Array.from({ length: total + 1 }, (_, i) => html`<span class=${i === page ? 'on' : ''}></span>`)}</div>
    <div class="nav">
      <button class="btn outline big" disabled=${page === 0} onClick=${() => go(page - 1)}>Précédent</button>
      ${page < total ? html`<button class="btn big" onClick=${() => go(page + 1)}>${page === 0 ? 'Commencer' : 'Suivant'}</button>`
        : html`<button class="btn big" onClick=${() => { ui.say('Bon appétit !'); ui.back() }}>Terminé</button>`}
    </div>
  </div>`
}

// Sonnerie du minuteur (le son doit être « débloqué » par un geste sur iPhone)
let audio = null
function unlockAudio() { try { audio ||= new (window.AudioContext || window.webkitAudioContext)(); audio.resume() } catch { /* pas de son */ } }
function ring() {
  try { navigator.vibrate?.([500, 300, 500, 300, 500]) } catch { /* pas de vibreur */ }
  if (!audio) return
  for (let i = 0; i < 6; i++) {
    const o = audio.createOscillator(); const g = audio.createGain()
    o.frequency.value = i % 2 ? 660 : 880; o.connect(g); g.connect(audio.destination)
    const t = audio.currentTime + i * 0.4
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(0.4, t + 0.02); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.3)
    o.start(t); o.stop(t + 0.32)
  }
}

// ---------------------------------------------------------------------------------------------- mes recettes

export function MyRecipesScreen() {
  const own = data.all.filter(r => r.own)
  const file = useRef()
  const importFile = async f => {
    try {
      const list = parseRecipeFile(await f.text())
      if (!list.length) throw new Error('Aucune recette dans ce fichier')
      const n = store.saveOwn(list); data.refresh()
      ui.say(n === 1 ? '1 recette importée' : `${n} recettes importées`)
    } catch (e) { ui.say('Import impossible : ' + e.message) }
  }
  const exportFile = () => {
    download('mes-recettes.json', JSON.stringify(own.map(encodeRecipe)), 'application/json')
    ui.say(`${own.length} recettes exportées`)
  }
  return html`<div class="page">
    <${TopBarBack} title="Mes recettes" />
    <div class="col pad">
      <button class="btn block" onClick=${() => ui.push({ name: 'editRecipe', id: null })}>Écrire une recette</button>
      <button class="btn outline block" onClick=${() => file.current.click()}>Importer un fichier de recettes (.json)</button>
      ${own.length > 0 && html`<button class="btn outline block" onClick=${exportFile}>${own.length === 1 ? 'Exporter ma recette' : `Exporter mes ${own.length} recettes`}</button>`}
      <input type="file" accept=".json,application/json,text/plain" ref=${file} class="hidden" onChange=${e => { const f = e.target.files[0]; if (f) importFile(f); e.target.value = '' }} />
      <p class="small muted" style="margin:0">Le fichier peut venir de l'appli Android (Exporter), ou de tes livres de cuisine convertis au format décrit sur la page du projet.
        L'import depuis un lien (Marmiton, 750g…) n'existe que dans l'appli Android : un site ne peut pas lire les pages d'autres sites.</p>
    </div>
    ${own.length ? html`<div class="section">${own.length} recette${own.length > 1 ? 's' : ''}</div>` : html`<${Hint}>Aucune recette à toi pour l'instant.</${Hint}>`}
    <div class="rlist">${own.map(r => html`<div class="rrow" onClick=${() => ui.push({ name: 'recipe', id: r.id })}><${RecipeThumb} r=${r} size=${48} /><div class="grow">${r.title}</div></div>`)}</div>
  </div>`
}

export function download(name, text, type) {
  const a = document.createElement('a')
  a.href = URL.createObjectURL(new Blob([text], { type }))
  a.download = name
  document.body.appendChild(a); a.click(); a.remove()
  setTimeout(() => URL.revokeObjectURL(a.href), 4000)
}

/** Écrire ou modifier une recette à soi. */
export function EditRecipeScreen({ id }) {
  const old = id ? data.get(id) : null
  const [title, setTitle] = useState(old?.title ?? '')
  const [servings, setServings] = useState(String(old?.servings ?? 4))
  const [kind, setKind] = useState(old?.kinds[0] ?? null)
  const [ingredients, setIngredients] = useState(old ? old.lines.map(l => (l.header ? '# ' + l.text : l.text)).join('\n') : '')
  const [steps, setSteps] = useState(old ? old.steps.map(s => (s.header ? '# ' + s.text : s.text)).join('\n') : '')
  const ok = title.trim() && ingredients.trim() && steps.trim()
  const save = () => {
    const n = Number(servings)
    const r = {
      id: old?.id ?? ('ma-' + Text.slug(title) + '-' + Date.now().toString(36)), title: title.trim(), kinds: kind ? [kind] : [],
      lines: ingredients.split('\n').map(l => l.trim()).filter(Boolean).map(l => (l.startsWith('#') ? { text: l.replace(/^[#\s]+/, ''), keys: [], header: true } : { text: l.replace(/^[-•*\s]+/, ''), keys: [], header: false })),
      steps: steps.split('\n').map(l => l.trim()).filter(Boolean).map(l => (l.startsWith('#') ? { text: l.replace(/^[#\s]+/, ''), header: true } : { text: l.replace(/^\d+[.)]\s*/, ''), header: false })),
      servings: n >= 1 && n <= 100 ? n : null, description: old?.description ?? null, image: old?.image ?? null, tips: old?.tips ?? [],
      source: old?.source ?? null, own: true, tags: old?.tags ?? [], origins: old?.origins ?? [], minutes: old?.minutes ?? null, altTitle: old?.altTitle ?? null,
    }
    store.saveOwn([r]); data.refresh(); ui.say('Recette enregistrée'); ui.back()
  }
  return html`<div class="page">
    <div class="topbar"><${IconBtn} n="back" label="Retour" onClick=${() => ui.back()} /><h2>${old ? 'Modifier' : 'Nouvelle recette'}</h2>
      <button class="btn text" disabled=${!ok} onClick=${save}>Enregistrer</button></div>
    <div class="col pad">
      <label class="field"><span class="lab">Nom</span><input value=${title} onInput=${e => setTitle(e.target.value)} /></label>
      <label class="field" style="max-width:160px"><span class="lab">Personnes</span><input inputmode="numeric" value=${servings} onInput=${e => setServings(e.target.value.replace(/\D/g, '').slice(0, 3))} /></label>
      <div class="chips wrap" style="padding:0">${KINDS.map(k => html`<${Chip} on=${kind === k} onClick=${() => setKind(kind === k ? null : k)}>${k}</${Chip}>`)}</div>
      <label class="field"><span class="lab">Ingrédients (un par ligne)</span><textarea style="min-height:200px" value=${ingredients} onInput=${e => setIngredients(e.target.value)}></textarea>
        <span class="help">« 200 g de farine » : la quantité au début s'ajuste au nombre de personnes. « # Pâte » pour un sous-titre.</span></label>
      <label class="field"><span class="lab">Étapes (une par ligne)</span><textarea style="min-height:260px" value=${steps} onInput=${e => setSteps(e.target.value)}></textarea></label>
      <div style="height:32px"></div>
    </div>
  </div>`
}

// ---------------------------------------------------------------------------------------------- publier

function PublishDialog({ r, onClose }) {
  const [photos, setPhotos] = useState([])
  const [draft, setDraft] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const [confirmRemove, setConfirmRemove] = useState(false)
  const account = community.account
  const remoteId = community.publishedId(r.id)
  const go = async () => {
    setBusy(true); setError(null)
    try { await community.publish(r, photos, { draft }); ui.say(draft ? 'Brouillon enregistré (visible par toi seul)' : remoteId ? 'Recette mise à jour' : 'Recette publiée, merci !'); onClose() } catch (e) { setError(e.message) }
    setBusy(false)
  }
  const unpublish = async () => {
    setBusy(true); setError(null)
    try { await community.remove(remoteId); ui.say('Recette retirée de la communauté'); onClose() } catch (e) { setError(e.message) }
    setBusy(false)
  }
  if (!account) return html`<${Dialog} title="Publier pour la communauté" onClose=${onClose} actions=${html`<button class="btn text" onClick=${onClose}>Fermer</button>
    <button class="btn text" onClick=${() => { onClose(); ui.push({ name: 'account' }) }}>Créer un compte</button>`}>
    <p>Pour partager tes recettes, crée d'abord un compte (e-mail + pseudo) dans Plus › Mon compte.</p></${Dialog}>`
  if (community.needsTerms || account.banned) return html`<${Dialog} title="Publier pour la communauté" onClose=${onClose} actions=${html`<button class="btn text" onClick=${onClose}>Fermer</button>
    <button class="btn text" onClick=${() => { onClose(); ui.push({ name: 'account' }) }}>Mon compte</button>`}>
    <p>${account.banned ? 'Ton compte est suspendu : tu ne peux pas publier pour le moment.' : 'Accepte d\'abord les conditions d\'utilisation (Plus › Mon compte).'}</p></${Dialog}>`
  const add = files => setPhotos([...photos, ...[...files].filter(f => f.type.startsWith('image/'))].slice(0, 6))
  return html`<${Dialog} title=${remoteId ? `Mettre à jour « ${r.title} »` : `Publier « ${r.title} »`} onClose=${onClose} actions=${html`
    ${remoteId && html`<button class="btn text" style="color:var(--error);margin-right:auto" disabled=${busy} onClick=${() => setConfirmRemove(true)}>Retirer</button>`}
    <button class="btn text" onClick=${onClose}>Annuler</button>
    <button class="btn" disabled=${busy} onClick=${go}>${busy ? 'Envoi…' : draft ? 'Enregistrer' : remoteId ? 'Mettre à jour' : 'Publier'}</button>`}>
    <p class="small muted" style="margin-top:0">${remoteId ? 'Les changements faits dans « Mes recettes » remplacent la version publiée (j\'aime, notes et commentaires sont gardés).'
      : `Elle sera visible par tous les utilisateurs de Nutrifood, sous le pseudo « ${account.pseudo} ». Tu pourras la modifier ou la retirer quand tu veux.`}</p>
    <div class="photo-picks">${photos.map((f, i) => html`<div class="pick" key=${i}><img src=${URL.createObjectURL(f)} alt="" />
        <button class="icon-btn filled" aria-label="Enlever cette photo" onClick=${() => setPhotos(photos.filter((_, j) => j !== i))}><${Icon} n="close" size=${16} /></button></div>`)}
      ${photos.length < 6 && html`<label class="pick add" title="Ajouter des photos"><${Icon} n="camera" /><span class="xsmall">${remoteId ? 'Ajouter' : 'Photos'}</span>
        <input type="file" accept="image/*" multiple class="hidden" onChange=${e => { add(e.target.files); e.target.value = '' }} /></label>`}</div>
    <p class="xsmall muted">Jusqu'à 6 photos, réduites avant l'envoi. La première sert de vignette.</p>
    <${Switch} checked=${draft} onChange=${setDraft} title="Brouillon" subtitle="Visible par toi seul, à publier plus tard" />
    ${busy && html`<div class="progress indet" style="margin-top:12px"><div></div></div>`}
    ${error && html`<p class="err small">${error}</p>`}
    ${confirmRemove && html`<${Dialog} title="Retirer de la communauté ?" onClose=${() => setConfirmRemove(false)} actions=${html`
      <button class="btn text" onClick=${() => setConfirmRemove(false)}>Annuler</button><button class="btn text" style="color:var(--error)" onClick=${unpublish}>Retirer</button>`}>
      <p>Elle disparaît de la communauté avec ses photos, j'aime, notes et commentaires. Elle reste dans « Mes recettes ».</p></${Dialog}>`}
  </${Dialog}>`
}

export { Spinner }
