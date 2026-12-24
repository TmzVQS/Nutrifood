/*
 * Comprendre une phrase, sans modèle ni Internet : recherche de recettes (« un truc chaud et rapide sans four ») et repas noté
 * d'un coup (« 2 œufs, une tranche de pain et un café »). Jumeau de data/RecipePhrase.kt et data/MealPhrase.kt :
 * mêmes tables (phrase.gen.js), même algorithme ; tools/verif-site.mjs compare les deux sur les vraies recettes.
 */
import { PHRASE_SOURCE, EATEN_SOURCE } from './phrase.gen.js'
import { RecipeNutrition, Text, Query, RecipeSearch, Quantities, Dietary, Weights, ALLERGENS, dietFind, dietTitle, ingredientsOf, capitalize, by } from './core.js'

// ---------------------------------------------------------------------------------------------- tables

const rows = PHRASE_SOURCE.split('\n').map(l => l.trim()).filter(Boolean).map(l => {
  const i = l.indexOf(' | ')
  const head = l.slice(0, i).trim(); const sp = head.indexOf(' ')
  return { tag: sp < 0 ? head : head.slice(0, sp), key: sp < 0 ? '' : head.slice(sp + 1).trim(), body: l.slice(i + 3).trim() }
})
const list = s => s.split(',').map(x => x.trim()).filter(Boolean)
const edge = src => new RegExp('(?<![a-z0-9_])(?:' + src + ')(?![a-z0-9_])', 'g')
const of = tag => rows.filter(r => r.tag === tag)

const PROTECT = of('PROTEGE').flatMap(r => list(r.body)).sort((a, b) => b.length - a.length || (a < b ? -1 : 1)).map(p => [edge(p), p.replaceAll(' ', '_')])
const RULES = of('REGLE').map(r => ({ key: r.key, re: edge(r.body) }))
const HEAD_RULES = RULES.findIndex(r => r.key !== 'IGNORE')
const NEGATIONS = of('NEGATION').map(r => edge(r.body))
const POSITIVES = of('AVEC').map(r => edge(r.body))
const VOID = new Set(of('VIDE').flatMap(r => list(r.body)))
const NO_EFFECT = new Set(of('SANSEFFET').flatMap(r => list(r.body)).map(w => Text.singular(w)))
/** Mots qui précisent l'aliment refusé (« sans lait entier ») sans rien demander d'autre. */
const QUALIFIERS = new Set(of('QUALIFIE').flatMap(r => list(r.body)).map(w => Text.singular(w)))
const FIXES = of('CORRIGE').flatMap(r => list(r.body))
/** Ce qu'un mot peut désigner : « mots » → [{ type, key, abstract }] */
const ITEMS = new Map()
const addItem = (phrase, item) => { const k = Text.words(phrase.replaceAll('_', ' ')).join(' '); if (!ITEMS.has(k)) ITEMS.set(k, []); ITEMS.get(k).push(item) }
for (const r of of('ALLERGENE')) for (const p of list(r.body)) addItem(p.replace('*', ''), { type: 'ALLERGY', key: r.key, abstract: p.endsWith('*') })
const GROUPS = {}
for (const r of of('GROUPE')) {
  const [label, triggers, members, ...more] = r.body.split('|').map(x => x.trim()); const raw = more.length ? r.body.split('|').slice(3).join('|').trim() : ''
  GROUPS[r.key] = { label, queries: list(members).map(m => new Query(m)), raw: raw ? new RegExp(raw) : null }
  for (const p of list(triggers)) addItem(p, { type: 'GROUP', key: r.key })
}
const TOOLS = {}
for (const r of of('OUTIL')) {
  const i = r.body.indexOf('|'), j = r.body.indexOf('|', i + 1)
  TOOLS[r.key] = { label: r.body.slice(0, i).trim(), re: r.body.slice(j + 1).trim() ? new RegExp('\\b(?:' + r.body.slice(j + 1).trim() + ')\\b') : null }
  for (const p of list(r.body.slice(i + 1, j))) addItem(p, { type: 'TOOL', key: r.key })
}
for (const r of of('GENRE')) for (const p of list(r.body)) addItem(p, { type: 'KIND', key: r.key })
const CUISINES = new Map(of('CUISINE').flatMap(r => list(r.body).map(p => [Text.singular(Text.norm(p)), r.key])))
const CUISINE_WORDS = k => new Set([...[...CUISINES].filter(x => x[1] === k).map(x => x[0]), Text.singular(Text.norm(k))])
const ITEM_MAX = Math.max(...[...ITEMS.keys()].map(k => k.split(' ').length))

const SMALL = new Set(['de', 'd', 'du', 'des', 'la', 'le', 'l', 'les', 'a', 'au', 'aux', 'en'])
const BARRIERS = new Set([',', ';', '~', 'et', 'ou', 'ni', 'sans', 'avec', 'mais', 'pour', 'puis'])
const PARTITIVE = pre => pre.includes('du') || pre.includes('des') || pre.includes('au') || pre.includes('aux') || (pre.includes('de') && pre.includes('la'))

// ---------------------------------------------------------------------------------------------- vocabulaire des recettes

/** Mots connus des recettes : ingrédients (du plus courant au plus rare) et noms de plats. Calculé une fois. */
export class Lexicon {
  constructor(recipes, vocabulary = RecipeSearch.vocabulary(recipes)) {
    this.phrases = new Map()                       // mots d'un ingrédient → son nom, avec accents
    this.words = new Map()                         // mot connu → rang (0 = le plus courant)
    this.shown = new Map()                         // mot de titre → écrit avec ses accents
    for (const v of vocabulary) {
      const w = Text.words(v)
      if (!w.length || w.length > 4) continue
      const k = w.join(' ')
      if (!this.phrases.has(k)) this.phrases.set(k, v)
      for (const x of w) if (!this.words.has(x)) this.words.set(x, this.words.size)
    }
    for (const r of recipes) for (const t of [r.title, r.altTitle]) if (t) for (const x of t.toLocaleLowerCase('fr').split(/[^\p{L}\d]+/u)) {
      const w = Text.words(x)
      if (w.length !== 1 || w[0].length < 2) continue
      if (!this.shown.has(w[0])) this.shown.set(w[0], x)
      if (!this.words.has(w[0])) this.words.set(w[0], this.words.size)
    }
    for (const k of ITEMS.keys()) for (const x of k.split(' ')) if (!this.words.has(x)) this.words.set(x, this.words.size)
    this.origins = new Map()
    for (const r of recipes) for (const o of r.origins) if (!this.origins.has(Text.singular(Text.norm(o)))) this.origins.set(Text.singular(Text.norm(o)), o)
    this.fixes = new Map()
  }
  label(words) { const k = words.join(' '); return this.phrases.get(k) || words.map(w => this.phrases.get(w) || this.shown.get(w) || w).join(' ') }
  /** « petit_dejeuner » → « petit déjeuner ». */
  accented(raw) { return raw.split('_').map(w => this.shown.get(w) || w).join(' ') }
  startsWith(p) { for (const w of this.words.keys()) if (w.startsWith(p)) return true; return false }

  /** Le mot connu le plus proche d'un mot mal écrit (une lettre d'écart, deux pour un mot long), ou null. */
  fix(word) {
    if (word.length < 4 || /\d/.test(word)) return null
    if (this.fixes.has(word)) return this.fixes.get(word)
    const max = word.length >= 8 ? 2 : 1
    let best = null, score = 1e9
    const look = (w, rank) => {
      if (w[0] !== word[0] || Math.abs(w.length - word.length) > max || w.length < 4) return
      const d = distance(word, w, max)
      if (d > max) return
      const s = d * 1e6 + rank
      if (s < score) { score = s; best = w }
    }
    FIXES.forEach((w, i) => look(w, i))
    for (const k of ITEMS.keys()) if (!k.includes(' ')) look(k, 500)
    let i = 1000
    for (const w of this.words.keys()) look(w, i++)
    this.fixes.set(word, best)
    return best
  }
}

