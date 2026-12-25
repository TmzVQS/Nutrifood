/**
 * Vérifications du site sur les vraies données (pendant des tests de l'appli, AuditTest.kt) : objectifs, bilans,
 * aliments conseillés, lecture des quantités. Lancé par build-data.mjs ; sort en erreur au premier écart.
 *   node web/tools/verif-site.mjs
 */
import { readFileSync } from 'node:fs'
import { gunzipSync } from 'node:zlib'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const web = join(dirname(fileURLToPath(import.meta.url)), '..')
const core = await import(join(web, 'js/core.js'))
const { Targets, Stats, Advice, Weights, Dietary } = core
const foods = core.parseCiqual(gunzipSync(readFileSync(join(web, 'data/ciqual.tsv.gz'))).toString('utf8'))
let failed = 0
const check = (ok, what) => { if (!ok) { failed++; console.log('  ÉCHEC :', what) } }

// Objectifs recalculés à la main (Mifflin-St Jeor) — comme AuditTest.targetsMatchHandCalculation
const t = (sex, age, h, w, act, goal) => Targets.compute({ sex, age, h, w, act, goal })
const a = t('FEMALE', 30, 165, 60, 'LIGHT', 'LOSE')
check(a.kcal === 1320 && a.proteins === 108 && a.fat === 44 && a.carbs === 122, `femme 30 ans perdre : ${JSON.stringify(a)}`)
check(t('FEMALE', 70, 150, 45, 'SEDENTARY', 'LOSE').kcal === 1050, 'petite dépense : objectif au-dessus de la dépense')
check(t('MALE', 40, 180, 150, 'LIGHT', 'LOSE').proteins === 146, '150 kg : protéines au poids de référence')
check(t('FEMALE', 55, 160, 62, 'SEDENTARY', 'LOSE').kcal === 1200, 'plancher 1 200 kcal')
check(t('MALE', 14, 165, 70, 'LIGHT', 'LOSE').kcal === t('MALE', 14, 165, 70, 'LIGHT', 'MAINTAIN').kcal, 'pas de régime avant 18 ans')

// Bilan : moyennes sur les jours notés, jours futurs ignorés, pas de « NaN g » de fruits et légumes
const goals = { kcal: 2000, proteins: 100, carbs: 250, fat: 70 }
const E = (day, meal, name, kcal, p, grams, fv) => ({ day, meal, name, grams, values: { kcal, p }, fv })
const all = [E('2026-12-14', 0, 'Pain', 300, 10, 100), E('2026-12-14', 1, 'Poulet', 700, 60, 200), E('2026-12-14', 2, 'Pomme', 100, 1, 150, 1),
  E('2026-12-15', 1, 'Pâtes', 1900, 95, 300), E('2026-12-16', 0, 'Banane (×2)', 200, 2, 0, 1), E('2026-12-16', 1, 'Carotte', 2100, 100, undefined, 1),
  E('2026-12-20', 1, 'Plus tard', 999, 9, 100)]
const s = Stats.compute(all, '2026-12-14', '2026-12-20', 'WEEK', goals, '2026-12-18', e => ({ fruitVeg: !!e.fv }))
check(s.days === 5 && s.loggedDays === 3 && Math.round(s.avg.kcal) === 1767 && s.daysOnTarget === 1 && s.proteinDays === 2, `bilan : ${JSON.stringify(s.avg)}`)
check(s.fruitVegPerDay === 50, `fruits et légumes : ${s.fruitVegPerDay}`)

// Aliments conseillés : vrais pour chaque régime et allergie — comme AuditTest.adviceFoodsAreTrue
const meat = /lingue|galantine|cheval|yakitori|rosette|chili con carne|cassoulet|palette|jambon|poulet|boeuf|bœuf|poisson|thon/i
for (const diet of ['ALL', 'VEGETARIAN', 'VEGAN']) for (const all of [[], ...core.ALLERGEN_IDS.map(x => [x])]) for (const goal of ['LOSE', 'MAINTAIN', 'MUSCLE']) {
  const list = Advice.foods(foods, { diet, all, goal })
  check(list.length >= 10, `${diet} ${all} ${goal} : liste trop courte`)
  for (const f of list) {
    check(!f.group.includes('boissons') && !/\bs[eè]c(he)?s?\b|feuille|moulu|farine/i.test(f.name), `${goal} : « ${f.name} »`)
    if (diet !== 'ALL') check(!meat.test(f.name) || /végétal|soja|seitan/i.test(f.name), `${diet} : « ${f.name} »`)
    if (diet === 'VEGAN') check(f.group !== 'produits laitiers et assimilés' && !/^oeuf/i.test(f.name), `${diet} : « ${f.name} »`)
    if (all.length) check(!Advice.foodAllergens(f).has(all[0]), `${all[0]} : « ${f.name} »`)
  }
}
check(Advice.foodAllergens(foods.find(f => f.name.startsWith('Fruits à coques'))).has('NUTS'), 'fruits à coque')

