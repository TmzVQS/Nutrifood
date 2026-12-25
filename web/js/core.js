/*
 * Nutrifood (site) : la logique de l'appli Android, portée telle quelle depuis Kotlin
 * (data/Recipes.kt, Food.kt, Aliases.kt, Profile.kt, Advice.kt, Stats.kt, Shops.kt).
 * Aucun accès au navigateur ici : le même fichier sert au script de préparation des données (Node).
 * Quand un calcul change dans l'appli, il doit changer ici aussi (tools/build-data.mjs le vérifie).
 */
import { ALIAS_SOURCE, ALIAS_CUTS } from './aliases.gen.js'
import { DIET_SOURCE } from './dietwords.gen.js'
import { UNIT_SOURCE, PIECE_SOURCE, DISH_SOURCE } from './weights.gen.js'

// Limites de mot comme Java (\b connaît les lettres accentuées) : « g » ne doit pas trouver « gâteau »
const WB = '(?<![\\p{L}\\p{N}_])'
const WE = '(?![\\p{L}\\p{N}_])'
const rx = (src, flags = '') => new RegExp(src.replaceAll('\\b<', WB).replaceAll('\\b>', WE), 'u' + flags)

const cmp = (a, b) => (a < b ? -1 : a > b ? 1 : 0)
/** Tri sur plusieurs clés (comme compareBy de Kotlin). */
export const by = (...keys) => (a, b) => { for (const k of keys) { const c = cmp(k(a), k(b)); if (c) return c } return 0 }
const minBy = (list, compare) => list.reduce((best, x) => (best === undefined || compare(x, best) < 0 ? x : best), undefined)

// ---------------------------------------------------------------------------------------------- texte

const SMALL = new Set(['de', 'd', 'du', 'des', 'la', 'le', 'l', 'les', 'a', 'au', 'aux', 'en', 'et', 'un', 'une', 'ou', 'pour', 'avec', 'sans'])
const KEEP = new Set(['riz', 'noix', 'jus', 'pois', 'anis', 'ananas', 'cassis', 'radis', 'mais', 'frais', 'gras', 'petits', 'brebis', 'tamaris', 'paris', 'chips'])
const DESCRIPTORS = new Set(['petit', 'petite', 'grand', 'grande', 'gro', 'gros', 'grosse', 'moyen', 'moyenne', 'beau', 'belle', 'bon', 'bonne',
  'joli', 'jolie', 'cuisson', 'facultatif', 'facultative', 'environ', 'quelque', 'bel'])

const EGG_TYPO = /\b(?:(b)(?:euf|ouef|eouf|oef|oeuff|oeeuf|ooeuf)|(?:euf|ouef|eouf|oef|oeuff|oeeuf|ooeuf|ouf(?=s\b)))(s?)\b/g

export const Text = {
  norm(s) {
    const t = String(s).toLocaleLowerCase('fr').replaceAll('œ', 'oe').replaceAll('æ', 'ae').replaceAll('’', "'")
    return Text.egg(t.normalize('NFD').replace(/\p{M}+/gu, '').replace(/[^a-z0-9]+/g, ' ').trim())
  },
  /** « ouef », « eufs », « beuf » : les fautes courantes sur œuf et bœuf, corrigées pour toutes les recherches (et pour les allergies). Comme Recipes.kt */
  egg(s) { return s.replace(EGG_TYPO, (_, b, x) => (b || '') + 'oeuf' + x) },
  singular(w) {
    if (w.length <= 3) return w
    if (KEEP.has(w)) return w === 'petits' ? 'petit' : w
    if (w.endsWith('eaux') || w.endsWith('eux')) return w.slice(0, -1)
    if (w.endsWith('aux')) return w.slice(0, -3) + 'al'
    if (w.endsWith('s') || w.endsWith('x')) return w.slice(0, -1)
    return w
  },
  words(s) { return Text.norm(s).split(' ').filter(w => w && !SMALL.has(w)).map(Text.singular) },
  ingredientWords(s) { return Text.words(s).filter(w => !DESCRIPTORS.has(w) && w.length > 1) },
  slug(s) { return Text.norm(s).replaceAll(' ', '-') || 'recette' },
  matchesAt(words, phrase, i) {
    if (!phrase.length || i < 0 || i + phrase.length > words.length) return false
    for (let k = 0; k < phrase.length; k++) if (words[i + k] !== phrase[k]) return false
    return true
  },
  containsPhrase(words, phrase) {
    if (!phrase.length || phrase.length > words.length) return false
    for (let i = 0; i <= words.length - phrase.length; i++) if (Text.matchesAt(words, phrase, i)) return true
    return false
  },
}
const capitalize = s => (s ? s.charAt(0).toLocaleUpperCase('fr') + s.slice(1) : s)
export { capitalize }

// ---------------------------------------------------------------------------------------------- recettes

/** Recette au format compact de l'appli (« t », « i », « s »…) → objet lisible. */
export function decodeRecipe(o) {
  // Listes parfois écrites comme un seul texte dans les données (ex. « tip » : 2 040 recettes)
  const list = v => (Array.isArray(v) ? v : v == null || v === '' ? [] : [v])
  const lines = list(o.i).map(l => (l.h != null ? { text: l.h, keys: [], header: true } : { text: l.x, keys: l.k || [], header: false }))
  const steps = list(o.s).map(s => (s && typeof s === 'object' ? { text: s.h, header: true } : { text: String(s), header: false }))
  const title = o.t
  return {
    id: o.id || Text.slug(title), title, kinds: list(o.k), tags: list(o.tg), origins: list(o.o), lines, steps,
    servings: o.n > 0 ? o.n : null, description: o.d || null, image: o.img || null, similar: o.ill === 1, tips: list(o.tip).map(String),
    source: o.src || (o.own ? null : title), own: !!o.own, minutes: o.min > 0 ? o.min : null, altTitle: o.at || null,
  }
}

export function encodeRecipe(r) {
  const o = { id: r.id, t: r.title }
  if (r.kinds?.length) o.k = r.kinds
  if (r.tags?.length) o.tg = r.tags
  if (r.origins?.length) o.o = r.origins
  o.i = r.lines.map(l => (l.header ? { h: l.text } : { x: l.text, k: l.keys || [] }))
  o.s = r.steps.map(s => (s.header ? { h: s.text } : s.text))
  if (r.servings != null) o.n = r.servings
  if (r.description != null) o.d = r.description
  if (r.image != null) o.img = r.image
  if (r.similar) o.ill = 1
  if (r.tips?.length) o.tip = r.tips
  if (r.source != null) o.src = r.source
  if (r.own) o.own = true
  if (r.minutes != null) o.min = r.minutes
  if (r.altTitle != null) o.at = r.altTitle
  return o
}

export const ingredientsOf = r => r.lines.filter(l => !l.header)

/** MD5 d'un texte (le rangement des fichiers de Wikimedia Commons en dépend). */
function md5(text) {
  const b = new TextEncoder().encode(text), n = b.length, words = new Int32Array((((n + 8) >> 6) + 1) * 16)
  for (let i = 0; i < n; i++) words[i >> 2] |= b[i] << ((i % 4) * 8)
  words[n >> 2] |= 0x80 << ((n % 4) * 8); words[words.length - 2] = n * 8
  const S = [7, 12, 17, 22, 5, 9, 14, 20, 4, 11, 16, 23, 6, 10, 15, 21]
  let h = [0x67452301, 0xefcdab89 | 0, 0x98badcfe | 0, 0x10325476]
  for (let o = 0; o < words.length; o += 16) {
    let [a, x, c, d] = h
    for (let i = 0; i < 64; i++) {
      const r = i >> 4
      const f = r === 0 ? (x & c) | (~x & d) : r === 1 ? (d & x) | (~d & c) : r === 2 ? x ^ c ^ d : c ^ (x | ~d)
      const g = [i, 5 * i + 1, 3 * i + 5, 7 * i][r] % 16
      const t = (a + f + Math.floor(Math.abs(Math.sin(i + 1)) * 2 ** 32) + words[o + g]) | 0
      const k = S[r * 4 + (i % 4)]
      a = d; d = c; c = x; x = (x + ((t << k) | (t >>> (32 - k)))) | 0
    }
    h = [(h[0] + a) | 0, (h[1] + x) | 0, (h[2] + c) | 0, (h[3] + d) | 0]
  }
  return h.map(v => [0, 8, 16, 24].map(k => ((v >>> k) & 255).toString(16).padStart(2, '0')).join('')).join('')
}

const commonsName = i => i.replaceAll(' ', '_')
/** Page de la photo sur Wikimedia Commons (auteur et licence), ou null. */
export const imagePage = r => (r.image && !r.image.startsWith('http') ? 'https://commons.wikimedia.org/wiki/File:' + encodeURIComponent(commonsName(r.image)) : null)

/** Adresse de la photo, ou null : la vignette de Wikimedia Commons, en direct (sans leurs redirections : 3 fois moins d'attente). */
export function imageUrl(r, width = 800) {
  const i = r.image
  if (!i) return null
  if (i.startsWith('http')) return i
  const f = commonsName(i), h = md5(f), q = encodeURIComponent(f)
  const w = [250, 500, 960, 1280].find(x => x >= width) || 1280   // les tailles toujours prêtes chez eux
  return `https://thumb.wikimedia.org/wikipedia/commons/thumb/${h[0]}/${h.slice(0, 2)}/${q}/${w}px-${q}${/\.webp$/i.test(f) ? '.jpg' : ''}`
}
/** Deuxième essai quand la vignette directe ne répond pas (photo plus petite que demandé, renommée…). */
export function imageFallback(url) {
  const m = /^https:\/\/thumb\.wikimedia\.org\/wikipedia\/commons\/thumb\/\w\/\w\w\/([^/]+)\/(\d+)px-/.exec(url || '')
  return m ? `https://commons.wikimedia.org/wiki/Special:FilePath/${m[1]}?width=${m[2]}` : null
}

export function sourceUrl(r) {
  const s = r.source
  if (!s) return null
  if (s.startsWith('http')) return s
  if (r.own) return null
  return 'https://fr.wikibooks.org/wiki/Livre_de_cuisine/' + encodeURIComponent(s.replaceAll(' ', '_'))
}

/** Fichier de recettes (export de Nutrifood, ou recettes tirées de livres). */
export function parseRecipeFile(text) {
  const t = text.trim()
  const v = JSON.parse(t)
  const arr = Array.isArray(v) ? v : (Array.isArray(v.recettes) ? v.recettes : [v])
  const out = []
  for (const o of arr) {
    try { const r = decodeRecipe(o); if (!r.title) continue; out.push(r.source === r.title ? { ...r, source: null } : r) } catch { /* recette illisible */ }
  }
  return out
}

// ---------------------------------------------------------------------------------------------- recherche

const SYNONYMS = {
  'chantilly': ['creme fouettee', 'creme chantilly'], 'creme fouettee': ['chantilly'], 'pomme terre': ['patate'], 'patate': ['pomme terre'],
  'oeuf': ['jaune oeuf', 'blanc oeuf'], 'viande hachee': ['boeuf hache', 'steak hache'], 'boeuf hache': ['viande hachee', 'steak hache'],
  'lardon': ['poitrine fumee'], 'maizena': ['fecule mai'], 'fecule mai': ['maizena'], 'courgette': ['zucchini'],
}
const NOT_THIS = {
  'pomme': [['pomme', 'terre']], 'noix': [['noix', 'coco'], ['noix', 'muscade'], ['noix', 'cajou'], ['noix', 'pecan']],
  'beurre': [['beurre', 'cacahuete'], ['beurre', 'arachide']], 'oignon': [['oignon', 'vert']], 'lait': [['lait', 'coco']],
}

export class Query {
  constructor(text) {
    const words = Text.words(text)
    const key = words.join(' ')
    this.bad = NOT_THIS[key] || []
    this.variants = words.length ? [words, ...(SYNONYMS[key] || []).map(s => Text.words(s))] : []
  }
  foundAt(lineWords, i) { return this.variants.some(v => Text.matchesAt(lineWords, v, i) && this.bad.every(b => !Text.matchesAt(lineWords, b, i))) }
  foundIn(lineWords) {
    return this.variants.some(v => {
      for (let i = 0; i <= lineWords.length - v.length; i++) if (Text.matchesAt(lineWords, v, i) && this.bad.every(b => !Text.matchesAt(lineWords, b, i))) return true
      return false
    })
  }
}

const LEAD = new Set(['jaune', 'blanc', 'zeste', 'jus', 'gousse', 'feuille', 'filet', 'morceau', 'tranche', 'brin', 'pincee', 'verre', 'tasse', 'boite',
  'sachet', 'botte', 'poignee', 'cuillere', 'cuilleree', 'soupe', 'cafe', 'the', 'demi', 'litre', 'ml', 'cl', 'dl', 'kg', 'gramme', 'son', 'poid', 'quantite',
  'necessaire', 'un', 'peu', 'noix', 'noisette', 'rondelle', 'cube', 'paquet', 'pot', 'canette', 'brique', 'bol', 'branche', 'tete', 'c', 's', 'cs', 'cc', 'g', 'l'])
const STAPLES = ['sel', 'poivre', 'eau', 'huile', 'huile olive', 'huile vegetale', 'fleur sel', 'glacon'].map(s => new Query(s))
const OPTIONAL = /facultati|optionnel|au choix|pour servir|pour décorer|pour la décoration|selon (le|votre) goût/iu

/** Mots d'une recette, calculés une fois (et seulement quand une recherche en a besoin). */
export class Indexed {
  constructor(recipe) {
    this.recipe = recipe
    this.titleNorm = Text.norm(recipe.title)
    this.altNorm = recipe.altTitle ? Text.norm(recipe.altTitle) : ''
  }
  get lineWords() { return (this._lw ||= ingredientsOf(this.recipe).map(l => Text.words(l.text + ' ' + l.keys.join(' ')))) }
  get altWords() { return (this._aw ||= Text.words(this.recipe.altTitle || '')) }
  get titleWords() { return (this._tw ||= Text.words(this.recipe.title)) }
  get heads() {
    return (this._h ||= ingredientsOf(this.recipe).map(l => {
      const w = Text.ingredientWords(RecipeNutrition.parseLine(l.text)[1])
      let i = 0
      while (i < w.length && (LEAD.has(w[i]) || /\d/.test(w[i]))) i++
      return w.slice(i)
    }))
  }
}