/** Lettres à changer pour passer d'un mot à l'autre (deux lettres inversées comptent pour une) ; au-delà de [max] : max + 1. */
export function distance(a, b, max) {
  let p2 = null, p1 = Array.from({ length: b.length + 1 }, (_, i) => i)
  for (let i = 1; i <= a.length; i++) {
    const row = [i]; let low = i
    for (let j = 1; j <= b.length; j++) {
      let v = Math.min(p1[j] + 1, row[j - 1] + 1, p1[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1))
      if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) v = Math.min(v, p2[j - 2] + 1)
      row.push(v); if (v < low) low = v
    }
    if (low > max) return max + 1
    p2 = p1; p1 = row
  }
  return p1[b.length]
}

// ---------------------------------------------------------------------------------------------- lecture de la phrase

const NUMBERS = { une: 1, un: 1, deux: 2, trois: 3, quatre: 4, cinq: 5, six: 6, huit: 8, dix: 10, quinze: 15, vingt: 20, trente: 30, quarante: 40, 'quarante cinq': 45, cinquante: 50 }
const NW = 'quarante cinq|' + Object.keys(NUMBERS).filter(n => n !== 'quarante cinq').join('|')
const TIME = edge(`(?:(?:en|sous|max|maximum|moins|pas plus|pret|prete|de|d|dans|les) )*(?:(\\d{1,4}) ?(?:h|heures?)(?: ?(\\d{1,2}))?( et demie)?|(\\d{1,4}) ?(?:minutes?|min|mn)|(${NW}) (heures?|minutes?)( et demie)?|(une? demie? heure|demie? heure)|(un quart d heure|quart d heure)|(trois quarts? d heure))(?: (?:minutes?|min|mn|max|maximum|chrono|top|au plus|au maximum|de preparation|de cuisson|en tout))*`)

/**
 * Mots d'allergie ou d'interdit : dans une telle phrase, un allergène cité est à éviter, quelle que soit la tournure (« œufs interdits »,
 * « allergique aux noix et aux œufs »), sauf après « avec ». Se tromper dans ce sens cache une recette ; dans l'autre, c'est dangereux.
 */
const ALARM = /\b(?:all?ergi\w*|intoll?eran\w*|anaphyla\w*|[co]{1,2}eliaques?|aplv|interdit\w*|interdiction|eviction|exempte?s?|depourvue?s?|denuee?s?|privee?s?|malades?|dangereu\w*|free)\b/
/** … et si rien n'a pu être exclu, il faut le dire. */
const ILL = /\b(?:all?ergi\w*|intoll?eran\w*|anaphyla\w*|interdit\w*|free)\b/
const GLUED = /(?<![a-z])sans(?=(?:gluten|lactose|lait|oeufs?|arachides?|noix)(?![a-z]))/g

/** Minuscules sans accents ; la ponctuation qui sépare devient « , ». */
const flat = s => ' ' + String(s).replace(/(\d)[.,](\d)/g, '$1 $2').split(/[,;+.!?\n:()]/).map(Text.norm).filter(Boolean).join(' , ') + ' '

const LABELS = {
  FAST: 'Rapide (30 min au plus)', HOT: 'Chaud', COLD: 'Froid', NOCOOK: 'Sans cuisson', VEGETARIAN: 'Végétarien', VEGAN: 'Végétalien',
  PROTEIN: 'Protéiné (20 g par part)', SIMPLE: 'Simple (8 ingrédients au plus)', SWEET: 'Sucré', SALTY: 'Salé',
}

/**
 * Ce que la phrase demande : [{ id, type, key, label, words? }].
 * Types : TIME, HOT, COLD, NOCOOK, VEGETARIAN, VEGAN, LIGHT, KCAL, PROTEIN, SIMPLE, MAXING, SWEET, SALTY, KIND, CUISINE, TOOL, NOTOOL,
 * ALLERGY (à éviter), EXCLUDE, NOGROUP, WANT, GROUP, et ce qui n'est pas appliqué mais montré : IGNORED, UNKNOWN.
 */
export function parsePhrase(text, lex) {
  const typing = /[\p{L}\p{N}]$/u.test(text)
  const first = read(flat(text), lex, typing)
  if (!first.fixes.length) return first.criteria
  let s = flat(text)
  for (const [bad, good] of first.fixes) s = s.replaceAll(' ' + bad + ' ', ' ' + good + ' ')
  return read(s, lex, typing).criteria
}

