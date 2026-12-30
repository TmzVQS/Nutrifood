/*
 * État de l'interface (comme AppViewModel) : onglet, écrans empilés (avec le bouton Retour du navigateur),
 * messages en bas de l'écran, et les actions partagées entre écrans.
 */
import { store } from './store.js'
import { data } from './data.js'
import { Quantities, RecipeNutrition, D, N, Levels } from './core.js'

export const TABS = [['JOURNAL', 'Journal', 'rings'], ['RECIPES', 'Recettes', 'book'], ['SHOPPING', 'Courses', 'list'], ['MORE', 'Profil', 'usercircle'], ['SCAN', 'Scanner', 'scan']]

/** Sens du mouvement entre deux écrans (« push », « pop » ou « tab »), lu par la feuille de style. */
let navTimer = null
const motion = kind => { const d = document.documentElement.dataset; d.nav = kind; clearTimeout(navTimer); navTimer = setTimeout(() => { delete d.nav }, 420) }

/** Tiré une fois par navigateur : deux personnes n'ont pas les mêmes idées de recettes. */
let seed = null
export function ideasSeed() {
  if (seed) return seed
  try { seed = localStorage.getItem('nutrifood-idees') } catch { /* navigation privée */ }
  if (!seed) { seed = Math.random().toString(36).slice(2, 10); try { localStorage.setItem('nutrifood-idees', seed) } catch { /* idem */ } }
  return seed
}

/** Onglet auquel appartient un écran : ce qui touche à la cuisine est dans Recettes, le reste dans Profil. */
const COOKING = new Set(['week', 'myRecipes', 'pantry', 'community'])
export const tabOf = name => (COOKING.has(name) ? 'RECIPES' : 'MORE')

const listeners = new Set()
export const ui = {
  tab: 'JOURNAL',
  stack: [],            // écrans au-dessus des onglets : { name, ...paramètres, scroll }
  tabScroll: {},
  message: null,        // { text, action, onAction }
  openedOn: D.today(),
  day: D.today(),       // jour affiché dans le journal
  weekStart: D.monday(D.today()),
  pantrySearch: null,   // « Que cuisiner avec mon placard ? »
  version: 0,

  get current() { return this.stack[this.stack.length - 1] || null },
  subscribe(f) { listeners.add(f); return () => listeners.delete(f) },
  /** Site laissé ouvert la nuit : le journal et les idées suivent la date. */
  followToday() {
    const now = D.today()
    if (now === this.openedOn) return
    if (this.day === this.openedOn) this.day = now
    if (this.weekStart === D.monday(this.openedOn)) this.weekStart = D.monday(now)
    this.openedOn = now
    this.redraw()
  },
  redraw() { this.version++; listeners.forEach(f => f(this.version)) },

  push(screen) {
    if (this.current) this.current.scroll = window.scrollY
    else this.tabScroll[this.tab] = window.scrollY
    motion('push')
    this.stack.push(screen)
    history.pushState({ depth: this.stack.length }, '', hashOf(screen))
    this.redraw()
    window.scrollTo(0, 0)
  },
  /** Remplace l'écran ouvert (recette enregistrée : « retour » ne revient pas au formulaire). */
  replace(screen) {
    motion('push')
    this.stack[this.stack.length - 1] = screen
    history.replaceState({ depth: this.stack.length }, '', hashOf(screen))
    this.redraw()
    window.scrollTo(0, 0)
  },
  /** Retour : comme le bouton du téléphone (passe par l'historique du navigateur). */
  back() { if (this.stack.length) history.back() },
  popTo(depth) {
    if (depth >= this.stack.length) return
    motion('pop')
    this.stack.length = depth
    this.redraw()
    const y = this.current ? this.current.scroll : this.tabScroll[this.tab]
    requestAnimationFrame(() => window.scrollTo(0, y || 0))
  },
  /** Change d'onglet ; « then » : écran à ouvrir ensuite (une fois l'historique revenu à l'onglet). */
  setTab(t, then = null) {
    const depth = this.stack.length
    if (then && depth) this._then = then
    if (!depth && this.tab === t && !then) { if (window.scrollY < 8) this.onRoot?.(); window.scrollTo({ top: 0, behavior: 'smooth' }); return }
    if (!depth) this.tabScroll[this.tab] = window.scrollY
    motion('tab')
    this.tab = t
    this.stack = []
    if (depth) { this._hash = '#' + t.toLowerCase(); history.go(-depth) } else history.replaceState({ depth: 0 }, '', '#' + t.toLowerCase())
    this.redraw()
    requestAnimationFrame(() => window.scrollTo(0, depth ? 0 : this.tabScroll[t] || 0))
    if (then && !depth) this.push(then)
  },

  say(text, action, onAction) {
    clearTimeout(this._t)
    this.message = { text, action, onAction }
    this.redraw()
    this._t = setTimeout(() => { this.message = null; this.redraw() }, action ? 6000 : 3500)
  },

  // ------------------------------------------------------------------ actions partagées
  addToShopping(r, lines, factor) {
    const n = store.addShopping(lines.map(l => Quantities.scale(l, factor)), r.title)
    this.say(n === 0 ? 'Déjà dans la liste de courses' : n === 1 ? '1 ingrédient ajouté aux courses' : `${n} ingrédients ajoutés aux courses`)
  },
  nutrition(r) { return RecipeNutrition.estimate(r, data.ciqual) },
  ateRecipe(r, day, meal, portions) {
    const e = this.nutrition(r)
    store.addEntry(day, meal, r.title + (portions !== 1 ? ` (×${Quantities.format(portions)})` : ''), 0, N.times(e.perServing, 100 * portions), 'recette:' + r.id)
    this.say('Ajouté au journal')
  },
  addFood(day, meal, name, grams, per100, source) { store.addEntry(day, meal, name, grams, N.times(per100, grams), source); this.say('Ajouté au journal') },
  /** Code lu ou tapé ; « target » : { day, meal } quand on scanne pour remplir un repas du journal. */
  onBarcode(code, target = null) {
    if (!Levels.validBarcode(code)) { this.say('Code-barres illisible, réessaie'); return }
    if (this.current?.name !== 'product') this.push({ name: 'product', barcode: code, ...(target || {}) })
  },
  /** Repas habituel de l'appli : toutes ses lignes ajoutées d'un geste. */
  useHabit(h, day, meal) {
    h.items.forEach(i => store.addEntry(day, meal, i.n, i.g || 0, i.v || {}, i.src))
    store.usedHabit(h.id)
    this.say(`« ${h.name} » ajouté`)
  },
  deleteEntry(e) {
    store.deleteEntry(e.id)
    this.say(`« ${e.name} » retiré`, 'Annuler', () => store.restoreEntry(e))
  },
}