const headIs = (head, p) => head.length > 0 && p.foundIn(head) && p.foundAt(head, 0)
const distinctByNorm = list => { const seen = new Set(); return list.filter(x => { const n = Text.norm(x); if (seen.has(n)) return false; seen.add(n); return true }) }

export const RecipeSearch = {
  /** Recettes avec les ingrédients choisis : celles qui les ont tous d'abord, puis le plus d'ingrédients en commun. */
  byIngredients(index, wanted) {
    const q = distinctByNorm(wanted.map(s => s.trim()).filter(Boolean))
    if (!q.length) return []
    const prepared = q.map(s => new Query(s))
    const out = []
    for (const ix of index) {
      const matched = q.filter((_, i) => { const p = prepared[i]; return ix.lineWords.some(w => p.foundIn(w)) || p.foundIn(ix.titleWords) })
      if (matched.length) out.push({ recipe: ix.recipe, matched, missing: q.filter(x => !matched.includes(x)) })
    }
    return out.sort(by(h => h.missing.length, h => ingredientsOf(h.recipe).length, h => h.recipe.title))
  },

  /** Placard : recettes faisables UNIQUEMENT avec [have] (plus sel, poivre, eau, huile et les ingrédients facultatifs). */
  onlyWith(index, have, allowMissing = 0) {
    const q = distinctByNorm(have.map(s => s.trim()).filter(Boolean))
    if (!q.length) return []
    const prepared = q.map(s => new Query(s))
    const out = []
    outer: for (const ix of index) {
      const used = new Set(); const missing = []
      const ings = ingredientsOf(ix.recipe)
      for (let n = 0; n < ings.length; n++) {
        const head = ix.heads[n]
        const hit = prepared.findIndex(p => headIs(head, p))
        if (hit >= 0) used.add(q[hit])
        else if (STAPLES.some(p => headIs(head, p)) || OPTIONAL.test(ings[n].text) || !head.length) { /* toujours là */ }
        else { missing.push(ings[n].text); if (missing.length > allowMissing) continue outer }
      }
      if (used.size) out.push({ recipe: ix.recipe, matched: q.filter(x => used.has(x)), missing })
    }
    return out.sort(by(h => h.missing.length, h => -h.matched.length, h => h.recipe.title))
  },

  /** Recettes dont le nom (ou sa traduction) contient tous les mots tapés. */
  byName(index, query) {
    const q = Text.norm(query)
    if (!q) return index.map(ix => ix.recipe)
    const parts = q.split(' ').filter(Boolean)
    const hit = norm => { const ws = norm.split(' '); return parts.every(p => ws.some(w => w.startsWith(p)) || ws.some(w => w.startsWith(Text.singular(p)))) }
    return index.filter(ix => hit(ix.titleNorm) || (ix.altNorm && hit(ix.altNorm)))
      .sort(by(ix => !ix.titleNorm.startsWith(q) && !ix.altNorm.startsWith(q), ix => !hit(ix.titleNorm), ix => ix.recipe.title.length))
      .map(ix => ix.recipe)
  },

  /** Ingrédients connus (pour proposer pendant la saisie), du plus courant au plus rare. */
  vocabulary(recipes) {
    const count = new Map()
    for (const r of recipes) for (const l of ingredientsOf(r)) for (const k of l.keys) {
      const t = k.trim().toLocaleLowerCase('fr')
      if (t.length >= 2 && t.length <= 40) count.set(t, (count.get(t) || 0) + 1)
    }
    return [...count.entries()].sort((a, b) => b[1] - a[1]).map(e => e[0])
  },
}

// ---------------------------------------------------------------------------------------------- quantités

const VULGAR = { '½': 0.5, '¼': 0.25, '¾': 0.75, '⅓': 1 / 3, '⅔': 2 / 3, '⅛': 0.125, '⅜': 0.375, '⅝': 0.625, '⅞': 0.875 }
// « 1 ½ », « 1 1/2 », « 1,5 », « 3/4 », « ½ »
const NUM = '(\\d+\\s?[½¼¾⅓⅔⅛⅜⅝⅞]|\\d+\\s\\d/\\d(?!\\d)|\\d+(?:[.,]\\d+)?(?:\\s*/\\s*\\d+)?|[½¼¾⅓⅔⅛⅜⅝⅞])'
const END = '(?![\\p{L}\\d])'
const MEASURE_UNIT = `(?:kg|g|gr|grammes?|ml|cl|dl|l|litres?)${END}`
const LEAD_QTY = new RegExp(`^(\\s*(?:[-•*·]\\s*)?(?:(?:environ|env\\.|~|≈)\\s*)?)${NUM}(?:(\\s*(?:à|-|–|ou)\\s*)${NUM})?`, 'iu')
const COUNT_WORDS = { un: 1, une: 1, deux: 2, trois: 3, quatre: 4, cinq: 5, six: 6, sept: 7, huit: 8, neuf: 9, dix: 10, douze: 12 }
const WORD_LEAD = new RegExp(`^(${Object.keys(COUNT_WORDS).sort((a, b) => b.length - a.length).join('|')})\\s(?!(?:peu|bon peu|filet|trait|soupçon|fois|demi|demie|dizaine|douzaine|quart|peu)${END})`, 'iu')
// « Farine : 250 g », « Beurre (100 g) » : la quantité après le nom
const TAIL_QTY = new RegExp(`^([^\\d(:]{3,60}?\\s?[:,(–\\-]*\\s?(?:environ\\s)?)${NUM}(?=\\s?${MEASURE_UNIT})`, 'iu')
// « 480 ml (225 g) de cheddar » : le poids entre parenthèses suit, sauf celui d'une boîte (« 2 boîtes (400 g) »)
const PAREN_QTY = new RegExp(`\\((?:environ\\s)?${NUM}\\s?${MEASURE_UNIT}(?:\\s?/\\s?${NUM}\\s?${MEASURE_UNIT})*\\)`, 'iu')
const NUM_UNIT = new RegExp(`${NUM}(?=\\s?${MEASURE_UNIT})`, 'giu')
const PACKED = /^\s*(?:(?:petite?s?|grande?s?|grosse?s?)\s)?(?:bo[iî]te|bocal|bocaux|conserve|paquet|pot|brique|sachet|barquette|bouteille|canette|tranche|steak|pi[eè]ce|morceau|filet|blanc|pav)/iu

export const fr1 = v => v.toFixed(1).replace('.', ',')

