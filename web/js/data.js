/* Recettes, table Ciqual et valeurs des recettes : chargées une fois (puis gardées hors connexion par sw.js). */
import { decodeRecipe, parseCiqual, CiqualIndex, Indexed, RecipeSearch, recipeFacts, Text } from './core.js'
import { store } from './store.js'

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
    this.refresh()
    this.ready = true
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

  get vocabulary() { return (this._vocab ||= RecipeSearch.vocabulary(this.builtIn)) },
}
