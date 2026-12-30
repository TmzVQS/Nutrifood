/*
 * « Ajouter une recette », la partie sans écran : une quantité, une unité et un nom deviennent « 200 g de farine » (et
 * l'inverse, pour modifier), un minuteur choisi s'écrit dans l'étape « … (10 min) », là où le mode cuisine le retrouve.
 * Jumeau de data/RecipeForm.kt : à garder identiques (mêmes cas dans RecipeFormTest et verif-site.mjs).
 */
import { Quantities, Text } from './core.js'

/** Unités proposées : code, nom sur le bouton, écrit au singulier, écrit au pluriel. */
export const UNITS = [
  ['', "à l'unité", '', ''], ['g', 'grammes', 'g', 'g'], ['kg', 'kilos', 'kg', 'kg'], ['ml', 'ml', 'ml', 'ml'], ['cl', 'cl', 'cl', 'cl'], ['l', 'litres', 'litre', 'litres'],
  ['cs', 'cuillères à soupe', 'cuillère à soupe', 'cuillères à soupe'], ['cc', 'cuillères à café', 'cuillère à café', 'cuillères à café'],
  ['verre', 'verres', 'verre', 'verres'], ['pincee', 'pincées', 'pincée', 'pincées'],
]
const FINE = { g: 1, ml: 1, cl: 1 }
/** « de » ou « d' » : le h de haricot ne s'élide pas. */
const HARD_H = /^(haricot|hareng|homard|houmous|hachis|hach|harissa|halloumi|halva|hollandaise|hot)/
const ARTICLE = /^(?:de la |de l['’]\s?|du |des |de |d['’]\s?)/i
const OTHER_UNIT = /^(?:g|gr|grammes?|kg|kilos?|ml|cl|dl|l|litres?|cuill\S*|c\.|cas|cac|verres?|pinc[ée]es?)(?:\s|\.|$)/i

const upper = s => s.charAt(0).toUpperCase() + s.slice(1)
const lower = s => (/^\p{Lu}[\p{Ll}\s'’]/u.test(s) ? s.charAt(0).toLowerCase() + s.slice(1) : s)
const of = n => { const w = Text.norm(n); return /^[aeiou]/.test(w) || (w.startsWith('h') && !HARD_H.test(w)) ? "d'" + n : 'de ' + n }

export const RecipeForm = {
  /** « 200 », « g », « Farine » → « 200 g de farine ». Sans quantité : le nom seul, ou la phrase déjà complète. */
  ingredient(qty, unit, name) {
    const raw = name.trim().replace(/\s+/g, ' ')
    if (!raw) return ''
    const bare = raw.replace(ARTICLE, '') || raw
    const q = qty.trim().replace(/\s+/g, ' ')
    const v = Quantities.parse(q)
    if (!(v > 0)) return upper(bare)
    const u = UNITS.find(x => x[0] === unit) || UNITS[0]
    const n = lower(bare)
    return u[0] ? `${q} ${v >= 2 ? u[3] : u[2]} ${of(n)}` : `${q} ${n}`
  },

  /** L'inverse, pour modifier une ligne ; une ligne écrite autrement reste entière dans le nom. */
  readIngredient(line) {
    const free = { qty: '', unit: '', name: line }
    const m = /^(\d+ \d\/\d|\d+\/\d+|\d+(?:[.,]\d+)?|[½¼¾⅓⅔])\s(.+)$/.exec(line)
    if (!m) return free
    let out = null
    for (const u of UNITS.slice(1)) for (const w of [u[3], u[2]]) {
      if (out || !m[2].startsWith(w + ' d')) continue
      out = { qty: m[1], unit: u[0], name: m[2].slice(w.length + 1).replace(/^(?:de |d')/, '') }
    }
    if (!out && !OTHER_UNIT.test(m[2])) out = { qty: m[1], unit: '', name: m[2] }
    return out && RecipeForm.ingredient(out.qty, out.unit, out.name) === line ? out : free
  },

  /** Boutons − et + de la quantité : 10 g par 10 g puis 50, une cuillère à la fois. Vide en dessous du minimum. */
  bump(qty, unit, dir) {
    const v = Quantities.parse(qty.trim()) ?? 0
    let n
    if (unit === 'cl') n = v + 5 * dir
    else if (FINE[unit]) { const at = dir > 0 ? v : v - 1; n = v + (at < 50 ? 10 : at < 500 ? 50 : 100) * dir }
    else if (dir > 0) n = v < 1 ? (v < 0.5 && v > 0 ? 0.5 : 1) : v + 1
    else n = v > 1 ? Math.max(v - 1, 0.5) : v > 0.5 ? 0.5 : 0
    return n > 0 ? Quantities.format(n) : ''
  },

  /** Étape avec son minuteur (en minutes) : « Laisser cuire (10 min). » Rien à ajouter si la phrase le dit déjà. */
  step(text, minutes) {
    const t = text.trim().replace(/\s+/g, ' ')
    if (!t || !(minutes > 0) || Quantities.durations(t).includes(minutes * 60)) return t
    const dot = /[^.]\.$/.test(t)
    return `${dot ? t.slice(0, -1) : t} (${Quantities.formatDuration(minutes * 60)})${dot ? '.' : ''}`
  },

  /** L'inverse : la phrase, et le minuteur ajouté à la fin (0 s'il n'y en a pas). */
  readStep(line) {
    const m = /^(.*\S) \((?:(\d+) h(?: (\d\d))?|(\d+) min)\)(\.?)$/.exec(line)
    if (!m) return { text: line, minutes: 0 }
    const out = { text: m[1] + m[5], minutes: m[4] ? Number(m[4]) : Number(m[2]) * 60 + Number(m[3] || 0) }
    return RecipeForm.step(out.text, out.minutes) === line ? out : { text: line, minutes: 0 }
  },

  /** Boutons − et + du minuteur. */
  bumpMinutes(m, dir) {
    const at = dir > 0 ? m : m - 1
    return Math.min(24 * 60, Math.max(1, m + (at < 10 ? 1 : at < 60 ? 5 : 15) * dir))
  },

  /** Texte collé : une ligne par ingrédient ou par étape, sans les numéros ni les puces ; « # Pâte » reste un titre. */
  pasted(text) {
    return text.split('\n').map(l => l.trim()).filter(Boolean)
      .map(l => (l.startsWith('#') ? { text: l.replace(/^[#\s]+/, ''), header: true } : { text: l.replace(/^(?:[-•*·]\s*|\d+[.)]\s+)/, ''), header: false }))
      .filter(l => l.text)
  },
}
