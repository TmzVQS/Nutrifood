/* Plus : profil et objectifs, conseils, sauvegarde, à propos ; et les écrans placard et semaine (ouverts depuis Recettes). */
import { html, useState, useMemo, useRef } from '../vendor/preact-htm.js'
import { Icon, IconBtn, C, Badge, MenuRow, Tag, Bar, Hint, Chip, Radio, Switch, NumberField, Dialog, ScreenTitle, TopBar, RecipeThumb, TipRow } from './kit.js'
import { ui, ideasSeed } from '../app-state.js'
import { store, Backup } from '../store.js'
import { data } from '../data.js'
import { community } from '../community.js'
import { download } from './recipes.js'
import { theme, setTheme } from '../theme.js'
import { SHORTCUTS, chosen, setShortcuts } from '../shortcuts.js'
import { Segmented } from './kit.js'
import { ReportDialog } from './stats.js'
import {
  Text, RecipeNutrition, Targets, Advice, ACTIVITY, GOAL, DIET, SEX, ALLERGENS, ALLERGEN_IDS, profileComplete, MEALS, D, N, Quantities, ingredientsOf, fr1,
} from '../core.js'

export function MoreScreen() {
  const [report, setReport] = useState(false)
  const me = community.available ? community.account : null
  return html`<div class="page">
    <${ScreenTitle} title="Plus" />
    <div class="more-grid pad">
      ${community.available && html`<div><div class="section-label">Mon compte</div>
        <div class="card" style="padding:4px">
          <${MenuRow} n="person" color=${C.primary} title=${me ? 'Mon compte · ' + me.pseudo : 'Se connecter ou créer un compte'}
            subtitle=${me ? 'Pseudo, mot de passe, mes données sur le serveur' : "Facultatif : pour partager des recettes et retrouver mes données ailleurs"} onClick=${() => ui.push({ name: 'account' })} />
        </div></div>`}
      <div><div class="section-label">Ma santé</div>
        <div class="card" style="padding:4px">
          <${MenuRow} n="flag" color=${C.teal} title="Mes objectifs" subtitle="Poids, taille, objectif, allergies, régime" onClick=${() => ui.push({ name: 'profile' })} />
          <${MenuRow} n="bulb" color=${C.secondary} title="Conseils pour mon objectif" subtitle="Ce qui manque, idées de repas, aliments à privilégier" onClick=${() => ui.push({ name: 'advice' })} />
          <${MenuRow} n="chart" color=${C.proteins} title="Statistiques" subtitle="Ce que j'ai mangé par jour, semaine, mois, année" onClick=${() => ui.push({ name: 'stats' })} />
          <${MenuRow} n="print" color=${C.berry} title="Relevé pour un nutritionniste" subtitle="Ce que j'ai mangé, à imprimer ou en PDF" onClick=${() => setReport(true)} />
        </div></div>
      <div><div class="section-label">Aide et réglages</div>
        <div class="card" style="padding:4px">
          <${MenuRow} n="help" color=${C.secondary} title="Aide et questions" subtitle="Comment ça marche, mes données, qui voit quoi, tout effacer" onClick=${() => ui.push({ name: 'help' })} />
          <${MenuRow} n="download" color=${C.teal} title="Sauvegarde" subtitle="Garder une copie de mes données dans un fichier, ou la remettre" onClick=${() => ui.push({ name: 'backup' })} />
          <${MenuRow} n="info" color=${C.variant} title="À propos" subtitle="Installer sur l'écran d'accueil, d'où viennent les données, licences" onClick=${() => ui.push({ name: 'about' })} />
        </div></div>
    </div>
    ${report && html`<${ReportDialog} onClose=${() => setReport(false)} />`}
  </div>`
}