function read(input, lex, typing) {
  let s = input.replace(GLUED, 'sans ')
  const alarm = ALARM.test(s), ill = ILL.test(s)
  const out = []; const fixes = []
  const add = (type, key, label, words) => { const id = type + ':' + key; if (!out.some(c => c.id === id)) out.push({ id, type, key: String(key), label, ...(words ? { words } : {}) }) }
  const ignored = t => { const v = t.replaceAll('_', ' ').trim(); if (v) add('IGNORED', v, '« ' + v + ' »') }
  for (const [re, w] of PROTECT) s = s.replace(re, w)
  for (const re of POSITIVES) s = s.replace(re, 'avec')
  // Ce qu'on ne sait pas appliquer, avant tout le reste (« plus de 30 min » n'est pas « 30 min »)
  for (const r of RULES.slice(0, HEAD_RULES)) s = s.replace(r.re, m => { ignored(m); return ' ; ' })
  // « 1 h 30 », « 20 min », « une demi-heure »
  s = s.replace(TIME, (m, h, hm, half, mn, nw, unit, nhalf, demi, quart, quarts) => {
    const v = h ? Number(h) * 60 + (hm ? Number(hm) : 0) + (half ? 30 : 0) : mn ? Number(mn)
      : nw ? NUMBERS[nw] * (unit.startsWith('h') ? 60 : 1) + (nhalf && unit.startsWith('h') ? 30 : 0) : demi ? 30 : quart ? 15 : quarts ? 45 : 0
    if (v <= 0) return m
    add('TIME', v, (v < 60 ? v + ' min' : Math.floor(v / 60) + ' h' + (v % 60 ? ' ' + String(v % 60).padStart(2, '0') : '')) + ' au plus')
    return ' ; '
  })
  for (const r of RULES.slice(HEAD_RULES)) {
    s = s.replace(r.re, (m, a) => {
      const neg = /^(?:sans|ni|pas de) /.test(m)
      if (r.key === 'IGNORE') ignored(m)
      else if (r.key === 'KCAL') { if (Number(a) >= 50) add('KCAL', Number(a), a + ' kcal au plus par part'); else ignored(m) }
      else if (r.key === 'MAXING') { const n = NUMBERS[a] || Number(a); add('MAXING', n, n + ' ingrédients au plus') }
      else if (r.key === 'FAST') add('TIME', 30, LABELS.FAST)
      else if (r.key === 'LIGHT') add('LIGHT', '', 'Léger')
      else add(r.key, '', LABELS[r.key])
      return neg && (r.key === 'VEGETARIAN' || r.key === 'VEGAN') ? ' ~ ' : ' ; '
    })
  }
  for (const re of NEGATIONS) s = s.replace(re, ' sans ')
  s = s.replace(edge('pas'), ' sans ')

  // Mots qui comptent, avec les petits mots qui les précèdent, et ce qui sépare
  const tokens = s.split(' ').filter(Boolean); const e = []
  let pre = []
  tokens.forEach((t, n) => {
    if (BARRIERS.has(t)) { e.push({ bar: t, pre }); pre = [] }
    else if (SMALL.has(t)) pre.push(t)
    else {
      // « petits_fours » : un seul nom, jamais coupé
      e.push({ words: Text.words(t.replaceAll('_', ' ')), w: Text.singular(t), raw: t, pre, last: n === tokens.length - 1 })
      pre = []
    }
  })
  const wordsAt = (i, n) => { const w = []; for (let k = 0; k < n; k++) { const x = e[i + k]; if (!x || x.bar || !x.words.length) return null; w.push(...x.words) } return w }

  let neg = false, fresh = false, conn = null, lastType = null, afterWith = false, lastWant = null
  for (let i = 0; i < e.length;) {
    const x = e[i]
    if (x.bar) {
      if (x.bar === 'sans' || x.bar === 'ni') { neg = true; fresh = true; conn = null; lastWant = null }
      else if (x.bar === '~') { neg = true; fresh = false; lastType = 'ALLERGY'; conn = null }
      else if (x.bar === ',' || x.bar === 'et' || x.bar === 'ou') { if (conn == null || conn === ',') conn = x.bar }
      else { neg = false; fresh = false; conn = null; if (x.bar === ';') lastWant = null }
      afterWith = x.bar === 'avec' || (afterWith && (x.bar === ',' || x.bar === 'et' || x.bar === 'ou'))
      i++; continue
    }
    // Le plus long nom reconnu à partir d'ici
    let size = 0, items = null, phrase = null
    for (let n = Math.min(4, e.length - i); n >= 1; n--) {
      const w = wordsAt(i, n)
      if (!w) continue
      const k = w.join(' ')
      let it = w.length <= ITEM_MAX ? ITEMS.get(k) : null
      if (it && x.raw === 'pate') it = null        // « une pâte » n'est pas « des pâtes »
      if (it || (lex.phrases.has(k) && !(n === 1 && VOID.has(x.raw)))) { size = n; items = it || null; phrase = w; break }
    }
    const allergy = items?.find(t => t.type === 'ALLERGY')
    const origin = size <= 1 && !items ? CUISINES.get(x.w) || lex.origins.get(x.w) : null
    if (!size && !origin && (VOID.has(x.raw) || VOID.has(x.w))) {
      // « sans oignon, un plat chaud » : une autre demande commence
      if (neg && !fresh) neg = false
      afterWith = false; i++; continue
    }

    // Encore dans le « sans … » ?
    if (neg && !fresh) {
      const kind = allergy ? 'ALLERGY' : items?.[0].type
      if (kind === 'KIND') neg = false
      else if (conn == null) {
        if (!items && !x.pre.length && QUALIFIERS.has(x.w)) { i++; continue }
        neg = !!allergy?.abstract
      }
      // « allergique aux fraises et aux kiwis » : la liste continue
      else if (ill && (x.pre.includes('au') || x.pre.includes('aux') || x.pre.includes('a')) && !items?.some(t => t.type === 'KIND')) neg = true
      else if (PARTITIVE(x.pre)) neg = false
      else if (lastType === 'TOOL') neg = kind === 'TOOL'
      else if (conn === ',') neg = kind === 'ALLERGY' || lastType !== 'ALLERGY'
    }
    // Mot d'allergie quelque part, ou gluten et lactose tout court : jamais une envie
    if (!neg && !afterWith && (allergy?.abstract || (alarm && (allergy || (phrase && hiddenAllergy(phrase)))))) neg = true
    // « sans lait d'amande », « sans pâte de fruits » : ce qui suit « de » précise ce qu'on refuse
    if (neg) {
      let end = i + Math.max(size, 1)
      while (end < e.length && !e[end].bar && e[end].words.length && e[end].pre.length === 1 && (e[end].pre[0] === 'd' || e[end].pre[0] === 'de')) end++
      if (end > i + Math.max(size, 1)) {
        const part = e.slice(i, end), w = part.flatMap(y => y.words)
        const said = part.map((y, k) => (k && y.pre.length ? y.pre.join(' ') + ' ' : '') + y.raw.replaceAll('_', ' ')).join(' ')
        const found = hiddenAllergy(w)
        if (found) { for (const a of found.split('+')) add('ALLERGY', a, 'Sans ' + allergenName(a)); lastType = 'ALLERGY' }
        else if (w.every(y => lex.words.has(y))) { add('EXCLUDE', w.join(' '), 'Sans ' + said); lastType = 'OTHER' }
        else { add('UNKNOWN', 'sans ' + said, '« sans ' + said + ' »'); lastType = 'OTHER' }
        i = end; fresh = false; conn = null; lastWant = null; continue
      }
    }
    if (!size) {
      if (/^\d+$/.test(x.raw)) { add('UNKNOWN', x.raw, '« ' + x.raw + ' »'); i++; fresh = false; conn = null; lastWant = null; continue }
      const known = x.raw.includes('_') || lex.words.has(x.w)
      if (origin && !neg) { add('CUISINE', origin, 'Cuisine ' + origin); i++; conn = null; lastWant = null; continue }
      if (neg && NO_EFFECT.has(x.w)) { ignored('sans ' + x.raw); i++; fresh = false; lastType = 'OTHER'; conn = null; continue }
      if (!known) {
        const more = typing && x.last && x.raw.length >= 3 && lex.startsWith(x.raw)
        const good = more ? null : lex.fix(x.w)
        if (good) { fixes.push([x.raw, good]); i++; fresh = false; continue }
        if (more && !neg) add('WANT', x.raw + '…', capitalize(x.raw) + '…', [{ prefix: x.raw }])
        else if (!(typing && x.last && x.raw.length < 3)) add('UNKNOWN', (neg ? 'sans ' : '') + x.raw, '« ' + (neg ? 'sans ' : '') + x.raw + ' »')
        i++; fresh = false; conn = null; lastWant = null; continue
      }
      size = 1; phrase = x.words
    }
    const tool = items?.find(t => t.type === 'TOOL'), group = items?.find(t => t.type === 'GROUP'), kind = items?.find(t => t.type === 'KIND')
    const name = x.raw.includes('_') && !lex.phrases.has(phrase.join(' ')) ? lex.accented(x.raw) : lex.label(phrase)
    if (neg) {
      // « sans lait entier » : le lait tout court ; « sans lait de coco » : seulement lui
      const hidden = allergy ? null : hiddenAllergy(phrase)
      if (allergy || hidden) {
        for (const a of (allergy ? allergy.key : hidden).split('+')) add('ALLERGY', a, 'Sans ' + allergenName(a))
        lastType = 'ALLERGY'
      } else if (tool) { add('NOTOOL', tool.key, 'Sans ' + TOOLS[tool.key].label); lastType = 'TOOL' }
      else if (group) { add('NOGROUP', group.key, 'Sans ' + GROUPS[group.key].label.toLocaleLowerCase('fr')); lastType = 'OTHER' }
      else if (NO_EFFECT.has(phrase[0]) && size === 1) { ignored('sans ' + x.raw); lastType = 'OTHER' }
      else { add('EXCLUDE', phrase.join(' '), 'Sans ' + name); lastType = 'OTHER' }
      lastWant = null
    } else if (tool) { add('TOOL', tool.key, capitalize(TOOLS[tool.key].label)); lastWant = null }
    else if (kind && (kind.key === 'Dessert' || kind.key === 'Plat' || !afterWith && !PARTITIVE(x.pre))) { add('KIND', kind.key, kind.key); lastWant = null }
    else if (allergy?.abstract) { add('UNKNOWN', x.raw, '« ' + x.raw + ' »'); lastWant = null }
    else {
      const part = group ? { group: group.key } : { word: phrase.join(' ') }
      const label = group ? GROUPS[group.key].label : name
      if (conn === 'ou' && lastWant && out.includes(lastWant)) {
        lastWant.words.push(part); lastWant.key += '|' + (part.group || part.word); lastWant.id = 'WANT:' + lastWant.key
        lastWant.label += ' ou ' + label.toLocaleLowerCase('fr')
      } else {
        add('WANT', part.group || part.word, capitalize(label), [part]); lastWant = out.find(c => c.id === 'WANT:' + (part.group || part.word)) || null
      }
    }
    i += size; fresh = false; conn = null
  }
  if (ill && !out.some(c => ['ALLERGY', 'EXCLUDE', 'NOGROUP'].includes(c.type) || c.key.startsWith('sans '))) add('UNKNOWN', 'sans allergie', '« allergie »')
  return { criteria: out, fixes }
}

