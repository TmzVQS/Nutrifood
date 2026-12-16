/* Raccourcis de la barre de gauche (ordinateur et tablette) : choisis par l'utilisateur, gardés dans prefs.shortcuts. */
import { store } from './store.js'
import { community } from './community.js'

export const SHORTCUTS = [
  { id: 'stats', label: 'Statistiques', icon: 'chart' },
  { id: 'pantry', label: 'Mon placard', icon: 'pantry' },
  { id: 'week', label: 'Ma semaine', icon: 'calendar' },
  { id: 'community', label: 'Communauté', icon: 'users', when: () => community.available },
  { id: 'myRecipes', label: 'Mes recettes', icon: 'book' },
  { id: 'profile', label: 'Profil et objectifs', icon: 'person' },
  { id: 'advice', label: 'Conseils', icon: 'bulb' },
  { id: 'account', label: 'Mon compte', icon: 'person', when: () => community.available },
  { id: 'backup', label: 'Sauvegarde', icon: 'download' },
  { id: 'moderation', label: 'Administration', icon: 'flag', when: () => community.staff },
]
export const DEFAULT_SHORTCUTS = ['stats', 'pantry', 'week', 'community']
const known = new Set(SHORTCUTS.map(s => s.id))

/** Raccourcis choisis, dans l'ordre, sans ceux indisponibles ici. */
export function shortcuts() {
  const ids = Array.isArray(store.prefs.shortcuts) ? store.prefs.shortcuts : DEFAULT_SHORTCUTS
  return ids.filter(id => known.has(id)).map(id => SHORTCUTS.find(s => s.id === id)).filter(s => !s.when || s.when())
}
export function chosen() { return Array.isArray(store.prefs.shortcuts) ? store.prefs.shortcuts.filter(id => known.has(id)) : [...DEFAULT_SHORTCUTS] }
export function setShortcuts(ids) { store.prefs.shortcuts = ids.filter(id => known.has(id)); store.changed('prefs') }