const FAQ = [
 [
  "Comment chercher une recette avec une phrase ?",
  "Dans Recettes › Par nom, écris ce que tu veux : « un truc chaud et rapide sans four », « dessert sans oeufs en moins de 20 min », « végétarien avec des lentilles ». Nutrifood comprend la durée, le four et quelques ustensiles, chaud ou froid, le régime, le genre de plat, la cuisine, les ingrédients voulus ou refusés, léger ou protéiné. Ce qu'il a compris s'affiche en étiquettes : touche-en une pour la retirer. « À vérifier » regroupe les recettes qui ne précisent pas tout (durée ou four, par exemple). Un simple nom de plat marche comme avant."
 ],
 [
  "« Sans gluten », « sans lait »… : est-ce sûr ?",
  "Non, ce n'est pas une garantie. Nutrifood cherche les allergènes dans le titre, les ingrédients et les étapes, et écarte la recette dans le doute. Mais une recette peut oublier de citer un ingrédient, et un produit tout prêt peut en contenir : en cas d'allergie, vérifie toujours la recette et les étiquettes."
 ],
 [
  "Puis-je noter tout un repas en une phrase ?",
  "Oui. Dans le Journal, touche le + du repas et écris par exemple « 2 oeufs, une tranche de pain et un café », puis touche « Noter ces 3 aliments d'un coup ». Tu vérifies chaque ligne : changer la quantité, changer d'aliment ou retirer. Les poids viennent de portions courantes. Ce qui n'est pas reconnu, ou sans quantité, est montré et n'est pas compté tant que tu ne l'as pas complété. Rien n'est noté avant ta validation."
 ],
 [
  "Le menu de la semaine composé pour moi, les vitamines, l'eau, les widgets, le ticket de caisse ?",
  "Ces fonctions sont pour l'instant dans l'appli Android seulement (Recettes › Ma semaine › « Composer le menu », Vitamines et minéraux, Eau dans le Journal, création des repas habituels, widgets sur l'écran d'accueil, ticket de caisse en photo pour remplir le placard). Si tu utilises l'appli et le site avec le même compte, le site garde ton eau quand il se synchronise, et tes repas habituels sont proposés quand tu ajoutes un aliment. Sur le site, tu peux prévoir tes repas toi-même dans Recettes › Ma semaine."
 ],
 [
  "Faut-il créer un compte ?",
  "Non. Tout marche sans compte. Le compte sert seulement à partager des recettes, noter, commenter, proposer des corrections, et (si tu le veux) retrouver tes données sur un autre appareil."
 ],
 [
  "Où sont gardées mes données ?",
  "Dans ce navigateur, sur cet appareil. Si tu effaces les données du navigateur ou changes d'appareil, elles disparaissent : pense à la Sauvegarde (un fichier), ou à un compte avec l'envoi de tes données."
 ],
 [
  "Sans compte, est-ce que quelque chose part sur Internet ?",
  "Rien de personnel. Pour fonctionner, Nutrifood demande seulement : la fiche d'un produit à Open Food Facts (le code-barres scanné), les photos des recettes à Wikimedia, la liste des corrections de recettes à notre serveur, et les magasins proches à OpenStreetMap (la ville ou la position que tu indiques)."
 ],
 [
  "Avec un compte, que garde le serveur ?",
  "Ton adresse e-mail (jamais affichée), ton pseudo, l'historique de tes connexions (date, appareil, adresse IP, gardé 12 mois pour la sécurité), et ce que tu publies : recettes, commentaires, notes, propositions. Ton journal, ton placard, ton poids, tes courses… ne sont envoyés que si tu actives l'envoi de tes données dans Mon compte."
 ],
 [
  "Qui voit quoi ?",
  "Tout le monde voit ton pseudo et ce que tu publies. Personne ne voit ton e-mail, ni tes données personnelles. L'administrateur du site peut lire les contenus signalés et masquer ce qui ne respecte pas les règles."
 ],
 [
  "Où est le serveur ? Mes données sont-elles vendues ?",
  "Le serveur des comptes est chez Supabase, en Irlande (Union européenne). Les e-mails (validation, mot de passe oublié) partent par Brevo. Le site est hébergé par Cloudflare. Il n'y a ni publicité ni traceur, et tes données ne sont ni vendues ni partagées."
 ],
 [
  "Comment tout effacer ?",
  "Dans Mon compte, tu peux effacer du serveur les données que tu y as envoyées (elles restent sur ton appareil), ou supprimer ton compte : il part avec tes recettes, commentaires et notes. Une photo déjà acceptée pour une recette y reste. Pour effacer ce qui est sur l'appareil : efface les données du site dans les réglages du navigateur."
 ],
 [
  "J'ai oublié mon mot de passe.",
  "Sur l'écran de connexion, touche « Mot de passe oublié ? » : un lien arrive par e-mail pour en choisir un nouveau. Une fois connecté, tu peux aussi le changer sur le site, dans Mon compte."
 ],
 [
  "Les calories sont-elles exactes ?",
  "Ce sont des estimations, calculées avec la table Ciqual (ANSES) et les fiches Open Food Facts. Elles aident à se repérer, mais ne remplacent pas l'avis d'un médecin ou d'un diététicien."
 ],
 [
  "Une recette contient une erreur.",
  "Ouvre la recette et touche le bouton « Proposer une correction » (il faut un compte). La proposition est relue avant d'être appliquée pour tout le monde."
 ]
]