const allergenName = a => (a === 'MILK' ? 'lait' : ALLERGENS[a][0].toLocaleLowerCase('fr'))
/** « lait entier », « noix de Grenoble » : un ingrédient qui contient l'allergène du mot demandé. */
function hiddenAllergy(phrase) {
  if (phrase.length < 2) return null
  const found = dietFind(phrase.join(' '))
  if (!phrase.some(w => ITEMS.get(w)?.some(t => t.type === 'ALLERGY'))) return null
  return Object.keys(ALLERGENS).filter(a => found.has(a)).join('+') || null
}

const SOFT = new Set(['WANT', 'UNKNOWN', 'IGNORED', 'CUISINE', 'TOOL'])
const NAMES = new Set(['Soupe', 'Sauce', 'Pain', 'Entrée', 'Boisson'])
/** La phrase demande plus qu'un nom : sinon la recherche par nom suffit et ne change pas. */
export const asksMore = criteria => criteria.some(c => !SOFT.has(c.type) && !(c.type === 'KIND' && NAMES.has(c.key)))

// ---------------------------------------------------------------------------------------------- ce qu'on sait d'une recette

const HEAT = /\b(cui(?:re|t|te|ts|tes|sez|sson|sent)|bouill\w*|ebullition|mijot\w*|fri(?:re|t|te|ts|tes)|four|enfourn\w*|poel\w*|chauff\w*|rechauff\w*|prechauff\w*|grill\w*|roti\w*|dorer|revenir|sauter|saisir|braise\w*|vapeur|fondre|fondu\w*|feu|brul\w*|toast\w*|torrefi\w*|fremir|fremiss\w*|micro ondes?|casserole)\b/
const BAKE = /\b(four|fours|enfourn\w*|prechauff\w*|thermostat|th ?\d)\b/
const NOT_BAKE = /\b(petits? fours?|fours? (?:a )?micro ?ondes?|sans four)\b/g
const DEGREES = /\b(?:1[3-9]0|2[0-5]0|3[0-9]0|4[0-5]0) ?(?:c|f|degre|degres)\b/
const FRYING = /\b(fri(?:re|ture|teuse|ts?|tes?)|huile|sirop|caramel|thermometre)\b/
const BAKED_TITLE = /\b(gateaux?|tartes?|tartelettes?|biscuits?|cookies?|pains?|brioches?|pizzas?|quiches?|cakes?|muffins?|gratins?|clafoutis|souffles?|sables?|macarons?|meringues?|madeleines?|focaccias?|torta|crostata|lasagnes?|rotis?|cheesecakes?)\b/
const HOT_SERVE = /\b(serv\w* (?:\w+ ){0,4}?(?:bien |tres |tout )?(?:chaude?s?|brulante?s?|aussitot|immediatement|tout de suite|fumante?s?|tiedes?)|(?:chaude?s?|aussitot|immediatement) (?:\w+ ){0,2}?serv\w*|deguste\w* (?:\w+ ){0,3}?chaude?s?)\b/
const COLD_SERVE = /\b(serv\w* (?:\w+ ){0,5}?(?:bien |tres )?(?:froide?s?|frais|fraiches?|glacee?s?|frappee?s?|temperature ambiante)|(?:froide?s?|glacee?s?|refroidi\w*) (?:\w+ ){0,3}?serv\w*|sorbetiere|glacons?|refroidir avant de servir)\b/
const CHILL = /\b(refrigerat\w*|refriger\w*|frigo|congelateur|congel\w*|refroidir completement)\b/
const COLD_TITLE = /\b(glaces?|sorbets?|gaspachos?|gazpachos?|froide?s?|carpaccio|tartares?|ceviche|cebiche|granitas?|smoothies?|milk ?shakes?|frappes?|semifreddo|glacee?s?|parfaits?|tiramisus?|cheesecakes?)\b/
const LONG_WAIT = /\b(toute la nuit|une nuit|la nuit|la veille|le lendemain|plusieurs heures|quelques heures|plusieurs jours|\d+ jours?|une semaine|\d+ semaines?|un mois|\d+ mois)\b/
const HOURS = { 'une heure': 60, 'une demi heure': 30, 'demi heure': 30, 'deux heures': 120, 'trois heures': 180, 'quatre heures': 240, 'un quart d heure': 15 }
const HOUR_WORDS = /\b(une demi heure|demi heure|une heure|deux heures|trois heures|quatre heures|un quart d heure)\b/g
const KEEPS = /\b(conserv\w*|se gard\w*|garde\w* jusqu)\b/

/** Traits d'une recette tirés de ses étapes, calculés une seule fois et seulement si on en a besoin. */
export function traits(ix) {
  if (ix._traits) return ix._traits
  const r = ix.recipe, title = ix.titleNorm + ' ' + ix.altNorm
  const steps = r.steps.filter(s => !s.header)
  const norms = steps.map(s => Text.norm(s.text))
  const text = norms.join(' ')
  const clean = text.replace(NOT_BAKE, ' ')
  const heat = HEAT.test(text)
  // Four : cité ; sinon « peut-être » dès qu'une température ou un gâteau cuit laisse un doute
  const oven = BAKE.test(clean) || /\bau four\b/.test(title) ? 1
    : heat && ((DEGREES.test(clean) && !FRYING.test(clean)) || BAKED_TITLE.test(title) || /\bcuire au (?:gril|grill)\b/.test(clean) || r.kinds.includes('Pain')) ? 0 : -1
  const hotServe = HOT_SERVE.test(text), iced = COLD_TITLE.test(title), coldServe = COLD_SERVE.test(text), chilled = CHILL.test(norms.slice(-2).join(' '))
  const dish = r.kinds.some(k => k === 'Plat' || k === 'Soupe' || k === 'Accompagnement')
  const hot = hotServe ? 1 : !heat || iced || coldServe ? -1 : dish ? (chilled ? 0 : 1) : chilled ? -1 : 0
  const isCold = iced ? 1 : hotServe ? -1 : coldServe || !heat ? 1 : dish ? (chilled ? 0 : -1) : chilled ? 1 : 0
  // Durée : celle de la recette, sinon les durées citées (repos compris)
  let cited = 0, any = false
  steps.forEach((s, i) => {
    if (KEEPS.test(norms[i])) return
    let sec = Math.max(0, ...Quantities.durations(s.text))
    for (const m of norms[i].matchAll(HOUR_WORDS)) sec = Math.max(sec, HOURS[m[1]] * 60)
    if (LONG_WAIT.test(norms[i])) sec = Math.max(sec, 8 * 3600)
    if (sec > 0) { any = true; cited += sec }
  })
  cited = Math.floor(cited / 60)
  return (ix._traits = { text, title, heat, oven, hot, cold: isCold, known: r.minutes ?? null, cited, any, estimate: cited + 3 * steps.length + 5 })
}