function hashOf(s) {
  if (s.name === 'recipe') return '#recette/' + encodeURIComponent(s.id)
  if (s.name === 'product') return '#produit/' + s.barcode
  return '#' + s.name
}

window.addEventListener('popstate', e => {
  const depth = e.state?.depth ?? 0
  if (ui._hash && depth === 0) { history.replaceState({ depth: 0 }, '', ui._hash); ui._hash = null }
  if (depth < ui.stack.length) ui.popTo(depth)
  if (ui._then && depth === 0) { const s = ui._then; ui._then = null; ui.push(s) }
})

// Lien de recette ou de produit ouvert alors que le site est déjà affiché (pas de rechargement)
window.addEventListener('hashchange', () => {
  const h = decodeURIComponent(location.hash.slice(1)), top = ui.stack[ui.stack.length - 1]
  if (!h.startsWith('recette/') && !h.startsWith('produit/')) return
  if (top && hashOf(top) === '#' + h.replace(/^recette\/(.*)$/, (_, id) => 'recette/' + encodeURIComponent(id))) return
  openFromHash(); ui.redraw?.()
})

/** Lien direct vers une recette ou un produit (#recette/…, #produit/…), ou un onglet. */
export function openFromHash() {
  const h = decodeURIComponent(location.hash.slice(1))
  history.replaceState({ depth: 0 }, '', location.pathname + location.search)
  const tab = TABS.find(t => t[0].toLowerCase() === h)
  if (tab) { ui.tab = tab[0]; history.replaceState({ depth: 0 }, '', '#' + h); return }
  if (h.startsWith('recette/')) ui.tab = 'RECIPES'
  // Recette du livre, ou partagée par la communauté (c-…, chargée depuis le serveur par l'écran)
  if (h.startsWith('recette/') && (data.get(h.slice(8)) || h.startsWith('recette/c-'))) ui.push({ name: 'recipe', id: h.slice(8) })
  else if (h === 'community' || h === 'account') { ui.tab = tabOf(h); ui.push({ name: h }) }
  else if (h.startsWith('produit/') && Levels.validBarcode(h.slice(8))) { ui.tab = 'SCAN'; ui.push({ name: 'product', barcode: h.slice(8) }) }
}