export const Quantities = {
  parse(s) {
    const t = s.trim()
    if (t.length === 1 && t in VULGAR) return VULGAR[t]
    let mixed = /^(\d+)\s?([½¼¾⅓⅔⅛⅜⅝⅞])$/.exec(t)
    if (mixed) return Number(mixed[1]) + VULGAR[mixed[2]]
    mixed = /^(\d+)\s(\d\/\d)$/.exec(t)
    if (mixed) { const f = Quantities.parse(mixed[2]); return f == null ? null : Number(mixed[1]) + f }
    if (t.includes('/')) {
      const parts = t.split('/').map(x => x.trim().replace(',', '.')).map(x => (/^[+-]?(\d+\.?\d*|\.\d+)$/.test(x) ? Number(x) : NaN))
      if (parts.length < 2 || parts.some(Number.isNaN)) return null
      const [a, b] = parts
      return b === 0 ? null : a / b
    }
    const x = t.replace(',', '.')
    return /^[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?$/.test(x) ? Number(x) : null
  },

  format(v) {
    if (v <= 0) return '0'
    const whole = Math.floor(v); const frac = v - whole
    let fracText
    if (frac < 0.07) fracText = ''
    else if (Math.abs(frac - 0.25) < 0.07) fracText = '1/4'
    else if (Math.abs(frac - 0.5) < 0.07) fracText = '1/2'
    else if (Math.abs(frac - 0.75) < 0.07) fracText = '3/4'
    else if (Math.abs(frac - 1 / 3) < 0.05) fracText = '1/3'
    else if (Math.abs(frac - 2 / 3) < 0.05) fracText = '2/3'
    else if (frac > 0.93) return String(whole + 1)
    else fracText = null
    if (fracText === null) return v >= 10 ? String(Math.round(v)) : fr1(v).replace(/,0$/, '')
    if (v >= 10) return String(Math.round(v))
    if (whole === 0 && fracText) return fracText
    if (!fracText) return String(whole)
    return `${whole} ${fracText}`
  },

  /** Ligne d'ingrédients pour [factor] fois plus de personnes. */
  scale(line, factor) {
    if (factor === 1) return line
    const m = LEAD_QTY.exec(line)
    if (!m) {
      const w = WORD_LEAD.exec(line)
      if (w) return Quantities.format(COUNT_WORDS[w[1].toLowerCase()] * factor) + ' ' + line.slice(w[0].length)
      const t = TAIL_QTY.exec(line)
      const v = t ? Quantities.parse(t[2]) : null
      return v == null ? line : t[1] + Quantities.format(v * factor) + line.slice(t[0].length)
    }
    const a = Quantities.parse(m[2])
    if (a == null) return line
    const after = line.slice(m[0].length)
    if (rx('^\\s*(°|degr|cm\\b>|mm\\b>|min|h\\b>|heure)').test(after)) return line
    const b = m[4] ? Quantities.parse(m[4]) : null
    const head = m[1] + Quantities.format(a * factor) + (b != null ? m[3] + Quantities.format(b * factor) : '')
    const p = PACKED.test(after) ? null : PAREN_QTY.exec(after)
    if (!p) return head + after
    const inner = p[0].replace(NUM_UNIT, (all, n) => { const v = Quantities.parse(n); return v == null ? all : Quantities.format(v * factor) })
    return head + after.slice(0, p.index) + inner + after.slice(p.index + p[0].length)
  },

  /** Durées citées dans une étape (en secondes), pour proposer des minuteurs. */
  durations(step) {
    const re = rx('(\\d+(?:[.,]\\d+)?)\\s*(?:(?:à|-)\\s*(\\d+(?:[.,]\\d+)?)\\s*)?(heures?|h|minutes?|min|mn|secondes?|s)\\b>(?:\\s*(\\d{1,2})\\b>(?!\\s*(?:°|g\\b>|cm)))?', 'gi')
    const out = []
    for (const m of step.matchAll(re)) {
      const v = Number((m[2] || m[1]).replace(',', '.'))
      if (Number.isNaN(v)) continue
      const unit = m[3].toLowerCase()
      const sec = Math.trunc(unit.startsWith('h') ? v * 3600 + (Number(m[4]) || 0) * 60 : unit.startsWith('s') ? v : v * 60)
      if (sec >= 10 && sec <= 48 * 3600 && !out.includes(sec)) out.push(sec)
    }
    return out
  },

  formatDuration(sec) {
    const h = Math.floor(sec / 3600); const m = Math.floor((sec % 3600) / 60); const s = sec % 60
    if (h > 0 && m > 0) return `${h} h ${String(m).padStart(2, '0')}`
    if (h > 0) return `${h} h`
    if (m > 0 && s > 0) return `${m} min ${s} s`
    if (m > 0) return `${m} min`
    return `${s} s`
  },
}

// ---------------------------------------------------------------------------------------------- nutriments

/** Valeurs pour 100 g (ou pour une quantité), au format de l'appli : kcal, p, g, s, l, ags, f, sel. */
export const NKEYS = ['kcal', 'p', 'g', 's', 'l', 'ags', 'f', 'sel']
export const N = {
  times(n, grams) { const f = grams / 100; const o = {}; for (const k of NKEYS) if (n?.[k] != null) o[k] = n[k] * f; return o },
  plus(a, b) { const o = {}; for (const k of NKEYS) { const x = a?.[k]; const y = b?.[k]; if (x != null || y != null) o[k] = (x ?? 0) + (y ?? 0) } return o },
  sum(list) { return list.reduce((acc, n) => N.plus(acc, n), {}) },
}

// ---------------------------------------------------------------------------------------------- Ciqual

export function parseCiqual(tsv) {
  const out = []
  const lines = tsv.split('\n')
  for (let i = 1; i < lines.length; i++) {
    const l = lines[i]
    if (!l.trim()) continue
    const c = l.split('\t')
    if (c.length < 12) continue
    const d = j => { const t = c[j]?.trim(); if (!t) return undefined; const v = Number(t); return Number.isNaN(v) ? undefined : v }
    const per100 = {}
    ;['kcal', 'p', 'g', 's', 'l', 'ags', 'f', 'sel'].forEach((k, j) => { const v = d(4 + j); if (v !== undefined) per100[k] = v })
    const f = { code: c[0], name: c[1], english: c[2], group: c[3], per100 }
    f.words = Text.words(f.name)
    out.push(f)
  }
  return out
}

const RAW = rx('\\b<(cru|crue|nature|frais|fraîche|entier)\\b>', 'i')
const PREPARED = rx('\\b<(préemballée?s?|enrichie?s?)\\b>', 'i')
const isRaw = name => RAW.test(name)
const isPrepared = f => f.group === 'entrées et plats composés' || f.group === 'aliments infantiles' || PREPARED.test(f.name)

export const Ciqual = {
  wordMatches(foodWord, w) { return foodWord === w || (foodWord.startsWith(w) && ['s', 'x', 'e', 'es'].includes(foodWord.slice(w.length))) },

  /** Aliments dont le nom contient les mots tapés (début de mot) : le premier mot compte le plus. */
  search(foods, query, limit = 50) {
    const q = Text.words(query)
    if (!q.length) return []
    return foods.filter(f => q.every(w => f.words.some(x => x.startsWith(w))))
      .sort(by(f => (f.words[0]?.startsWith(q[0]) ? 0 : 1), f => (isRaw(f.name) ? 0 : 1), f => f.name.length))
      .slice(0, limit)
  },

  best(candidates, q) {
    if (!candidates.length || !q.length) return null
    const wm = Ciqual.wordMatches
    const matched = f => q.filter(w => f.words.some(x => wm(x, w))).length
    const starts = f => f.words.length > 0 && q.some(w => wm(f.words[0], w))
    const score = f => matched(f) + (starts(f) ? 1 : 0)
    // … ou dans le premier mot d'un aliment (« vrai beurre ») : « charbon de bois » n'est pas du lait
    const first = candidates.filter(f => f.words.length && wm(f.words[0], q[0]))
    const pool0 = first.length ? first : candidates.filter(f => q.slice(0, 3).some(w => f.words.length && wm(f.words[0], w)))
    const simple = pool0.filter(f => !isPrepared(f))
    const pool = simple.length ? simple : pool0
    if (!pool.length) return null
    return minBy(pool, by(f => -score(f), f => (f.words.length && wm(f.words[0], q[0]) ? 0 : 1), f => (isPrepared(f) ? 1 : 0),
      f => (isRaw(f.name) ? 0 : 1), f => f.words.filter(fw => !q.some(w => wm(fw, w))).length, f => f.name.length, f => f.code))
  },
}

/** Index des aliments par mot : retrouver l'aliment d'un ingrédient très vite (CiqualIndex de l'appli). */
export class CiqualIndex {
  constructor(foods) {
    this.foods = foods
    this.byWord = new Map()
    for (const f of foods) for (const w of new Set(f.words)) { if (!this.byWord.has(w)) this.byWord.set(w, []); this.byWord.get(w).push(f) }
    this.keys = [...this.byWord.keys()]
    this.byName = new Map(foods.map(f => [f.name, f]))
    this.byCode = new Map(foods.map(f => [f.code, f]))
    this.memo = new Map(); this.matches = new Map()
  }
  with(w) {
    let s = this.memo.get(w)
    if (!s) {
      s = new Set()
      for (const k of this.keys) if (Ciqual.wordMatches(k, w)) for (const f of this.byWord.get(k)) s.add(f)
      this.memo.set(w, s)
    }
    return s
  }
  bestMatch(ingredient) {
    const q = Text.ingredientWords(ingredient)
    if (!q.length) return null
    const key = q.join(' ')
    if (this.matches.has(key)) return this.matches.get(key)
    const aliasName = Aliases.find(q)
    let r = aliasName ? this.byName.get(aliasName) : undefined
    if (!r && aliasName !== '?') { const c = Aliases.core(q); const set = new Set(); for (const w of c) for (const f of this.with(w)) set.add(f); r = Ciqual.best([...set], c) }
    this.matches.set(key, r || null)
    return r || null
  }
}

// ---------------------------------------------------------------------------------------------- correspondances

const RULES = ALIAS_SOURCE.split('\n').map(l => l.trim()).filter(Boolean).map(l => {
  const [left, name] = l.split('=>').map(x => x.trim())
  const parts = left.split(' ').filter(Boolean)
  return { head: Text.singular(parts[0]), need: parts.slice(1).filter(p => p.startsWith('+')).map(p => p.slice(1)), not: parts.slice(1).filter(p => p.startsWith('-')).map(p => p.slice(1)), name }
})
const CONTAINERS = new Set(ALIAS_CUTS.split(' '))

export const Aliases = {
  find(q) {
    if (!q.length) return null
    const has = w => q.some(x => Ciqual.wordMatches(x, w))
    const r = RULES.find(r => q[0] === r.head && r.need.every(has) && !r.not.some(has))
    if (r) return r.name
    return q.length > 1 && CONTAINERS.has(q[0]) ? Aliases.find(q.slice(1)) : null
  },
  /** Les mots sans les découpes et contenants du début. */
  core(q) { let i = 0; while (i < q.length && CONTAINERS.has(q[i])) i++; return i < q.length ? q.slice(i) : q },
  names() { return new Set(RULES.map(r => r.name).filter(n => n !== '?')) },
}

// ---------------------------------------------------------------------------------------------- valeurs d'une recette

/** Poids d'une ligne d'ingrédient (jumeau de data/Weights.kt, mêmes tables). Tout se lit en minuscules et sans accents. */
const UNITS = UNIT_SOURCE.split('\n').map(l => { const c = l.split(' | ').map(x => x.trim()); return { re: new RegExp('^(?:' + c[0] + ')'), grams: c[1] === '?' ? null : Number(c[1]), volume: c[2] === 'v' } })
const PIECES = PIECE_SOURCE.split(/[\n,]/).map(x => x.trim().split('=')).map(([k, g]) => [Text.words(k), Number(g)])
const DISHES = DISH_SOURCE.split('\n').map(l => { const c = l.split(' | ').map(x => x.trim()); return { grams: Number(c[1]), max: Number(c[2]), words: c[3].split(',').map(x => Text.words(x)) } })
const QN = '(\\d+ ?[½¼¾⅓⅔]|\\d+ \\d/\\d(?!\\d)|\\d+(?:[.,]\\d+)?(?: ?/ ?\\d+)?|[½¼¾⅓⅔⅛⅞])'
const NUMBER_WORDS = new Map(Object.entries({ un: 1, une: 1, deux: 2, trois: 3, quatre: 4, cinq: 5, six: 6, sept: 7, huit: 8, neuf: 9, dix: 10, douze: 12, quinze: 15, vingt: 20, demi: 0.5, demie: 0.5,
  'un demi': 0.5, 'une demi': 0.5, 'une demie': 0.5, quelques: 3, plusieurs: 3, 'une dizaine': 10, 'une douzaine': 12, 'un quart': 0.25, 'la moitie': 0.5, chaque: 1 }))
const WORD_QTY = new RegExp('^(' + [...NUMBER_WORDS.keys()].sort((a, b) => b.length - a.length).join('|') + ")(?: de |[ -]|\\b)(?:d'|de )?")
const LEAD_NOISE = /^(?:[-•*·] ?|\((?:optionnel|facultatif|eventuellement)\) ?|(?:optionnel|facultatif|eventuellement) ?[:,]? ?|(?:environ|env\.?|a peu pres|soit|encore|jusqu'a|au moins)\b ?|[~≈±+] ?|(?:le|la|les|du|des|de la) (?=\d))+/
const SPLIT_QTY = /^(\d) (\d{3}) ?(g|ml)\b/
const COUNT = new RegExp(`^${QN} ?(?:(?:a|-|–|ou) ?${QN})? ?`)
const SIZE_WORD = /^((?:petit|grand|gros|bon|beau|bel|moyen|jeune|belle|grosse|bonne|moyenne|petite|grande|plein|pleine|joli|jolie|beaux)(?:s|es)?) /
const INNER = new RegExp(`^[a-z' ]{0,30}?(?:de|d'|d'environ|\\() ?(?:environ )?${QN} ?(kg|g|gr|grammes?|ml|cl|dl|l|litres?)\\b(?! \\d)(?: chacune?s?| chaque)?`)
const PART = /^(?:de |d')(?:une? )?(?=cuill|tasse|verre|litre|kilo|kg|botte|bouquet|miche|boite|paquet|sachet|poivron|oignon|chou|citron)/
const HALF = /^ ?et demie?\b/
const PLUS = new RegExp(`^ ?(?:plus|et|\\+) ${QN} ?`)
const PAREN_WEIGHT = /\((?:environ |env\. |soit |~ ?|≈ ?)?(\d{1,3}(?: \d{3})+|\d+(?:[.,]\d+)?)(?: ?(?:-|a) ?\d+)? ?(kg|g|gr|grammes?)\b[^)]*\)/
const AFTER = new RegExp(`^([^\\d(:]{3,60}?) ?[:,(–-]* ?(?:environ )?${QN} ?(kg|g|gr|grammes?|ml|cl|dl|l|litres?)\\b`)
// « Sucre (4 cuillères à soupe) », « Jaunes d'œufs (7) », « Chou, 1 moyen » : remis dans l'ordre habituel
const LATER = new RegExp(`^([^\\d(:]{2,60}?[a-z]) ?[:,(–-]* \\(?(?:environ )?(${QN}(?: ?(?:a|-|–|ou) ?${QN})?)(?= |\\)|,|$) ?([^),]*)`)
const LATER_SIZE = /^(?:(petite?s?|grande?s?|gros|grosses?|moyen(?:ne)?s?)\b|(?:unites?|pieces?|entiere?s?)\b|$)/
const JUICE = /^(?:le )?jus (?:de |d')(?:(\d ?\/ ?\d|\d+|[½¼¾])|(un|une|deux|un demi|une demi|demi))?[ -]?(gros |petits? |grands? )?(citron|orange|lime|pamplemousse)s?/
const OF = /^ ?(?:\. ?)?(?:de la |de l'|de |d'|des |du )?/
const CONTAINER = /^(boite|bocal|bocaux|conserve|paquet|pot|brique|sachet|bouteille|barquette|bloc|plaquette|tablette|canette|tranche|morceau|piece|pave|blanc|steak|filet|contenant|poche|tube|miche|boule)/
const unitGrams = u => (u === 'kg' || u === 'l' || u.startsWith('litre') ? 1000 : u === 'cl' ? 10 : u === 'dl' ? 100 : 1)
const isVolume = u => u.endsWith('l') || u.startsWith('litre')

export const Weights = {
  number(s) { return Quantities.parse(s) },

  /** Minuscules sans accents ; même longueur que [soft]. */
  plain(s) { return Weights.soft(s).normalize('NFD').replace(/\p{M}+/gu, '') },
  soft(s) { return Text.egg(s.normalize('NFC').toLocaleLowerCase('fr').replaceAll('œ', 'oe').replaceAll('æ', 'ae').replaceAll('’', "'").replaceAll('[', '(').replaceAll(']', ')').replace(/[\s\u00a0\u202f]+/g, ' ').trim()) },

  /** { grams (ou ml si volume), null si la ligne ne le dit pas ; name : l'aliment ; counted : une quantité est donnée }. */
  /** « 1 bavette de bœuf de 1 kg », « 1 petit caneton de 1,4 kg » : une seule pièce, dont le poids est donné après. Comme Weights.kt */
  read(line) {
    const r = Weights.readRaw(line)
    if (r.grams != null) return r
    const m = /^(?:1|une?) ([^\d]{3,60}?),? (?:de |d'environ |environ |env\.? |pesant (?:environ )?)(\d+(?:[.,]\d+)?) ?(kg|g|gr|grammes?)\b/.exec(Weights.plain(line))
    if (!m) return r
    return { grams: parseFloat(m[2].replace(',', '.')) * (m[3] === 'kg' ? 1000 : 1), name: m[1].trim(), volume: false, counted: true }
  },
  readRaw(line) {
    let t = Weights.plain(line).replaceAll('-a-', ' a ').replace(LEAD_NOISE, '')
    const out = (grams, name, volume, counted) => ({ grams, name, volume, counted })
    if (SPLIT_QTY.test(t)) t = t.slice(2)
    const j = JUICE.exec(t)
    if (j) {
      const n = (j[1] ? Weights.number(j[1]) : null) ?? NUMBER_WORDS.get(j[2]) ?? 1
      return out(n * (j[4] === 'orange' || j[4] === 'pamplemousse' ? 80 : 40), 'jus de ' + j[4], false, true)
    }
    const q = COUNT.exec(t)
    const w = q ? null : WORD_QTY.exec(t)
    if (!q && !w) {
      // « farine de blé (type 55) : 600 g » : la parenthèse cachait la quantité
      const m = AFTER.exec(t) ?? AFTER.exec(t.replace(/\([^)]*\)/g, ' ').replace(/ {2,}/g, ' '))
      if (m) {
        const n = Weights.number(m[2])
        return out(n == null ? null : n * unitGrams(m[3]), m[1].trim(), isVolume(m[3]), true)
      }
      const l = LATER.exec(t.replaceAll('(', ' (').replace(/ {2,}/g, ' '))
      if (l) {
        const name = l[1].trim(); const tail = l[5].trim()
        for (const u of UNITS) { const x = u.re.exec(tail); if (x) return Weights.read(`${l[2]} ${x[0].trim()} de ${name}`) }
        const z = LATER_SIZE.exec(tail)
        if (z && !/\b(type|no|farine|t)$/.test(name)) return Weights.read(`${l[2]} ${z[1] || ''} ${name}`.replace('  ', ' '))
      }
      return out(null, t, false, false)
    }
    let count; let rest
    if (q) {
      count = Weights.number(q[1])
      if (count == null) return out(null, t, false, false)
      const b = q[2] ? Weights.number(q[2]) : null
      if (b != null && b > count) count = (count + b) / 2
      // « 1/4 de cuillère à café », « 1/4 d'une tasse »
      rest = t.slice(q[0].length).replace(PART, '')
    } else { count = NUMBER_WORDS.get(w[1]); rest = t.slice(w[0].length) }
    // « 300 cc de crème » : centimètres cubes ; « 2 cc » : cuillères à café
    if (count >= 10) rest = rest.replace(/^cc\b/, 'ml')
    const paren = PAREN_WEIGHT.exec(rest)
    let inParen = null
    if (paren) {
      const v = Weights.number(paren[1].replaceAll(' ', ''))
      if (v != null) inParen = v * unitGrams(paren[2])
      rest = (rest.slice(0, paren.index) + rest.slice(paren.index + paren[0].length)).replace(/ {2,}/g, ' ').trim()
    }
    let size = 1
    const sized = SIZE_WORD.exec(rest)
    let bare = rest
    if (sized) { bare = rest.slice(sized[0].length); size = sized[0].startsWith('petit') ? 0.7 : /^(gros|grand)/.test(sized[0]) ? 1.35 : 1 }
    let grams = null; let volume = false; let name = bare
    let unit = null; let um = null
    for (const u of UNITS) { const m = u.re.exec(bare); if (m) { unit = u; um = m; break } }
    name = name.replace(/^(?:ou plus |de plus )(?:de |d')?/, '')
    const container = CONTAINER.test(bare)
    const inner = container ? INNER.exec(bare) : null
    if (inner) {
      const v = Weights.number(inner[1])
      grams = v == null ? null : v * (count * unitGrams(inner[2])); volume = isVolume(inner[2])
      name = bare.slice(inner[0].length).replace(/^[ )]+/, '').replace(OF, '')
      if (!name.trim()) name = bare
    } else if (unit) {
      grams = unit.grams == null ? null : unit.grams * count; volume = unit.volume
      name = bare.slice(um[0].length)
      if (unit.grams === 1000 && !volume) { const m = /^ ?(\d{3})\b/.exec(name); if (m) { grams += Number(m[1]); name = name.slice(m[0].length) } }
    }
    if (unit && !inner) {
      // « 1 verre et demi de lait »
      const h = HALF.exec(name)
      if (h) { if (grams != null) grams += (unit.grams ?? 0) / 2; name = name.slice(h[0].length) }
      // « 1 cuillère à soupe plus ½ cuillère à café de sel »
      const p = PLUS.exec(name)
      if (p) {
        const after = name.slice(p[0].length)
        const u = UNITS.find(x => x.re.test(after) && x.volume === volume)
        if (u) { if (grams != null) grams += (u.grams ?? 0) * (Weights.number(p[1]) ?? 0); name = after.replace(u.re, '') }
      }
    }
    name = name.replace(OF, '').trim()
    if (!unit && !inner) {
      const full = Text.words(bare.split('(')[0])
      // La pièce nommée en premier ; la plus précise (« tomate cerise » avant « tomate »)
      let p = null
      for (let i = 0; i < Math.min(full.length, 4) && !p; i++) for (const x of PIECES) if (Text.matchesAt(full, x[0], i) && (!p || x[0].length > p[0].length)) p = x
      if (p && count <= 200) grams = count * p[1] * (p[0].includes('oeuf') || p[0].includes('jaune') ? 1 : size)
    }
    if (inParen != null) {
      // « 2 boîtes (400 g) » : chacune ; « 2 boîtes (810 g) » ou « 4 blancs (1 115 g) » : le tout
      const each = ((container || !unit) && /chacun|chaque/.test(paren[0])) || (count >= 2 && inParen <= 500 && !inner && /^(boite|bocal|paquet|pot|brique|sachet|barquette|conserve|bouteille)/.test(bare))
      grams = each ? inParen * count : inParen; volume = false
    }
    return out(grams, name, volume, true)
  },
}

/** Alcools et sirops servis par petits verres, pas par verres de 25 cl. */
const STRONG = new Set(['liqueur', 'limoncello', 'grappa', 'rhum', 'nocino', 'resoli', 'rosolio', 'sirop', 'extrait', 'concentre', 'vie', 'umeshu', 'aufgesetzter', 'grenadine'])
const FRYING = /friture|friteuse|pour frire|à frire|bain d'huile/iu
const SAUCE_TITLE = /^(huile|ghee|beurre clarifié|mayonnaise|vinaigrette|pesto|confit)/iu
const OPTIONAL_LINE = /facultati|optionnel|servir|accompagn|decor|garni|au gout|selon|a volonte|badigeon|graisser|le moule|la poele|plan de travail|saupoudr|dorure|dorer|parsemer/
const MINOR = /^(Huile|Beurre à|Matière grasse|Saindoux|Farine|Sucre|Amidon|Crème \d|Miel|Moutarde|Graisse|Chapelure|Levure|Cacao|Parmesan|Emmental ou emmenthal, râpé|Bouillon|Gélatine|Sésame|Mayonnaise|Ketchup|Vin |Rhum|Liqueur|Sirop)|poudre|séché|graine/
const ASIDE = /\((?!par )[^)]*\)/g
/** « Riz basmati, cuit » */
const COOKED_ASIDE = /^(riz|pates|lentilles|pois chiches|haricots)\b[^,(]*, (deja |bien |pre)?cuite?s?\b/
/** Sans quantité, ne change rien au total : « Ail », « Noix de muscade », « Thym, laurier » */
const SEASONING = /^(quelques |un peu (de |d')|\d+ )?(gousses? d'|gousses |tetes? d')?(ails?|noix de muscade|muscade|safran|thym|romarin|laurier|origan|clous? de girofle|epices?|glacons?|cubes? de glace|persil|sauge|cannelle|cumin|paprika|moutarde|capres)\b/
const SPICE = /piment|poudre|paprika|pimenton|^huile|concentre|pate de (tomate|curry)|extrait|menthe|estragon|bord du verre/
const MAIN_GROUPS = new Set(['', 'produits céréaliers', 'viandes, œufs, poissons et assimilés', 'fruits, légumes, légumineuses et oléagineux'])
const FLAVOR = /bouquet|colorant|epice|levain|levure|presure|arome|feuilles?\b|sachet|bouillon|(?<!en )(?<!en petits )cube|pincee|goutte|zeste|herbe|assaison|poivre|sel\b|papier|brin|branche|baton|clou|gousse|etoile|rub\b|melange|marinade|eau\b|bois|charbon|galanga|racine|tige|fleur|noyau|baie|grains? de|glacon|spray|sumac/
const VERB = /^(faites|[a-z]{3,}ez)\b/
const STOCK = /\b(bouillon|fond|fumet|sauce|cube|graisse|gelatine|jus de|arome|extrait|saindoux|concentre|maggi|consomme|boyau|os)\b/
const DRY = /^(Riz .*cru|Pâtes .*crues|Pâtes ou nouilles.*crues|Vermicelles.*crues|Quinoa, cru|Boulgour de blé, cru|Graine de couscous|Polenta.*cuire|Lentille.*sèche|Pois (chiche|cassé), sec|Haricot.*sec$|Fève, sèche|Semoule de blé dur, crue)/

export const RecipeNutrition = {
  /** Grammes par ml d'un aliment mesuré en volume (une tasse de farine pèse 130 g, pas 240). */
  density(f) {
    const n = Text.norm(f.name)
    const has = (...w) => w.some(x => new RegExp('\\b' + x).test(n))
    if (has('huile', 'matiere grasse')) return 0.92
    if (has('miel', 'sirop', 'melasse')) return 1.4
    if (has('confiture')) return 1.3
    if (has('beurre', 'saindoux', 'margarine')) return 0.95
    if (has('sel blanc', 'sel marin')) return 1.2
    if (has('sucre glace')) return 0.5
    if (has('sucre') && !has('cacao', 'lait', 'yaourt', 'guimauve')) return 0.85
    if (has('farine', 'amidon', 'fecule', 'chapelure', 'cacao sans', 'lait en poudre', 'pain')) return 0.55
    if (has('guimauve')) return 0.2
    if (has('flocon', 'avoine crue')) return 0.4
    if (has('pates seches', 'nouilles')) return 0.45
    if (has('riz blanc cuit', 'riz complet cuit')) return 0.75
    if (has('olive', 'croutons?', 'cracker', 'biscuit', 'cereales', 'petales', 'cafe moulu') && !has('huile')) return 0.5
    if (has('orge perlee', 'sorgho')) return 0.8
    if (has('feta', 'pecorino')) return 0.55
    if (has('safran', 'estragon', 'cerfeuil', 'sauge', 'herbes aromatiques', 'agar')) return 0.3
    if (has('ail cru', 'gingembre racine')) return 0.6
    // Viande et jambon en dés : une tasse pèse 140 g
    if (f.group.startsWith('viandes') && !has('oeuf', 'hache', 'farce', 'sang', 'bouillon')) return 0.6
    if (has('riz', 'semoule', 'polenta', 'lentille', 'pois', 'haricot', 'quinoa', 'boulgour', 'couscous') && has('cru', 'sec', 'seche', 'a cuire')) return 0.8
    if (has('rape', 'emmental', 'parmesan', 'gruyere', 'cheddar', 'mozzarella', 'fromage aliment moyen', 'chair seche')) return 0.45
    if (has('chocolat')) return 0.65
    if (has('amande', 'noisette', 'noix', 'pignon', 'cacahuete', 'pistache', 'raisin sec', 'sesame', 'graine') && !has('boisson', 'lait')) return 0.6
    if (has('persil', 'coriandre', 'basilic', 'menthe', 'ciboul', 'aneth', 'epinard', 'salade', 'laitue', 'roquette')) return 0.25
    if (has('poudre', 'seche', 'paprika', 'cannelle', 'cumin', 'curcuma', 'origan', 'thym', 'romarin', 'muscade', 'girofle', 'poivre')) return 0.5
    if (has('levure', 'bicarbonate')) return 0.9
    if (f.group.startsWith('fruits, légumes') && !has('coulis', 'puree', 'concentre', 'jus', 'lait')) return 0.6
    return 1.0
  },

  /** [grammes ou null, ce que désigne la ligne]. Le nom garde ses accents : il s'affiche dans les courses et les magasins. */
  parseLine(line) {
    const r = Weights.read(line)
    const plain = Weights.plain(line); const soft = Weights.soft(line)
    for (let n = r.name.length; n >= Math.min(r.name.length, 4) && n > 0; n--) {
      const i = plain.lastIndexOf(r.name.slice(0, n))
      if (i >= 0 && soft.length === plain.length) return [r.grams, soft.slice(i).trim()]
      if (!line.includes('(')) break
    }
    return [r.grams, r.name]
  },

  /** Grammes d'une part, et nombre de parts au plus, quand la recette ne dit pas pour combien elle est. */
  dish(recipe, sauce) {
    if (sauce) return [30, 80]
    const has = k => recipe.kinds.includes(k)
    const w = Text.words(recipe.title)
    // « Pâte brisée » et « pâté » se partagent en petites parts ; « pâtes aux tomates » est une assiette
    if (/^p[âa]tes(?![\p{L}\d])/iu.test(recipe.title) && !has('Soupe')) return [380, 12]
    if (w[0] === 'pate' && !has('Soupe')) return [80, 24]
    if (has('Boisson') && w.some(x => STRONG.has(x))) return [40, 40]
    if (!has('Boisson') && !has('Soupe')) {
      if (!has('Plat') && !has('Entrée')) for (const d of DISHES) if (d.words.some(k => Text.containsPhrase(w, k))) return [d.grams, d.max]
      if (has('Pain')) return [80, 24]
      if (has('Dessert')) return [130, 24]
    }
    if (has('Boisson')) return [250, 40]
    if (has('Soupe')) return [400, 12]
    if (has('Entrée') || has('Accompagnement')) return [200, 12]
    return [380, 12]
  },

  /** Valeurs d'une portion, et la part des ingrédients reconnus. */
  estimate(recipe, index) {
    const sauce = recipe.kinds.includes('Sauce') || SAUCE_TITLE.test(recipe.title)
    const titled = new Set(Text.words(recipe.title).filter(x => x.length >= 4))
    let missing = null
    const parts = ingredientsOf(recipe).map((l, i) => {
      const r = Weights.read(l.text)
      const name = r.name.replace(/\([^)]*\)/g, ' ').split(',')[0].split(' ou ')[0].trim()
      // La ligne elle-même d'abord (« levure chimique », pas seulement le mot-clé « levure »), puis le mot-clé
      const found = VERB.test(name) ? null : index.bestMatch(COOKED_ASIDE.test(r.name) ? name + ' cuit' : name) || (l.keys.length ? index.bestMatch(l.keys[0]) : null)
      // « 1 litre de bouillon de cube » : prêt à boire, pas en poudre
      const food = r.volume && (r.grams ?? 0) >= 60 && found?.name.endsWith('déshydraté') ? index.bestMatch('bouillon de legumes') : found
      const one = r.volume && food && r.grams != null ? r.grams * RecipeNutrition.density(food) : r.grams
      const g = one != null && /par (personne|convive)/i.test(l.text.replace(ASIDE, '')) ? one * (recipe.servings ?? 4) : one
      // Bain de friture : la pâte n'en absorbe qu'une petite partie (environ 10 %)
      const bath = g != null && (FRYING.test(l.text) || (g > 400 && !sauce && food && (food.name.startsWith('Huile') || food.name.startsWith('Graisse'))))
      if ((g == null || !food) && missing == null && RecipeNutrition.matters(l.text, g, food, titled, r.counted)) missing = l.text
      // Le premier ingrédient sans quantité (« Farine de blé » d'un pain) : c'est en général le principal
      if (i === 0 && g == null && food && missing == null && (food.per100.kcal ?? 0) >= 50 && MAIN_GROUPS.has(food.group) && !/^(Huile|Matière grasse|Saindoux|Graisse|Beurre|Margarine)/.test(food.name) && !SPICE.test(Weights.plain(l.text)) && !FRYING.test(l.text) && !FLAVOR.test(Weights.plain(l.text)) &&
        !OPTIONAL_LINE.test(Weights.plain(l.text))) missing = l.text
      return { line: l.text, grams: bath ? g * 0.1 : g, food: g == null ? null : food }
    })
    const counted = parts.filter(p => p.grams != null && p.food)
    const total = counted.reduce((acc, p) => N.plus(acc, N.times(p.food.per100, p.grams)), {})
    const wet = recipe.kinds.includes('Soupe') || recipe.kinds.includes('Boisson') || sauce
    // Poids dans l'assiette : le riz ou les pâtes gonflent, l'eau de cuisson s'en va
    const weight = counted.reduce((s, p) => s + p.grams * (DRY.test(p.food.name) ? 2.4 : !wet && (p.food.name === 'Eau du robinet' || p.food.name.startsWith('Bouillon')) ? 0.2 : 1), 0)
    const [portion, most] = RecipeNutrition.dish(recipe, sauce)
    const kcal = total.kcal ?? 0
    // Une part estimée ne dépasse pas 900 kcal : on coupe en plus de parts
    const byWeight = Math.min(Math.max(Math.round(weight / portion), Math.ceil(kcal / 900), 2), most)
    // « Pour 1 » sur une fournée entière (pâte à tarte, glace, gâteau) : plus de 1 200 kcal par part ne tient pas
    const s = recipe.servings
    const declared = s != null && (kcal / s <= (portion <= 130 ? 800 : 1200) || s >= byWeight) ? s : null
    const n = Math.max(declared ?? byWeight, 1)
    const perServing = N.times(total, 100 / n)
    const known = counted.length
    const each = perServing.kcal ?? 0
    const reliable = missing == null && known >= 2 && known * 2 >= parts.length && each >= (RecipeNutrition.light(recipe, sauce) ? 5 : 80) && each <= 1200 && (perServing.p ?? 0) <= 110
    return { perServing, servings: n, known, total: parts.length, parts, missing, reliable }
  },

  /** Sauce, boisson, soupe, entrée, accompagnement, dessert, pain : une petite valeur y est normale ; pas dans un plat. */
  light(recipe, sauce) { return sauce || (recipe.kinds.length > 0 && !recipe.kinds.includes('Plat')) },

  /** Pour combien sont les quantités affichées, comment on appelle une part, et ce qu'il faut en dire. */
  base(recipe, e) {
    const said = recipe.servings
    const n = (e?.reliable ? e.servings : null) ?? said ?? 4
    if (said === n) return { count: n, word: 'personne', note: null }
    if (said != null) return { count: n, word: 'part', note: `La recette annonce « pour ${said} », mais ses quantités donnent plutôt environ ${n} parts.` }
    if (e?.reliable) return { count: n, word: 'part', note: `Nombre de parts non précisé par la recette : environ ${n}, estimé d'après les quantités.` }
    return { count: n, word: 'personne', note: `Nombre de personnes non précisé par la recette : ${n} par défaut.` }
  },

  /** Cet ingrédient non compté change-t-il vraiment le total ? (viande, riz, fromage… ; pas le sel, les herbes ni l'huile de la poêle) */
  matters(line, grams, food, titled, counted) {
    const t = Weights.plain(line)
    if (OPTIONAL_LINE.test(t)) return false
    if (dietFind(line).has('MEAT') && !STOCK.test(t)) return true
    if (grams == null && SEASONING.test(t)) return false
    // L'ingrédient du titre sans quantité (« Grosses pommes de terre » de pommes de terre frites) compte, même peu calorique
    if (food) return ((food.per100.kcal ?? 0) >= 100 && !MINOR.test(food.name)) ||
      (grams == null && (food.per100.kcal ?? 0) >= 40 && !MINOR.test(food.name) && !FLAVOR.test(t) && !SPICE.test(t) && Text.words(line).some(x => titled.has(x)))
    if (grams != null) return grams >= 60
    // « 2 coquelets », ou les tortellonis d'un plat de tortellonis : on ne sait pas les compter
    return !FLAVOR.test(t) && (counted || Text.words(line).some(x => titled.has(x)))
  },
}

// ---------------------------------------------------------------------------------------------- profil, allergies

export const SEX = { FEMALE: 'Femme', MALE: 'Homme' }
export const ACTIVITY = {
  SEDENTARY: ['Sédentaire', 'Assis la plupart du temps, peu de sport', 1.2],
  LIGHT: ['Peu actif', 'Marche, sport 1 à 3 fois par semaine', 1.375],
  MODERATE: ['Actif', 'Sport 3 à 5 fois par semaine', 1.55],
  ACTIVE: ['Très actif', 'Sport presque tous les jours', 1.725],
  ATHLETE: ['Sportif intensif', 'Entraînement intense ou métier physique', 1.9],
}
export const GOAL = { LOSE: 'Perdre du poids', MAINTAIN: 'Garder mon poids', MUSCLE: 'Prendre du muscle' }
export const DIET = { ALL: 'Tout', VEGETARIAN: 'Végétarien', VEGAN: 'Végétalien' }

export const ALLERGENS = {
  GLUTEN: ['Gluten', ['gluten']], MILK: ['Lait', ['milk']], EGGS: ['Œufs', ['eggs']], NUTS: ['Fruits à coque', ['nuts']], PEANUTS: ['Arachides', ['peanuts']],
  SOY: ['Soja', ['soybeans']], FISH: ['Poisson', ['fish']], CRUSTACEANS: ['Crustacés', ['crustaceans']], MOLLUSCS: ['Mollusques', ['molluscs']],
  SESAME: ['Sésame', ['sesame-seeds']], MUSTARD: ['Moutarde', ['mustard']], CELERY: ['Céleri', ['celery']],
  SULPHITES: ['Sulfites', ['sulphur-dioxide-and-sulphites']], LUPIN: ['Lupin', ['lupin']],
}
export const ALLERGEN_IDS = Object.keys(ALLERGENS)
export const allergenLabel = a => ALLERGENS[a][0]

export function defaultProfile() { return { act: 'LIGHT', goal: 'MAINTAIN', diet: 'ALL', all: [], auto: true, hide: true } }
/** Profil enregistré (format de l'appli) → valeurs propres. */
export function readProfile(o) {
  const p = defaultProfile()
  if (!o) return p
  if (o.sex in SEX) p.sex = o.sex
  if (o.age > 0) p.age = o.age
  if (o.h > 0) p.h = o.h
  if (typeof o.w === 'number' && o.w > 0) p.w = o.w
  if (o.act in ACTIVITY) p.act = o.act
  if (o.goal in GOAL) p.goal = o.goal
  if (o.diet in DIET) p.diet = o.diet
  p.all = (o.all || []).filter(a => a in ALLERGENS)
  p.auto = o.auto !== false; p.hide = o.hide !== false
  return p
}
export const profileComplete = p => p.sex != null && p.age != null && p.h != null && p.w != null

export const Targets = {
  loseNote(p) {
    const t = Targets.tdee(p); if (t == null) return ''
    const floor = p.sex === 'MALE' ? 1500 : 1200
    if ((p.age ?? 18) < 18) return "Avant 18 ans, pas de régime sans l'avis d'un médecin : l'objectif est ta dépense, pour bien grandir."
    if (t <= floor) return `Ta dépense est déjà sous ${floor} kcal : manger moins serait risqué. L'objectif est donc ta dépense ; pour perdre, bouge davantage et parles-en à un médecin.`
    if (t - 500 < floor) return `On ne descend pas sous ${floor} kcal par jour : la perte sera plus lente que 0,5 kg par semaine. Bouger davantage aide.`
    return 'Pour perdre environ 0,5 kg par semaine : 500 kcal de moins, et beaucoup de protéines pour garder le muscle.'
  },
  bmr(p) { if (p.w == null || p.h == null || p.age == null || p.sex == null) return null; return 10 * p.w + 6.25 * p.h - 5 * p.age + (p.sex === 'MALE' ? 5 : -161) },
  tdee(p) { const b = Targets.bmr(p); return b == null ? null : b * ACTIVITY[p.act][2] },
  compute(p) {
    const t = Targets.tdee(p)
    if (t == null || p.w == null) return null
    const floor = p.sex === 'MALE' ? 1500 : 1200
    // Jamais plus que la dépense pour perdre du poids ; protéines au poids « de référence » (IMC 25) en cas de surpoids. Comme Profile.kt
    const kcal = p.goal === 'LOSE' ? ((p.age ?? 18) < 18 ? t : Math.min(Math.max(t - 500, floor), t)) : p.goal === 'MAINTAIN' ? t : t + 300
    const ref = Math.min(p.w, 25 * (p.h / 100) ** 2)
    const protein = ref * (p.goal === 'LOSE' ? 1.8 : p.goal === 'MAINTAIN' ? 1.2 : 2.0)
    const fat = kcal * 0.30 / 9
    const carbs = Math.max((kcal - protein * 4 - fat * 9) / 4, 50)
    return { kcal: Math.round(kcal / 10) * 10, proteins: Math.round(protein), carbs: Math.round(carbs), fat: Math.round(fat) }
  },
  bmi(p) { if (p.w == null || p.h == null) return null; const h = p.h / 100; return p.w / (h * h) },
}

// Mots des ingrédients : table de l'appli (data/DietWords.kt), copiée par tools/build-data.mjs
const DIET_NOT = new Map(), DIET_FIRST = new Map()
for (const line of DIET_SOURCE.split('\n')) {
  const at = line.indexOf(':'), key = line.slice(0, at)
  for (const part of line.slice(at + 1).split(',')) {
    const w = Text.words(part)
    if (!w.length) continue
    const [map, k, v] = key.endsWith('!') ? [DIET_NOT, key.slice(0, -1), w] : [DIET_FIRST, w[0], { key, words: w }]
    if (!map.has(k)) map.set(k, [])
    map.get(k).push(v)
  }
}
const PLANT_BASED = new Set(['vegetal', 'vegetale', 'vegetarien', 'vegetarienne', 'vegetalien', 'vegetalienne', 'vegan', 'vegane', 'veggie'])
const ANIMALS = new Set(['MEAT', 'FISH', 'CRUSTACEANS', 'MOLLUSCS'])
/** Ce que contient une ligne d'ingrédient : allergènes, MEAT (viande, poisson, fruits de mer) et HONEY. */
export function dietFind(line) {
  const w = Text.words(line), out = new Set()
  w.forEach((first, i) => {
    for (const e of DIET_FIRST.get(first) || []) {
      if (!Text.matchesAt(w, e.words, i)) continue
      if ((DIET_NOT.get(e.key) || []).some(ex => ex.some((_, k) => Text.matchesAt(w, ex, i - k)))) continue
      const end = i + e.words.length
      if (ANIMALS.has(e.key) && w.slice(end, end + 2).some(x => PLANT_BASED.has(x))) continue
      out.add(e.key)
      if (ANIMALS.has(e.key)) out.add('MEAT')
    }
  })
  return out
}
/** Texte et mots-clés d'un ingrédient ; un mot-clé déjà dans le texte (« poulet » pour « œufs de poulet ») n'ajoute rien et tromperait. */
export function dietLine(l) {
  const w = new Set(Text.words(l.text))
  return [l.text, ...l.keys.filter(k => !Text.words(k).every(x => w.has(x)))].join(' ; ')
}
/** Le titre trahit parfois ce que la liste d'ingrédients oublie. Pas le gluten (« pain de viande »), ni les plats qui imitent la viande. */
const MEATLESS = /sans viande|seitan|tofu|soja|falafel|agar|v[ée]g[ée]t|vegan|cioccolato|chocolat/i
export const dietTitle = t => { const f = dietFind(t); f.delete('GLUTEN'); if (MEATLESS.test(t)) for (const k of [...ANIMALS, 'MILK', 'EGGS', 'HONEY']) f.delete(k); return f }
const bannedBy = diet => (diet === 'VEGETARIAN' ? ['MEAT'] : ['MEAT', 'HONEY', 'MILK', 'EGGS'])
/** « bouillon de poulet ou de légumes », « jambon (facultatif) » : on peut s'en passer. */
/** « bouillon de poulet ou de légumes », « jambon (facultatif) » : on peut s'en passer. Pas « viande hachée (bœuf, agneau ou porc) ». */
const avoidable = line => /facultati[fv]|optionnel|en option/i.test(line) || (/(^|\s)ou\s/i.test(line) && /légume|vég[ée]ta|vegan|agar|champignon|citron|airelle|tofu|soja|[àa] la place/i.test(line))

export const Dietary = {
  allergensIn(lines) {
    const found = new Set(lines.flatMap(l => [...dietFind(l)]))
    return new Set(ALLERGEN_IDS.filter(a => found.has(a)))
  },
  allergensOf(r) {
    const title = dietTitle(r.title), found = Dietary.allergensIn(ingredientsOf(r).map(dietLine))
    return new Set(ALLERGEN_IDS.filter(a => found.has(a) || title.has(a)))
  },
  fits(r, diet) {
    if (diet === 'ALL') return true
    if (!Dietary.fitsDiet(ingredientsOf(r).map(dietLine), r.tags, diet)) return false
    const title = dietTitle(r.title)
    return r.tags.includes('Végétarien') || r.tags.includes('Végétalien') || !bannedBy(diet).some(b => title.has(b))
  },
  /** Étiquettes affichées : seulement celles que les ingrédients confirment (comme dans l'appli). */
  shownTags(r) {
    return [...new Set(r.tags.map(t =>
      t === 'Végétalien' ? (Dietary.fits(r, 'VEGAN') ? t : Dietary.fits(r, 'VEGETARIAN') ? 'Végétarien' : null)
        : t === 'Végétarien' ? (Dietary.fits(r, 'VEGETARIAN') ? t : null)
        : t === 'Sans gluten' ? (Dietary.allergensOf(r).has('GLUTEN') ? null : t) : t).filter(Boolean))]
  },
  fitsDiet(lines, tags, diet) {
    if (diet === 'ALL') return true
    const banned = bannedBy(diet)
    const tagged = tags.includes('Végétalien') || (diet === 'VEGETARIAN' && tags.includes('Végétarien'))
    return lines.every(l => { const f = dietFind(l); return !banned.some(b => f.has(b)) || (tagged && avoidable(l)) })
  },
  /** Allergènes d'un produit (déclarés, puis en traces) qui me concernent. */
  productAlerts(p, mine) {
    const match = list => new Set(mine.filter(a => list.some(t => ALLERGENS[a][1].includes(t.split(':').slice(1).join(':') || t))))
    const has = match(p.allt || []); const tr = match(p.tr || [])
    return [has, new Set([...tr].filter(a => !has.has(a)))]
  },
}

/** Faits d'une recette : valeurs d'une portion, allergènes, régimes (calculés une fois). */
export function recipeFacts(r, index) {
  const e = RecipeNutrition.estimate(r, index)
  return {
    kcal: e.perServing.kcal ?? null, p: e.perServing.p ?? null, g: e.perServing.g ?? null, l: e.perServing.l ?? null, reliable: e.reliable,
    allergens: [...Dietary.allergensOf(r)], veg: Dietary.fits(r, 'VEGETARIAN'), vegan: Dietary.fits(r, 'VEGAN'),
  }
}

// ---------------------------------------------------------------------------------------------- produits

const ALLERGEN_NAMES = {
  'gluten': 'gluten', 'milk': 'lait', 'eggs': 'œufs', 'nuts': 'fruits à coque', 'peanuts': 'arachides', 'soybeans': 'soja', 'fish': 'poisson',
  'crustaceans': 'crustacés', 'molluscs': 'mollusques', 'celery': 'céleri', 'mustard': 'moutarde', 'sesame-seeds': 'sésame',
  'sulphur-dioxide-and-sulphites': 'sulfites', 'lupin': 'lupin',
}
const after = t => (t.includes(':') ? t.slice(t.indexOf(':') + 1) : t)

/** Réponse « product » d'Open Food Facts → produit au format de l'appli (null si inconnu). */
export function productFromOff(barcode, root) {
  if (root?.status !== 1) return null
  const p = root.product
  if (!p) return null
  const n = p.nutriments || {}
  const d = k => (typeof n[k] === 'number' ? n[k] : (n[k] != null && !Number.isNaN(Number(n[k])) && n[k] !== '' ? Number(n[k]) : undefined))
  const tags = k => (Array.isArray(p[k]) ? p[k].map(String) : [])
  const kcal = d('energy-kcal_100g') ?? (d('energy_100g') != null ? d('energy_100g') / 4.184 : undefined)
  const name = ['product_name_fr', 'product_name', 'generic_name_fr', 'generic_name'].map(k => String(p[k] ?? '').trim()).find(Boolean)
  const nut = {}
  ;[['kcal', kcal], ['p', d('proteins_100g')], ['g', d('carbohydrates_100g')], ['s', d('sugars_100g')], ['l', d('fat_100g')], ['ags', d('saturated-fat_100g')],
    ['f', d('fiber_100g')], ['sel', d('salt_100g')]].forEach(([k, v]) => { if (v != null) nut[k] = v })
  const analysis = tags('ingredients_analysis_tags')
  const ns = String(p.nutriscore_grade ?? '').toLowerCase()
  const eco = String(p.ecoscore_grade || p.environmental_score_grade || '').toLowerCase()
  const out = {
    b: barcode, name: name || `Produit ${barcode}`, n: nut,
    all: [...new Set(tags('allergens_tags').map(after).map(t => ALLERGEN_NAMES[t] || t.replaceAll('-', ' ')))],
    add: tags('additives_tags').map(after).map(t => t.toUpperCase()), cat: tags('categories_tags'),
    allt: tags('allergens_tags'), tr: tags('traces_tags'),
  }
  const brand = String(p.brands ?? '').split(',')[0]?.trim(); if (brand) out.brand = brand
  const qty = String(p.quantity ?? '').trim(); if (qty) out.qty = qty
  const img = ['image_front_url', 'image_url'].map(k => String(p[k] ?? '')).find(u => u.startsWith('http')); if (img) out.img = img
  if ('abcde'.includes(ns) && ns.length === 1) out.ns = ns
  const nova = Number(p.nova_group); if (nova >= 1 && nova <= 4) out.nova = nova
  const ing = String(p.ingredients_text_fr || p.ingredients_text || '').trim(); if (ing) out.ing = ing
  const serv = Number(p.serving_quantity); if (serv > 0) out.serv = serv
  if (['a-plus', 'a', 'b', 'c', 'd', 'e', 'f'].includes(eco)) out.eco = eco
  if (analysis.includes('en:palm-oil')) out.palm = true; else if (analysis.includes('en:palm-oil-free')) out.palm = false
  if (analysis.includes('en:vegan')) out.vegan = true; else if (analysis.includes('en:non-vegan')) out.vegan = false
  if (analysis.includes('en:vegetarian')) out.veg = true; else if (analysis.includes('en:non-vegetarian')) out.veg = false
  return out
}

export const Levels = {
  level(v, low, high) { return v <= low ? 'LOW' : v > high ? 'HIGH' : 'MEDIUM' },
  fat: v => Levels.level(v, 3, 17.5), saturated: v => Levels.level(v, 1.5, 5), sugars: v => Levels.level(v, 5, 22.5), salt: v => Levels.level(v, 0.3, 1.5),
  /** Code-barres EAN-13 / EAN-8 / UPC-A valide (chiffre de contrôle). */
  validBarcode(code) {
    if (!/^\d+$/.test(code) || ![8, 12, 13].includes(code.length)) return false
    const digits = [...code].map(Number)
    const body = digits.slice(0, -1).reverse()
    const sum = body.reduce((s, d, i) => s + (i % 2 === 0 ? d * 3 : d), 0)
    return (10 - (sum % 10)) % 10 === digits[digits.length - 1]
  },
}

// ---------------------------------------------------------------------------------------------- conseils

const r0 = v => Math.round(v)
/** Ce qui ne fait pas un repas, même riche en protéines : pas dans les idées. */
const NOT_A_MEAL = new Set(['Boisson', 'Sauce', 'Dessert', 'Pain', 'Base'])
const NOT_A_MEAL_WORDS = new Set(['epice', 'sauce', 'marinade', 'biere', 'bouillon', 'fumet', 'fond', 'lait', 'leche', 'vinaigrette', 'confiture', 'gateau', 'biscuit',
  'cookie', 'croissant', 'sorbet', 'glace', 'pain', 'sirop', 'liqueur', 'boisson', 'dip', 'assaisonnement', 'assaisonne', 'beurre', 'yaourt', 'dessert', 'mousse', 'muffin', 'smoothie',
  'farce', 'fermente', 'fermentee', 'natto'])
// Aliments conseillés : comme Advice.kt
const NOT_ADVICE = /(?<![\p{L}\p{N}])(crue?s?|s[eè]c(he)?s?|feuille)(?![\p{L}\p{N}])|poudre|déshydraté|lyophilisé|moulu|farine|graine entière|pâte (brisée|feuilletée|sablée)|biscuit/iu
const READY_MADE = /préemballé|appertisé/i
const SUBSTITUTE = /soja|seitan|tempeh|tofu|v[ée]g[ée]tal|convient aux v/i
const NOT_VEGAN = /ne convient pas aux v|fromage|œuf|oeuf/i
const PLANT_MILK = /v[ée]g[ée]tal|soja|(?<![\p{L}\p{N}])riz(?![\p{L}\p{N}])|amande|avoine|coco|noisette|cajou/iu
const ANIMAL_GROUP = 'viandes, œufs, poissons et assimilés', DAIRY_GROUP = 'produits laitiers et assimilés'

export const Advice = {
  foodAllergens(f) {
    const found = Dietary.allergensIn([f.name])
    if (f.group === DAIRY_GROUP && !PLANT_MILK.test(f.name)) found.add('MILK')
    return found
  },
  foodFits(f, diet) {
    if (diet === 'ALL') return true
    if (!Dietary.fitsDiet([f.name], [], diet)) return false
    const egg = /^(œuf|oeuf)/i.test(f.name)
    const plant = SUBSTITUTE.test(f.name) && (diet === 'VEGETARIAN' || !NOT_VEGAN.test(f.name))
    if (f.group === ANIMAL_GROUP) return plant || (diet === 'VEGETARIAN' && egg)
    if (f.group === DAIRY_GROUP) return diet === 'VEGETARIAN' || PLANT_MILK.test(f.name)
    if (f.group === 'entrées et plats composés') return plant
    return true
  },
  product(p, profile) {
    const out = []
    const [has, traces] = Dietary.productAlerts(p, profile.all)
    if (has.size) out.push(['BAD', 'Contient : ' + [...has].map(a => allergenLabel(a).toLowerCase()).join(', ') + ' (tes allergies)'])
    if (traces.size) out.push(['WARN', 'Peut contenir des traces de ' + [...traces].map(a => allergenLabel(a).toLowerCase()).join(', ')])
    if (profile.diet === 'VEGAN' && p.vegan === false) out.push(['BAD', 'Pas végétalien'])
    if (profile.diet === 'VEGETARIAN' && p.veg === false) out.push(['BAD', 'Pas végétarien'])
    const { kcal, p: prot, s: sug, l: fat, f: fib, sel: salt } = p.n || {}
    if (profile.goal === 'LOSE') {
      if (kcal != null && kcal >= 400) out.push(['WARN', `Très calorique (${r0(kcal)} kcal/100 g) : petite portion pour perdre du poids`])
      if (sug != null && Levels.sugars(sug) === 'HIGH') out.push(['WARN', `Riche en sucres (${r0(sug)} g/100 g) : à limiter pour perdre du poids`])
      if (fat != null && Levels.fat(fat) === 'HIGH') out.push(['WARN', `Riche en graisses (${r0(fat)} g/100 g)`])
      if (fib != null && fib >= 6) out.push(['GOOD', 'Riche en fibres : rassasiant'])
      if (prot != null && prot >= 12 && (kcal ?? 999) < 250) out.push(['GOOD', 'Riche en protéines et peu calorique : rassasiant'])
    } else if (profile.goal === 'MUSCLE') {
      if (prot != null && prot >= 15) out.push(['GOOD', `Riche en protéines (${r0(prot)} g/100 g) : bon pour prendre du muscle`])
      else if (prot != null && kcal != null && kcal > 0 && prot * 4 / kcal >= 0.25) out.push(['GOOD', 'Bonne part de protéines'])
      if (sug != null && Levels.sugars(sug) === 'HIGH') out.push(['WARN', "Riche en sucres : plutôt après l'entraînement, en petite quantité"])
    } else {
      if (fib != null && fib >= 6) out.push(['GOOD', 'Riche en fibres'])
      if (sug != null && Levels.sugars(sug) === 'HIGH') out.push(['WARN', 'Riche en sucres : à garder occasionnel'])
    }
    if (salt != null && Levels.salt(salt) === 'HIGH') out.push(['WARN', `Très salé (${fr1(salt)} g/100 g)`])
    if (p.nova === 4) out.push(['WARN', 'Ultra-transformé (NOVA 4) : à consommer moins souvent'])
    if (p.palm === true) out.push(['WARN', "Contient de l'huile de palme"])
    if (p.ns === 'a' || p.ns === 'b') out.push(['GOOD', `Bonne qualité nutritionnelle (Nutri-Score ${p.ns.toUpperCase()})`])
    else if ((p.ns === 'd' || p.ns === 'e') && out.every(t => t[0] === 'GOOD')) out.push(['WARN', `Qualité nutritionnelle faible (Nutri-Score ${p.ns.toUpperCase()})`])
    const rank = { GOOD: 0, WARN: 1, BAD: 2 }
    return out.map((t, i) => [t, i]).sort((a, b) => rank[b[0][0]] - rank[a[0][0]] || a[1] - b[1]).map(x => ({ level: x[0][0], text: x[0][1] }))
  },

  foods(foods, profile, limit = 30) {
    const skip = new Set(['aides culinaires et ingrédients divers', 'matières grasses', 'aliments infantiles', 'glaces et sorbets', 'produits sucrés'])
    const ok = foods.filter(f => !skip.has(f.group) && !f.group.includes('boissons') && (f.per100.kcal ?? 0) > 0 && !NOT_ADVICE.test(f.name) &&
      (!READY_MADE.test(f.name) && f.group !== 'entrées et plats composés' || SUBSTITUTE.test(f.name) && profile.diet !== 'ALL') &&
      ![...Advice.foodAllergens(f)].some(a => profile.all.includes(a)) && Advice.foodFits(f, profile.diet))
    const n = f => f.per100
    let ranked
    if (profile.goal === 'MUSCLE') ranked = ok.filter(f => (n(f).p ?? 0) >= 15).sort((a, b) => (n(b).p ?? 0) / (n(b).kcal ?? 1) - (n(a).p ?? 0) / (n(a).kcal ?? 1))
    else if (profile.goal === 'LOSE') {
      const sc = f => ((n(f).p ?? 0) + 2 * (n(f).f ?? 0)) / (n(f).kcal ?? 1)
      ranked = ok.filter(f => (n(f).kcal ?? 999) <= 130 && ((n(f).f ?? 0) >= 3 || (n(f).p ?? 0) >= 10)).sort((a, b) => sc(b) - sc(a))
    } else ranked = ok.filter(f => (n(f).f ?? 0) >= 5 && (n(f).s ?? 0) < 15).sort((a, b) => (n(b).f ?? 0) - (n(a).f ?? 0))
    const seen = new Set()
    return ranked.filter(f => { const k = f.words[0]; if (seen.has(k)) return false; seen.add(k); return true }).slice(0, limit)
  },

  /**
   * Idées de recettes pour ce qu'il reste à manger aujourd'hui : les plus adaptées forment une réserve, dont le tirage
   * dépend du jour et de la personne (seed). Même liste toute la journée, une autre le lendemain. Comme Advice.kt.
   */
  recipes(all, facts, profile, kcalLeft, proteinLeft, day, seed, limit = 15) {
    const budget = Math.min(Math.max(kcalLeft, 250), 900)
    const list = []
    for (const r of all) {
      const f = facts.get(r.id)
      if (!f || !f.reliable || f.kcal == null || f.kcal < 120 || f.kcal > budget || (f.p ?? 0) > 80) continue
      if (f.allergens.some(a => profile.all.includes(a))) continue
      if (!(profile.diet === 'ALL' || (profile.diet === 'VEGETARIAN' && f.veg) || (profile.diet === 'VEGAN' && f.vegan))) continue
      if (r.kinds.some(k => NOT_A_MEAL.has(k)) || Text.words(r.title).some(w => NOT_A_MEAL_WORDS.has(w))) continue
      list.push([r, f])
    }
    const score = ([, f]) => { const p = f.p ?? 0; return proteinLeft > 15 ? p * 4 / f.kcal : -f.kcal / 1000 + p * 4 / f.kcal }
    const pool = list.map((x, i) => [x, score(x), i]).sort((a, b) => b[1] - a[1] || a[2] - b[2])
      .slice(0, Math.min(300, Math.max(60, Math.trunc(list.length / 4)))).map(x => x[0])
    const drawn = pool.map((x, i) => [x, Advice.draw(`${seed}|${day}|${x[0].id}`), i]).sort((a, b) => a[1] - b[1] || a[2] - b[2]).map(x => x[0])
    // Variété : pas plus de deux « Poulet… » ou « Soupe… » à la fois
    const seen = new Map(), out = [], rest = []
    for (const x of drawn) {
      const k = Text.words(x[0].title)[0] || '', n = seen.get(k) || 0
      seen.set(k, n + 1); (n < 2 ? out : rest).push(x)
    }
    return [...out, ...rest].slice(0, limit)
  },

  /** Nombre tiré d'un texte (FNV-1a puis mélange), toujours le même pour le même texte. */
  draw(s) {
    let h = 0x811c9dc5
    for (let i = 0; i < s.length; i++) h = Math.imul(h ^ s.charCodeAt(i), 0x01000193)
    h = Math.imul(h ^ (h >>> 16), 0x85ebca6b); h = Math.imul(h ^ (h >>> 13), 0xc2b2ae35)
    return (h ^ (h >>> 16)) >>> 0
  },

  week(totals, goals) {
    const logged = totals.filter(t => (t.kcal ?? 0) > 0)
    const days = logged.length
    if (!days) return null
    const avg = k => logged.reduce((s, t) => s + (t[k] ?? 0), 0) / days
    return { days, kcal: avg('kcal') / goals.kcal - 1, p: avg('p') / goals.proteins - 1, g: avg('g') / goals.carbs - 1, l: avg('l') / goals.fat - 1 }
  },

  /** Ce qu'il manque dans la semaine. On ne cite que des aliments permis par le régime et les allergies. Comme Advice.kt. */
  weekTip(g, p) {
    const rank = { ALL: 0, VEGETARIAN: 1, VEGAN: 2 }
    const allowed = all => all.filter(([, diet, ...al]) => rank[p.diet] <= rank[diet] && !al.some(a => p.all.includes(a))).map(x => x[0])
    const proteins = [...allowed([['œufs', 'VEGETARIAN', 'EGGS'], ['poisson', 'ALL', 'FISH'], ['viande blanche', 'ALL'], ['légumineuses', 'VEGAN'], ['skyr ou fromage blanc', 'VEGETARIAN', 'MILK']]),
      ...(p.diet !== 'ALL' && !p.all.includes('SOY') ? ['tofu'] : [])].join(', ')
    const snack = allowed([['fruits secs', 'VEGAN', 'NUTS', 'SULPHITES'], ['laitage', 'VEGETARIAN', 'MILK'], ['pain complet', 'VEGAN', 'GLUTEN'], ['banane', 'VEGAN']]).join(', ')
    const worst = Math.max(Math.abs(g.kcal), Math.abs(g.p), Math.abs(g.g), Math.abs(g.l))
    const warn = text => ({ level: 'WARN', text })
    if (g.kcal < -0.3) return warn('Tu notes beaucoup moins que ton objectif : des repas oubliés dans le journal, ou des portions trop petites ?')
    if (g.p < -0.15) return warn(`Il te manque des protéines : ${proteins} à chaque repas.`)
    if (p.goal === 'LOSE' && g.kcal > 0.05) return warn('Tu dépasses ton objectif calorique en moyenne : regarde les collations et les boissons sucrées.')
    if (p.goal === 'MUSCLE' && g.kcal < -0.1) return warn(`Tu manges moins que ton objectif : ajoute une collation (${snack}).`)
    if (g.kcal > 0.15) return warn('Tu manges plus que ton objectif en moyenne : regarde les portions, les collations et les boissons sucrées.')
    if (g.kcal < -0.15) return warn(`Tu manges moins que ton objectif en moyenne : ajoute une collation (${snack}).`)
    if (g.g < -0.25) return warn("Peu de glucides : féculents complets, fruits et légumineuses donnent de l'énergie.")
    if (g.l > 0.25) return warn('Beaucoup de lipides : privilégie les cuissons douces et les huiles végétales en petite quantité.')
    if (g.l < -0.25) return warn("Peu de lipides : un filet d'huile d'olive ou de colza, ou un avocat, en apporte de bons.")
    if (worst > 0.25) return { level: 'GOOD', text: "Tes calories sont proches de ton objectif. Regarde ci-dessus ce qui s'en écarte encore." }
    return { level: 'GOOD', text: 'Ta semaine est bien équilibrée par rapport à tes objectifs.' }
  },

  general(p) {
    const nuts = !p.all.includes('NUTS')
    const out = p.goal === 'LOSE' ? ["Des légumes à chaque repas (la moitié de l'assiette) : volume et fibres pour peu de calories.",
      "Des protéines à chaque repas pour garder le muscle et tenir jusqu'au repas suivant.",
      "Limite les boissons sucrées, l'alcool et les produits ultra-transformés (NOVA 4).",
      'Vise environ 0,5 kg par semaine : plus vite, on perd aussi du muscle.']
      : p.goal === 'MUSCLE' ? ['Des protéines réparties sur 3 à 4 repas (20 à 40 g à chaque fois).',
        "Un repas avec glucides et protéines dans les heures qui suivent l'entraînement.",
        `Des féculents complets et des bonnes graisses (huile d'olive, ${nuts ? 'noix, ' : ''}avocat) pour l'énergie.`,
        'Sans musculation régulière, les protéines en plus ne construisent pas de muscle.']
        : ['Cinq fruits et légumes par jour, des féculents complets, des légumineuses deux fois par semaine.',
          p.diet === 'ALL' && !p.all.includes('FISH') ? 'Du poisson deux fois par semaine, dont un gras (sardine, maquereau, saumon).'
            : `Des oméga-3 tous les jours : huile de colza${nuts ? ', noix' : ''}, graines de lin ou de chia.`,
          "Fais-toi plaisir de temps en temps : c'est l'équilibre sur la semaine qui compte."]
    return p.diet === 'VEGAN' ? [...out, "Sans aucun produit animal, un complément de vitamine B12 est nécessaire : parles-en à ton médecin ou à ton pharmacien."] : out
  },
}

// ---------------------------------------------------------------------------------------------- dates (« AAAA-MM-JJ »)

const MS = 86400000
const toUTC = s => { const [y, m, d] = s.split('-').map(Number); return Date.UTC(y, m - 1, d) }
const fromUTC = t => new Date(t).toISOString().slice(0, 10)
export const D = {
  today() { const n = new Date(); return fromUTC(Date.UTC(n.getFullYear(), n.getMonth(), n.getDate())) },
  add(s, n) { return fromUTC(toUTC(s) + n * MS) },
  diff(a, b) { return Math.round((toUTC(b) - toUTC(a)) / MS) },
  /** 0 = lundi */
  weekday(s) { return (new Date(toUTC(s)).getUTCDay() + 6) % 7 },
  monday(s) { return D.add(s, -D.weekday(s)) },
  addMonths(s, n) { const [y, m, d] = s.split('-').map(Number); const t = new Date(Date.UTC(y, m - 1 + n, 1)); const last = new Date(Date.UTC(t.getUTCFullYear(), t.getUTCMonth() + 1, 0)).getUTCDate(); return fromUTC(Date.UTC(t.getUTCFullYear(), t.getUTCMonth(), Math.min(d, last))) },
  addYears(s, n) { return D.addMonths(s, 12 * n) },
  date(s) { return new Date(toUTC(s)) },
  fmt(s, opts) { return new Intl.DateTimeFormat('fr-FR', { timeZone: 'UTC', ...opts }).format(D.date(s)) },
}

export const MEALS = ['Petit-déjeuner', 'Déjeuner', 'Dîner', 'Collations']
/** Repas par défaut selon l'heure. */
export function mealNow() { const h = new Date().getHours(); return h < 10 ? 0 : h < 15 ? 1 : h < 18 ? 3 : 2 }

// ---------------------------------------------------------------------------------------------- journal

const PORTIONS = / \(×([0-9]+(?:[.,][0-9]+)?)\)$/
export const EntryEdit = {
  portions(name) { const m = PORTIONS.exec(name); if (!m) return [name, 1]; return [name.slice(0, m.index), Number(m[1].replace(',', '.')) || 1] },
  amount(e) { return e.grams > 0 ? e.grams : EntryEdit.portions(e.name)[1] },
  baseName(e) { return e.grams > 0 ? e.name : EntryEdit.portions(e.name)[0] },
  apply(e, name, meal, amount) {
    const old = EntryEdit.amount(e)
    const values = old > 0 ? N.times(e.values, 100 * amount / old) : e.values
    const clean = name.trim() || EntryEdit.baseName(e)
    if (e.grams > 0) return { ...e, name: clean, meal, grams: amount, values }
    return { ...e, name: clean + (amount !== 1 ? ` (×${Quantities.format(amount)})` : ''), meal, values }
  },
}

// ---------------------------------------------------------------------------------------------- statistiques

export const PERIODS = { DAY: 'Jour', WEEK: 'Semaine', MONTH: 'Mois', YEAR: 'Année' }
export const Period = {
  range(p, d) {
    if (p === 'DAY') return [d, d]
    if (p === 'WEEK') { const m = D.monday(d); return [m, D.add(m, 6)] }
    if (p === 'MONTH') { const f = d.slice(0, 8) + '01'; return [f, D.add(D.addMonths(f, 1), -1)] }
    const f = d.slice(0, 4) + '-01-01'; return [f, D.add(D.addYears(f, 1), -1)]
  },
  shift(p, d, n) { return p === 'DAY' ? D.add(d, n) : p === 'WEEK' ? D.add(d, 7 * n) : p === 'MONTH' ? D.addMonths(d, n) : D.addYears(d, n) },
}
export const REFERENCES = { FIBER_MIN: 30, SUGARS_MAX: 50, SALT_MAX: 5, SATURATED_MAX: 20, FRUIT_VEG_MIN: 400 }
const NOT_FRUIT_VEG = /noix|amande|noisette|pistache|cajou|arachide|cacahu|graine|sésame|pignon|macadamia|pécan|huile|beurre de/iu

export const Stats = {
  isFruitVeg(f) { return f.group.startsWith('fruits, légumes') && !NOT_FRUIT_VEG.test(f.name) },
  foodName(e) { return EntryEdit.portions(e.name)[0].trim() },

  compute(all, from, to, period, goals, today, info) {
    const end = to < today ? to : today
    const inRange = all.filter(e => e.day >= from && e.day <= to && e.day <= end)
    const dayTotals = new Map()
    for (const e of inRange) dayTotals.set(e.day, N.plus(dayTotals.get(e.day) || {}, e.values))
    const logged = new Map([...dayTotals].filter(([, t]) => (t.kcal ?? 0) > 0))
    const n = logged.size
    const days = end < from ? 0 : D.diff(from, end) + 1
    const avgOf = k => { if (!n || [...logged.values()].every(t => t[k] == null)) return null; let s = 0; for (const t of logged.values()) s += t[k] ?? 0; return s / n }
    const avg = {}
    for (const k of NKEYS) { const v = avgOf(k); if (v != null) avg[k] = v }
    let bars
    if (period === 'DAY') bars = MEALS.map((name, i) => { const v = inRange.filter(e => e.meal === i).reduce((s, e) => s + (e.values.kcal ?? 0), 0); return { label: name, value: v, date: null, logged: v > 0 } })
    else if (period === 'WEEK' || period === 'MONTH') {
      bars = []
      for (let d = from; d <= to; d = D.add(d, 1)) {
        const v = dayTotals.get(d)?.kcal ?? 0
        bars.push({ label: period === 'WEEK' ? D.fmt(d, { weekday: 'short' }).replace('.', '') : String(Number(d.slice(8))), value: v, date: d, logged: v > 0 })
      }
    } else {
      bars = []
      for (let m = 0; m < 12; m++) {
        const first = D.addMonths(from, m)
        const inMonth = [...logged].filter(([d]) => d.slice(0, 7) === first.slice(0, 7))
        const v = inMonth.length ? inMonth.reduce((s, [, t]) => s + (t.kcal ?? 0), 0) / inMonth.length : 0
        bars.push({ label: D.fmt(first, { month: 'short' }).replace('.', ''), value: v, date: first, logged: inMonth.length > 0 })
      }
    }
    const kcalByMeal = MEALS.map((_, i) => inRange.filter(e => e.meal === i).reduce((s, e) => s + (e.values.kcal ?? 0), 0))
    const daysOnTarget = [...logged.values()].filter(t => { const k = t.kcal ?? 0; return k >= goals.kcal * 0.9 && k <= goals.kcal * 1.1 }).length
    const proteinDays = [...logged.values()].filter(t => (t.p ?? 0) >= goals.proteins * 0.95).length
    const infos = new Map(inRange.map(e => [e, info(e)]))
    const fruitVeg = inRange.filter(e => infos.get(e).fruitVeg).reduce((s, e) => s + (e.grams > 0 ? e.grams : 0), 0)
    const names = inRange.map(Stats.foodName)
    const before = new Set(all.filter(e => e.day < from).map(e => Stats.foodName(e).toLowerCase()))
    const seenNew = new Set(); const newFoods = []
    for (const nm of names) { const l = nm.toLowerCase(); if (seenNew.has(l)) continue; seenNew.add(l); if (!before.has(l)) newFoods.push(nm) }
    const recipes = inRange.filter(e => infos.get(e).recipe)
    const cuisines = countSorted(recipes.map(e => infos.get(e).cuisine).filter(Boolean))
    const counts = new Map(); for (const nm of names) counts.set(nm, (counts.get(nm) || 0) + 1)
    const topByCount = [...counts].sort((a, b) => b[1] - a[1] || cmp(a[0], b[0])).slice(0, 8)
    const kcalBy = new Map(); for (const e of inRange) { const k = Stats.foodName(e); kcalBy.set(k, (kcalBy.get(k) || 0) + (e.values.kcal ?? 0)) }
    const topByKcal = [...kcalBy].sort((a, b) => b[1] - a[1]).slice(0, 8)
    const totalKcal = inRange.reduce((s, e) => s + (e.values.kcal ?? 0), 0)
    let groups = []
    if (totalKcal > 0) {
      const g = new Map()
      for (const e of inRange) {
        const i = infos.get(e)
        const key = i.recipe ? 'Recettes' : (i.nutriScore != null || e.source?.startsWith('produit:')) ? 'Produits scannés' : !i.group ? 'Autres' : capitalize(i.group)
        g.set(key, (g.get(key) || 0) + (e.values.kcal ?? 0))
      }
      groups = [...g].map(([k, v]) => [k, v / totalKcal]).sort((a, b) => b[1] - a[1])
    }
    const scanned = inRange.filter(e => e.source?.startsWith('produit:'))
    const nutriScores = {}
    for (const e of scanned) { const s = infos.get(e).nutriScore?.toLowerCase(); if (s && 'abcde'.includes(s)) nutriScores[s] = (nutriScores[s] || 0) + 1 }
    return {
      from, to, days, loggedDays: n, avg, bars, kcalByMeal, daysOnTarget, proteinDays, fruitVegPerDay: n === 0 ? 0 : fruitVeg / n,
      distinctFoods: new Set(names.map(x => x.toLowerCase())).size, newFoods, recipes: recipes.length, cuisines, topByCount, topByKcal, groups,
      nutriScores, ultraProcessed: scanned.filter(e => infos.get(e).nova === 4).length, products: scanned.length, entries: inRange.length,
    }
  },

  change(now, before) { return now == null || before == null || before === 0 ? null : now / before - 1 },

  streak(loggedDays, today) {
    let d = loggedDays.has(today) ? today : D.add(today, -1); let n = 0
    while (loggedDays.has(d)) { n++; d = D.add(d, -1) }
    return n
  },

  previousLabel(p) { return { DAY: 'la veille', WEEK: "la semaine d'avant", MONTH: "le mois d'avant", YEAR: "l'année d'avant" }[p] },

  recap(s, prev, period, goals, weights) {
    if (s.loggedDays === 0) return ['Rien de noté sur cette période.']
    const out = []
    const pl = (v, w) => `${v} ${w}${v > 1 ? 's' : ''}`
    if (period !== 'DAY') out.push(`Noté ${pl(s.loggedDays, 'jour')} sur ${s.days} (${Math.round(100 * s.loggedDays / Math.max(s.days, 1))} %).`)
    if (s.avg.kcal != null) {
      const ch = Stats.change(s.avg.kcal, prev?.avg?.kcal)
      out.push(`${n0(s.avg.kcal)} kcal${period === 'DAY' ? '' : ' par jour en moyenne'}` +
        (ch != null && Math.abs(ch) >= 0.03 ? `, ${Math.round(Math.abs(ch) * 100)} % de ${ch > 0 ? 'plus' : 'moins'} que ${Stats.previousLabel(period)}` : '') +
        ` (objectif ${n0(goals.kcal)}).`)
    }
    if (period !== 'DAY') out.push(`Dans l'objectif de calories (±10 %) : ${pl(s.daysOnTarget, 'jour')} ; protéines atteintes : ${pl(s.proteinDays, 'jour')}.`)
    if (s.avg.p != null) out.push(`Protéines : ${n0(s.avg.p)} g${period === 'DAY' ? '' : ' par jour'} pour un objectif de ${goals.proteins} g.`)
    if (s.fruitVegPerDay > 0 || s.loggedDays >= 3) out.push(`Fruits et légumes notés : ${n0(s.fruitVegPerDay)} g${period === 'DAY' ? '' : ' par jour'} (repère : 400 g).`)
    if (s.avg.f != null && s.avg.f < REFERENCES.FIBER_MIN * 0.6) out.push(`Fibres : ${n0(s.avg.f)} g, loin des 30 g conseillés.`)
    if (s.avg.sel != null && s.avg.sel > REFERENCES.SALT_MAX) out.push(`Sel : ${fr1(s.avg.sel)} g, au-dessus des 5 g conseillés.`)
    if (period !== 'DAY') {
      const k = s.distinctFoods
      out.push(`${k} aliment${k > 1 ? 's' : ''} différent${k > 1 ? 's' : ''}` + (s.newFoods.length ? `, dont ${s.newFoods.length} jamais noté${s.newFoods.length > 1 ? 's' : ''} avant.` : '.'))
    }
    if (s.recipes > 0) out.push(`${s.recipes} recette${s.recipes > 1 ? 's' : ''} mangée${s.recipes > 1 ? 's' : ''}` +
      (s.cuisines.length ? `, cuisine${s.cuisines.length > 1 ? 's' : ''} ${s.cuisines.slice(0, 4).map(c => c[0]).join(', ')}` : '') + '.')
    const top = s.topByCount[0]
    if (top && top[1] > 1) out.push(`Le plus souvent : ${top[0]} (${top[1]} fois).`)
    if (period !== 'DAY') {
      const m = s.kcalByMeal; const tot = m.reduce((a, b) => a + b, 0)
      if (tot > 0) { let i = 0; m.forEach((v, j) => { if (v > m[i]) i = j }); out.push(`Repas le plus copieux : ${MEALS[i].toLowerCase()} (${Math.round(100 * m[i] / tot)} % des calories).`) }
    }
    if (s.products > 0 && Object.keys(s.nutriScores).length) {
      const good = (s.nutriScores.a || 0) + (s.nutriScores.b || 0)
      out.push(`Produits scannés mangés : ${s.products}, dont ${good} notés A ou B` + (s.ultraProcessed > 0 ? ` et ${s.ultraProcessed} ultra-transformés.` : '.'))
    }
    const w = weights.filter(x => x.day >= s.from && x.day <= s.to)
    const earlier = weights.filter(x => x.day < s.from)
    const start = earlier.length ? earlier[earlier.length - 1].kg : w[0]?.kg
    const endW = w[w.length - 1]?.kg
    if (start != null && endW != null && w.length && (w.length > 1 || earlier.length)) {
      const d = endW - start
      out.push(`Poids : ${fr1(start)} → ${fr1(endW)} kg (${d > 0 ? '+' : d < 0 ? '−' : ''}${fr1(Math.abs(d))} kg).`)
    }
    return out
  },
}

function countSorted(list) {
  const m = new Map(); for (const x of list) m.set(x, (m.get(x) || 0) + 1)
  return [...m].sort((a, b) => b[1] - a[1])
}

/** Nombre entier lisible : « 1 234 ». */
export function n0(v) { return v == null ? '–' : Math.round(v).toLocaleString('fr-FR').replace(/[  ]/g, ' ') }
export function n1(v) { return v == null ? '–' : fr1(v) }

// ---------------------------------------------------------------------------------------------- relevé

export const Reports = {
  proteinRange: [10, 20], carbsRange: [40, 55], fatRange: [35, 40],
  build(all, weights, from, to, today, profile, goals, info, name = '', notes = '', detail = true) {
    const end = to < today ? to : today
    const stats = Stats.compute(all, from, to, 'MONTH', goals, today, info)
    const inRange = all.filter(e => e.day >= from && e.day <= end)
    const days = []
    if (end >= from) for (let d = from; d <= end; d = D.add(d, 1)) {
      const list = inRange.filter(e => e.day === d)
      const meals = MEALS.map((_, i) => [i, list.filter(e => e.meal === i)]).filter(([, l]) => l.length)
      days.push({ day: d, total: N.sum(list.map(e => e.values)), meals })
    }
    const g = new Map()
    for (const e of inRange) { const k = Stats.foodName(e).toLowerCase(); if (!g.has(k)) g.set(k, []); g.get(k).push(e) }
    const foods = [...g.values()].map(l => ({ name: Stats.foodName(l[0]), times: l.length, kcal: l.reduce((s, e) => s + (e.values.kcal ?? 0), 0) }))
      .sort((a, b) => b.times - a.times || b.kcal - a.kcal || cmp(a.name, b.name))
    return { from, to, made: today, name: name.trim(), notes: notes.trim(), detail, profile, goals, stats, days, foods, energy: Reports.energy(stats.avg),
      weights: weights.filter(w => w.day >= from && w.day <= end), weightBefore: weights.filter(w => w.day < from).pop() || null }
  },
  energy(n) {
    const p = (n.p ?? 0) * 4; const g = (n.g ?? 0) * 4; const l = (n.l ?? 0) * 9; const t = p + g + l
    return t <= 0 ? null : { p: p / t, g: g / t, l: l / t }
  },
  amount(e) {
    if (e.grams > 0) return `${Math.round(e.grams)} g`
    const n = EntryEdit.portions(e.name)[1]
    const t = Number.isInteger(n) ? String(n) : n.toFixed(2).replace('.', ',').replace(/0+$/, '').replace(/,$/, '')
    return t + (n >= 2 ? ' portions' : ' portion')
  },
}

// ---------------------------------------------------------------------------------------------- magasins

export const CHAINS = [
  ['carrefour', 'Carrefour', 'https://www.carrefour.fr/s?q=%s'], ['leclerc', 'E.Leclerc', 'https://www.e.leclerc/recherche?q=%s'],
  ['intermarche', 'Intermarché', 'https://www.intermarche.com/recherche/%s'], ['auchan', 'Auchan', 'https://www.auchan.fr/recherche?text=%s'],
  ['u', 'Magasins U', 'https://www.coursesu.com/recherche?q=%s'], ['lidl', 'Lidl', 'https://www.lidl.fr/q/search?q=%s'],
  ['aldi', 'Aldi', 'https://www.aldi.fr/recherche.html?query=%s'], ['monoprix', 'Monoprix', 'https://courses.monoprix.fr/search?q=%s'],
  ['casino', 'Casino', null], ['franprix', 'Franprix', null], ['netto', 'Netto', null], ['picard', 'Picard', 'https://www.picard.fr/recherche?q=%s'],
  ['biocoop', 'Biocoop', 'https://www.biocoop.fr/catalogsearch/result/?q=%s'], ['cora', 'Cora', null], ['grandfrais', 'Grand Frais', null],
].map(([id, label, search]) => ({ id, label, search }))

export const Chains = {
  byId: id => CHAINS.find(c => c.id === id),
  of(name) {
    if (!name) return null
    const n = ' ' + String(name).toLowerCase().normalize('NFD').replace(/\p{M}+/gu, '').replace(/[^a-z0-9]+/g, ' ').trim() + ' '
    if (n.includes('carrefour')) return 'carrefour'
    if (n.includes('leclerc')) return 'leclerc'
    if (n.includes('intermarche')) return 'intermarche'
    if (n.includes('auchan')) return 'auchan'
    if (/ (super|hyper|magasins|systeme) u | u express | courses ?u /.test(n)) return 'u'
    if (n.includes(' lidl ')) return 'lidl'
    if (n.includes(' aldi ')) return 'aldi'
    if (n.includes('monoprix')) return 'monoprix'
    if (n.includes('casino')) return 'casino'
    if (n.includes('franprix')) return 'franprix'
    if (n.includes(' netto ')) return 'netto'
    if (n.includes('picard')) return 'picard'
    if (n.includes('biocoop')) return 'biocoop'
    if (n.includes(' cora ')) return 'cora'
    if (n.includes('grand frais')) return 'grandfrais'
    return null
  },
  searchUrl(id, item) {
    const c = Chains.byId(id)
    return c?.search ? c.search.replace('%s', encodeURIComponent(item)) : 'https://duckduckgo.com/?q=' + encodeURIComponent(`${c?.label ?? id} ${item}`)
  },
}

const SIZE = /^(petite?s?|grosse?s?|beaux|belles?|bonne?s?|demi|une?)\s+(?!pois(?![\p{L}\p{N}_]))/u
const MEASURE = /^(gousses?|feuilles?|brins?|branches?|bottes?|tranches?|morceaux?|filets?|pincées?|poignées?|zestes?|jus|sachets?|boîtes?|pots?|briques?|verres?|bouquets?)\s+(de |d')/u
const STOP = new Set(['en', 'pour', 'selon', 'au', 'aux', 'à', 'a', 'ou', 'et', 'finement', 'bien', 'très', 'frais', 'fraîche', 'fraîches',
  'entier', 'entière', 'entiers', 'moyen', 'moyenne', 'moyens', 'environ', 'désossé', 'désossée', 'désossés'])
const PARTICIPLE = /^(coup|hach|râp|éminc|précuit|cuit|cru|pel|égoutt|écras|fondu|ramolli|mix|tranch|épluch|lav|sech|séch|émiett)\p{L}*$/u

/** « 350 g de poulet désossé coupé en dés » → « poulet ». */
export function itemNameOf(line) {
  let t = RecipeNutrition.parseLine(line)[1].toLowerCase()
  t = t.split(',')[0].split('(')[0].split(' ou ')[0].split(' pour ')[0].trim()
  for (let k = 0; k < 2; k++) t = t.replace(SIZE, '').replace(MEASURE, '').replace(/^(de |d'|des |du )/u, '').trim()
  const words = []
  for (const w of t.split(/\s+/)) {
    if (!w) continue
    if (words.length && (STOP.has(w) || PARTICIPLE.test(w))) break
    words.push(w)
    if (words.length === 3) break
  }
  while (words.length > 1 && ['de', "d'", 'des', 'du', 'la', 'le', 'les'].includes(words[words.length - 1])) words.pop()
  return words.join(' ') || line.trim()
}

export function distanceKm(a1, o1, a2, o2) {
  const rad = x => x * Math.PI / 180
  const da = rad(a2 - a1); const dO = rad(o2 - o1)
  const h = Math.sin(da / 2) ** 2 + Math.cos(rad(a1)) * Math.cos(rad(a2)) * Math.sin(dO / 2) ** 2
  return 2 * 6371 * Math.asin(Math.sqrt(h))
}

// ---------------------------------------------------------------------------------------------- apparence des recettes

const KIND_LOOK = { Dessert: ['#E8A0B4', '🍰'], Plat: ['#E9A86A', '🍲'], 'Entrée': ['#9CCB8B', '🥗'], Soupe: ['#E7C46B', '🥣'], Accompagnement: ['#B5C98A', '🥔'],
  Sauce: ['#D98C6F', '🫙'], Pain: ['#D7B27A', '🥖'], Boisson: ['#8FC3E0', '🥤'] }
export const KINDS = ['Plat', 'Dessert', 'Entrée', 'Soupe', 'Accompagnement', 'Sauce', 'Pain', 'Boisson']
export const kindLook = k => KIND_LOOK[k] || ['#C9B8A6', '🍽️']
