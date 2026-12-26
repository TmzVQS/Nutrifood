/*
 * Mes données sur le serveur (facultatif) : pour ceux qui ont un compte et l'ont choisi, une copie de tout
 * (même format que le fichier de sauvegarde) est envoyée après chaque changement, et reprise à l'ouverture
 * si elle est plus récente (modifiée depuis un autre appareil). On peut l'arrêter et tout effacer du serveur.
 */
import { store, Backup } from './store.js'
import { community } from './community.js'

const LOCAL = 'nutrifood-sync'   // { on, uid (compte qui a donné son accord), stamp (date serveur de la dernière copie connue), dirty }
const read = () => { try { return JSON.parse(localStorage.getItem(LOCAL)) || {} } catch { return {} } }
const save = v => localStorage.setItem(LOCAL, JSON.stringify(v))
const device = () => (/iPhone|iPad/.test(navigator.userAgent) ? 'site (iPhone)' : /Android/.test(navigator.userAgent) ? 'site (Android)' : 'site (ordinateur)')

const listeners = new Set()
export const sync = {
  state: 'off',          // off | idle | sending | error
  error: null,
  last: null,            // date de la dernière copie (serveur)
  applying: false,
  timer: null,

  /** Actif seulement pour le compte qui l'a choisi : jamais envoyer les données de quelqu'un sur le compte d'un autre. */
  get on() { const l = read(), a = community.account; return community.available && !!l.on && !!a && l.uid === a.id },
  subscribe(f) { listeners.add(f); return () => listeners.delete(f) },
  emit() { listeners.forEach(f => f()) },
  set(state, error = null) { this.state = state; this.error = error; this.emit() },

  /** Au démarrage : écoute les changements, et reprend la copie du serveur si elle est plus récente. */
  init() {
    // Choix fait avant que le compte soit noté (jusqu'à 2.3.0) : celui connecté maintenant
    if (read().on && !read().uid && community.account) save({ ...read(), uid: community.account.id })
    store.subscribe(() => {
      if (!this.on || this.applying) return
      const keys = [...store.dirty]
      if (!keys.some(k => k === 'tables' || k === 'prefs' || k === 'own')) return
      save({ ...read(), dirty: true })
      clearTimeout(this.timer)
      this.timer = setTimeout(() => this.push(), 4000)
    })
    community.onSignOut = () => { save({}); this.set('off') }
    document.addEventListener('visibilitychange', () => {
      if (!this.on) return
      if (document.visibilityState === 'hidden' && read().dirty) this.push()
      else if (document.visibilityState === 'visible') this.pull()
    })
    if (this.on) { this.last = read().stamp || null; this.set('idle'); this.pull() }
  },

  async remote(withData = false) {
    const rows = await community.raw('GET', `/rest/v1/user_data?select=${withData ? 'data,' : ''}updated_at,device&id=eq.${community.account.id}`)
    return rows[0] || null
  },

  /** Envoie la copie de cet appareil (remplace celle du serveur). */
  async push() {
    if (!this.on) return
    clearTimeout(this.timer)
    this.set('sending')
    try {
      const rows = await community.raw('POST', '/rest/v1/user_data?on_conflict=id&select=updated_at',
        { id: community.account.id, data: JSON.parse(Backup.export()), device: device(), updated_at: new Date().toISOString() },
        { prefer: 'resolution=merge-duplicates,return=representation' })
      this.last = rows[0]?.updated_at || new Date().toISOString()
      save({ ...read(), stamp: this.last, dirty: false })
      this.set('idle')
    } catch (e) { this.set('error', e.message) }
  },

  /** Reprend la copie du serveur si elle a changé ailleurs depuis (sinon, envoie ce qui attend). */
  async pull() {
    if (!this.on) return
    try {
      const r = await this.remote()
      const local = read()
      if (!r) { await this.push(); return }
      // Même date que la dernière copie connue : personne n'a rien envoyé d'ailleurs. On compare l'égalité, pas
      // l'ordre : la date vient de l'horloge de l'appareil qui envoie, et un téléphone en retard enverrait une date « plus ancienne ».
      if (local.stamp && r.updated_at === local.stamp) { if (local.dirty) await this.push(); return }
      // Changée ailleurs : la copie du serveur est reprise, même si cet appareil a des changements non envoyés
      // (la copie locale est gardée : Profil › Sauvegarde › « Revenir à l'état d'avant »)
      const full = await this.remote(true)
      await this.apply(full, { keepUndo: !!local.dirty })
    } catch (e) { this.set('error', e.message) }
  },

  async apply(row, opts) {
    this.applying = true
    try { await Backup.restore(row.data, opts) } finally { this.applying = false }
    this.last = row.updated_at
    save({ ...read(), stamp: row.updated_at, dirty: false })
    this.set('idle')
    this.onRestored?.()
  },

  /**
   * Active l'envoi. S'il existe déjà une copie sur le serveur, renvoie ses infos pour demander laquelle garder :
   * appeler ensuite choose('server' | 'device').
   */
  async enable() {
    const r = await this.remote()
    save({ on: true, uid: community.account.id, stamp: null, dirty: false })
    if (r) { this.pendingChoice = r; this.set('idle'); return r }
    await this.push()
    return null
  },
  async choose(which) {
    this.pendingChoice = null
    if (which === 'server') await this.apply(await this.remote(true), { keepUndo: true })
    else await this.push()
  },

  /** Arrête l'envoi (les données restent sur cet appareil et, si on ne les efface pas, sur le serveur). */
  disable() { clearTimeout(this.timer); save({}); this.set('off') },

  /** Les 5 versions précédentes gardées par le serveur (si un appareil a écrasé un autre par erreur). */
  async history() {
    return community.raw('GET', '/rest/v1/user_data_history?select=id,device,saved_at&order=saved_at.desc&limit=5')
  },
  /** Revient à une version précédente : elle remplace les données de cet appareil, puis du serveur. */
  async restoreVersion(id) {
    const rows = await community.raw('GET', `/rest/v1/user_data_history?select=data,saved_at&id=eq.${id}`)
    if (!rows[0]) throw new Error('Version introuvable.')
    this.applying = true
    try { await Backup.restore(rows[0].data, { keepUndo: true }) } finally { this.applying = false }
    this.onRestored?.()
    await this.push()
  },

  /** Efface mes données du serveur (et leurs versions précédentes) et arrête l'envoi. */
  async erase() {
    await community.raw('DELETE', `/rest/v1/user_data?id=eq.${community.account.id}`)
    await community.raw('DELETE', `/rest/v1/user_data_history?user_id=eq.${community.account.id}`)
    this.disable()
  },
}
