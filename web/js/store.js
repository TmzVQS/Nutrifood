/*
 * Tout ce que l'on saisit reste dans le navigateur (IndexedDB), comme dans l'appli : journal, courses, placard,
 * semaine, produits scannés, pesées, mes recettes, favoris, profil, objectifs.
 * Le fichier de sauvegarde a exactement le format de l'appli Android : on passe de l'un à l'autre.
 */
import { decodeRecipe, encodeRecipe, readProfile, Targets, Text, D, N } from './core.js'

const DB = 'nutrifood'
const KEYS = ['tables', 'prefs', 'own', 'community', 'shops', 'extra']

function idb() {
  return new Promise((resolve, reject) => {
    const r = indexedDB.open(DB, 1)
    r.onupgradeneeded = () => r.result.createObjectStore('kv')
    r.onsuccess = () => resolve(r.result)
    r.onerror = () => reject(r.error)
  })
}
async function readAll() {
  const db = await idb()
  return new Promise((resolve, reject) => {
    const out = {}
    const tx = db.transaction('kv', 'readonly')
    const st = tx.objectStore('kv')
    KEYS.forEach(k => { const g = st.get(k); g.onsuccess = () => { out[k] = g.result } })
    tx.oncomplete = () => resolve(out)
    tx.onerror = () => reject(tx.error)
  })
}
async function write(key, value) {
  const db = await idb()
  return new Promise((resolve, reject) => {
    const tx = db.transaction('kv', 'readwrite')
    tx.objectStore('kv').put(value, key)
    tx.oncomplete = resolve
    tx.onerror = () => reject(tx.error)
  })
}

const emptyTables = () => ({ journal: [], shopping: [], pantry: [], plan: [], product: [], weight: [] })
export const DEFAULT_GOALS = { kcal: 2000, proteins: 75, carbs: 250, fat: 70 }

