/* Nutrifood sur le web : onglets (barre flottante en bas sur téléphone, colonne à gauche sur grand écran), écrans empilés. */
import { html, render, useState, useEffect, useErrorBoundary } from './vendor/preact-htm.js'
import { Icon, Logo, Spinner, TopBar } from './ui/kit.js'
import { ui, TABS, tabOf, openFromHash } from './app-state.js'
import { store } from './store.js'
import { data } from './data.js'
import { community } from './community.js'
import { sync } from './sync.js'
import { applyTheme } from './theme.js'
import { RecipesScreen, RecipeScreen, CookScreen, MyRecipesScreen } from './ui/recipes.js'
import { EditRecipeScreen } from './ui/edit-recipe.js'
import { JournalScreen, AddFoodScreen, MealCheckScreen } from './ui/journal.js'
import { ScanScreen, ScanForMealScreen, ProductScreen } from './ui/scan.js'
import { ShoppingScreen, StoresScreen } from './ui/shopping.js'
import { MoreScreen, ProfileScreen, AdviceScreen, PantryScreen, WeekScreen, BackupScreen, AboutScreen, HelpScreen } from './ui/more.js'
import { StatsScreen, ReportScreen } from './ui/stats.js'
import { CommunityScreen, AccountScreen, AdminScreen, SuggestScreen } from './ui/community.js'
import { shortcuts } from './shortcuts.js'
import { ShortcutsDialog, WelcomeDialog } from './ui/more.js'

applyTheme()
watchKeyboard()

/** Clavier à l'écran : sa hauteur (--kb) sert à garder au-dessus les boutons du bas, les fenêtres et le champ où l'on écrit. */
function watchKeyboard() {
  const root = document.documentElement
  const typing = () => !!document.activeElement?.matches?.('input:not([type=checkbox]):not([type=radio]):not([type=range]):not([type=file]), textarea, select, [contenteditable]')
  const vv = window.visualViewport
  const update = () => {
    const kb = vv ? Math.max(0, Math.round(window.innerHeight - vv.height - vv.offsetTop)) : 0
    root.style.setProperty('--kb', (typing() && kb > 80 ? kb : 0) + 'px')
    root.style.setProperty('--vvh', (vv ? vv.height : window.innerHeight) + 'px')
    root.classList.toggle('typing', typing())
  }
  if (vv) { vv.addEventListener('resize', update); vv.addEventListener('scroll', update) }
  window.addEventListener('resize', update)
  document.addEventListener('focusin', e => {
    update()
    if (!typing() || !matchMedia('(pointer: coarse)').matches) return
    // Une fois le clavier ouvert, le champ est ramené au milieu de ce qui reste visible
    setTimeout(() => { update(); e.target.scrollIntoView?.({ block: 'center', behavior: 'smooth' }) }, 350)
  })
  document.addEventListener('focusout', () => setTimeout(update, 120))
  // Safari ne prévient pas quand le champ disparaît avec sa fenêtre : la barre d'onglets resterait cachée
  for (const e of ['pointerup', 'keyup', 'popstate']) window.addEventListener(e, () => { if (root.classList.contains('typing')) setTimeout(update, 450) })
  update()
}

const SCREENS = {
  recipe: RecipeScreen, cook: CookScreen, myRecipes: MyRecipesScreen, editRecipe: EditRecipeScreen,
  addFood: AddFoodScreen, mealCheck: MealCheckScreen, scan: ScanForMealScreen, product: ProductScreen, stores: StoresScreen,
  profile: ProfileScreen, advice: AdviceScreen, pantry: PantryScreen, week: WeekScreen, backup: BackupScreen, about: AboutScreen, help: HelpScreen,
  stats: StatsScreen, report: ReportScreen, community: CommunityScreen, account: AccountScreen, moderation: AdminScreen, suggest: SuggestScreen,
}
const TAB_SCREENS = { RECIPES: RecipesScreen, SCAN: ScanScreen, JOURNAL: JournalScreen, SHOPPING: ShoppingScreen, MORE: MoreScreen }
// Écrans plein écran (sans barre d'onglets en bas)
const FULL = new Set(['recipe', 'cook', 'report', 'editRecipe'])

