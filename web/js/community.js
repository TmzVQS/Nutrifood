/*
 * Comptes et recettes partagées, sur Supabase (même projet et mêmes règles que l'appli : tools/supabase/schema.sql).
 * Sans adresse de projet dans config.js, la fonction est simplement absente.
 */
import { CONFIG } from './config.js'
import { store } from './store.js'
import { decodeRecipe, encodeRecipe } from './core.js'

const base = (CONFIG.supabaseUrl || '').replace(/\/+$/, '')
const key = CONFIG.supabaseKey || ''
/** Version des conditions d'utilisation (web/confidentialite.html), la même que public.terms_version() dans la base. */
export const TERMS_VERSION = 1
/** Longueur demandée pour un nouveau mot de passe (les anciens, plus courts, marchent toujours pour se connecter). */
export const PASSWORD_MIN = 10
export const PSEUDO = /^[\p{L}\p{N}_.\- ]{3,24}$/u
const PUBLISHED = 'nutrifood-publiees'   // mes recettes publiées : id local → id sur le serveur

function message(code, text) {
  let o = null; try { o = JSON.parse(text) } catch { /* pas du JSON */ }
  const m = o?.msg || o?.error_description || o?.message || ''
  if (m.includes('Invalid login')) return 'E-mail ou mot de passe incorrect.'
  if (m.includes('already registered')) return 'Un compte existe déjà avec cet e-mail.'
  if (m.includes('Email not confirmed')) return "Confirme d'abord ton adresse (lien reçu par e-mail)."
  if (m.includes('should be different')) return "Choisis un mot de passe différent de l'ancien."
  if (m.includes('Password should be')) return `Mot de passe trop court ou trop simple (${PASSWORD_MIN} caractères au moins).`
  if (m.includes('duplicate key') && m.includes('pseudo')) return 'Ce pseudo est déjà pris.'
  if (m.includes('duplicate key')) return 'Déjà fait.'
  if (code === 401 || m.includes('permission denied')) return 'Connexion expirée : reconnecte-toi.'
  if (m.includes('row-level security')) {
    if (community.needsTerms) return "Accepte d'abord les conditions d'utilisation : Mon compte › « J'accepte »."
    if (community.account?.banned) return 'Ton compte est suspendu : tu ne peux pas faire ça pour le moment.'
    return "Action refusée : ce contenu n'est pas à toi."
  }
  if (m.includes('Réservé') || m.includes('non acceptée')) return m
  if (code === 429) return 'Trop de tentatives, réessaie dans un moment.'
  return `Erreur du serveur (${code})` + (m ? ' : ' + m : '')
}

/** Une recette du serveur (vue recipe_cards) → recette lisible par l'appli, avec ses infos de partage. */
function card(o, me) {
  const photos = (o.photos || []).map(p => `${base}/storage/v1/object/public/photos/${p}`)
  const recipe = { ...decodeRecipe(o.data), id: 'c-' + o.id, image: photos[0] || null, own: false, source: 'Partagée par ' + o.pseudo }
  recipe.shared = { id: o.id, author: o.author, pseudo: o.pseudo, photos, paths: o.photos || [], likes: o.likes || 0, rating: o.rating == null ? null : Number(o.rating),
    ratings: o.ratings || 0, comments: o.comments || 0, liked: !!o.liked, myStars: o.my_stars ?? null, status: o.status, mine: o.author === me, at: o.created_at }
  return recipe
}
const CARD = 'id,author,pseudo,status,created_at,data,photos,likes,rating,ratings,comments,liked,my_stars'