const inTitle = (ix, q) => q.foundIn(ix.titleWords) || (ix.altNorm !== '' && q.foundIn(ix.altWords))
const inLines = (ix, q) => ix.lineWords.some(w => q.foundIn(w))

const rawIn = (ix, re) => re != null && (re.test(ix.titleNorm) || re.test(ix.altNorm))
const inGroup = (ix, key) => { const g = GROUPS[key]; return groupInTitle(ix, key) || g.queries.some(q => inLines(ix, q)) || (g.raw != null && ingredientsOf(ix.recipe).some(l => g.raw.test(Text.norm(l.text)))) }
const groupInTitle = (ix, key) => GROUPS[key].queries.some(q => inTitle(ix, q)) || rawIn(ix, GROUPS[key].raw)

/** 1 : la recette convient ; -1 : non ; 0 : elle ne le dit pas ([notes] reçoit alors, ou pour une estimation, ce qu'il faut savoir). */
function test(c, ix, facts, notes, light) {
  const r = ix.recipe
  const f = () => facts(r)
  switch (c.type) {
    case 'IGNORED': case 'UNKNOWN': return 1
    case 'TIME': {
      const t = traits(ix), max = Number(c.key)
      if (t.known != null) { if (t.known > max) return -1; notes.push(t.known + ' min'); return 1 }
      if (t.cited > max) return -1
      if (!t.any) { notes.push('durée non indiquée'); return 0 }
      if (t.estimate > max) return -1
      notes.push('environ ' + t.estimate + ' min d\'après les étapes'); return 1
    }
    case 'HOT': { const h = traits(ix).hot; if (h === 0) notes.push('chaud ou froid : pas précisé'); return h }
    case 'COLD': { const h = traits(ix).cold; if (h === 0) notes.push('chaud ou froid : pas précisé'); return h }
    case 'NOCOOK': return traits(ix).heat ? -1 : 1
    case 'VEGETARIAN': return f().veg ? 1 : -1
    case 'VEGAN': return f().vegan ? 1 : -1
    case 'LIGHT': case 'KCAL': {
      const x = f(), max = c.type === 'KCAL' ? Number(c.key) : light
      if (!x.reliable || x.kcal == null) { notes.push('calories inconnues'); return 0 }
      if (x.kcal > max) return -1
      notes.push('≈ ' + Math.round(x.kcal) + ' kcal par part'); return 1
    }
    case 'PROTEIN': {
      const x = f()
      if (!x.reliable || x.p == null) { notes.push('protéines inconnues'); return 0 }
      if (x.p < 20) return -1
      notes.push('≈ ' + Math.round(x.p) + ' g de protéines par part'); return 1
    }
    case 'SIMPLE': return ingredientsOf(r).length <= 8 ? 1 : -1
    case 'MAXING': return ingredientsOf(r).length <= Number(c.key) ? 1 : -1
    case 'SWEET': return r.kinds.includes('Dessert') ? 1 : -1
    case 'SALTY': return r.kinds.includes('Dessert') || r.kinds.includes('Boisson') ? -1 : 1
    case 'CUISINE': { const w = CUISINE_WORDS(c.key); return r.origins.includes(c.key) || ix.titleWords.some(x => w.has(x)) || ix.altWords.some(x => w.has(x)) ? 1 : -1 }
    case 'TOOL': return (c.key === 'OVEN' ? traits(ix).oven === 1 : TOOLS[c.key].re.test(traits(ix).text) || TOOLS[c.key].re.test(traits(ix).title)) ? 1 : -1
    case 'NOTOOL':
      if (c.key === 'OVEN') { const o = traits(ix).oven; if (o === 0) notes.push('four : pas précisé'); return -o }
      return TOOLS[c.key].re.test(traits(ix).text) || TOOLS[c.key].re.test(traits(ix).title) ? -1 : 1
    case 'ALLERGY': return hasAllergen(c.key, ix, f()) ? -1 : 1
    case 'EXCLUDE': { const q = c._q ||= new Query(c.key); return inTitle(ix, q) || inLines(ix, q) || q.foundIn(stepWords(ix)) ? -1 : 1 }
    case 'NOGROUP': return inGroup(ix, c.key) ? -1 : 1
    case 'WANT': return c.words.some(p => p.prefix
      ? [ix.titleWords, ix.altWords, ...ix.lineWords].some(l => l.some(w => w.startsWith(p.prefix)))
      : p.group ? inGroup(ix, p.group) : inTitle(ix, p._q ||= new Query(p.word)) || inLines(ix, p._q)) ? 1 : -1
  }
  return 1
}

const stepWords = ix => (ix._sw ||= Text.words(traits(ix).text))
/** Mots des étapes qui trompent : la pâte (sans farine aussi), le moule à gâteau, la coque et la coquille (d'œuf, de noix). */
const STEP_NOISE = new Set(['pate', 'moule', 'coque', 'coquille'])
/** Dans le doute, l'allergène est présent : ingrédients et titre (comme partout), nom traduit, et même s'il n'est cité que dans les étapes. */
export function hasAllergen(a, ix, f) {
  if (f.allergens.includes(a)) return true
  if (ix.altNorm && dietTitle(ix.recipe.altTitle).has(a)) return true
  return (ix._sd ||= dietFind(stepWords(ix).filter(w => !STEP_NOISE.has(w)).join(' '))).has(a)
}

/**
 * Recherche « Par nom » : les recettes dont le nom contient tous les mots (comme avant, dans le même ordre), puis, si la phrase
 * demande plus qu'un nom, celles qui conviennent et celles où il manque une information (jamais données pour sûres).
 * [removed] : puces retirées. Rend { criteria, named, sure, unsure, notes }.
 */
/** Ce qu'il faut dire avant la liste : allergènes sans garantie, exclusions qu'on n'a pas comprises. */
export function phraseWarnings(criteria) {
  const out = [], lost = criteria.filter(c => c.type === 'UNKNOWN' && c.key.startsWith('sans '))
  if (lost.length) out.push(lost.map(c => c.label).join(', ') + ' : pas compris. Les recettes peuvent en contenir.')
  if (criteria.some(c => c.type === 'ALLERGY')) out.push("Allergènes repérés dans le texte des recettes : ce n'est pas une garantie. Vérifie la recette et les étiquettes.")
  return out
}