function App() {
  const [, setV] = useState(0)
  const [editShortcuts, setEditShortcuts] = useState(false)
  // Première visite (rien de noté, pas venu par un lien de recette) : fenêtre de bienvenue, une seule fois
  const [welcome, setWelcome] = useState(() => !store.prefs.welcomed && !ui.current && !store.prefs.favorites.length && Object.values(store.tables).every(t => !t.length))
  useEffect(() => {
    // Toujours +1 (jamais ui.version, qui pouvait retomber sur la valeur déjà affichée : l'écran ne changeait pas)
    const a = ui.subscribe(() => setV(x => x + 1)); const b = store.subscribe(() => setV(x => x + 1)); const c = sync.subscribe(() => setV(x => x + 1))
    const back = () => { if (document.visibilityState === 'visible') ui.followToday() }
    document.addEventListener('visibilitychange', back)
    return () => { a(); b(); c(); document.removeEventListener('visibilitychange', back) }
  }, [])
  const cur = ui.current
  const Screen = cur ? SCREENS[cur.name] : TAB_SCREENS[ui.tab]
  const key = cur ? cur.name + JSON.stringify(cur) : ui.tab
  const full = cur && FULL.has(cur.name)
  const shopCount = store.tables.shopping.filter(s => !s.checked).length
  const badge = t => t === 'SHOPPING' && shopCount > 0 && html`<span class="count">${shopCount > 99 ? '99+' : shopCount}</span>`
  const tabButton = ([t, label, icon]) => html`<button class=${(ui.tab === t ? 'on' : '') + (t === 'SCAN' ? ' scan' : '')} aria-current=${ui.tab === t ? 'page' : null} onClick=${() => ui.setTab(t)}>
    <${Icon} n=${icon} size=${25} weight=${ui.tab === t ? 2.1 : 1.8} />${badge(t)}<span>${label}</span></button>`
  return html`<div class="app">
    <nav class="sidebar" aria-label="Navigation">
      <div class="brand"><${Logo} size=${32} />Nutrifood</div>
      ${TABS.map(([t, label, icon]) => html`<button class=${ui.tab === t && !shortcuts().some(sc => sc.id === cur?.name) ? 'on' : ''} aria-current=${ui.tab === t ? 'page' : null} onClick=${() => ui.setTab(t)}>
        <${Icon} n=${icon} size=${21} />${label}${badge(t)}</button>`)}
      <div class="label">Raccourcis<button class="side-edit" onClick=${() => setEditShortcuts(true)}>Modifier</button></div>
      ${shortcuts().map(sc => html`<button key=${sc.id} class=${cur?.name === sc.id ? 'on' : ''} onClick=${() => ui.setTab(tabOf(sc.id), { name: sc.id })}><${Icon} n=${sc.icon} size=${21} />${sc.label}</button>`)}
      ${!shortcuts().length && html`<button onClick=${() => setEditShortcuts(true)}><${Icon} n="plus" size=${21} />Ajouter un raccourci</button>`}
      <div style="flex:1"></div>
      <button class=${cur?.name === 'help' ? 'on' : ''} onClick=${() => ui.setTab('MORE', { name: 'help' })}><${Icon} n="help" size=${21} />Aide</button>
      ${sync.on && html`<div class="sync-state"><span class="dot" style=${`background:${sync.state === 'error' ? 'var(--error)' : 'var(--good)'}`}></span>${sync.state === 'error' ? 'Données non envoyées' : 'Données sur mon compte'}</div>`}
    </nav>
    <main class="main"><${Guard} key=${key}><${Screen} ...${cur || {}} /></${Guard}></main>
    ${!full && html`<nav class="tabbar" aria-label="Onglets"><div class="tabs">${TABS.filter(t => t[0] !== 'SCAN').map(tabButton)}</div>${tabButton(TABS.find(t => t[0] === 'SCAN'))}</nav>`}
    ${editShortcuts && html`<${ShortcutsDialog} onClose=${() => setEditShortcuts(false)} />`}
    ${welcome && !ui.current && html`<${WelcomeDialog} onClose=${() => { store.prefs.welcomed = true; store.changed('prefs'); setWelcome(false) }} />`}
    ${ui.message && html`<div class=${'snack' + (full ? ' low' : '')} role="status"><span class="grow">${ui.message.text}</span>
      ${ui.message.action && html`<button onClick=${() => { ui.message.onAction(); ui.message = null; ui.redraw() }}>${ui.message.action}</button>`}</div>`}
  </div>`
}