export const community = {
  get available() { return base.startsWith('https://') && !!key },
  get account() { const s = store.community; return s?.uid ? { id: s.uid, email: s.email || '', pseudo: s.pseudo || '', role: s.role || 'user', terms: s.terms ?? null, banned: s.banned || null } : null },
  get needsTerms() { const a = this.account; return !!a && (a.terms ?? 0) < TERMS_VERSION },
  get staff() { const r = this.account?.role; return r === 'moderator' || r === 'admin' },
  client: 'site',

  async raw(method, path, body, { auth = true, type = 'application/json', prefer = null, headers: extra = {}, retried = false } = {}) {
    if (!this.available) throw new Error('Partage de recettes pas encore activé.')
    const token = auth ? await this.token() : null
    const headers = { apikey: key, Authorization: 'Bearer ' + (token || key), ...extra }
    if (prefer) headers.Prefer = prefer
    else if (path.startsWith('/rest/') && method !== 'GET' && !path.includes('/rpc/')) headers.Prefer = 'return=minimal'
    if (body != null) headers['Content-Type'] = type
    let r
    try { r = await fetch(base + path, { method, headers, body: body == null ? undefined : (type === 'application/json' ? JSON.stringify(body) : body) }) } catch { throw Object.assign(new Error('Pas de connexion au serveur.'), { status: 0 }) }
    const text = await r.text()
    // Jeton refusé (mot de passe changé ailleurs, session fermée) : on renouvelle une fois, sinon on déconnecte proprement
    if (r.status === 401 && token && !retried) {
      if (store.community) { store.community = { ...store.community, expires: 0 } }
      return this.raw(method, path, body, { auth, type, prefer, headers: extra, retried: true })
    }
    if (r.status === 401 && token) { this.signOut(); throw new Error('Session expirée : reconnecte-toi.') }
    if (!r.ok && auth && !token && (r.status === 401 || text.includes('permission denied'))) throw new Error("Connecte-toi d'abord.")
    if (!r.ok) throw Object.assign(new Error(message(r.status, text)), { status: r.status })
    try { return text ? JSON.parse(text) : {} } catch { return {} }
  },
  rpc(name, args = {}, opts) { return this.raw('POST', '/rest/v1/rpc/' + name, args, opts) },

  // ------------------------------------------------------------------ comptes

  /** Crée le compte. Renvoie false si Supabase demande d'abord de confirmer l'adresse (lien reçu par e-mail). */
  async signUp(email, password, pseudo) {
    pseudo = pseudo.trim()
    if (!PSEUDO.test(pseudo)) throw new Error('Pseudo : 3 à 24 lettres, chiffres, espace, _ . -')
    if (!(await this.pseudoFree(pseudo))) throw new Error('Ce pseudo est déjà pris.')
    // Seulement les messageries reconnues (liste sur le serveur : allowed_email_domains), pas d'adresses jetables
    if ((await this.rpc('email_allowed', { email: email.trim() }, { auth: false })) !== true) throw new Error('Adresse e-mail non acceptée : utilise une messagerie reconnue (Gmail, Outlook, iCloud, Proton, Orange…), pas une adresse jetable.')
    const r = await this.raw('POST', '/auth/v1/signup', { email, password, data: { pseudo, terms: String(TERMS_VERSION) } }, { auth: false })
    if (!r.access_token) return false
    await this.session(r, 'signup'); return true
  },
  async pseudoFree(pseudo) {
    const taken = await this.raw('GET', '/rest/v1/profiles?select=id&pseudo=ilike.' + encodeURIComponent(pseudo.replace(/[%_*]/g, '')), null, { auth: false })
    return !taken.some(t => t.id !== this.account?.id)
  },
  async signIn(email, password) { await this.session(await this.raw('POST', '/auth/v1/token?grant_type=password', { email, password }, { auth: false }), 'login') },
  /** Envoie le lien « mot de passe oublié » par e-mail. */
  async resetPassword(email) { await this.raw('POST', '/auth/v1/recover', { email }, { auth: false }) },
  /** Changer de mot de passe (depuis le lien « mot de passe oublié », ou connecté). */
  async setPassword(password) { await this.raw('PUT', '/auth/v1/user', { password }) },
  /** Lien reçu par e-mail (validation de l'adresse, mot de passe oublié) : Supabase revient sur le site avec
   *  la session dans l'adresse (#access_token=…&type=…). La lit et l'efface de l'adresse. */
  readLink() {
    const h = new URLSearchParams(location.hash.slice(1))
    if (!h.has('access_token') && !h.has('error_description')) return null
    history.replaceState(null, '', location.pathname + location.search)
    if (!h.has('access_token')) return { error: h.get('error_description') || '' }
    return { type: h.get('type') || '', access_token: h.get('access_token'), refresh_token: h.get('refresh_token'), expires_in: Number(h.get('expires_in')) || 3600 }
  },
  async fromLink(l) {
    // Seulement les liens que Nutrifood envoie
    if (!['signup', 'recovery', 'email_change', 'magiclink', 'invite'].includes(l.type)) throw new Error('Lien inconnu.')
    const user = await this.raw('GET', '/auth/v1/user', null, { auth: false, headers: { Authorization: 'Bearer ' + l.access_token } })
    // Un lien piégé pourrait ouvrir le compte de quelqu'un d'autre à la place du mien : jamais sans se déconnecter d'abord
    if (this.account && this.account.id !== user.id) throw Object.assign(new Error(`Ce lien concerne un autre compte (${user.email}). Déconnecte-toi d'abord si c'est bien le tien.`), { otherAccount: true })
    await this.session({ ...l, user }, 'login')
  },
  signOut() { store.community = null; store.changed('community'); this.onSignOut?.() },
  /** Se déconnecter : la session est aussi fermée sur le serveur (un jeton copié ne sert plus). [everywhere] : tous les appareils. */
  async logout(everywhere = false) {
    const close = this.raw('POST', '/auth/v1/logout?scope=' + (everywhere ? 'global' : 'local'))
    if (everywhere) await close   // l'utilisateur doit savoir si ça n'a pas marché
    else await Promise.race([close.catch(() => {}), new Promise(r => setTimeout(r, 4000))])
    this.signOut()
  },

  async session(r, kind) {
    const user = r.user
    store.community = { access: r.access_token, refresh: r.refresh_token, expires: Math.floor(Date.now() / 1000) + (r.expires_in || 3600) - 60, uid: user.id, email: user.email || '' }
    await this.refreshProfile()
    // Connexion notée sur le serveur (IP lue par le serveur : sécurité, gardée 12 mois)
    this.rpc('note_connexion', { kind, client: this.client }).catch(() => {})
  },
  /** Relit mon profil (pseudo, rôle, conditions acceptées, suspension). */
  async refreshProfile() {
    const uid = store.community?.uid; if (!uid) return
    let p = (await this.rpc('my_profile'))[0]
    if (!p) {   // compte créé avant le profil automatique
      await this.raw('POST', '/rest/v1/profiles', { id: uid, pseudo: 'cuisinier-' + uid.slice(0, 6) })
      p = (await this.rpc('my_profile'))[0]
    }
    store.community = { ...store.community, pseudo: p.pseudo, role: p.role, terms: p.terms_version, bio: p.bio || '',
      banned: p.banned_until && new Date(p.banned_until) > new Date() ? { until: p.banned_until, reason: p.ban_reason } : null }
    store.changed('community')
  },
  /** À l'ouverture : profil à jour et visite notée (au plus une fois par heure, décidé par le serveur). */
  async opened() {
    if (!this.available || !this.account) return
    try { await this.refreshProfile(); await this.rpc('note_connexion', { kind: 'open', client: this.client }) } catch { /* hors ligne */ }
  },
  async acceptTerms() { await this.rpc('accept_terms'); await this.refreshProfile() },
  async setPseudo(pseudo) {
    pseudo = pseudo.trim()
    if (!PSEUDO.test(pseudo)) throw new Error('Pseudo : 3 à 24 lettres, chiffres, espace, _ . -')
    if (!(await this.pseudoFree(pseudo))) throw new Error('Ce pseudo est déjà pris.')
    await this.raw('PATCH', '/rest/v1/profiles?id=eq.' + this.account.id, { pseudo })
    await this.refreshProfile()
  },
  /** Mes dernières connexions (date, IP, appareil). */
  async myConnections() { return this.raw('GET', '/rest/v1/login_events?select=kind,ip,client,user_agent,created_at&order=created_at.desc&limit=20') },

  /** Supprime le compte : photos, puis le compte lui-même (profil, recettes, données partent avec lui). */
  async deleteAccount() {
    const me = this.account; if (!me) return
    try {
      const files = await this.raw('POST', '/storage/v1/object/list/photos', { prefix: me.id, limit: 1000 })
      // Les photos proposées et acceptées restent : elles illustrent des recettes de tout le monde
      const kept = new Set()
      if (files.some(f => f.name.startsWith('sugg-'))) {
        for (const o of await this.overrides()) if (o.photo) kept.add(o.photo)
        for (const o of await this.raw('GET', `/rest/v1/recipe_photos?select=path&path=like.${me.id}/sugg-*`)) kept.add(o.path)
      }
      const gone = files.map(f => `${me.id}/${f.name}`).filter(p => !kept.has(p))
      if (gone.length) await this.raw('DELETE', '/storage/v1/object/photos', { prefixes: gone })
    } catch { /* pas de photo */ }
    await this.rpc('delete_my_account')
    localStorage.removeItem(PUBLISHED)
    this.signOut()
  },

  async token() {
    const s = store.community
    if (!s?.access) return null
    if (Date.now() / 1000 < s.expires) return s.access
    // Une seule demande à la fois : réutiliser un jeton de renouvellement ferait fermer la session par le serveur
    this.renewing ||= this.renew(s).finally(() => { this.renewing = null })
    return this.renewing
  },
  async renew(s) {
    try {
      const r = await this.raw('POST', '/auth/v1/token?grant_type=refresh_token', { refresh_token: s.refresh }, { auth: false })
      store.community = { ...s, access: r.access_token, refresh: r.refresh_token, expires: Math.floor(Date.now() / 1000) + (r.expires_in || 3600) - 60 }
      store.changed('community')
      return r.access_token
    } catch (e) {
      if (![400, 401, 403].includes(e.status)) throw e   // hors ligne ou serveur en panne : on reste connecté
      this.signOut(); throw new Error('Session expirée : reconnecte-toi.')
    }
  },

  // ------------------------------------------------------------------ recettes

  /** Recettes partagées : récentes, populaires ou mieux notées ; recherche en français ; ou les miennes. */
  async list({ query = '', sort = 'recent', mine = false, offset = 0 } = {}) {
    const me = this.account?.id
    let q = `/rest/v1/recipe_cards?select=${CARD}&limit=30&offset=${offset}`
    q += mine ? `&author=eq.${me}` : '&status=eq.published'
    if (query.trim().length >= 2) q += '&search=wfts(fr).' + encodeURIComponent(query.trim())
    q += sort === 'popular' ? '&order=likes.desc,created_at.desc' : sort === 'rated' ? '&order=rating.desc.nullslast,ratings.desc,created_at.desc' : '&order=created_at.desc'
    const arr = await this.raw('GET', q, null, { auth: !!store.community?.access })
    return arr.map(o => { try { return card(o, me) } catch { return null } }).filter(Boolean)
  },
  async get(id) {
    const arr = await this.raw('GET', `/rest/v1/recipe_cards?select=${CARD}&id=eq.${id}`, null, { auth: !!store.community?.access })
    return arr[0] ? card(arr[0], this.account?.id) : null
  },

  publishedId(localId) { try { return JSON.parse(localStorage.getItem(PUBLISHED) || '{}')[localId] || null } catch { return null } },
  rememberPublished(localId, remoteId) {
    const m = JSON.parse(localStorage.getItem(PUBLISHED) || '{}')
    if (remoteId) m[localId] = remoteId; else delete m[localId]
    localStorage.setItem(PUBLISHED, JSON.stringify(m))
  },

  /** Publie (ou met à jour) une de mes recettes, avec jusqu'à 6 photos (réduites à 1080 px, JPEG). */
  async publish(recipe, photoFiles = [], { draft = false } = {}) {
    const me = this.account
    if (!me) throw new Error("Connecte-toi d'abord.")
    const data = encodeRecipe({ ...recipe, own: false, image: null, source: null, altTitle: null })
    delete data.own; delete data.src; delete data.id
    let id = this.publishedId(recipe.id)
    if (id && !(await this.get(id))) id = null   // retirée entre-temps : on la republie
    if (id) await this.rpc('update_recipe', { recipe_id: id, data, draft })
    else { id = await this.rpc('publish_recipe', { data, draft }); this.rememberPublished(recipe.id, id) }
    if (photoFiles.length) await this.addPhotos(id, photoFiles)
    return id
  },
  async addPhotos(recipeId, files) {
    const me = this.account
    const existing = await this.raw('GET', `/rest/v1/recipe_photos?select=position&recipe=eq.${recipeId}&order=position.desc&limit=1`)
    let pos = existing[0] ? existing[0].position + 1 : 0
    for (const f of files.slice(0, 6)) {
      const { blob, width, height } = await jpeg(f)
      const path = `${me.id}/${crypto.randomUUID()}.jpg`
      await this.raw('POST', '/storage/v1/object/photos/' + path, blob, { type: 'image/jpeg' })
      try { await this.raw('POST', '/rest/v1/recipe_photos', { recipe: recipeId, path, position: pos++, width, height }) } catch (e) {
        await this.raw('DELETE', '/storage/v1/object/photos', { prefixes: [path] }).catch(() => {}); throw e
      }
    }
  },
  // ------------------------------------------------------------------ propositions de correction

  /** URL publique d'une photo du stockage. */
  photoUrl(path) { return `${base}/storage/v1/object/public/photos/${path}` },
  /** Corrections acceptées des recettes de base (lisibles sans compte). */
  async overrides() { return this.raw('GET', '/rest/v1/base_overrides?select=recipe,data,photo,updated_at', null, { auth: false }) },
  /** Propose une correction : texte (champs t, d, i, s, tip au format de l'appli) ou photo, pour une recette de base ou partagée. */
  async suggest(r, { data = null, file = null, note = '' }) {
    const me = this.account
    if (!me) throw new Error("Connecte-toi d'abord.")
    const target = r.shared ? { recipe: r.shared.id } : { base_recipe: r.id }
    let photo = null
    if (file) {
      const { blob } = await jpeg(file)
      photo = `${me.id}/sugg-${crypto.randomUUID()}.jpg`
      await this.raw('POST', '/storage/v1/object/photos/' + photo, blob, { type: 'image/jpeg' })
    }
    try {
      await this.raw('POST', '/rest/v1/suggestions', { ...target, kind: photo ? 'photo' : 'text', data: photo ? null : data, photo, note: note.trim().slice(0, 500) || null })
    } catch (e) {
      if (photo) await this.raw('DELETE', '/storage/v1/object/photos', { prefixes: [photo] }).catch(() => {})
      throw e
    }
  },
  async mySuggestions() { return this.raw('GET', '/rest/v1/suggestions?select=id,base_recipe,recipe,kind,status,reply,created_at,handled_at&order=created_at.desc&limit=50') },
  async cancelSuggestion(id) { await this.raw('DELETE', '/rest/v1/suggestions?id=eq.' + id) },
  adminSuggestions(all = false) { return this.rpc('admin_suggestions', { only_pending: !all }) },
  async handleSuggestion(id, accept, reply) { await this.rpc('handle_suggestion', { suggestion_id: id, accept, reply: reply || null }) },
  async resetOverride(recipeId) { await this.rpc('reset_base_override', { recipe_id: recipeId }) },
  async deleteSuggestion(id) { await this.rpc('admin_delete_suggestion', { suggestion_id: id }) },

  async removePhoto(path) {
    await this.raw('DELETE', '/rest/v1/recipe_photos?path=eq.' + encodeURIComponent(path))
    await this.raw('DELETE', '/storage/v1/object/photos', { prefixes: [path] }).catch(() => {})
  },
  /** Retire une recette publiée (et ses photos). */
  async remove(id) {
    const photos = await this.raw('GET', `/rest/v1/recipe_photos?select=path&recipe=eq.${id}`).catch(() => [])
    await this.raw('DELETE', '/rest/v1/recipes?id=eq.' + id)
    if (photos.length) await this.raw('DELETE', '/storage/v1/object/photos', { prefixes: photos.map(p => p.path) }).catch(() => {})
    const m = JSON.parse(localStorage.getItem(PUBLISHED) || '{}')
    for (const [k, v] of Object.entries(m)) if (v === id) this.rememberPublished(k, null)
  },

  // ------------------------------------------------------------------ j'aime, notes, commentaires

  async like(id, on) {
    if (on) await this.raw('POST', '/rest/v1/recipe_likes', { recipe: id }, { prefer: 'resolution=ignore-duplicates,return=minimal' })
    else await this.raw('DELETE', `/rest/v1/recipe_likes?recipe=eq.${id}&user_id=eq.${this.account.id}`)
  },
  async rate(id, stars) {
    if (stars) await this.raw('POST', '/rest/v1/recipe_ratings?on_conflict=recipe,user_id', { recipe: id, user_id: this.account.id, stars }, { prefer: 'resolution=merge-duplicates,return=minimal' })
    else await this.raw('DELETE', `/rest/v1/recipe_ratings?recipe=eq.${id}&user_id=eq.${this.account.id}`)
  },
  async comments(id) {
    return this.raw('GET', `/rest/v1/comment_cards?select=id,author,pseudo,body,status,created_at,updated_at&recipe=eq.${id}&order=created_at.asc&limit=200`, null, { auth: !!store.community?.access })
  },
  async comment(id, body) { await this.raw('POST', '/rest/v1/recipe_comments', { recipe: id, body: body.trim().slice(0, 1000) }) },
  async editComment(commentId, body) { await this.raw('PATCH', '/rest/v1/recipe_comments?id=eq.' + commentId, { body: body.trim().slice(0, 1000) }) },
  async deleteComment(commentId) { await this.raw('DELETE', '/rest/v1/recipe_comments?id=eq.' + commentId) },
  async report(target, id, reason) {
    try { await this.raw('POST', '/rest/v1/reports', { [target === 'comment' ? 'comment' : 'recipe']: id, reason: reason.slice(0, 300) }) } catch (e) {
      if (e.message !== 'Déjà fait.') throw e   // déjà signalé par moi : rien à refaire
    }
  },

  // ------------------------------------------------------------------ modération (modérateurs et administrateur)

  get admin() { return this.account?.role === 'admin' },
  adminStats() { return this.rpc('admin_stats') },
  adminReports() { return this.rpc('admin_reports') },
  adminHidden() { return this.rpc('admin_hidden') },
  adminLog() { return this.rpc('admin_log', { lim: 300 }) },
  adminAccounts() { return this.rpc('admin_accounts') },
  async setRole(userId, role) { await this.rpc('set_role', { user_id: userId, new_role: role }) },
  async deleteUser(userId, reason) { await this.rpc('admin_delete_user', { user_id: userId, reason: reason || null }) },
  async moderate(type, id, action, reason) { await this.rpc('moderate', { target_type: type, target_id: id, action, reason }) },
  async ban(userId, until, reason) { await this.rpc('ban_user', { user_id: userId, until, reason }) },
}

/** Photo réduite à 1080 px de côté, en JPEG de moins de 200 Ko si possible. */
async function jpeg(file) {
  const bmp = await createImageBitmap(file).catch(() => { throw new Error('Photo illisible') })
  const scale = Math.min(1, 1080 / Math.max(bmp.width, bmp.height))
  const canvas = document.createElement('canvas')
  canvas.width = Math.round(bmp.width * scale); canvas.height = Math.round(bmp.height * scale)
  canvas.getContext('2d').drawImage(bmp, 0, 0, canvas.width, canvas.height)
  for (let q = 0.85; ; q -= 0.15) {
    const blob = await new Promise(res => canvas.toBlob(res, 'image/jpeg', q))
    if (blob.size < 200000 || q <= 0.4) return { blob, width: canvas.width, height: canvas.height }
  }
}
