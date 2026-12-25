/* Recettes : accueil, recherche par nom ou par ingrédients, une recette, mode cuisine, mes recettes. */
import { html, useState, useMemo, useEffect, useRef } from '../vendor/preact-htm.js'
import { Icon, IconBtn, C, Badge, MenuRow, Chip, Segmented, Hint, Lazy, Dialog, RecipeThumb, Img, TipRow, Spinner, Radio, Switch, ScreenTitle, LinkBtn, TopBar, Menu, Stepper } from './kit.js'
import { SharedPanel, useSharedRecipe } from './community.js'
import { ui, ideasSeed } from '../app-state.js'
import { store } from '../store.js'
import { data } from '../data.js'
import { community } from '../community.js'
import {
  RecipeSearch, RecipeNutrition, Text, Quantities, Advice, Dietary, KINDS, kindLook, imageUrl, imagePage, sourceUrl, ingredientsOf, capitalize, allergenLabel,
  profileComplete, recipeFacts, GOAL, DIET, MEALS, mealNow, D, N, encodeRecipe, parseRecipeFile,
} from '../core.js'
import { CUISINE_SOURCE } from '../cuisines.gen.js'
import { searchPhrase, phraseWarnings } from '../phrase.js'

// ---------------------------------------------------------------------------------------------- liste

const saved = { byIngredients: false, onlyMine: false, oneMissing: false, query: '', wanted: [], kind: null, veg: false, favOnly: false, cuisine: null, showAll: false, removed: [] }

export function RecipesScreen() {
  const [s, setS] = useState(saved)
  const set = patch => setS(old => { const n = { ...old, ...patch }; Object.assign(saved, n); return n })
  const [pickCuisine, setPickCuisine] = useState(false)
  const profile = store.profile
  const favorites = store.prefs.favorites

  // « Que cuisiner avec mon placard ? »
  useEffect(() => {
    if (ui.pantrySearch) { set({ byIngredients: true, onlyMine: true, wanted: ui.pantrySearch, query: '' }); ui.pantrySearch = null }
  }, [ui.pantrySearch])

  const filtering = s.kind != null || s.veg || s.favOnly || s.cuisine != null
  const home = !s.byIngredients && !s.query.trim() && !filtering && !s.showAll
  const clearAll = () => set({ kind: null, veg: false, favOnly: false, cuisine: null, showAll: false, query: '', removed: [] })
  // Toucher l'onglet déjà ouvert, en haut de page : retour à l'accueil des recettes
  useEffect(() => { ui.onRoot = () => set({ kind: null, veg: false, favOnly: false, cuisine: null, showAll: false, query: '', removed: [], byIngredients: false }); return () => { ui.onRoot = null } }, [])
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
    <div class="pad" style="max-width:720px">
      <div class="search">
        <${Icon} n="search" />
        <input value=${s.query} enterkeyhint=${s.byIngredients ? 'done' : 'search'} aria-label=${s.byIngredients ? 'Un ingrédient' : "Nom d'une recette, ou phrase"}
          placeholder=${s.byIngredients ? 'Un ingrédient (banane, poulet…)' : 'Un nom, ou « rapide et sans four »'}
          onFocus=${() => !s.byIngredients && data.warm()}
          onInput=${e => { const v = e.target.value; if (s.byIngredients && v.endsWith(',')) addWanted(v); else set(v.trim() ? { query: v } : { query: v, removed: [] }) }}
          onKeyDown=${e => { if (e.key === 'Enter') { if (s.byIngredients) addWanted(s.query); else e.target.blur() } }} />
        ${s.query ? html`<${IconBtn} n="close" label="Effacer" onClick=${() => set({ query: '', removed: [] })} />`
          : s.byIngredients && pantry.length > 0 && html`<${IconBtn} n="pantry" label="Ajouter mon placard"
            onClick=${() => set({ wanted: [...s.wanted, ...pantry].filter((w, i, a) => a.findIndex(x => Text.norm(x) === Text.norm(w)) === i), onlyMine: true })} />`}
      </div>
      <${Segmented} style="margin-top:12px" options=${[[false, 'Par nom'], [true, 'Avec mes ingrédients']]} value=${s.byIngredients} onChange=${v => set({ byIngredients: v, query: '' })} />
    </div>
    ${home && html`<${Library} onFav=${() => set({ favOnly: true })} />`}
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
      ${!s.byIngredients && (filtering || s.showAll) && html`<button class="chip" onClick=${clearAll}><${Icon} n="back" size=${16} weight=${2.4} />Recettes</button>`}
      <${Chip} on=${s.favOnly} icon="heart" onClick=${() => set({ favOnly: !s.favOnly })}>Favoris</${Chip}>
      <${Chip} on=${s.cuisine != null} onClick=${() => (s.cuisine != null ? set({ cuisine: null }) : setPickCuisine(true))}>${s.cuisine ? 'Cuisine ' + s.cuisine : 'Cuisine du monde'}${s.cuisine && html`<${Icon} n="close" size=${16} />`}</${Chip}>
      <${Chip} on=${s.veg} onClick=${() => set({ veg: !s.veg })}>Végétarien</${Chip}>
      ${KINDS.map(k => html`<${Chip} on=${s.kind === k} onClick=${() => set({ kind: s.kind === k ? null : k })}>${k}</${Chip}>`)}
    </div>`}
    ${pickCuisine && html`<${CuisineDialog} onClose=${() => setPickCuisine(false)} onPick=${c => { set({ cuisine: c }); setPickCuisine(false) }} />`}
    ${home ? html`<${RecipesHome} onKind=${k => set({ kind: k })} onVeg=${() => set({ veg: true })}
        onCuisine=${c => set({ cuisine: c })} onPickCuisine=${() => setPickCuisine(true)} onAll=${() => set({ showAll: true })} />`
      : html`<${Results} s=${s} r=${results} resetKey=${resetKey} set=${set} />`}
  </div>`
}