function Splash({ text, error }) {
  return html`<div class="splash"><div style="display:grid;gap:14px;place-items:center">
    <${Logo} size=${72} /><div style="font-size:24px;font-weight:700">Nutrifood</div>
    ${error ? html`<p class="err" style="max-width:320px">${error}</p><button class="btn" onClick=${() => location.reload()}>Réessayer</button>`
      : html`<${Spinner} /><div class="small muted">${text}</div>`}</div></div>`
}

async function start() {
  const root = document.getElementById('app')
  if (!('DecompressionStream' in window)) {
    render(html`<${Splash} error="Ce navigateur est trop ancien pour Nutrifood. Mets à jour Safari (iOS 16.4 ou plus), Chrome ou Firefox." />`, root); return
  }
  render(html`<${Splash} text="Chargement…" />`, root)
  try {
    await store.load()
    await data.load(t => render(html`<${Splash} text=${t} />`, root))
  } catch (e) {
    console.error(e)
    render(html`<${Splash} error=${'Chargement impossible : ' + (e.message || e) + '. Vérifie ta connexion (la première ouverture a besoin d\'Internet).'} />`, root); return
  }
  history.replaceState({ depth: 0 }, '', location.href)
  const link = community.available ? community.readLink() : null
  openFromHash()
  sync.onRestored = () => { data.refresh(); ui.redraw() }
  if (community.available) {
    sync.init(); community.opened()
    // Corrections acceptées des recettes de base (appliquées aussi hors connexion grâce à la copie locale)
    community.overrides().then(list => { data.applyOverrides(list); data.refresh(); ui.redraw() }).catch(() => {})
  }
  render(html`<${App} />`, root)
  if (link) openLink(link)
  window.addEventListener('pagehide', () => store.flush())
  if ('serviceWorker' in navigator && location.protocol === 'https:') navigator.serviceWorker.register('sw.js').catch(() => {})
}
start()

/** Retour d'un lien reçu par e-mail : connecté, puis « Mon compte » (avec le choix du nouveau mot de passe si c'est un oubli). */
async function openLink(link) {
  await new Promise(r => setTimeout(r, 300))   // l'écran doit être affiché pour montrer le message
  const expired = 'Ce lien a expiré ou a déjà servi : redemande-le depuis Profil › Mon compte.'
  if (link.error != null) { ui.say(expired); return }
  try { await community.fromLink(link) } catch (e) { ui.say(e.otherAccount || /Pas de connexion/.test(e.message) ? e.message : expired); return }
  const recovery = link.type === 'recovery'
  ui.setTab('MORE', { name: 'account', newPassword: recovery })
  if (!recovery) ui.say(link.type === 'signup' ? `Adresse validée : tu es connecté (${community.account?.email}).` : `Tu es connecté (${community.account?.email}).`)
}

/** Un écran qui plante affiche un message (avec retour) au lieu de bloquer tout le site. */
function Guard({ children }) {
  const [error, reset] = useErrorBoundary(e => console.error(e))
  if (!error) return children
  return html`<div class="page"><${TopBar} title="" onBack=${() => { reset(); ui.back() }} />
    <p class="hint">Cette page n'a pas pu s'afficher. Reviens en arrière ou recharge la page.</p></div>`
}