/** Première visite : à quoi sert Nutrifood, et par où commencer. */
export function WelcomeDialog({ onClose }) {
  const go = (tab, then) => { onClose(); ui.setTab(tab, then) }
  const rows = [
    ['book', C.primary, 'Trouver une recette', "Par son nom, ou avec ce que j'ai dans la cuisine", () => go('RECIPES')],
    ['scan', C.teal, 'Scanner un produit', "Savoir s'il est bon pour la santé, grâce à son code-barres", () => go('SCAN')],
    ['today', C.secondary, 'Noter ce que je mange', 'Les calories et les protéines sont comptées pour moi', () => go('JOURNAL')],
    ['cart', C.violet, 'Faire ma liste de courses', 'À la main, ou en un geste depuis une recette', () => go('SHOPPING')],
  ]
  return html`<${Dialog} title="Bienvenue dans Nutrifood" onClose=${onClose} actions=${html`
    <button class="btn text" onClick=${() => go('MORE', { name: 'help' })}><${Icon} n="help" size=${18} />Mode d'emploi</button><button class="btn" onClick=${onClose}>Commencer</button>`}>
    <p style="margin:0 0 12px">Gratuit, sans publicité et sans compte : ce que tu notes reste sur cet appareil. Que veux-tu faire ?</p>
    <div class="welcome">${rows.map(([n, color, t, s, f]) => html`<button onClick=${f}><${Badge} n=${n} color=${color} /><span class="grow"><div class="t">${t}</div><div class="s">${s}</div></span><${Icon} n="right" size=${20} /></button>`)}</div>
  </${Dialog}>`
}

/** Mode d'emploi en mots simples, pour quelqu'un qui découvre (ou qui utilise peu un téléphone). */
export function HelpScreen() {
  const Q = ({ n, color, title, children }) => html`<div class="card help-card"><div class="row" style="gap:12px;align-items:flex-start"><${Badge} n=${n} color=${color} />
    <div class="grow"><h3>${title}</h3>${children}</div></div></div>`
  const go = (tab, then) => html`<button class="btn tonal" style="margin-top:10px" onClick=${() => ui.setTab(tab, then)}>Y aller</button>`
  return html`<div class="page">
    <${TopBar} title="Aide et questions" onBack=${() => ui.back()} />
    <div class="pad20 help" style="max-width:720px">
      <p>Nutrifood t'aide à savoir ce que tu manges, à trouver des recettes et à faire tes courses. Tout se fait avec les boutons du bas de l'écran (sur ordinateur : la colonne de gauche).</p>
      <p class="small muted">Pas besoin de compte : tout reste sur cet appareil. Pour revenir en arrière, touche la flèche ← en haut à gauche.</p>
      <${Q} n="book" color=${C.primary} title="Recettes">
        <p>Tape le nom d'un plat dans la barre de recherche (par exemple « soupe »), puis touche une recette pour la lire. « Avec mes ingrédients » cherche ce que tu peux cuisiner avec ce que tu as. Sous la recherche : ta semaine de repas, tes recettes, ton placard et les recettes de la communauté.</p>${go('RECIPES')}</${Q}>
      <${Q} n="scan" color=${C.teal} title="Scanner">
        <p>Montre le code-barres d'un produit à la caméra pour voir s'il est bon pour la santé. Si la caméra ne marche pas, touche « Taper les chiffres du code-barres » et écris les chiffres écrits sous les barres.</p>${go('SCAN')}</${Q}>
      <${Q} n="today" color=${C.secondary} title="Journal">
        <p>Note ce que tu as mangé dans la journée : touche le bouton + du repas (petit-déjeuner, déjeuner…), cherche l'aliment, le produit ou la recette (ou scanne-le), indique la quantité. Un plat prévu dans Ma semaine se note d'un seul geste. Nutrifood fait le compte des calories pour toi.</p>${go('JOURNAL')}</${Q}>
      <${Q} n="cart" color=${C.violet} title="Courses">
        <p>Ta liste de courses. Ajoute un article, et coche-le quand il est dans ton panier. Les ingrédients d'une recette s'ajoutent d'un seul geste depuis la recette.</p>${go('SHOPPING')}</${Q}>
      <${Q} n="more" color=${C.berry} title="Plus">
        <p>Tes objectifs (poids, régime), des conseils, tes statistiques, la sauvegarde, l'aide, et ton compte si tu en veux un.</p>${go('MORE')}</${Q}>
      ${community.available && html`<${Q} n="person" color=${C.primary} title="Le compte (facultatif)">
        <p>Le bouton « Se connecter », en haut à droite, sert seulement si tu veux partager des recettes ou retrouver tes données sur un autre téléphone ou ordinateur. Il faut une adresse e-mail et un mot de passe.</p>
        <button class="btn tonal" style="margin-top:10px" onClick=${() => ui.push({ name: 'account' })}>${community.account ? 'Mon compte' : 'Se connecter ou créer un compte'}</button></${Q}>`}
      <${Q} n="download" color=${C.teal} title="Ne rien perdre">
        <p>Tes données sont gardées par ce navigateur. Si tu changes de téléphone ou effaces l'historique du navigateur, elles peuvent disparaître : fais de temps en temps une « Sauvegarde » (Plus › Sauvegarde), ou crée un compte et active l'envoi de tes données.</p></${Q}>
      <${Q} n="home" color=${C.secondary} title="Ouvrir Nutrifood comme une appli">
        <p>Sur iPhone : touche le bouton Partager de Safari, puis « Sur l'écran d'accueil ». Sur Android : menu ⋮ de Chrome, puis « Ajouter à l'écran d'accueil ». Nutrifood aura alors son icône, comme une appli.</p></${Q}>
      <h2 class="help-h2">Questions fréquentes</h2>
      <p class="small muted" style="margin-top:0">Touche une question pour lire la réponse.</p>
      <div class="card faq" style="padding:4px 0">${FAQ.map(([q, r]) => html`<details><summary>${q}</summary><p>${r}</p></details>`)}</div>
      <p><a class="btn text wrap" href="confidentialite.html" target="_blank" rel="noopener"><${Icon} n="file" size=${18} />Lire la politique de confidentialité complète</a></p>
      <p class="small muted">Pour grossir le texte : sur ordinateur, appuie sur Ctrl et + (Cmd et + sur Mac) ; sur téléphone, écarte deux doigts sur l'écran ou règle la taille du texte du téléphone.</p>
    </div>
  </div>`
}

// ---------------------------------------------------------------------------------------------- profil

const Title = ({ children }) => html`<h3 class="form-title">${children}</h3>`

export function ProfileScreen() {
  const p = store.profile; const goals = store.goals
  const update = patch => store.setProfile({ ...p, ...patch })
  const suggested = Targets.compute(p)
  const bmi = Targets.bmi(p)
  const manual = g => { store.setGoals(g); if (p.auto) update({ auto: false }) }
  const same = suggested && ['kcal', 'proteins', 'carbs', 'fat'].every(k => suggested[k] === goals[k])
  const inRange = (v, a, b) => (v != null && v >= a && v <= b ? v : null)
  return html`<div class="page">
    <${TopBar} title="Mes objectifs" onBack=${() => ui.back()} />
    <div class="pad20 form" style="max-width:720px">
      <p class="small muted" style="margin:0">Ces informations restent sur cet appareil. Elles servent à calculer tes objectifs et à adapter les conseils.</p>
      <${Title}>Objectif</${Title}>
      ${Object.entries(GOAL).map(([k, l]) => html`<${Radio} name="goal" checked=${p.goal === k} onChange=${() => update({ goal: k })}>${l}</${Radio}>`)}
      <${Title}>Moi</${Title}>
      <div class="chips wrap" style="padding:0">${Object.entries(SEX).map(([k, l]) => html`<${Chip} on=${p.sex === k} onClick=${() => update({ sex: k })}>${l}</${Chip}>`)}</div>
      <div class="row" style="gap:10px;margin-top:8px;align-items:flex-start">
        <${NumberField} label="Âge" value=${p.age} style="flex:1" onChange=${v => update({ age: inRange(v != null ? Math.trunc(v) : null, 10, 110) })} />
        <${NumberField} label="Taille (cm)" value=${p.h} style="flex:1" onChange=${v => update({ h: inRange(v != null ? Math.trunc(v) : null, 100, 250) })} />
        <${NumberField} label="Poids (kg)" decimal value=${p.w} style="flex:1" onChange=${v => update({ w: inRange(v, 25, 400) })} />
      </div>
      ${bmi != null && html`<p class="small" style="margin:6px 0 0">IMC : ${fr1(bmi)} (${bmi < 18.5 ? 'maigreur' : bmi < 25 ? 'corpulence normale' : bmi < 30 ? 'surpoids' : 'obésité'})</p>`}
      <${Title}>Activité</${Title}>
      ${Object.entries(ACTIVITY).map(([k, [l, d]]) => html`<${Radio} name="act" checked=${p.act === k} onChange=${() => update({ act: k })}><div>${l}</div><div class="xsmall muted">${d}</div></${Radio}>`)}
      <${Title}>Objectifs du jour</${Title}>
      <${Switch} checked=${p.auto} onChange=${v => update({ auto: v })} title="Calcul automatique"
        subtitle=${profileComplete(p) ? "D'après ton profil (formule de Mifflin-St Jeor)" : 'Renseigne sexe, âge, taille et poids'} />
      ${suggested && html`<div class="card high" style="margin:6px 0">
        <div class="small">Dépense estimée : ${Math.round(Targets.tdee(p))} kcal/jour</div>
        <div class="xsmall muted">${p.goal === 'LOSE' ? Targets.loseNote(p)
          : p.goal === 'MAINTAIN' ? 'Pour garder ton poids : autant que ta dépense.' : 'Pour prendre du muscle : 300 kcal de plus et 2 g de protéines par kg, avec de la musculation.'}</div>
        <div class="bold" style="margin-top:6px">${suggested.kcal} kcal · ${suggested.proteins} g de protéines · ${suggested.carbs} g de glucides · ${suggested.fat} g de lipides</div>
        ${!p.auto && !same && html`<button class="btn" style="margin-top:6px" onClick=${() => { store.setGoals(suggested); update({ auto: true }) }}>Utiliser ces objectifs</button>`}
      </div>`}
      <div class="small muted" style="margin-top:6px">À la main (désactive le calcul automatique) :</div>
      <div class="row" style="gap:8px;align-items:flex-start">
        <${NumberField} label="kcal" value=${goals.kcal} style="flex:1.2" onChange=${v => v >= 800 && v <= 6000 && manual({ ...goals, kcal: Math.trunc(v) })} />
        <${NumberField} label="Prot. g" value=${goals.proteins} style="flex:1" onChange=${v => v >= 10 && v <= 400 && manual({ ...goals, proteins: Math.trunc(v) })} />
        <${NumberField} label="Gluc. g" value=${goals.carbs} style="flex:1" onChange=${v => v >= 10 && v <= 900 && manual({ ...goals, carbs: Math.trunc(v) })} />
        <${NumberField} label="Lip. g" value=${goals.fat} style="flex:1" onChange=${v => v >= 10 && v <= 300 && manual({ ...goals, fat: Math.trunc(v) })} />
      </div>
      <p class="small muted">Sur la semaine : ${goals.kcal * 7} kcal et ${goals.proteins * 7} g de protéines. Le Journal te dit chaque jour ce qui manque.</p>
      <${Title}>Régime</${Title}>
      <div class="chips wrap" style="padding:0">${Object.entries(DIET).map(([k, l]) => html`<${Chip} on=${p.diet === k} onClick=${() => update({ diet: k })}>${l}</${Chip}>`)}</div>
      <${Title}>Allergies et intolérances</${Title}>
      <div class="chips wrap" style="padding:0">${ALLERGEN_IDS.map(a => html`<${Chip} on=${p.all.includes(a)}
        onClick=${() => update({ all: p.all.includes(a) ? p.all.filter(x => x !== a) : [...p.all, a] })}>${ALLERGENS[a][0]}</${Chip}>`)}</div>
      <${Switch} checked=${p.hide} onChange=${v => update({ hide: v })} title="Cacher les recettes qui en contiennent"
        subtitle="Sinon, elles restent visibles avec un avertissement. Les produits scannés sont toujours signalés." />
      <p class="xsmall muted">Les recettes sont analysées d'après leurs ingrédients : vérifie toujours l'étiquette des produits que tu utilises.</p>
      <p class="xsmall muted" style="padding:8px 0 24px">Ces calculs sont des repères, pas un avis médical.</p>
    </div>
  </div>`
}

// ---------------------------------------------------------------------------------------------- conseils

export function AdviceScreen() {
  const p = store.profile; const goals = store.goals
  const today = N.sum(store.entries(D.today()).map(e => e.values))
  const week = store.totalsByDay(D.add(D.today(), -7), D.add(D.today(), -1))
  const kcalLeft = goals.kcal - (today.kcal ?? 0); const protLeft = goals.proteins - (today.p ?? 0)
  const ideas = useMemo(() => Advice.recipes(data.all, data.facts, p, kcalLeft, protLeft, D.today(), ideasSeed()), [p, D.today(), Math.trunc(kcalLeft / 50), Math.trunc(protLeft / 10)])
  const foods = useMemo(() => Advice.foods(data.foods, p), [p])
  const gap = Advice.week([...week.values()], goals)
  const pct = g => Math.round(g * 100)
  const GapRow = ({ label, g, color }) => {
    const v = pct(g); const state = Math.abs(v) <= 10 ? C.primary : Math.abs(v) <= 25 ? C.carbs : C.error
    return html`<div style="padding:5px 0"><div class="row"><span class="grow" style=${`color:${color};font-weight:500`}>${label}</span>
      <span style=${`color:${state};font-weight:600`}>${Math.abs(v) <= 10 ? "dans l'objectif" : v < 0 ? `${v} %` : `+${v} %`}</span></div>
      <${Bar} progress=${(1 + g) / 1.5} color=${color} style="margin-top:4px" /></div>`
  }
  return html`<div class="page">
    <${TopBar} title="Conseils pour mon objectif" onBack=${() => ui.back()} />
    <div class="col pad advice">
      <div class="card primary-c">
        <div class="row"><${Badge} n="flag" color=${C.primary} /><div class="grow">
          <div class="bold" style="font-size:17px">Objectif : ${GOAL[p.goal].toLowerCase()}</div>
          <div class="small">${goals.kcal} kcal et ${goals.proteins} g de protéines par jour</div></div></div>
        ${!profileComplete(p) && html`<button class="btn wrap" style="margin-top:10px" onClick=${() => ui.push({ name: 'profile' })}>Compléter mon profil pour des objectifs précis</button>`}
      </div>
      <h3 class="head">Aujourd'hui</h3>
      <div class="row" style="gap:10px;align-items:stretch">
        <div class="card grow"><div style=${`font-size:26px;font-weight:700;color:${kcalLeft >= 0 ? C.primary : C.error}`}>${kcalLeft >= 0 ? Math.round(kcalLeft) : '+' + Math.round(-kcalLeft)}</div>
          <div class="small muted">${kcalLeft >= 0 ? "kcal qu'il te reste" : "kcal de plus que l'objectif"}</div><${Bar} progress=${(today.kcal ?? 0) / goals.kcal} color=${kcalLeft >= 0 ? C.primary : C.error} style="margin-top:8px" /></div>
        <div class="card grow"><div style=${`font-size:26px;font-weight:700;color:${C.proteins}`}>${protLeft > 0 ? Math.round(protLeft) + ' g' : '✓'}</div>
          <div class="small muted">${protLeft > 0 ? 'de protéines à manger' : 'protéines : objectif atteint'}</div><${Bar} progress=${(today.p ?? 0) / goals.proteins} color=${C.proteins} style="margin-top:8px" /></div>
      </div>
      <h3 class="head">Les 7 derniers jours</h3>
      <div class="card">${!gap || gap.days < 2 ? html`<span class="muted">Note tes repas au moins deux jours pour voir ce qui manque en moyenne (la journée en cours n'est pas comptée).</span>`
        : html`<div class="small muted">Moyenne sur ${gap.days} jours notés, par rapport à l'objectif</div>
          <${GapRow} label="Calories" g=${gap.kcal} color=${C.primary} /><${GapRow} label="Protéines" g=${gap.p} color=${C.proteins} />
          <${GapRow} label="Glucides" g=${gap.g} color=${C.carbs} /><${GapRow} label="Lipides" g=${gap.l} color=${C.fat} />
          <div style="margin-top:6px"><${TipRow} tip=${Advice.weekTip(gap, p)} /></div>`}</div>
      <h3 class="head">Idées de repas pour la suite de ta journée</h3>
      ${ideas.length > 0 && html`<div class="small muted">De nouvelles idées chaque jour, choisies pour toi.</div>`}
      ${!ideas.length && html`<span class="muted">Aucune recette ne correspond pour l'instant.</span>`}
      <div class="grid2">${ideas.map(([r, f]) => html`<div class="card click" style="padding:10px" onClick=${() => ui.push({ name: 'recipe', id: r.id })}>
        <div class="row"><${RecipeThumb} r=${r} size=${56} /><div class="grow"><div class="clamp2" style="font-weight:500">${r.title}</div>
          <div class="row" style="gap:6px;margin-top:4px">${f.kcal != null && html`<${Tag} text=${`≈ ${Math.round(f.kcal)} kcal`} />`}${f.p != null && html`<${Tag} text=${`${Math.round(f.p)} g protéines`} color=${C.proteins} />`}</div></div></div></div>`)}</div>
      <h3 class="head">${p.goal === 'MUSCLE' ? 'Aliments riches en protéines' : p.goal === 'LOSE' ? 'Aliments rassasiants et peu caloriques' : 'Aliments riches en fibres'}</h3>
      <div class="small muted">À mettre sur ta liste de courses (sans tes allergènes${p.diet !== 'ALL' ? ' ni ce que ton régime exclut' : ''}).</div>
      <div class="grid2">${foods.map(f => html`<div class="card" style="padding:12px"><div class="row"><div class="grow">
        <div class="clamp2" style="font-weight:500">${f.name}</div>
        <div class="row wrap" style="gap:6px;margin-top:4px">${f.per100.kcal != null && html`<${Tag} text=${`${Math.round(f.per100.kcal)} kcal`} />`}
          ${f.per100.p != null && html`<${Tag} text=${`${Math.round(f.per100.p)} g prot.`} color=${C.proteins} />`}
          ${(f.per100.f ?? 0) >= 1 && html`<${Tag} text=${`${Math.round(f.per100.f)} g fibres`} color=${C.fiber} />`}</div>
        <div class="xsmall muted" style="margin-top:2px">pour 100 g</div></div>
        <button class="btn tonal" onClick=${() => { store.addShopping([f.name.split(',')[0]], null); ui.say('Ajouté aux courses') }}><${Icon} n="cartplus" size=${18} />Courses</button></div></div>`)}</div>
      <h3 class="head">Repères</h3>
      <div class="card">${Advice.general(p).map(t => html`<div class="row" style="align-items:flex-start;padding:4px 0"><span class="primary" style="display:flex;padding-top:2px"><${Icon} n="ok" size=${18} /></span><span class="small">${t}</span></div>`)}</div>
      <p class="xsmall muted" style="padding-bottom:16px">Ces conseils sont des repères généraux, pas un avis médical.</p>
    </div>
  </div>`
}

// ---------------------------------------------------------------------------------------------- placard

export function PantryScreen() {
  const items = store.pantry()
  const [text, setText] = useState('')
  const suggestions = text.length < 2 ? [] : data.vocabulary.filter(v => Text.norm(v).startsWith(Text.norm(text))).slice(0, 6)
  const add = s => { if (s.trim()) { store.addPantry(s.trim()); setText('') } }
  return html`<div class="page">
    <${TopBar} title="Mon placard" onBack=${() => ui.back()} />
    <div class="pad" style="max-width:720px">
      <p class="muted" style="margin:0">Note ce que tu as chez toi. Dans Recettes › « Avec mes ingrédients », le bouton placard les ajoute d'un coup.</p>
      <div class="row" style="margin-top:12px"><label class="field grow"><input placeholder="Riz, oeufs, tomates…" value=${text} onInput=${e => setText(e.target.value)} onKeyDown=${e => e.key === 'Enter' && add(text)} /></label>
        <${IconBtn} n="plus" label="Ajouter" onClick=${() => add(text)} /></div>
      <div class="row wrap" style="gap:6px">${suggestions.map(s => html`<button class="btn text" onClick=${() => add(s)}>+ ${s}</button>`)}</div>
      <div class="chips wrap" style="padding:8px 0 0">${items.map(s => html`<button class="chip input" onClick=${() => store.removePantry(s)} aria-label=${'Retirer ' + s}>${s}<${Icon} n="close" size=${16} /></button>`)}</div>
      ${items.length > 0 && html`<button class="btn block" style="margin:16px 0" onClick=${() => { ui.pantrySearch = items; ui.setTab('RECIPES') }}>Que cuisiner avec mon placard ?</button>`}
    </div>
  </div>`
}

// ---------------------------------------------------------------------------------------------- semaine

export function WeekScreen() {
  const start = ui.weekStart
  const setStart = d => { ui.weekStart = d; ui.redraw() }
  const plan = store.plan(start, D.add(start, 6))
  const toShopping = () => {
    let n = 0
    for (const p of plan) { const r = data.get(p.recipe); if (r) n += store.addShopping(ingredientsOf(r).map(l => Quantities.scale(l.text, p.servings / RecipeNutrition.base(r, ui.nutrition(r)).count)), r.title) }
    ui.say(n ? `${n} ingrédient${n > 1 ? 's' : ''} ajouté${n > 1 ? 's' : ''} aux courses` : 'Déjà dans la liste de courses')
  }
  return html`<div class="page">
    <${TopBar} title="Ma semaine" onBack=${() => ui.back()} />
    <div style="max-width:720px;margin:0 auto">
      <div class="daypick"><${IconBtn} n="left" label="Semaine précédente" onClick=${() => setStart(D.add(start, -7))} />
        <span class="mid">Semaine du ${D.fmt(start, { day: 'numeric', month: 'long' })}</span>
        <${IconBtn} n="right" label="Semaine suivante" onClick=${() => setStart(D.add(start, 7))} /></div>
      ${!plan.length ? html`<${Hint}>Rien de prévu. Ouvre une recette et touche « Prévoir un jour » : elle apparaîtra ici, et tu pourras faire la liste de courses de la semaine.</${Hint}>`
        : html`<div class="pad" style="margin-top:12px"><button class="btn tonal block" onClick=${toShopping}>Ajouter tous les ingrédients aux courses</button></div>`}
      <div class="cards" style="margin-top:12px">${[0, 1, 2, 3, 4, 5, 6].map(i => {
        const d = D.add(start, i); const list = plan.filter(p => p.day === d)
        const label = D.fmt(d, { weekday: 'long', day: 'numeric', month: 'long' })
        return html`<div class=${'card week-day' + (d === D.today() ? ' today' : '')}>
          <div class="week-day-h">${label.charAt(0).toUpperCase() + label.slice(1)}${d === D.today() && html`<span class="role-tag">aujourd'hui</span>`}</div>
          ${!list.length && html`<div class="small muted" style="padding:2px 0 6px">Rien de prévu</div>`}
          ${list.map(p => { const r = data.get(p.recipe); return html`<div class="week-item" onClick=${() => r && ui.push({ name: 'recipe', id: r.id })}>
            <div class="grow" style="min-width:0"><div class="clip">${r?.title ?? 'Recette supprimée'}</div><div class="small muted">${MEALS[p.meal]} · ${p.servings} pers.</div></div>
            <${IconBtn} n="close" cls="muted" label="Retirer" onClick=${e => { e.stopPropagation(); store.deletePlan(p.id) }} /></div>` })}</div>`
      })}</div>
      <div style="height:24px"></div>
    </div>
  </div>`
}

// ---------------------------------------------------------------------------------------------- sauvegarde

export function BackupScreen() {
  const file = useRef()
  const [pending, setPending] = useState(null)
  const [error, setError] = useState(null)
  const save = async () => {
    const text = Backup.export(); const name = Backup.fileName()
    const f = new File([text], name, { type: 'application/json' })
    try {
      if (navigator.canShare?.({ files: [f] }) && /iPhone|iPad|Android/.test(navigator.userAgent)) { await navigator.share({ files: [f], title: name }); }
      else download(name, text, 'application/json')
      localStorage.setItem('nutrifood-derniere-sauvegarde', D.today()); ui.redraw()
    } catch (e) { if (e?.name !== 'AbortError') ui.say('Enregistrement impossible : ' + e.message) }
  }
  const open = async f => {
    setError(null)
    try { const o = Backup.decode(await f.text()); setPending(o) } catch (e) { setError(e.message) }
  }
  const last = localStorage.getItem('nutrifood-derniere-sauvegarde')
  const undo = localStorage.getItem('nutrifood-avant-restauration')
  return html`<div class="page">
    <${TopBar} title="Sauvegarde" onBack=${() => ui.back()} />
    <div class="col pad" style="max-width:720px">
      <p class="muted" style="margin:0">Ton journal, tes courses, ton placard, ta semaine, tes produits, ton profil et tes recettes, dans un seul fichier.
        C'est le même format que l'appli Android : tu peux passer de l'une à l'autre.</p>
      <div class="card">
        <div class="bold">Enregistrer une sauvegarde</div>
        <div class="small muted">${last ? 'Dernière : ' + D.fmt(last, { day: 'numeric', month: 'long', year: 'numeric' }) : 'Aucune sauvegarde faite depuis ce navigateur.'}</div>
        <button class="btn" style="margin-top:10px" onClick=${save}><${Icon} n="download" size=${18} />Enregistrer le fichier</button>
        <p class="xsmall muted" style="margin-bottom:0">Sur iPhone : « Enregistrer dans Fichiers » (iCloud Drive) dans le menu de partage.</p>
      </div>
      <div class="card">
        <div class="bold">Restaurer</div>
        <div class="small muted">Remplace toutes les données de ce navigateur par celles du fichier.</div>
        <button class="btn outline" style="margin-top:10px" onClick=${() => file.current.click()}><${Icon} n="file" size=${18} />Choisir un fichier</button>
        <input type="file" accept=".json,application/json" class="hidden" ref=${file} onChange=${e => { const f = e.target.files[0]; if (f) open(f); e.target.value = '' }} />
        ${error && html`<p class="err small">${error}</p>`}
        ${undo && html`<button class="btn text" style="margin-top:6px" onClick=${() => setPending({ ...JSON.parse(undo), undo: true })}>Revenir à l'état d'avant la dernière restauration</button>`}
      </div>
      <div class="card low"><div class="small">Sur iPhone, Safari peut effacer les données d'un site non utilisé depuis 7 jours. Ajoute Nutrifood à l'écran d'accueil (Partager › Sur l'écran d'accueil) pour les garder, et fais une sauvegarde de temps en temps.</div></div>
    </div>
    ${pending && html`<${Dialog} title=${pending.undo ? "Revenir à l'état d'avant ?" : 'Restaurer cette sauvegarde ?'} onClose=${() => setPending(null)} actions=${html`
      <button class="btn text" onClick=${() => setPending(null)}>Annuler</button>
      <button class="btn text" style="color:var(--error)" onClick=${async () => { const o = pending; setPending(null); await Backup.restore(o); await data.refresh(); ui.say('Sauvegarde restaurée') }}>Restaurer</button>`}>
      ${pending.date && html`<p class="small muted" style="margin-top:0">Faite le ${new Date(pending.date).toLocaleString('fr-FR', { dateStyle: 'long', timeStyle: 'short' })}</p>`}
      <p>${Backup.summary(pending)}</p><p class="small">Tout ce qui est dans ce navigateur sera remplacé.</p>
    </${Dialog}>`}
  </div>`
}

// ---------------------------------------------------------------------------------------------- à propos

export function AboutScreen() {
  const [shortcutsOpen, setShortcutsOpen] = useState(false)
  const ios = /iPhone|iPad|iPod/.test(navigator.userAgent)
  const standalone = matchMedia('(display-mode: standalone)').matches || navigator.standalone
  const sources = [
    ['Recettes : Wikilivres « Livre de cuisine » et les livres de cuisine Wikibooks anglais, espagnol, italien et allemand (traduits automatiquement), licence CC BY-SA 4.0', 'https://fr.wikibooks.org/wiki/Livre_de_cuisine'],
    ["Valeurs nutritionnelles : table Ciqual 2020 de l'ANSES (licence ouverte Etalab)", 'https://ciqual.anses.fr'],
    ['Produits : Open Food Facts (licence ODbL)', 'https://world.openfoodfacts.org'],
    ['Magasins : OpenStreetMap (ODbL)', 'https://www.openstreetmap.org/copyright'],
    ['Lecture des codes-barres : ZXing (Apache 2.0)', 'https://github.com/zxing-js/library'],
    ['Interface : Preact et htm (MIT)', 'https://preactjs.com'],
    ['Code source de Nutrifood (GPL 3.0)', 'https://github.com/TmzVQS/Nutrifood'],
  ]
  return html`<div class="page">
    <${TopBar} title="À propos et sources" onBack=${() => ui.back()} />
    <div class="pad20" style="max-width:720px">
      ${!standalone && html`<div class="card primary-c" style="margin-bottom:12px"><div class="bold">Installer Nutrifood</div>
        <div class="small">${ios ? "Dans Safari : bouton Partager, puis « Sur l'écran d'accueil ». Nutrifood s'ouvre alors comme une appli, fonctionne sans réseau, et tes données sont gardées."
          : "Dans le menu du navigateur : « Installer l'application » ou « Ajouter à l'écran d'accueil ». Sur Android, l'appli complète est aussi disponible sur GitHub."}</div></div>`}
      <h3 class="form-title">Apparence</h3>
      <${Segmented} options=${[['auto', 'Système'], ['light', 'Clair'], ['dark', 'Sombre']]} value=${theme()} onChange=${v => { setTheme(v); ui.redraw() }} />
      <h3 class="form-title">Raccourcis</h3>
      <p class="small muted" style="margin-top:0">Affichés dans la barre de gauche, sur ordinateur et tablette.</p>
      <button class="btn outline" onClick=${() => setShortcutsOpen(true)}><${Icon} n="edit" size=${18} />Choisir mes raccourcis</button>
      ${shortcutsOpen && html`<${ShortcutsDialog} onClose=${() => setShortcutsOpen(false)} />`}
      <h3 class="form-title">Confidentialité</h3>
      <p style="font-size:14px">Nutrifood ne contient ni publicité ni pistage, et ne demande aucun compte. Ton journal, tes recettes et tes listes restent dans ce navigateur.
        Internet sert seulement à lire les fiches produits (Open Food Facts), afficher les photos des recettes et trouver les magasins proches${community.available ? ', et aux recettes de la communauté si tu crées un compte' : ''}.</p>
      <h3 class="form-title">Ce que seule l'appli Android fait</h3>
      <p style="font-size:14px">Reconnaître un plat en photo, importer une recette depuis un lien, ajouter un produit à Open Food Facts depuis l'appli (ici : un lien vers leur site), Santé Connect, la sauvegarde automatique dans un dossier, l'envoi chiffré du relevé.</p>
      <h3 class="form-title">Sources</h3>
      ${sources.map(([t, u]) => html`<a class="link-row" href=${u} target="_blank" rel="noopener"><${Icon} n="link" size=${16} /><span>${t}</span></a>`)}
      <div style="height:32px"></div>
    </div>
  </div>`
}

/** Choix et ordre des raccourcis de la barre de gauche. */
export function ShortcutsDialog({ onClose }) {
  const [ids, setIds] = useState(chosen)
  const avail = SHORTCUTS.filter(s => !s.when || s.when())
  const on = avail.filter(s => ids.includes(s.id)).sort((a, b) => ids.indexOf(a.id) - ids.indexOf(b.id))
  const off = avail.filter(s => !ids.includes(s.id))
  const save = next => { setIds(next); setShortcuts(next); ui.redraw() }
  const move = (id, d) => { const i = ids.indexOf(id), j = i + d; if (j < 0 || j >= ids.length) return; const n = [...ids]; [n[i], n[j]] = [n[j], n[i]]; save(n) }
  return html`<${Dialog} title="Mes raccourcis" onClose=${onClose} actions=${html`<button class="btn text" onClick=${() => save(['stats', 'pantry', 'week', 'community'])}>Par défaut</button><button class="btn text" onClick=${onClose}>Terminé</button>`}>
    <p class="small muted" style="margin-top:0">Ils s'affichent dans la barre de gauche, dans cet ordre.</p>
    <div class="sc-list">${on.map((s, i) => html`<div class="sc-row" key=${s.id}><${Icon} n=${s.icon} /><span class="grow">${s.label}</span>
      <${IconBtn} n="left" label="Monter" cls="rot90" disabled=${i === 0} onClick=${() => move(s.id, -1)} />
      <${IconBtn} n="right" label="Descendre" cls="rot90" disabled=${i === on.length - 1} onClick=${() => move(s.id, 1)} />
      <${IconBtn} n="close" label="Retirer" onClick=${() => save(ids.filter(x => x !== s.id))} /></div>`)}
      ${!on.length && html`<p class="small muted">Aucun raccourci.</p>`}</div>
    ${off.length > 0 && html`<div class="lab small" style="margin:14px 0 8px">Ajouter</div>
      <div class="sc-add">${off.map(s => html`<button class="chip" key=${s.id} onClick=${() => save([...ids, s.id])}><${Icon} n="plus" size=${16} />${s.label}</button>`)}</div>`}
  </${Dialog}>`
}