/** Ma cuisine, à portée de pouce : favoris, mes recettes, semaine, placard, communauté, avec leur nombre. */
function Library({ onFav }) {
  const week = store.plan(D.today(), D.add(D.today(), 6)).length
  const items = [
    ['Favoris', 'heart', C.berry, store.prefs.favorites.length, onFav],
    ['Mes recettes', 'book', C.secondary, data.all.filter(r => r.own).length, () => ui.push({ name: 'myRecipes' })],
    ['Ma semaine', 'calendar', C.proteins, week, () => ui.push({ name: 'week' })],
    ['Mon placard', 'pantry', C.teal, store.pantry().length, () => ui.push({ name: 'pantry' })],
    ...(community.available ? [['Communauté', 'users', C.violet, null, () => ui.push({ name: 'community' })]] : []),
  ]
  return html`<div class="library pad">${items.map(([label, icon, color, n, go]) => html`<button key=${label} onClick=${go}>
    <span class="top"><${Badge} n=${icon} color=${color} />${n != null && html`<span class="n">${n}</span>`}</span><span class="t">${label}</span></button>`)}</div>`
}

function Results({ s, r, resetKey, set }) {
  if (s.byIngredients && !s.wanted.length) return html`<${Hint}>Ajoute un ou plusieurs ingrédients : les recettes qui les ont tous s'affichent en premier, puis celles qui en ont une partie.</${Hint}>`
  if (s.byIngredients && s.onlyMine) {
    if (!r.hits.length) return html`<${Hint}>Aucune recette faisable seulement avec ça (sel, poivre, eau et huile comptent comme toujours disponibles).${s.oneMissing ? '' : ' Essaie « Il peut manquer 1 ingrédient », ou ajoute d\'autres aliments à ton placard.'}</${Hint}>`
    const ready = r.hits.filter(h => !h.missing.length); const almost = r.hits.filter(h => h.missing.length)
    return html`<div>
      ${ready.length > 0 && html`<div class="section">Faisables avec ce que tu as (${ready.length})</div>`}
      <${Lazy} cls="rlist grid" items=${ready} resetKey=${resetKey} render=${h => html`<${RecipeRow} key=${'r' + h.recipe.id} r=${h.recipe} note=${'Avec ' + h.matched.join(', ')} />`} />
      ${almost.length > 0 && html`<div class="section">Il manque un ingrédient (${almost.length})</div>
        <${Lazy} cls="rlist grid" items=${almost} resetKey=${resetKey} render=${h => html`<${RecipeRow} key=${'a' + h.recipe.id} r=${h.recipe} note=${'Il manque : ' + h.missing.join(', ')} />`} />`}
    </div>`
  }
  if (s.byIngredients) {
    if (!r.hits.length) return html`<${Hint}>Aucune recette avec ces ingrédients. Essaie un nom plus simple (« poulet » plutôt que « blanc de poulet »).</${Hint}>`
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
  return html`<div class="rrow" onClick=${() => ui.push({ name: 'recipe', id: r.id })} role="link" tabindex="0" onKeyDown=${e => e.key === 'Enter' && ui.push({ name: 'recipe', id: r.id })}>
    <${RecipeThumb} r=${r} size=${56} />
    <div class="grow">
      <div class="t clamp2">${r.title}</div>
      ${r.altTitle && html`<div class="alt clip">≈ ${r.altTitle}</div>`}
      <div class=${'s clamp2' + (note ? ' note' : '')}>${note || [r.kinds[0], r.origins[0] && capitalize(r.origins[0]), `${ingredientsOf(r).length} ingrédients`, r.own && 'ma recette'].filter(Boolean).join(' · ')}</div>
    </div>
    ${fav && html`<span class="faved"><${Icon} n="heart" size=${15} fill=${true} /></span>`}
    <${Menu} cls="muted" label=${'Actions pour ' + r.title} items=${[
      { n: 'heart', label: fav ? 'Retirer des favoris' : 'Ajouter aux favoris', fill: fav, onClick: () => store.toggleFavorite(r.id) },
      { n: 'cart', label: 'Ajouter aux courses', onClick: () => ui.addToShopping(r, ingredientsOf(r).map(l => l.text), 1) },
    ]} />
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

/** Cuisines du monde : même table et mêmes règles que l'appli (Cuisines.kt). */
const CUISINES = new Map(CUISINE_SOURCE.split('\n').map(l => l.split('|')).map(([name, iso, place, tone]) => [name, { name, iso, place, tone: '#' + (tone || '56606E') }]))
const cuisineOf = name => CUISINES.get(name) || { name, iso: '', place: capitalize(name), tone: '#56606E' }
const cuisineCounts = () => { const m = new Map(); for (const r of data.all) { const o = r.origins[0]; if (o) m.set(o, (m.get(o) || 0) + 1) } return m }
/** Pays montrés au hasard : tirés à chaque ouverture du site, puis inchangés tant qu'on s'y promène. */
const cuisineRank = new Map([...CUISINES.keys()].map(k => [k, Math.random()]))
const pickCuisines = (counts, n) => [...counts].filter(([k, c]) => c >= 5 && cuisineOf(k).iso).map(([k]) => cuisineOf(k)).sort((a, b) => cuisineRank.get(a.name) - cuisineRank.get(b.name)).slice(0, n)
/** Drapeau dessiné : les émojis de drapeaux ne s'affichent pas sous Windows. Décoratif, le nom du pays est écrit à côté. */
const Flag = ({ iso }) => html`<svg class=${'flag' + (iso === 'NP' ? ' free' : '')} viewBox="0 0 36 26" aria-hidden="true"><use href=${'icons/drapeaux.svg#' + iso} width="36" height="26" /></svg>`

function CuisineDialog({ onClose, onPick }) {
  const [filter, setFilter] = useState('')
  const counts = useMemo(() => [...cuisineCounts()].map(([k, n]) => [cuisineOf(k), n]).sort((a, b) => (Text.norm(a[0].place) < Text.norm(b[0].place) ? -1 : 1)), [])
  const f = Text.norm(filter)
  const list = counts.filter(([k]) => !filter.trim() || Text.norm(k.place).includes(f) || Text.norm(k.name).includes(f))
  const rows = l => l.map(([k, n]) => html`<div class="list-row cuisine" key=${k.name} role="button" tabindex="0" onKeyDown=${e => e.key === 'Enter' && onPick(k.name)} onClick=${() => onPick(k.name)}>
    ${k.iso ? html`<${Flag} iso=${k.iso} />` : html`<span class="globe" aria-hidden="true">🌍</span>`}<span class="grow">${k.place}</span><span class="muted">${n > 1 ? n + ' recettes' : '1 recette'}</span></div>`)
  const countries = list.filter(x => x[0].iso), others = list.filter(x => !x[0].iso)
  return html`<${Dialog} title="Toutes les cuisines" onClose=${onClose}>
    <label class="field"><input placeholder="Chercher un pays (Inde, Japon…)" value=${filter} onInput=${e => setFilter(e.target.value)} /></label>
    <div class="cuisine-list">${countries.length > 0 && html`<div class="group">${rows(countries)}</div>`}
      ${others.length > 0 && html`<div class="section" style="padding-left:4px">Régions et traditions</div><div class="group">${rows(others)}</div>`}
      ${!list.length && html`<${Hint}>Aucune cuisine à ce nom.</${Hint}>`}</div>
  </${Dialog}>`
}

/** Accueil : mon objectif, idées pour aujourd'hui, catégories à parcourir. */
function RecipesHome({ onKind, onVeg, onCuisine, onPickCuisine, onAll }) {
  const profile = store.profile; const goals = store.goals
  const today = N.sum(store.entries(D.today()).map(e => e.values))
  const kcalLeft = goals.kcal - (today.kcal ?? 0); const protLeft = goals.proteins - (today.p ?? 0)
  const ideas = useMemo(() => Advice.recipes(data.all, data.facts, profile, kcalLeft, protLeft, D.today(), ideasSeed(), 12).map(x => x[0]),
    [data.all, profile, D.today(), Math.trunc(kcalLeft / 50), Math.trunc(protLeft / 10)])
  // 6 tuiles, et 3 autres drapeaux pour « Toutes les cuisines »
  const [cuisines, cuisineCount] = useMemo(() => { const m = cuisineCounts(); return [pickCuisines(m, 9), m.size] }, [data.all])
  const complete = profileComplete(profile)
  const [first, ...others] = ideas
  return html`<div>
    <div class="section big">${profile.goal === 'MAINTAIN' ? "Idées du jour" : 'Idées pour ' + GOAL[profile.goal].charAt(0).toLowerCase() + GOAL[profile.goal].slice(1)}</div>
    <div class="section-sub">${!ideas.length ? "Pas d'idée qui tienne dans ce qu'il reste aujourd'hui."
      : complete ? (kcalLeft >= 0 ? `Choisies pour les ${Math.trunc(kcalLeft)} kcal qu'il te reste` : 'Choisies pour toi, renouvelées chaque jour') : 'Renouvelées chaque jour'}</div>
    ${first && html`<div class="ideas"><${RecipeCard} key=${first.id} r=${first} kcal=${data.facts.get(first.id)?.kcal} big />
      ${others.map(r => html`<${RecipeCard} key=${r.id} r=${r} kcal=${data.facts.get(r.id)?.kcal} />`)}</div>`}
    ${!complete && html`<div class="pad" style="max-width:720px;padding-top:12px"><div class="card"><${MenuRow} n="flag" color=${C.primary} title="Règle ton objectif"
      subtitle="Poids, taille, allergies : pour des idées et des conseils adaptés" onClick=${() => ui.push({ name: 'profile' })} /></div></div>`}
    <div class="section big">Parcourir</div>
    <div class="browse pad">
      <button style="--tone:#1F7F3B" onClick=${onVeg}><span>Végétarien</span><i>🥕</i></button>
      ${KINDS.map(k => html`<button key=${k} style=${`--tone:${KIND_TONE[k]}`} onClick=${() => onKind(k)}><span>${k}</span><i>${kindLook(k)[1]}</i></button>`)}
    </div>
    <div class="section big">Cuisines du monde</div>
    <div class="browse world pad">
      ${cuisines.slice(0, 6).map(k => html`<button key=${k.name} style=${`--tone:${k.tone}`} onClick=${() => onCuisine(k.name)}><span>${k.place}</span><${Flag} iso=${k.iso} /></button>`)}
      <button class="all" style="--tone:#3B4757" onClick=${onPickCuisine}><span>Toutes les cuisines<small>${cuisineCount} cuisines du monde</small></span>${cuisines.slice(6).map(k => html`<${Flag} key=${k.name} iso=${k.iso} />`)}</button>
    </div>
    <div class="pad" style="padding-top:24px;max-width:720px"><div class="card"><${MenuRow} n="book" color=${C.variant} title="Toutes les recettes" subtitle=${`${data.all.length.toLocaleString('fr-FR')} recettes`} onClick=${onAll} /></div></div>
  </div>`
}

/** Couleurs des tuiles « Parcourir », assez foncées pour un texte blanc. */
const KIND_TONE = { Plat: '#C2540F', Dessert: '#D6336C', 'Entrée': '#3F8F3A', Soupe: '#9A6412', Accompagnement: '#58761B', Sauce: '#C0392B', Pain: '#8D6239', Boisson: '#1B75AB' }

function RecipeCard({ r, kcal, big = false }) {
  const [bg, emoji] = kindLook(r.kinds[0])
  const open = () => ui.push({ name: 'recipe', id: r.id })
  return html`<div class=${'rcard' + (big ? ' big' : '')} style=${`--tone:${bg}`} onClick=${open} role="link" tabindex="0" onKeyDown=${e => e.key === 'Enter' && open()}>
    <span class="emo">${emoji}</span><${Img} src=${imageUrl(r, big ? 900 : 500)} />
    <div class="over">${big && html`<div class="k">Recette du jour</div>`}<div class="t clamp2">${r.altTitle || r.title}</div>
      <div class="s">${[r.kinds[0], kcal != null && `${Math.trunc(kcal)} kcal par part`].filter(Boolean).join(' · ')}</div></div>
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

  const photo = imageUrl(r, 1100)
  const e4 = e && [['kcal', e.perServing.kcal, ''], ['Protéines', e.perServing.p, ' g'], ['Glucides', e.perServing.g, ' g'], ['Lipides', e.perServing.l, ' g']]
  return html`<div class=${'page wide full recipe' + (photo ? ' with-photo' : '')}>
    <${TopBar} title=${r.title} onBack=${() => ui.back()}>
      <${IconBtn} n="heart" size=${21} cls=${'glass' + (fav ? ' fav' : '')} fill=${fav} label=${fav ? 'Retirer des favoris' : 'Ajouter aux favoris'} onClick=${() => store.toggleFavorite(r.id)} />
      <${Menu} items=${[
        { n: 'calendar', label: 'Prévoir un jour', onClick: () => setDialog('plan') },
        { n: 'share', label: 'Partager', onClick: share },
        !r.own && community.available && { n: 'edit', label: 'Proposer une correction', onClick: () => ui.push({ name: 'suggest', id: r.id }) },
        r.own && community.available && { n: 'upload', label: community.publishedId(r.id) ? 'Mettre à jour sur la communauté' : 'Publier pour la communauté', onClick: () => setDialog('publish') },
        imagePage(r) && { n: 'image', label: 'Auteur de la photo', onClick: () => window.open(imagePage(r), '_blank', 'noopener') },
        r.own && { n: 'edit', label: 'Modifier', onClick: () => ui.push({ name: 'editRecipe', id: r.id }) },
        r.own && { n: 'trash', label: 'Supprimer', danger: true, onClick: () => setDialog('delete') },
      ]} />
    </${TopBar}>
    <div class="recipe-cols pad">
      <div class="sticky">
        ${photo && html`<div class="hero-box"><${Img} src=${photo} cls="hero" alt=${r.title} /></div>`}
        ${imagePage(r) && html`<a class="photo-note" href=${imagePage(r)} target="_blank" rel="noopener">${r.similar ? "Photo d'un plat semblable" : 'Photo : Wikimedia Commons'} · auteur</a>`}
        <div class="recipe-head">
          ${meta.length > 0 && html`<div class="eyebrow">${meta.join(' · ')}</div>`}
          <h1>${r.title}</h1>
          ${r.altTitle && html`<div class="alt">≈ ${r.altTitle} (traduction automatique du nom)</div>`}
          ${r.description && html`<p>${r.description}</p>`}
          <div class="actions-row">
            <button onClick=${() => setDialog('plan')}><${Icon} n="calendar" size=${22} />Prévoir</button>
            <button onClick=${share}><${Icon} n="share" size=${22} />Partager</button>
            <button onClick=${() => ui.addToShopping(r, r.lines.filter((l, i) => !l.header && !checked.has(i)).map(l => l.text), factor)}><${Icon} n="cart" size=${22} />Courses</button>
          </div>
        </div>
        ${mine.length > 0 && html`<${TipRow} tip=${{ level: 'BAD', text: 'Contient : ' + mine.map(a => allergenLabel(a).toLowerCase()).join(', ') + ' (tes allergies)' }} />`}
        ${!dietOk && html`<${TipRow} tip=${{ level: 'WARN', text: `Pas ${DIET[profile.diet].toLowerCase()} d'après ses ingrédients` }} />`}
        ${e && html`<div class="nutri-box">${e4.map(([l, v, u]) => html`<div class="nv"><div class="v">${v == null ? '—' : Math.round(v) + u}</div><div class="l">${l}</div></div>`)}</div>
        <p class="footnote">Pour 1 ${base.word}.${servings > 1 && e.perServing.kcal != null ? ` ${Math.round(e.perServing.kcal * servings).toLocaleString('fr-FR')} kcal pour ${many(servings)}.` : ''} Estimé à partir de ${e.known} ingrédient${e.known > 1 ? 's' : ''} sur ${e.total} (table Ciqual).</p>`}

      </div>
      <div>
        <div class="group-h"><h2>Ingrédients</h2>
          <${Stepper} value=${base.word === 'part' ? many(servings) : servings + ' pers.'} minus=${`Moins de ${base.word}s`} plus=${`Plus de ${base.word}s`} disabled=${servings <= 1}
            onMinus=${() => servings > 1 && setServings(servings - 1)} onPlus=${() => servings < 100 && setServings(servings + 1)} /></div>
        ${base.note && html`<p class="footnote" style="margin-top:0">${base.note}</p>`}
        <div class="card ings">${r.lines.map((l, i) => (l.header ? html`<div class="subhead">${l.text}</div>`
          : html`<label class=${'ing' + (checked.has(i) ? ' done' : '')}><input type="checkbox" class="check round" checked=${checked.has(i)} onChange=${() => toggle(i)} /><span>${Quantities.scale(l.text, factor)}</span></label>`))}</div>
        <button class="btn tonal block" style="margin-top:12px" onClick=${() => ui.addToShopping(r, r.lines.filter((l, i) => !l.header && !checked.has(i)).map(l => l.text), factor)}>
          <${Icon} n="cart" size=${19} />${checked.size ? 'Ajouter ce qui manque aux courses' : 'Ajouter aux courses'}</button>
        <p class="footnote">Coche ce que tu as déjà : seul le reste part dans les courses.</p>
        <div class="group-h"><h2>Préparation</h2></div>
        <div class="card steps">${r.steps.map(s => (s.header ? html`<div class="subhead">${s.text}</div>`
          : html`<div class="step"><div class="num">${++stepNo}</div><div class="txt">${s.text}</div></div>`))}</div>
        ${r.tips.length > 0 && html`<div class="group-h"><h2>Conseils</h2></div><div class="card steps">${r.tips.map(t => html`<div class="step"><div class="txt">${t}</div></div>`)}</div>`}
        ${src && !r.shared && html`<div style="margin-top:20px"><p class="xsmall muted" style="margin:0 0 8px">${srcText}</p>
          <${LinkBtn} href=${src}>${r.own ? "Ouvrir la page d'origine" : "Voir la recette d'origine"}</${LinkBtn}></div>`}
        ${r.shared && html`<${SharedPanel} r=${r} key=${r.shared.id} />`}
        ${r.corrected && html`<p class="xsmall muted" style="margin-top:12px">Recette corrigée grâce aux propositions de la communauté.
          ${community.staff && html` <button class="btn text" style="margin-top:6px" onClick=${() => community.resetOverride(r.id).then(async () => { data.applyOverrides(await community.overrides()); data.refresh(); ui.say("Recette remise à l'origine"); ui.redraw() }, e => ui.say(e.message))}>Annuler les corrections</button>`}</p>`}
      </div>
    </div>
    <div class="bottom-actions"><div>
      <button class="btn glassy" onClick=${() => setDialog('eat')}>J'en ai mangé</button>
      <button class="btn" onClick=${() => ui.push({ name: 'cook', id: r.id, servings, base: base.count, word: base.word })}>Cuisiner</button>
    </div></div>
    ${dialog === 'eat' && html`<${EatDialog} onClose=${() => setDialog(null)} onDone=${(day, meal, p) => { ui.ateRecipe(r, day, meal, p); setDialog(null) }} />`}
    ${dialog === 'plan' && html`<${PlanDialog} base=${servings} word=${base.word} onClose=${() => setDialog(null)} onDone=${(day, meal, n) => { store.addPlan(day, meal, r.id, n); ui.say('Ajouté à la semaine'); setDialog(null) }} />`}
    ${dialog === 'publish' && html`<${PublishDialog} r=${r} onClose=${() => setDialog(null)} />`}
    ${dialog === 'delete' && html`<${Dialog} alert title=${`Supprimer « ${r.title} » ?`} onClose=${() => setDialog(null)} actions=${html`
      <button class="btn text" onClick=${() => setDialog(null)}>Annuler</button>
      <button class="btn text" style="color:var(--error)" onClick=${() => { setDialog(null); store.deleteOwn(r.id); data.refresh(); ui.back() }}>Supprimer</button>`}>
      <p>Cette recette sera retirée de Nutrifood.</p></${Dialog}>`}
  </div>`
}

function TopBarBack({ title }) { return html`<${TopBar} title=${title} onBack=${() => ui.back()} />` }

/** « J'en ai mangé » : quel repas, combien de parts. */
export function EatDialog({ onClose, onDone }) {
  const [meal, setMeal] = useState(mealNow())
  const [portions, setPortions] = useState(1)
  return html`<${Dialog} title="Ajouter au journal" onClose=${onClose} actions=${html`<button class="btn text" onClick=${() => onDone(D.today(), meal, portions)}>Ajouter</button>`}>
    ${MEALS.map((n, i) => html`<${Radio} name="meal" checked=${meal === i} onChange=${() => setMeal(i)}>${n}</${Radio}>`)}
    <div class="cell" style="margin-top:16px"><span class="grow">Parts</span>
      <${Stepper} value=${Quantities.format(portions)} disabled=${portions <= 0.5} onMinus=${() => portions > 0.5 && setPortions(portions - 0.5)} onPlus=${() => setPortions(portions + 0.5)} /></div>
  </${Dialog}>`
}

/** Prévoir la recette un jour (aujourd'hui et les 13 jours suivants). */
function PlanDialog({ base, word, onClose, onDone }) {
  const days = useMemo(() => Array.from({ length: 14 }, (_, i) => D.add(D.today(), i)), [])
  const [day, setDay] = useState(days[0]); const [meal, setMeal] = useState(2); const [n, setN] = useState(base)
  return html`<${Dialog} title="Prévoir cette recette" onClose=${onClose} actions=${html`<button class="btn text" onClick=${() => onDone(day, meal, n)}>Prévoir</button>`}>
    <div class="dayrow">${days.map(d => html`<button key=${d} class=${day === d ? 'on' : ''} aria-pressed=${day === d} aria-label=${D.fmt(d, { weekday: 'long', day: 'numeric', month: 'long' })} onClick=${() => setDay(d)}>
      <span>${D.fmt(d, { weekday: 'short' }).replace('.', '')}</span><b>${Number(d.slice(8))}</b></button>`)}</div>
    <p class="footnote" style="text-align:center">${day === days[0] ? "Aujourd'hui" : capitalize(D.fmt(day, { weekday: 'long', day: 'numeric', month: 'long' }))}</p>
    <${Segmented} options=${[1, 2].map(i => [i, MEALS[i]])} value=${meal} onChange=${setMeal} />
    <div class="cell" style="margin-top:16px"><span class="grow">${word === 'part' ? 'Parts' : 'Personnes'}</span>
      <${Stepper} value=${n} disabled=${n <= 1} onMinus=${() => n > 1 && setN(n - 1)} onPlus=${() => setN(n + 1)} /></div>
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
      ${page === 0 ? html`<h2 class="cook-h">Ingrédients pour ${servings} ${known.word}${servings > 1 ? 's' : ''}</h2>
        ${r.lines.map(l => html`<div class="ingl" style=${l.header ? 'font-weight:600' : ''}>${l.header ? l.text : '• ' + Quantities.scale(l.text, factor)}</div>`)}`
      : html`<div class="eyebrow tinted">Étape ${page} sur ${total}</div>
        ${pages[page - 1][0] && html`<div style="font-size:18px;font-weight:600;margin-top:4px">${pages[page - 1][0]}</div>`}
        <p class="big" style="margin-top:12px">${pages[page - 1][1]}</p>
        <div class="chips wrap" style="padding:16px 0 0">${Quantities.durations(pages[page - 1][1]).map(d => html`<button class="chip" onClick=${() => { unlockAudio(); setTimers([...timers, { label: `Étape ${page}`, seconds: d, start: Date.now() }]) }}>
          <${Icon} n="timer" size=${18} />Minuteur ${Quantities.formatDuration(d)}</button>`)}</div>`}
    </div>
    <div class="dots" aria-hidden="true">${Array.from({ length: total + 1 }, (_, i) => html`<span class=${i <= page ? 'on' : ''}></span>`)}</div>
    <div class="nav">
      <button class="btn tonal big" disabled=${page === 0} onClick=${() => go(page - 1)}>Précédent</button>
      ${page < total ? html`<button class="btn big" onClick=${() => go(page + 1)}>${page === 0 ? 'Commencer' : 'Suivant'}</button>`
        : html`<button class="btn big" onClick=${() => { ui.say('Bon appétit !'); ui.back() }}>Terminé</button>`}
    </div>
  </div>`
}

// Sonnerie du minuteur (le son doit être « débloqué » par un geste sur iPhone)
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
    <div class="pad">
      <div class="card"><${MenuRow} n="edit" color=${C.primary} title="Écrire une recette" onClick=${() => ui.push({ name: 'editRecipe', id: null })} />
        <${MenuRow} n="download" color=${C.proteins} title="Importer un fichier" subtitle="Fichier de recettes (.json)" onClick=${() => file.current.click()} />
        ${own.length > 0 && html`<${MenuRow} n="share" color=${C.secondary} title=${own.length === 1 ? 'Exporter ma recette' : `Exporter mes ${own.length} recettes`} onClick=${exportFile} />`}</div>
      <input type="file" accept=".json,application/json,text/plain" ref=${file} class="hidden" onChange=${e => { const f = e.target.files[0]; if (f) importFile(f); e.target.value = '' }} />
      <p class="footnote">Le fichier peut venir de l'appli Android (Exporter), ou de tes livres de cuisine convertis au format décrit sur la page du projet.
        L'import depuis un lien (Marmiton, 750g…) n'existe que dans l'appli Android : un site ne peut pas lire les pages d'autres sites.</p>
    </div>
    ${own.length ? html`<div class="section">${own.length} recette${own.length > 1 ? 's' : ''}</div>` : html`<${Hint}>Aucune recette à toi pour l'instant.</${Hint}>`}
    <div class="rlist">${own.map(r => html`<${RecipeRow} key=${r.id} r=${r} />`)}</div>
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
    <${TopBar} title=${old ? 'Modifier' : 'Nouvelle recette'} onBack=${() => ui.back()}><button class="btn small-btn" disabled=${!ok} onClick=${save}>Enregistrer</button></${TopBar}>
    <div class="col pad">
      <label class="field"><span class="lab">Nom</span><input value=${title} onInput=${e => setTitle(e.target.value)} /></label>
      <label class="field" style="max-width:160px"><span class="lab">Personnes</span><input inputmode="numeric" value=${servings} onInput=${e => setServings(e.target.value.replace(/\D/g, '').slice(0, 3))} /></label>
      <div class="chips wrap" style="padding:0">${KINDS.map(k => html`<${Chip} on=${kind === k} onClick=${() => setKind(kind === k ? null : k)}>${k}</${Chip}>`)}</div>
      <label class="field"><span class="lab">Ingrédients (un par ligne)</span><textarea style="min-height:200px" value=${ingredients} onInput=${e => setIngredients(e.target.value)}></textarea>
        <span class="help">« 200 g de farine » : la quantité au début s'ajuste au nombre de personnes. « # Pâte » pour un sous-titre.</span></label>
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
  if (!account) return html`<${Dialog} title="Publier pour la communauté" onClose=${onClose} actions=${html`<button class="btn text" onClick=${() => { onClose(); ui.push({ name: 'account' }) }}>Créer un compte</button>`}>
    <p>Pour partager tes recettes, crée d'abord un compte (e-mail + pseudo) dans Profil › Mon compte.</p></${Dialog}>`
  if (community.needsTerms || account.banned) return html`<${Dialog} title="Publier pour la communauté" onClose=${onClose} actions=${html`<button class="btn text" onClick=${() => { onClose(); ui.push({ name: 'account' }) }}>Mon compte</button>`}>
    <p>${account.banned ? 'Ton compte est suspendu : tu ne peux pas publier pour le moment.' : 'Accepte d\'abord les conditions d\'utilisation (Profil › Mon compte).'}</p></${Dialog}>`
  const add = files => setPhotos([...photos, ...[...files].filter(f => f.type.startsWith('image/'))].slice(0, 6))
  return html`<${Dialog} title=${remoteId ? `Mettre à jour « ${r.title} »` : `Publier « ${r.title} »`} onClose=${onClose} actions=${html`
    ${remoteId && html`<button class="btn text" style="color:var(--error);margin-right:auto" disabled=${busy} onClick=${() => setConfirmRemove(true)}>Retirer</button>`}
    <button class="btn" disabled=${busy} onClick=${go}>${busy ? 'Envoi…' : draft ? 'Enregistrer' : remoteId ? 'Mettre à jour' : 'Publier'}</button>`}>
    <p class="small muted" style="margin-top:0">${remoteId ? 'Les changements faits dans « Mes recettes » remplacent la version publiée (j\'aime, notes et commentaires sont gardés).'
      : `Elle sera visible par tous les utilisateurs de Nutrifood, sous le pseudo « ${account.pseudo} ». Tu pourras la modifier ou la retirer quand tu veux.`}</p>
    <div class="photo-picks">${photos.map((f, i) => html`<div class="pick" key=${i}><img src=${URL.createObjectURL(f)} alt="" />
        <button class="icon-btn filled" aria-label="Enlever cette photo" onClick=${() => setPhotos(photos.filter((_, j) => j !== i))}><${Icon} n="close" size=${16} /></button></div>`)}
      ${photos.length < 6 && html`<label class="pick add" title="Ajouter des photos"><${Icon} n="camera" /><span class="xsmall">${remoteId ? 'Ajouter' : 'Photos'}</span>
        <input type="file" accept="image/*" multiple class="hidden" onChange=${e => { add(e.target.files); e.target.value = '' }} /></label>`}</div>
    <p class="xsmall muted">Jusqu'à 6 photos, réduites avant l'envoi. La première sert de vignette.</p>
    <${Switch} checked=${draft} onChange=${setDraft} title="Brouillon" subtitle="Visible par toi seul, à publier plus tard" />
    ${busy && html`<div class="progress indet" style="margin-top:12px"><div></div></div>`}
    ${error && html`<p class="err small">${error}</p>`}
    ${confirmRemove && html`<${Dialog} alert title="Retirer de la communauté ?" onClose=${() => setConfirmRemove(false)} actions=${html`
      <button class="btn text" onClick=${() => setConfirmRemove(false)}>Annuler</button><button class="btn text" style="color:var(--error)" onClick=${unpublish}>Retirer</button>`}>
      <p>Elle disparaît de la communauté avec ses photos, j'aime, notes et commentaires. Elle reste dans « Mes recettes ».</p></${Dialog}>`}
  </${Dialog}>`
}

export { Spinner }
