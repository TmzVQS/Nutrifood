/* Recettes, table Ciqual et valeurs des recettes : chargées une fois (puis gardées hors connexion par sw.js). */
import { decodeRecipe, encodeRecipe, parseCiqual, CiqualIndex, Indexed, RecipeSearch, recipeFacts, Text } from './core.js'
import { store } from './store.js'
import { Lexicon, traits } from './phrase.js'
import { CONFIG } from './config.js'

const OVERRIDES = 'nutrifood.overrides'
const PHOTO_BASE = () => (CONFIG.supabaseUrl || '').replace(/\/$/, '') + '/storage/v1/object/public/photos/'
function readOverrides() { try { return JSON.parse(localStorage.getItem(OVERRIDES) || '[]') } catch { return [] } }

async function gunzipText(url) {
  const r = await fetch(url)
  if (!r.ok) throw new Error(`${url} : ${r.status}`)
  const buf = new Uint8Array(await r.arrayBuffer())
  // Certains hébergeurs décompressent déjà le fichier : on vérifie la signature gzip
  if (buf[0] !== 0x1f || buf[1] !== 0x8b) return new TextDecoder().decode(buf)
  const stream = new Blob([buf]).stream().pipeThrough(new DecompressionStream('gzip'))
  return await new Response(stream).text()
}

export const data = {
  ready: false,
  builtIn: [],
  all: [],
  byId: new Map(),
  aliases: {},
  foods: [],
  ciqual: null,
  facts: new Map(),
  index: [],
  _vocab: null,
  _lex: null,
  extra: new Map(),  // recettes de la communauté ouvertes (non gardées)
  _allVersion: -1,

  async load(progress = () => {}) {
    progress('Chargement des recettes…')
    const [recipes, ciqual, facts, aliases] = await Promise.all([
      gunzipText('data/recipes.json.gz'), gunzipText('data/ciqual.tsv.gz'), gunzipText('data/facts.json.gz'),
      fetch('data/recipes-alias.json').then(r => r.json()).catch(() => ({})),
    ])
    progress('Préparation…')
    this.builtIn = JSON.parse(recipes).map(decodeRecipe)
    this.foods = parseCiqual(ciqual)
    this.ciqual = new CiqualIndex(this.foods)
    this.aliases = aliases
    const f = JSON.parse(facts).r
    for (const [id, a] of Object.entries(f)) {
      this.facts.set(id, { kcal: a[0], p: a[1], g: a[2], l: a[3], reliable: !!a[4], allergens: a[5] ? a[5].split(',') : [], veg: !!a[6], vegan: !!a[7] })
    }
    // Favoris enregistrés sous un ancien identifiant (recette fusionnée avec son doublon)
    const favs = store.prefs.favorites.map(id => aliases[id] || id)
    if (favs.some((id, i) => id !== store.prefs.favorites[i])) { store.prefs.favorites = [...new Set(favs)]; store.changed('prefs') }
    this.applyOverrides(readOverrides(), false)
    this.refresh()
    this.ready = true
  },

  /** Corrections acceptées (base_overrides) : remplacent titre, texte ou photo des recettes de base. Gardées hors connexion. */
  applyOverrides(list, save = true) {
    if (!Array.isArray(list)) return
    if (save) try { localStorage.setItem(OVERRIDES, JSON.stringify(list)) } catch { /* plein */ }
    this._original ||= new Map()
    for (const [id, r] of this._original) { const i = this.builtIn.findIndex(x => x.id === id); if (i >= 0) this.builtIn[i] = r }
    this._original.clear()
    for (const o of list) {
      const i = this.builtIn.findIndex(x => x.id === o.recipe)
      if (i < 0) continue
      const orig = this.builtIn[i]
      const enc = encodeRecipe(orig), fix = { ...(o.data || {}) }
      // Les lignes d'ingrédients inchangées gardent leurs aliments reconnus (placard, valeurs nutritionnelles)
      if (Array.isArray(fix.i)) {
        const keys = new Map((enc.i || []).filter(l => l.x && l.k).map(l => [l.x, l.k]))
        fix.i = fix.i.map(l => (l && l.x && !l.k && keys.has(l.x) ? { ...l, k: keys.get(l.x) } : l))
      }
      const merged = decodeRecipe({ ...enc, ...fix, id: orig.id, src: orig.source })
      if (o.photo) merged.image = o.photo.startsWith('http') ? o.photo : PHOTO_BASE() + o.photo
      merged.corrected = true
      this._original.set(orig.id, orig)
      this.builtIn[i] = merged
      if (o.data?.i) this.facts.set(orig.id, recipeFacts(merged, this.ciqual))
    }
    this._vocab = null
  },

  /** Recettes incluses + les miennes (les miennes remplacent celles du même identifiant), triées par nom. */
  refresh() {
    const own = store.own
    const ids = new Set(own.map(r => r.id))
    const list = [...own, ...this.builtIn.filter(r => !ids.has(r.id))]
    const keyed = list.map(r => [Text.norm(r.title), r]).sort((a, b) => (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0))
    this.all = keyed.map(x => x[1])
    this.byId = new Map(this.all.map(r => [r.id, r]))
    const oldIndex = new Map(this.index.map(ix => [ix.recipe, ix]))
    this.index = this.all.map(r => oldIndex.get(r) || new Indexed(r))
    // Mes recettes : valeurs calculées ici (celles incluses sont précalculées)
    for (const r of own) if (!this.facts.has(r.id) || r._factsFor !== r) { this.facts.set(r.id, recipeFacts(r, this.ciqual)); r._factsFor = r }
    this._allVersion = store.revision
  },

  get(id) { return this.byId.get(this.aliases[id] || id) || this.extra.get(id) || null },

  /** Mots connus des recettes, pour la recherche par phrase (calculés à la première phrase). */
  get lexicon() {
    if (this._lex?.list !== this.all) this._lex = { list: this.all, lexicon: new Lexicon(this.all, this.vocabulary) }
    return this._lex.lexicon
  },
  /** Lit les étapes des recettes par petits paquets, dès qu'on touche le champ de recherche : la première phrase ne bloque pas l'écran. */
  warm() {
    if (this._warming) return
    this._warming = true
    let i = 0
    const list = this.index
    const step = () => { const t = performance.now(); while (i < list.length && performance.now() - t < 12) traits(list[i++]); if (i < list.length) setTimeout(step, 4) }
    setTimeout(step, 50)
  },
  get vocabulary() { return (this._vocab ||= RecipeSearch.vocabulary(this.builtIn)) },
}