// Quantités après le nom — comme AuditTest.quantitiesAfterTheName
for (const [line, g] of [['Farine de blé (type 55) : 600 g', 600], ['Purée de tomate (tomate naturelle écrasée, sans pépins) 90 g', 90],
  ['1 bavette de bœuf de 1 kg', 1000], ['1 petit caneton de 1,4 kg', 1400], ['1 rouleau de mozzarella, env. 300 g', 300]]) {
  check(Weights.read(line).grams === g, `« ${line} » : ${Weights.read(line).grams}`)
}
check(Dietary.allergensIn(['Fruits à coques et cacahuète']).has('NUTS'), 'mot « fruits à coque »')

// Recherche par phrase et repas en une phrase : exactement ce que comprend l'appli (phrases-ref.json, écrit par PhraseParityTest)
{
  const { createHash } = await import('node:crypto')
  const phrase = await import(join(web, 'js/phrase.js'))
  const recipes = JSON.parse(gunzipSync(readFileSync(join(web, 'data/recipes.json.gz'))).toString('utf8')).map(core.decodeRecipe)
  const values = JSON.parse(gunzipSync(readFileSync(join(web, '../app/src/main/assets/valeurs.dat'))).toString('utf8'))
  const facts = r => { const v = values[r.id]; return { kcal: v[0], p: v[1], reliable: !!v[4], allergens: v[5] ? v[5].split(',') : [], veg: !!v[6], vegan: !!v[7] } }
  const index = recipes.map(r => new core.Indexed(r)), lex = new phrase.Lexicon(recipes), ciqual = new core.CiqualIndex(foods)
  const ref = JSON.parse(readFileSync(join(web, 'tools/phrases-ref.json'), 'utf8'))
  const n = Object.keys(ref.recettes).length + Object.keys(ref.repas).length
  for (const [q, wanted] of Object.entries(ref.recettes)) {
    const r = phrase.searchPhrase(index, q, lex, facts)
    const order = [...r.named.map(x => 'n' + x.id), ...r.sure.map(x => 's' + x.id + (r.notes[x.id] || '')), ...r.unsure.map(x => 'u' + x.id + (r.notes[x.id] || ''))].join('\n')
    const got = [phrase.parsePhrase(q, lex).map(c => c.id + '=' + c.label).join(' | '), r.named.length, r.sure.length, r.unsure.length, createHash('sha256').update(order).digest('hex').slice(0, 16)]
    check(JSON.stringify(got) === JSON.stringify(wanted), `phrase « ${q} » : ${JSON.stringify(got)} au lieu de ${JSON.stringify(wanted)}`)
  }
  for (const [q, wanted] of Object.entries(ref.repas)) {
    const got = [phrase.looksLikeMeal(q), phrase.parseMeal(q, ciqual).map(l => [l.state, l.text, l.food?.name ?? '-', l.grams == null ? '-' : core.Quantities.format(l.grams), l.portion ?? '-', l.note ?? '-'].join('~')).join(' | ')]
    check(JSON.stringify(got) === JSON.stringify(wanted), `repas « ${q} » : ${JSON.stringify(got)} au lieu de ${JSON.stringify(wanted)}`)
  }
  console.log(`Phrases : ${n} comparées à l'appli`)

  // « œuf » s'écrit presque toujours « oeuf », et souvent avec une faute : même résultat partout, comme OeTest.kt
  for (const [good, others] of [['oeuf', ['œuf', 'ŒUF', 'OEUF', 'euf', 'ouef', 'eouf', 'oef', 'œeuf']], ['oeufs', ['œufs', 'eufs', 'ouefs', 'oufs']], ['boeuf', ['bœuf', 'BOEUF', 'beuf', 'bouef', 'beouf']]]) for (const w of others) {
    const same = (what, f) => check(JSON.stringify(f(w)) === JSON.stringify(f(good)), `« ${w} » : ${what}`)
    same('recettes', x => core.RecipeSearch.byName(index, x).map(r => r.id))
    same('ingrédients', x => core.RecipeSearch.byIngredients(index, [x]).map(h => h.recipe.id))
    same('placard', x => core.RecipeSearch.onlyWith(index, [x, 'farine', 'sucre'], 1).map(h => h.recipe.id))
    same('aliments', x => core.Ciqual.search(foods, x).map(f => f.code))
    same('allergènes', x => [...Dietary.allergensIn([`3 ${x}`])])
    same('repas', x => phrase.parseMeal(`2 ${x} et un café`, ciqual).map(l => [l.food?.code, l.grams]))
    same('phrase', x => phrase.searchPhrase(index, `dessert sans ${x} rapide`, lex, facts).sure.map(r => r.id))
  }
  for (const w of ['neuf', 'neufs', 'ouf', 'pouf', 'veuf', 'chef']) check(!core.Text.norm(w).includes('oeuf'), `« ${w} » n'est pas un œuf`)
}

console.log(failed ? `Vérifications du site : ${failed} échec(s)` : 'Vérifications du site : tout est juste')
if (failed) process.exitCode = 1
