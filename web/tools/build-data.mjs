#!/usr/bin/env node
/*
 * Prépare les données du site à partir de celles de l'appli (une seule source) :
 *   - js/aliases.gen.js      : la table des correspondances ingrédient → aliment Ciqual (lue dans Aliases.kt)
 *   - js/weights.gen.js      : unités, poids à la pièce, tailles de portion (lus dans Weights.kt)
 *   - js/cuisines.gen.js     : cuisines du monde, pays et couleurs (lus dans Cuisines.kt)
 *   - icons/drapeaux.svg     : les drapeaux de l'appli (assets/drapeaux.txt), un symbole par pays
 *   - js/dietwords.gen.js    : les mots des allergènes et régimes (lus dans DietWords.kt)
 *   - data/recipes.json.gz   : les recettes (copie de recipes.dat)
 *   - data/recipes-alias.json, data/ciqual.tsv.gz
 *   - data/facts.json.gz     : valeurs par portion, allergènes et régimes de chaque recette (calculés ici une fois)
 *   - sw.js                  : numéro de version du cache mis à jour
 * Usage : node web/tools/build-data.mjs [référence.tsv]
 * Avec un fichier de référence (id, kcal, p, g, l, fiable, parts, connus, allergènes, végé, végétalien) produit par
 * l'appli Kotlin, compare les deux calculs recette par recette.
 */
import { readFileSync, writeFileSync, copyFileSync, readdirSync, statSync } from 'node:fs'
import { gunzipSync, gzipSync } from 'node:zlib'
import { createHash } from 'node:crypto'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const web = join(dirname(fileURLToPath(import.meta.url)), '..')
const app = join(web, '..', 'app', 'src', 'main')

// 1. Table des correspondances, copiée telle quelle depuis le code Kotlin
const kt = readFileSync(join(app, 'java/app/nutrifood/data/Aliases.kt'), 'utf8')
const m = /private val SOURCE = """([\s\S]*?)"""/.exec(kt)
if (!m) throw new Error('SOURCE introuvable dans Aliases.kt')
const rules = m[1].split('\n').map(l => l.trim()).filter(Boolean).join('\n')
writeFileSync(join(web, 'js/aliases.gen.js'), '// Généré par tools/build-data.mjs depuis app/…/data/Aliases.kt : ne pas modifier à la main.\nexport const ALIAS_SOURCE = ' + JSON.stringify(rules) + '\nexport const ALIAS_CUTS = ' + JSON.stringify(/CUTS = "([^"]*)"/.exec(kt)[1]) + '\n')

const dw = /private val SOURCE = """([\s\S]*?)"""/.exec(readFileSync(join(app, 'java/app/nutrifood/data/DietWords.kt'), 'utf8'))
if (!dw) throw new Error('SOURCE introuvable dans DietWords.kt')
writeFileSync(join(web, 'js/dietwords.gen.js'), '// Généré par tools/build-data.mjs depuis app/…/data/DietWords.kt : ne pas modifier à la main.\nexport const DIET_SOURCE = ' + JSON.stringify(dw[1].trim()) + '\n')

// Unités, poids à la pièce et tailles de portion
const wt = readFileSync(join(app, 'java/app/nutrifood/data/Weights.kt'), 'utf8')
const table = n => { const t = new RegExp(`val ${n} = """([\\s\\S]*?)"""`).exec(wt); if (!t) throw new Error(n + ' introuvable dans Weights.kt'); return t[1].trim() }
const tables = ['UNIT', 'PIECE', 'DISH'].map(n => `export const ${n}_SOURCE = ${JSON.stringify(table({ UNIT: 'UNITS', PIECE: 'PIECES', DISH: 'DISHES' }[n]))}`).join('\n')
writeFileSync(join(web, 'js/weights.gen.js'), '// Généré par tools/build-data.mjs depuis app/…/data/Weights.kt : ne pas modifier à la main.\n' + tables + '\n')