export const store = {
  tables: emptyTables(),
  prefs: { profile: readProfile(null), goals: { ...DEFAULT_GOALS }, favorites: [] },
  own: [],          // mes recettes (objets lisibles)
  community: null,  // session du compte de partage (jamais dans la sauvegarde)
  shops: {},        // magasins : position, liste, disponibilité habituelle
  extra: {},        // tables de l'appli Android pas encore affichées ici (repas habituels, eau) : gardées pour la synchro
  revision: 0,
  listeners: new Set(),
  dirty: new Set(),
  timer: null,

  async load() {
    try {
      const v = await readAll()
      if (v.tables) this.tables = { ...emptyTables(), ...v.tables }
      if (v.prefs) this.prefs = { ...this.prefs, ...v.prefs, profile: readProfile(v.prefs.profile) }
      if (v.own) this.own = v.own.map(decodeRecipe).map(r => ({ ...r, own: true }))
      this.community = v.community || null
      this.shops = v.shops || {}
      this.extra = v.extra || {}
    } catch (e) { console.warn('Lecture des données impossible', e) }
    // Le navigateur garde les données même s'il manque de place (quand il l'accepte)
    try { navigator.storage?.persist?.() } catch { /* pas grave */ }
  },

  /** Signale un changement : les écrans se redessinent, et la partie touchée est enregistrée. */
  changed(...keys) {
    keys.forEach(k => this.dirty.add(k))
    this.revision++
    this.listeners.forEach(f => f(this.revision))
    clearTimeout(this.timer)
    this.timer = setTimeout(() => this.flush(), 250)
  },
  async flush() {
    const keys = [...this.dirty]; this.dirty.clear()
    for (const k of keys) {
      const value = k === 'own' ? this.own.map(encodeRecipe) : this[k]
      try { await write(k, JSON.parse(JSON.stringify(value))) } catch (e) { console.warn('Enregistrement impossible', e) }
    }
  },
  subscribe(f) { this.listeners.add(f); return () => this.listeners.delete(f) },

  nextId(table) { return this.tables[table].reduce((m, r) => Math.max(m, r.id || 0), 0) + 1 },

  // ------------------------------------------------------------------ journal
  addEntry(day, meal, name, grams, values, source) {
    const e = { id: this.nextId('journal'), day, meal, name, grams, values, source: source || null, added: Date.now() }
    this.tables.journal.push(e); this.changed('tables'); return e
  },
  updateEntry(e) { const i = this.tables.journal.findIndex(x => x.id === e.id); if (i >= 0) { this.tables.journal[i] = e; this.changed('tables') } },
  deleteEntry(id) { this.tables.journal = this.tables.journal.filter(e => e.id !== id); this.changed('tables') },
  restoreEntry(e) { this.tables.journal.push({ ...e, id: this.nextId('journal') }); this.changed('tables') },
  entries(day) { return this.tables.journal.filter(e => e.day === day).sort((a, b) => a.meal - b.meal || a.added - b.added) },
  totalsByDay(from, to) {
    const out = new Map()
    for (const e of this.tables.journal) if (e.day >= from && e.day <= to) out.set(e.day, N.plus(out.get(e.day) || {}, e.values))
    return out
  },
  /** Aliments ajoutés récemment (un par nom), pour les rajouter en un geste. */
  recentFoods(limit = 30) {
    const seen = new Map()
    for (const e of this.tables.journal) { const k = e.name; const old = seen.get(k); if (!old || e.added >= old.added) seen.set(k, e) }
    return [...seen.values()].sort((a, b) => b.added - a.added).slice(0, limit)
  },

  // ------------------------------------------------------------------ repas habituels (créés dans l'appli)
  habits() {
    const items = s => { try { const l = typeof s === 'string' ? JSON.parse(s) : s; return Array.isArray(l) ? l : [] } catch { return [] } }
    return (this.extra.habit || []).map(h => ({ id: h.id, name: h.name, meal: h.meal, used: h.used || 0, items: items(h.items) }))
      .filter(h => h.items.length).sort((a, b) => b.used - a.used)
  },
  usedHabit(id) { const h = (this.extra.habit || []).find(x => x.id === id); if (h) { h.used = Date.now(); this.changed('extra') } },

  // ------------------------------------------------------------------ poids
  setWeight(day, kg) { this.tables.weight = this.tables.weight.filter(w => w.day !== day); this.tables.weight.push({ day, kg }); this.tables.weight.sort((a, b) => (a.day < b.day ? -1 : 1)); this.changed('tables') },
  weights() { return [...this.tables.weight].sort((a, b) => (a.day < b.day ? -1 : 1)) },

  // ------------------------------------------------------------------ produits
  saveProduct(p) {
    const old = this.tables.product.find(x => x.barcode === p.b)
    this.tables.product = this.tables.product.filter(x => x.barcode !== p.b)
    this.tables.product.push({ barcode: p.b, p, seen: Date.now(), fav: old?.fav || 0 })
    this.changed('tables')
  },
  product(barcode) { return this.tables.product.find(x => x.barcode === barcode)?.p || null },
  products(favFirst = false) {
    return [...this.tables.product].sort((a, b) => (favFirst ? (b.fav - a.fav) : 0) || b.seen - a.seen).map(x => [x.p, x.fav === 1])
  },
  setProductFavorite(barcode, fav) { const x = this.tables.product.find(r => r.barcode === barcode); if (x) { x.fav = fav ? 1 : 0; this.changed('tables') } },
  deleteProduct(barcode) { this.tables.product = this.tables.product.filter(x => x.barcode !== barcode); this.changed('tables') },

  // ------------------------------------------------------------------ courses
  shopping() { return [...this.tables.shopping].sort((a, b) => a.checked - b.checked || a.added - b.added) },
  addShopping(lines, recipe) {
    const existing = new Set(this.tables.shopping.filter(s => !s.checked).map(s => Text.norm(s.text)))
    const now = Date.now(); let n = 0; const seen = new Set()
    lines.map(l => l.trim()).filter(Boolean).forEach(t => {
      const k = Text.norm(t)
      if (existing.has(k) || seen.has(k)) return
      seen.add(k)
      this.tables.shopping.push({ id: this.nextId('shopping'), text: t, checked: 0, recipe: recipe || null, added: now + n }); n++
    })
    if (n) this.changed('tables')
    return n
  },
  toggleShopping(id) { const s = this.tables.shopping.find(x => x.id === id); if (s) { s.checked = s.checked ? 0 : 1; this.changed('tables') } },
  deleteShopping(id) { this.tables.shopping = this.tables.shopping.filter(x => x.id !== id); this.changed('tables') },
  clearChecked() { this.tables.shopping = this.tables.shopping.filter(x => !x.checked); this.changed('tables') },
  clearShopping() { this.tables.shopping = []; this.changed('tables') },

  // ------------------------------------------------------------------ placard
  pantry() { return this.tables.pantry.map(p => p.name).sort((a, b) => a.localeCompare(b, 'fr', { sensitivity: 'base' })) },
  addPantry(name) {
    const n = name.trim(); if (!n) return
    if (this.tables.pantry.some(p => Text.norm(p.name) === Text.norm(n))) return
    this.tables.pantry.push({ name: n, added: Date.now() }); this.changed('tables')
  },
  removePantry(name) { this.tables.pantry = this.tables.pantry.filter(p => p.name !== name); this.changed('tables') },

  // ------------------------------------------------------------------ semaine
  plan(from, to) { return this.tables.plan.filter(p => p.day >= from && p.day <= to).sort((a, b) => (a.day < b.day ? -1 : a.day > b.day ? 1 : a.meal - b.meal)) },
  addPlan(day, meal, recipe, servings) { this.tables.plan.push({ id: this.nextId('plan'), day, meal, recipe, servings }); this.changed('tables') },
  deletePlan(id) { this.tables.plan = this.tables.plan.filter(p => p.id !== id); this.changed('tables') },

  // ------------------------------------------------------------------ profil, objectifs, favoris
  get profile() { return this.prefs.profile },
  get goals() { return this.prefs.goals },
  setGoals(g) { this.prefs.goals = g; this.changed('prefs') },
  setProfile(p) {
    const before = this.prefs.profile.w
    this.prefs.profile = p
    if (p.w != null && (p.w !== before || !this.tables.weight.length)) this.setWeight(D.today(), p.w)
    if (p.auto) { const t = Targets.compute(p); if (t) this.prefs.goals = t }
    this.changed('prefs')
  },
  isFavorite(id) { return this.prefs.favorites.includes(id) },
  toggleFavorite(id) {
    const f = this.prefs.favorites
    this.prefs.favorites = f.includes(id) ? f.filter(x => x !== id) : [...f, id]
    this.changed('prefs')
  },

  // ------------------------------------------------------------------ mes recettes
  saveOwn(list) {
    const ids = new Set(list.map(r => r.id))
    this.own = [...this.own.filter(r => !ids.has(r.id)), ...list.map(r => ({ ...r, own: true }))]
    this.changed('own'); return list.length
  },
  deleteOwn(id) { this.own = this.own.filter(r => r.id !== id); this.changed('own') },
}