export function searchPhrase(index, text, lex, facts, removed = []) {
  const named = RecipeSearch.byName(index, text)
  const none = { phrase: false, criteria: [], named, sure: [], unsure: [], notes: {} }
  if (!text.trim()) return none
  const all = parsePhrase(text, lex)
  const words = Text.norm(text).split(' ')
  if (named.length && (words.length < 2 || !asksMore(all))) return none
  if (all.every(c => c.type === 'UNKNOWN' || c.type === 'IGNORED')) return none
  const criteria = all.filter(c => !removed.includes(c.id))
  const active = criteria.filter(c => c.type !== 'UNKNOWN' && c.type !== 'IGNORED')
  const notes = {}
  const kinds = active.filter(c => c.type === 'KIND').map(c => c.key)
  const small = kinds.length > 0 && !kinds.includes('Plat')
  const wants = active.filter(c => c.type === 'WANT')
  // Les refus rapides d'abord ; ce qui demande de lire les étapes à la fin
  const cost = c => (['CUISINE', 'SWEET', 'SALTY', 'SIMPLE', 'MAXING'].includes(c.type) ? 0 : ['VEGETARIAN', 'VEGAN', 'LIGHT', 'KCAL', 'PROTEIN'].includes(c.type) ? 1 : c.type === 'WANT' ? 2 : c.type === 'NOGROUP' ? 3 : 4)
  const order = active.filter(c => c.type !== 'KIND').map((c, i) => [c, i]).sort((a, b) => cost(a[0]) - cost(b[0]) || a[1] - b[1]).map(x => x[0])
  const check = ix => {
    const kindOk = !kinds.length || kinds.some(k => ix.recipe.kinds.includes(k)) || kinds.some(k => ix.titleWords.includes(Text.singular(Text.norm(k))))
    if (!kindOk) return null
    const said = new Map(); let doubt = false
    for (const c of order) {
      const n = []; const v = test(c, ix, facts, n, small ? 250 : 400)
      if (v < 0) return null
      if (v === 0) doubt = true
      if (n.length) said.set(c.id, n[0])
    }
    return { doubt, said: [...new Set(order.length ? active.map(c => said.get(c.id)).filter(Boolean) : [])] }
  }
  const have = new Set(named.map(r => r.id))
  if (named.length) for (const ix of index) if (have.has(ix.recipe.id)) {
    // Nom trouvé mais allergène à éviter : on le garde (c'est ce qui est écrit), en le disant
    const bad = active.filter(c => c.type === 'ALLERGY' && hasAllergen(c.key, ix, facts(ix.recipe))).map(c => allergenName(c.key))
    if (bad.length) notes[ix.recipe.id] = 'Attention, contient peut-être : ' + bad.join(', ')
  }
  const sure = [], unsure = []
  if (active.length) for (const ix of index) {
    if (have.has(ix.recipe.id)) continue
    const v = check(ix)
    if (!v) continue
    if (v.said.length) notes[ix.recipe.id] = v.said.join(' · ')
    ;(v.doubt ? unsure : sure).push(ix)
  }
  const meal = ix => (kinds.length || ix.recipe.kinds.some(k => k === 'Plat' || k === 'Soupe' || k === 'Entrée' || k === 'Dessert') ? 0 : 1)
  const hits = ix => -wants.filter(c => c.words.some(p => (p.prefix ? ix.titleWords.some(w => w.startsWith(p.prefix)) : p.group ? groupInTitle(ix, p.group) : inTitle(ix, p._q ||= new Query(p.word))))).length
  const rank = l => l.map(ix => ({ r: ix.recipe, n: ingredientsOf(ix.recipe).length, k: [hits(ix), meal(ix), ix.recipe.image && !ix.recipe.similar ? 0 : 1] }))
    .sort(by(x => x.k[0], x => x.k[1], x => x.k[2], x => (x.n < 4 ? 100 : x.n), x => x.r.id)).map(x => x.r)
  return { phrase: true, reduced: criteria.length < all.length, criteria, named, sure: rank(sure), unsure: rank(unsure), notes }
}

// ---------------------------------------------------------------------------------------------- un repas en une phrase