// Mots pour comprendre une phrase (recherche de recettes, repas dicté en une ligne)
const pw = readFileSync(join(app, 'java/app/nutrifood/data/PhraseWords.kt'), 'utf8')
const phrase = n => { const t = new RegExp(`const val ${n} = """([\\s\\S]*?)"""`).exec(pw); if (!t) throw new Error(n + ' introuvable dans PhraseWords.kt'); return t[1].trim() }
writeFileSync(join(web, 'js/phrase.gen.js'), '// Généré par tools/build-data.mjs depuis app/…/data/PhraseWords.kt : ne pas modifier à la main.\n' +
  `export const PHRASE_SOURCE = ${JSON.stringify(phrase('SOURCE'))}\nexport const EATEN_SOURCE = ${JSON.stringify(phrase('EATEN'))}\n`)

// Cuisines du monde et leurs drapeaux
const cu = /const val SOURCE = """([\s\S]*?)"""/.exec(readFileSync(join(app, 'java/app/nutrifood/data/Cuisines.kt'), 'utf8'))
if (!cu) throw new Error('SOURCE introuvable dans Cuisines.kt')
writeFileSync(join(web, 'js/cuisines.gen.js'), '// Généré par tools/build-data.mjs depuis app/…/data/Cuisines.kt : ne pas modifier à la main.\nexport const CUISINE_SOURCE = ' + JSON.stringify(cu[1].trim()) + '\n')
const flags = readFileSync(join(app, 'assets/drapeaux.txt'), 'utf8').trim().split('\n').map(l => l.split('\t'))
const noFlag = cu[1].trim().split('\n').map(l => l.split('|')[1]).filter(iso => iso && !flags.some(f => f[0] === iso))
if (noFlag.length) throw new Error('Drapeaux absents (tools/drapeaux/convertir.py) : ' + noFlag)
writeFileSync(join(web, 'icons/drapeaux.svg'), '<svg xmlns="http://www.w3.org/2000/svg"><!-- Twemoji, CC BY 4.0. Généré par tools/build-data.mjs -->\n' + flags.map(([iso, ...shapes]) =>
  `<symbol id="${iso}" viewBox="0 5 36 26">${shapes.map(s => { const i = s.indexOf(' '); const odd = s[0] === '*'; return `<path fill="#${s.slice(odd ? 1 : 0, i)}"${odd ? ' fill-rule="evenodd"' : ''} d="${s.slice(i + 1)}"/>` }).join('')}</symbol>`).join('\n') + '\n</svg>\n')

const core = await import(join(web, 'js/core.js'))

// 2. Données copiées
copyFileSync(join(app, 'assets/recipes.dat'), join(web, 'data/recipes.json.gz'))
copyFileSync(join(app, 'assets/recipes-alias.json'), join(web, 'data/recipes-alias.json'))
copyFileSync(join(app, 'assets/ciqual.dat'), join(web, 'data/ciqual.tsv.gz'))

// 3. Valeurs de chaque recette
const foods = core.parseCiqual(gunzipSync(readFileSync(join(app, 'assets/ciqual.dat'))).toString('utf8'))
const missingNames = [...core.Aliases.names()].filter(n => !foods.some(f => f.name === n))
if (missingNames.length) console.warn('Noms de la table absents de Ciqual :', missingNames)
const index = new core.CiqualIndex(foods)
const recipes = JSON.parse(gunzipSync(readFileSync(join(app, 'assets/recipes.dat'))).toString('utf8')).map(core.decodeRecipe)
const t0 = Date.now()
const facts = {}
const r1 = v => (v == null ? null : Math.round(v * 10) / 10)
const full = new Map()
for (const r of recipes) {
  const f = core.recipeFacts(r, index)
  const e = core.RecipeNutrition.estimate(r, index)
  full.set(r.id, { f, e })
  facts[r.id] = [r1(f.kcal), r1(f.p), r1(f.g), r1(f.l), f.reliable ? 1 : 0, f.allergens.join(','), f.veg ? 1 : 0, f.vegan ? 1 : 0]
}
console.log(`${recipes.length} recettes calculées en ${Date.now() - t0} ms, ${Object.values(facts).filter(f => f[4]).length} fiables`)
const version = createHash('sha256').update(readFileSync(join(app, 'assets/recipes.dat'))).update(readFileSync(join(web, 'js/core.js'))).update(kt).update(wt).update(dw[1]).digest('hex').slice(0, 12)
writeFileSync(join(web, 'data/facts.json.gz'), gzipSync(JSON.stringify({ v: version, r: facts }), { level: 9 }))