// ---------------------------------------------------------------------- sauvegarde (même fichier que l'appli)

export const Backup = {
  KIND: 'nutrifood-sauvegarde', VERSION: 2,

  export() {
    const t = store.tables
    const tables = {
      journal: t.journal.map(e => clean({ id: e.id, day: e.day, meal: e.meal, name: e.name, grams: e.grams, json: JSON.stringify(e.values), source: e.source, added: e.added })),
      shopping: t.shopping.map(s => clean({ id: s.id, text: s.text, checked: s.checked ? 1 : 0, recipe: s.recipe, added: s.added })),
      pantry: t.pantry.map(p => ({ name: p.name, added: p.added })),
      plan: t.plan.map(p => ({ ...p })),
      product: t.product.map(p => ({ barcode: p.barcode, json: JSON.stringify(p.p), seen: p.seen, fav: p.fav })),
      weight: t.weight.map(w => ({ day: w.day, kg: w.kg })),
      // Tables de l'appli que le site n'affiche pas encore (repas habituels, eau) : gardées telles quelles
      ...Object.fromEntries(Object.entries(store.extra || {}).map(([k, v]) => [k, v])),
    }
    const g = store.prefs.goals
    const reglages = {
      profil: { p: { t: 's', v: JSON.stringify(store.prefs.profile) } },
      objectifs: { kcal: { t: 'i', v: g.kcal }, p: { t: 'i', v: g.proteins }, g: { t: 'i', v: g.carbs }, l: { t: 'i', v: g.fat } },
      recettes: { fav: { t: 'set', v: store.prefs.favorites } },
    }
    const o = { type: Backup.KIND, version: Backup.VERSION, date: new Date().toISOString().slice(0, 19), tables, reglages }
    if (store.own.length) o.mesRecettes = store.own.map(encodeRecipe)
    return JSON.stringify(o)
  },

  /** Lit une sauvegarde (de l'appli ou du site) sans rien changer. */
  decode(text) {
    let o
    try { o = JSON.parse(text) } catch { throw new Error("Ce fichier n'est pas une sauvegarde de Nutrifood.") }
    if (o?.type !== Backup.KIND) throw new Error("Ce fichier n'est pas une sauvegarde de Nutrifood.")
    if ((o.version || 0) > Backup.VERSION) throw new Error('Sauvegarde faite avec une version plus récente de Nutrifood.')
    return o
  },

  summary(o) {
    const t = o.tables || {}
    const n = k => (Array.isArray(t[k]) ? t[k].length : 0)
    const days = new Set((t.journal || []).map(e => e.day)).size
    const mr = o.mesRecettes; const recipes = Array.isArray(mr) ? mr.length : Array.isArray(mr?.recettes) ? mr.recettes.length : 0
    const pl = (v, one, many) => `${v} ${v > 1 ? many : one}`
    return [
      pl(n('journal'), 'aliment noté', 'aliments notés') + ' sur ' + pl(days, 'jour', 'jours'),
      n('shopping') && pl(n('shopping'), 'article de courses', 'articles de courses'),
      n('pantry') && `${n('pantry')} dans le placard`,
      n('plan') && pl(n('plan'), 'repas prévu', 'repas prévus'),
      n('product') && pl(n('product'), 'produit scanné', 'produits scannés'),
      n('weight') && pl(n('weight'), 'pesée', 'pesées'),
      recipes && pl(recipes, 'recette à moi', 'recettes à moi'),
    ].filter(Boolean).join(' · ')
  },

  /** Remplace toutes mes données par celles de la sauvegarde (l'état d'avant est gardé pour pouvoir revenir). */
  async restore(o, { keepUndo = true } = {}) {
    if (keepUndo) try { localStorage.setItem('nutrifood-avant-restauration', Backup.export()) } catch { /* trop gros : tant pis */ }
    const t = o.tables || {}
    const parse = s => { try { return typeof s === 'string' ? JSON.parse(s) : (s || {}) } catch { return {} } }
    store.tables = {
      journal: (t.journal || []).map(e => ({ id: e.id, day: e.day, meal: e.meal, name: e.name, grams: e.grams, values: parse(e.json), source: e.source ?? null, added: e.added || 0 })),
      shopping: (t.shopping || []).map(s => ({ id: s.id, text: s.text, checked: s.checked ? 1 : 0, recipe: s.recipe ?? null, added: s.added || 0 })),
      pantry: (t.pantry || []).map(p => ({ name: p.name, added: p.added || 0 })),
      plan: (t.plan || []).map(p => ({ id: p.id, day: p.day, meal: p.meal, recipe: p.recipe, servings: p.servings })),
      product: (t.product || []).map(p => ({ barcode: p.barcode, p: parse(p.json), seen: p.seen || 0, fav: p.fav ? 1 : 0 })).filter(p => p.p.b),
      weight: (t.weight || []).map(w => ({ day: w.day, kg: w.kg })),
    }
    store.extra = Object.fromEntries(['habit', 'water'].filter(k => Array.isArray(t[k])).map(k => [k, t[k]]))
    const r = o.reglages || {}
    const pv = r.profil?.p?.v
    const g = r.objectifs || {}
    store.prefs = {
      profile: readProfile(pv ? parse(pv) : null),
      goals: { kcal: g.kcal?.v ?? 2000, proteins: g.p?.v ?? 75, carbs: g.g?.v ?? 250, fat: g.l?.v ?? 70 },
      favorites: r.recettes?.fav?.v || [],
    }
    const mr = o.mesRecettes
    const list = Array.isArray(mr) ? mr : Array.isArray(mr?.recettes) ? mr.recettes : []
    store.own = list.map(x => { try { return { ...decodeRecipe(x), own: true } } catch { return null } }).filter(Boolean)
    store.changed('tables', 'prefs', 'own', 'extra')
    await store.flush()
  },

  fileName() { return `Nutrifood-${D.today()}.json` },
}

function clean(o) { for (const k of Object.keys(o)) if (o[k] == null) delete o[k]; return o }