/** Mots d'un aliment tel qu'on le dit ; « sans » compte (« coca sans sucre » n'est pas « coca sucré »). */
const mealWords = s => Text.norm(s).split(' ').filter(w => w && (w === 'sans' || !SMALL.has(w))).map(w => (w === 'sans' ? w : Text.singular(w)))
const EATEN = new Map()
for (const l of EATEN_SOURCE.split('\n')) {
  const [names, food, sizes] = l.split(' | ')
  const units = {}
  let piece = null
  sizes.split(';').map(x => x.trim()).filter(Boolean).forEach((x, i) => {
    const m = /^([\d.]+) (.+)$/.exec(x)
    if (m) { if (i === 0) piece = { grams: Number(m[1]), label: m[2] } } else { const [u, g] = x.split(' '); units[u] = Number(g) }
  })
  for (const n of list(names)) EATEN.set(mealWords(n).join(' '), { food, piece, units })
}
const MEAL_UNITS = /^(tasses?|mugs?|bols?|verres?|assiettes?|parts?|portions?|pots?|morceaux?|bouts?|tranches?|canettes?|bouteilles?|pintes?|coupes?|barquettes?|carres?|tablettes?|barres?|pailles?|sachets?|poignees?|grappes?|quarts?|boules?|cornets?|gourdes?|filets?|noix|noisettes?|plaquettes?|rondelles?|paves?|boites?|paquets?)\b/
const OF_UNIT = /^ ?(?:a (?:cafe|the|vin)(?= d))?(?: ?(?:de la |de l'|de |d'|des |du ))?/
/** Précisions qui ne changent pas l'aliment. */
const HARMLESS = new Set(['chaud', 'chaude', 'froid', 'froide', 'nature', 'maison', 'frai', 'frais', 'fraiche', 'petit', 'petite', 'grand', 'grande', 'gro', 'gros', 'grosse', 'bon', 'bonne', 'bio', 'cuit', 'cuite', 'tiede', 'mur', 'mure', 'moyen', 'moyenne', 'beau', 'belle', 'autre', 'eau', 'vapeur', 'roti', 'rotie', 'grille', 'grillee', 'entier', 'entiere'])
const MEAL_LEAD = /^(?:(?:alors|donc|bon|bonjour|ce|cet|cette|au|a|pour|le|la(?! moitie)|mon|matin|midi|soir|aujourd'hui|gouter|petit[ -]dejeuner|petit[ -]dej|dejeuner|diner|souper|repas|j'ai|j ai|je|on|a|ai|viens de|me suis|suis|mange|manger|pris|prendre|bu|boire|avale|grignote|aussi|encore|juste|seulement|puis|ensuite|enfin|environ|fait|c'etait|il y avait|avec|et)(?![a-z0-9'])[ :]*)+/
const ACCENTS = { poignee: 'poignée', carre: 'carré', pave: 'pavé', boite: 'boîte' }
/** « 2 tranches », « 3 pommes de terre ». */
const counted = (n, unit) => {
  const one = ACCENTS[unit] || unit
  return Quantities.format(n) + ' ' + (n < 2 ? one : one.split(' de ').map((x, i) => (i ? x : x.split(' ').map(y => (/[sxz]$/.test(y) ? y : /eau$/.test(y) ? y + 'x' : y + 's')).join(' '))).join(' de '))
}
const MEAL_NOT = /^(?:pas |sans |aucune? |rien\b|ni |je n'ai pas |j'ai pas |on n'a pas |sauf )|\bn'ai (?:pas|rien)\b|\bj'ai (?:pas|rien)\b/
const SPLIT_MEAL = / (?:et(?! demi| quart)|avec|puis|ainsi que|suivie? d[eu']s?|accompagnee?s? d[eu']s?|dans|plus|mais(?= (?:une? |des |du |de la |quand meme |aussi |juste |\d))) | (?:(?<=tartine )|(?<=tartines ))(?:de |d'|au |a la |a l'|a )(?!pain)|[;+\n&]|,(?!\d)|\.(?!\d)/

/** Une phrase décrit-elle plusieurs aliments, ou une quantité ? (sinon : la recherche habituelle) */
export function looksLikeMeal(text) {
  const t = ' ' + Weights.plain(text) + ' '
  const parts = t.split(SPLIT_MEAL).filter(p => /[a-z]{2}/.test(p))
  return parts.length > 1 || (parts.length === 1 && /^ *(?:j'ai |\d|[½¼¾]|(?:une?|deux|trois|quatre|cinq|six|demi|quelques) )/.test(parts[0]) && Text.words(parts[0]).length > 0 && t.trim().length > 4) ||
    /[a-z] ?[(:]? ?\d+(?:[.,]\d+)? ?(?:kg|g|gr|grammes?|l|cl|ml|dl)\)? *$|[a-z] ?x ?\d+ *$/.test(t)
}

/**
 * Découpe un repas en aliments. Chaque ligne : { text (ce qui est écrit), food (aliment Ciqual ou null), grams (ou null), portion, note, state }.
 * state : 'ok' ; 'quantity' (aliment reconnu, quantité à donner) ; 'unknown' (à choisir) ; 'not' (écrit comme non mangé).
 * Rien n'est deviné : sans correspondance de tous les mots, l'aliment est à choisir.
 */
export function parseMeal(text, foods) {
  const soft = Weights.soft(' ' + text.replace(/["«»“”]/g, ' ') + ' ').replace(/(\d+) ?x (?=\p{L})/gu, '$1 ')
  const plain = Weights.plain(soft)
  // Mêmes positions dans le texte avec accents (affiché) et sans (lu)
  const same = soft.length === plain.length
  const out = []
  let at = 0
  const push = (a, b) => {
    const raw = plain.slice(a, b), shown = (same ? soft.slice(a, b) : raw).trim().replaceAll('oeuf', 'œuf')
    if (/[a-z0-9]/.test(raw)) out.push(...mealLines(raw.trim(), shown, foods))
  }
  for (const m of (' ' + plain + ' ').matchAll(new RegExp(SPLIT_MEAL.source, 'g'))) { push(at, Math.max(at, m.index - 1)); at = m.index + m[0].length - 1 }
  push(at, plain.length)
  return out
}

/** Une ligne, ou deux quand deux aliments se suivent sans rien entre eux (« steak frites »). */
function mealLines(raw, shown, foods) {
  const l = mealLine(raw, shown, foods)
  if (l == null) return []
  const two = l.state === 'unknown' ? /^(.*?)([a-z]+) ([a-z]+)$/.exec(raw) : null
  if (two && EATEN.has(mealWords(two[2]).join(' ')) && EATEN.has(mealWords(two[3]).join(' ')) && mealWords(two[2]).length && mealWords(two[3]).length) {
    const at = raw.length - two[3].length
    const a = mealLine(raw.slice(0, at - 1), shown.length === raw.length ? shown.slice(0, at - 1) : raw.slice(0, at - 1), foods)
    const b = mealLine(raw.slice(at), shown.length === raw.length ? shown.slice(at) : raw.slice(at), foods)
    if (a?.food && b?.food) return [a, b]
  }
  return [l]
}

function mealLine(raw, shown, foods) {
  const line = (food, grams, portion, note, state) => ({ text: shown, food, grams, portion, note, state })
  if (MEAL_NOT.test(raw)) return line(null, null, null, 'non compté', 'not')
  const lead = MEAL_LEAD.exec(raw)
  let t = lead ? raw.slice(lead[0].length) : raw
  if (!/[a-z]/.test(t)) return /[a-z0-9]/.test(t) || !lead ? line(null, null, null, 'pas compris', 'unknown') : null
  const times = / ?x ?(\d+)$/.exec(t)
  if (times) t = times[1] + ' ' + t.slice(0, times.index)
  // « lait entier 250 ml », « riz : 150 g »
  const after = /^([a-z][^\d]*?) ?[(:]? ?(\d+(?:[.,]\d+)? ?(?:kg|g|gr|grammes?|l|cl|ml|dl))\)?$/.exec(t)
  if (after) t = after[2] + ' de ' + after[1]
  if (t !== raw && shown.endsWith(t)) shown = t
  else if (lead && shown.length === raw.length) shown = shown.slice(lead[0].length)

  // Quantité, puis ce qu'elle désigne
  const r = Weights.read(t)
  const count = quantityOf(t)
  let rest = count.rest, unit = null
  const u = MEAL_UNITS.exec(rest)
  if (u) {
    const name = rest.slice(u[0].length).replace(OF_UNIT, '').trim()
    if (name && EATEN.get(mealWords(rest).join(' ')) == null) { unit = Text.singular(u[1]); rest = name }
  }
  const measured = r.counted && r.grams != null && !unit
  // « 200 g de riz » : le nom vient de la lecture du poids ; « 2 œufs » : du mot qui suit le nombre
  let name = measured && weighed(t) ? r.name : rest
  let hit = matchFood(name, foods)
  if (!hit && unit) { const again = matchFood(count.rest, foods); if (again) { hit = again; unit = null; name = count.rest } }
  if (!hit) return line(null, null, null, 'aliment à choisir', 'unknown')
  const { food, entry, note } = hit
  const size = count.size
  let grams = null, portion = null
  if (weighed(t) && r.grams != null) { grams = r.volume ? r.grams * RecipeNutrition.density(food) : r.grams }
  else if (unit) {
    if (entry?.units[unit] != null) { grams = count.n * size * entry.units[unit]; portion = counted(count.n, unit) }
    else if (r.grams != null && !(unit === 'verre' && r.grams > 0 && !r.volume)) { grams = r.volume ? r.grams * RecipeNutrition.density(food) : r.grams; portion = counted(count.n, unit) }
  } else if (count.given) {
    if (entry?.piece) { grams = count.n * size * entry.piece.grams; portion = counted(count.n, entry.piece.label) }
    else if (!entry) { const p = onePiece(rest); if (p != null) { grams = count.n * size * p; portion = counted(count.n, 'pièce') } }
  }
  if (grams != null && (grams <= 0 || grams > 3000)) { grams = null; portion = null }
  if (grams != null) grams = grams < 10 ? Math.round(grams * 10) / 10 : Math.round(grams)
  return line(food, grams, portion, note, grams == null ? 'quantity' : 'ok')
}

/** « 200 g de », « 20 cl de », « 2 cuillères à soupe de » : une vraie mesure. */
const MEASURED = /^(?:[~≈]? ?(?:environ )?)?(?:(?:\d+(?:[.,]\d+)?(?: ?\/ ?\d+)?|[½¼¾⅓⅔]|une?|deux|trois|quatre|cinq|demi) ?)(?:petite?s? |grande?s? |grosse?s? |bonnes? )?(?:kg|kilos?|g|gr|grs|grammes?|mg|l|litres?|dl|cl|ml|centilitres?|millilitres?|cuill\w*|c\.? ?a ?[sc]|cas|cac|livres?|pincees?)\b/
const weighed = t => MEASURED.test(t)
const plainLine = text => { const t = Weights.plain(Weights.soft(text.replace(/["«»“”]/g, ' '))).trim(); const l = MEAL_LEAD.exec(t); return l ? t.slice(l[0].length) : t }
/** Le nom seul, sans quantité, pour chercher un aliment à la main (« une part de tarte au citron » → « tarte au citron »). */
export function mealSearchText(text) {
  const t = plainLine(text)
  if (weighed(t)) return Weights.read(t).name.trim()
  const rest = quantityOf(t.replace(/ ?x ?\d+$/, '')).rest
  const u = MEAL_UNITS.exec(rest)
  return u ? rest.slice(u[0].length).replace(OF_UNIT, '').trim() || rest : rest
}
/** Le poids écrit dans la phrase (« 200 g »), pour l'aliment choisi à la main ; null si aucun. */
export function writtenGrams(text, food) {
  const t = plainLine(text)
  if (!weighed(t)) return null
  const r = Weights.read(t)
  const g = r.grams == null ? null : r.volume ? r.grams * RecipeNutrition.density(food) : r.grams
  return g > 0 && g <= 3000 ? g : null
}
const QTY_WORDS = { 'un demi': 0.5, 'une demi': 0.5, 'une demie': 0.5, demi: 0.5, demie: 0.5, 'la moitie': 0.5, 'une moitie': 0.5, moitie: 0.5, 'un quart': 0.25, 'trois quarts': 0.75, 'une dizaine': 10, 'une douzaine': 12, 'une vingtaine': 20, une: 1, un: 1, deux: 2, trois: 3, quatre: 4, cinq: 5, six: 6, sept: 7, huit: 8, neuf: 9, dix: 10, douze: 12, quinze: 15, vingt: 20 }
const QTY_START = new RegExp('^(?:(\\d+ ?[½¼¾⅓⅔]|\\d+ \\d/\\d(?!\\d)|\\d+(?:[.,]\\d+)?(?: ?/ ?\\d+)?|[½¼¾⅓⅔])|(' + Object.keys(QTY_WORDS).sort((a, b) => b.length - a.length).join('|') + ')(?![a-z]))[ -]?')
/** Nombre de pièces : { n, given (un nombre est écrit), size (petit, grand), rest }. */
function quantityOf(t) {
  const m = QTY_START.exec(t)
  let n = 1, given = false, rest = t
  if (m) {
    const v = m[1] ? Quantities.parse(m[1]) : QTY_WORDS[m[2]]
    if (v != null && v > 0) { n = v; given = true; rest = t.slice(m[0].length) }
  }
  // « la moitié d'une pizza », « un quart de la quiche »
  rest = rest.replace(/^(?:quelques |de la |de l'|d'une? |d'|de |des |du |la |le |les |l')+/, '')
  let size = 1
  const s = /^(petite?s?|minis?|grande?s?|gros|grosses?|bons?|bonnes?|beaux?|belles?) (?!pois|suisse|dej|beurre|pain|four)/.exec(rest)
  if (s) { size = /^(petit|mini)/.test(s[1]) ? 0.7 : /^(grand|gros)/.test(s[1]) ? 1.35 : 1; rest = rest.slice(s[0].length) }
  const half = /^([a-z' ]+?) et demie?\b/.exec(rest)
  if (half) { n += 0.5; rest = half[1] + rest.slice(half[0].length) }
  return { n, given, size, rest: rest.trim() }
}

/** Poids d'une pièce quand le nom commence par elle (« 2 figues »), jamais un mot du milieu (« jus d'orange »). */
function onePiece(name) {
  const w = Text.words(name)
  if (NOT_PIECE.test(w.join(' '))) return null
  for (const k of [2, 1]) if (w.length >= k) {
    const r = Weights.read('1 ' + w.slice(0, k).join(' '))
    if (r.grams != null && !r.volume && !MEAL_UNITS.test(w[0]) && (w.length === k || k === 1 && w.slice(1).every(x => HARMLESS.has(x)))) return r.grams
  }
  return null
}

const NOT_PIECE = /\b(jus|compote|farine|puree|poudre|huile|confiture|chip|sirop|nectar|soupe|salade|tarte|gateau|glace|sorbet|sauce)\b/
const NOT_EATEN = /\b(infantile|nourrisson|bebe|1er age|2e age|croissance|poudre|a reconstituer|deshydrate\w*|seche?s?|sec|a cuire|surgele\w* crue?s?|moulue?|feuille)\b/
const LIGHTER = /\b(allegee?s?|reduite?s?|light)\b/
const RAW = /\b(crue?s?)\b/
/** Aliment dont le nom contient tous les mots, et commence par le premier ; cuit et prêt à manger de préférence. null : rien de sûr. */
function matchFood(name, foods) {
  const w = mealWords(name).filter(x => x !== 'environ')
  if (!w.length) return null
  const get = food => foods.byName.get(food)
  const exact = EATEN.get(w.join(' '))
  if (exact) return { food: get(exact.food), entry: exact, note: null }
  const cut = w.indexOf('sans')
  if (cut > 0) {
    // « yaourt sans sucre » : seulement si l'aliment le dit ; sinon l'aliment simple, et la précision est signalée
    const q = w.slice(cut + 1).join(' ')
    const all = byWords(w.filter(x => x !== 'sans'), foods).filter(f => !Text.norm(f.name).includes('sans precision sur la teneur') && Text.norm(f.name).split(' ').map(x => (x === 'sans' ? x : Text.singular(x))).join(' ').includes('sans ' + q))
    if (all.length) return pick(all, w)
    const base = matchFood(w.slice(0, cut).join(' '), foods)
    return base && { ...base, note: '« sans ' + q + ' » n\'est pas pris en compte' }
  }
  // « pâtes » et « pâte » ont le même singulier : des pâtes ne sont jamais une pâte à tarte
  const all = byWords(w, foods).filter(f => !/^pates\b/.test(name) || /^pates\b/.test(Text.norm(f.name)))
  const found = all.length ? pick(all, w) : null
  if (found) return found
  const plain = w.filter(x => !HARMLESS.has(x))
  if (plain.length && plain.length < w.length) return matchFood(plain.join(' '), foods)
  const fixed = w.map(x => (EATEN_WORDS.has(x) || foods.byWord.has(x) ? x : nearFood(x, foods)))
  if (fixed.every(Boolean) && fixed.join(' ') !== w.join(' ')) { const m = matchFood(fixed.join(' '), foods); if (m) return { ...m, note: 'lu « ' + fixed.join(' ') + ' »' } }
  return null
}
const EATEN_WORDS = new Set([...EATEN.keys()].flatMap(k => k.split(' ')))
const byWords = (w, foods) => foods.foods.filter(f => f.words.length && f.group !== 'aliments infantiles' && (f.words[0] === w[0] || f.words[0].startsWith(w[0]) && ['s', 'x', 'e', 'es'].includes(f.words[0].slice(w[0].length))) &&
  w.every(x => f.words.some(y => y === x || (y.startsWith(x) && ['s', 'x', 'e', 'es'].includes(y.slice(x.length))))))
const best = (all, w) => {
  const said = new Set(w)
  return all.slice().sort(by(f => { const n = Text.norm(f.name); return NOT_EATEN.test(n) && !w.some(x => NOT_EATEN.test(x)) ? 1 : 0 },
    f => (!w.some(x => RAW.test(x)) && rawButCooked(f) ? 1 : 0),
    f => (!w.some(x => LIGHTER.test(x) || x === 'sans') && LIGHTER.test(Text.norm(f.name)) ? 1 : 0),
    f => f.words.filter(x => !said.has(x)).length - (f.name.includes('aliment moyen') ? 3 : 0), f => f.name.length, f => f.code))[0]
}
/** Le meilleur, sauf s'il est cru, sec ou à cuire alors qu'on ne l'a pas dit (« pâtes au beurre » n'est pas une pâte brisée crue). */
const pick = (all, w) => {
  const f = best(all, w), n = Text.norm(f.name)
  if (!w.some(x => RAW.test(x) || NOT_EATEN.test(x)) && (NOT_EATEN.test(n) || rawButCooked(f))) return null
  return { food: f, entry: null, note: null }
}
/** Cru, alors que ça se mange cuit : tout sauf les fruits et les légumes de salade. */
const COOKED_VEG = /\b(patates?|pommes? de terre|haricots?|lentilles?|pois|feves?|manioc|igname|aubergines?|poireaux?|courges?|potirons?|navets?|taro)\b/
const rawButCooked = f => { const n = Text.norm(f.name); return RAW.test(n) && (!f.group.startsWith('fruits') || COOKED_VEG.test(n)) }
function nearFood(x, foods) {
  if (x.length < 5) return null
  const max = x.length >= 8 ? 2 : 1
  let win = null, score = 99
  const look = y => { if (y[0] !== x[0] || Math.abs(y.length - x.length) > max || y.length < 4) return; const d = distance(x, y, max); if (d < score && d <= max) { score = d; win = y } }
  for (const y of EATEN_WORDS) look(y)
  for (const y of foods.byWord.keys()) look(y)
  return win
}