// 4. Cache hors connexion : liste des fichiers du site, et version = empreinte de leur contenu
const sw = join(web, 'sw.js')
const files = []
const walk = d => { for (const n of readdirSync(join(web, d)).sort()) { const rel = d ? `${d}/${n}` : n; if (statSync(join(web, rel)).isDirectory()) { if (!['tools', 'node_modules'].includes(n)) walk(rel) } else if (!/^(sw\.js|_headers|README.*|LISEZMOI.*|.*\.txt|\..*)$/.test(n) && !rel.startsWith('icons/icon.svg')) files.push(rel) } }
walk('')
const all = createHash('sha256')
for (const f of files) all.update(f).update(readFileSync(join(web, f)))
const shell = all.digest('hex').slice(0, 12)
writeFileSync(sw, readFileSync(sw, 'utf8').replace(/const VERSION = '[^']*'/, `const VERSION = '${shell}'`).replace(/const FILES = \[[^\]]*\]/, `const FILES = ${JSON.stringify(['./', ...files.filter(f => f !== 'index.html')])}`))
console.log(`Cache hors connexion : ${files.length} fichiers, version ${shell}`)

// 5. Comparaison avec l'appli : mêmes valeurs, allergènes et régimes que valeurs.dat (calculées par le code Kotlin)
{
  const ref = JSON.parse(gunzipSync(readFileSync(join(app, 'assets/valeurs.dat'))).toString('utf8'))
  const list = s => (s ? s.split(',').sort().join(',') : '')
  const bad = Object.keys(facts).filter(id => {
    const a = ref[id]; const b = facts[id]
    return !a || [0, 1, 2, 3].some(i => Math.abs((a[i] ?? -1) - (b[i] ?? -1)) > 0.11) || !!a[4] !== !!b[4] || list(a[5]) !== list(b[5]) || !!a[6] !== !!b[6] || !!a[7] !== !!b[7]
  })
  console.log(`Appli et site : ${Object.keys(facts).length - bad.length} recettes identiques, ${bad.length} différentes`)
  bad.slice(0, 20).forEach(id => console.log('  ', id, JSON.stringify(ref[id]), JSON.stringify(facts[id])))
  if (bad.length) process.exitCode = 1
}

const ref = process.argv[2]
if (ref) {
  let same = 0; const diffs = []
  for (const line of readFileSync(ref, 'utf8').split('\n')) {
    if (!line) continue
    const [id, kcal, p, g, l, reliable, servings, known, all, veg, vegan] = line.split('\t')
    const x = full.get(id)
    if (!x) { diffs.push(`${id} : absente`); continue }
    const close = (a, b) => (a === '-' ? x.e.perServing[b] == null : Math.abs(Number(a) - (x.e.perServing[b] ?? NaN)) < 0.01)
    const ok = close(kcal, 'kcal') && close(p, 'p') && close(g, 'g') && close(l, 'l') && String(x.e.reliable) === reliable &&
      String(x.e.servings) === servings && String(x.e.known) === known && [...x.f.allergens].sort().join(',') === all &&
      String(x.f.veg) === veg && String(x.f.vegan) === vegan
    if (ok) same++
    else diffs.push(`${id} : appli ${kcal} kcal ×${servings} (${known} connus) ${all} ${veg}/${vegan} · site ${x.e.perServing.kcal?.toFixed(3)} ×${x.e.servings} (${x.e.known}) ${[...x.f.allergens].sort().join(',')} ${x.f.veg}/${x.f.vegan}`)
  }
  console.log(`Identiques à l'appli : ${same}, différentes : ${diffs.length}`)
  diffs.slice(0, 30).forEach(d => console.log('  ' + d))
  if (diffs.length) process.exitCode = 1
}

// Objectifs, bilans, aliments conseillés : mêmes cas que AuditTest.kt
await import('./verif-site.mjs')
