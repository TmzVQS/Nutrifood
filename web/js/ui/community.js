/* Compte (facultatif) : recettes de la communauté (j'aime, notes, commentaires), mes données sur le serveur, modération. */
import { html, useState, useEffect } from '../vendor/preact-htm.js'
import { Icon, IconBtn, C, Badge, Hint, Dialog, Spinner, TopBar, RecipeThumb, Switch, Segmented, Img, MenuRow } from './kit.js'
import { ui } from '../app-state.js'
import { store } from '../store.js'
import { data } from '../data.js'
import { community, TERMS_VERSION, PASSWORD_MIN } from '../community.js'
import { encodeRecipe, imageUrl } from '../core.js'
import { sync } from '../sync.js'

const when = (d, style = 'medium') => new Date(d).toLocaleString('fr-FR', { dateStyle: style, timeStyle: 'short' })
const ago = d => {
  const s = (Date.now() - new Date(d)) / 1000
  if (s < 3600) return `il y a ${Math.max(1, Math.round(s / 60))} min`
  if (s < 86400) return `il y a ${Math.round(s / 3600)} h`
  if (s < 86400 * 30) return `il y a ${Math.round(s / 86400)} j`
  return new Date(d).toLocaleDateString('fr-FR', { day: 'numeric', month: 'short', year: 'numeric' })
}

/** Étoiles : affichage (value décimale) ou choix (onPick). */
export function Stars({ value, onPick, size = 18 }) {
  const [hover, setHover] = useState(null)
  const v = hover ?? value ?? 0
  return html`<span class="stars" onMouseLeave=${() => setHover(null)} role=${onPick ? 'radiogroup' : 'img'} aria-label=${onPick ? 'Ma note' : `${value ?? 0} sur 5`}>${[1, 2, 3, 4, 5].map(i => {
    const fill = v >= i - 0.25
    const star = html`<svg width=${size} height=${size} viewBox="0 0 24 24" fill=${fill ? 'currentColor' : 'none'} stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"><path d="m12 2 3.1 6.3 6.9 1-5 4.9 1.2 6.8L12 17.8 5.8 21l1.2-6.8-5-4.9 6.9-1z"/></svg>`
    return onPick ? html`<button class="star" key=${i} aria-label=${`${i} étoile${i > 1 ? 's' : ''}`} aria-checked=${value === i} role="radio"
      onMouseEnter=${() => setHover(i)} onClick=${() => onPick(value === i ? null : i)}>${star}</button>` : html`<span class="star" key=${i}>${star}</span>`
  })}</span>`
}

function Stat({ r }) {
  const s = r.shared
  return html`<span class="shared-stat">
    <span><${Icon} n="heart" size=${14} fill=${s.liked} />${s.likes}</span>
    ${s.ratings > 0 && html`<span><${Stars} value=${s.rating} size=${13} />${s.rating.toLocaleString('fr-FR')}</span>`}
    ${s.comments > 0 && html`<span>💬 ${s.comments}</span>`}</span>`
}

// ---------------------------------------------------------------------------------------------- liste

export function CommunityScreen() {
  const me = community.account
  const [query, setQuery] = useState('')
  const [sort, setSort] = useState('recent')
  const [items, setItems] = useState([])
  const [busy, setBusy] = useState(true)
  const [error, setError] = useState(null)
  const [end, setEnd] = useState(false)
  const load = async (reset) => {
    setBusy(true); setError(null)
    try {
      const list = await community.list({ query, sort: sort === 'mine' ? 'recent' : sort, mine: sort === 'mine', offset: reset ? 0 : items.length })
      list.forEach(r => data.extra.set(r.id, r))
      setItems(reset ? list : [...items, ...list]); setEnd(list.length < 30)
    } catch (e) { setError(e.message) }
    setBusy(false)
  }
  useEffect(() => { const t = setTimeout(() => load(true), query ? 400 : 0); return () => clearTimeout(t) }, [query, sort])
  const sorts = [['recent', 'Récentes'], ['popular', 'Populaires'], ['rated', 'Mieux notées'], ...(me ? [['mine', 'Les miennes']] : [])]
    .map(([v, l]) => [v, html`<span class="long">${l}</span><span class="short">${{ recent: 'Récentes', popular: 'Populaires', rated: 'Top notes', mine: 'Miennes' }[v]}</span>`])
  const shareBtn = html`<button class="btn" onClick=${() => ui.push({ name: 'myRecipes' })}><${Icon} n="share" size=${18} />Partager une recette</button>`
  return html`<div class="page wide">
    <${TopBar} title="Communauté" onBack=${() => ui.back()}>
      ${community.staff && html`<${IconBtn} n="flag" cls="glass" size=${21} label="Modération" onClick=${() => ui.push({ name: 'moderation' })} />`}
      <${IconBtn} n="person" size=${21} cls=${'glass' + (me ? ' tint' : '')} label=${me ? 'Mon compte' : 'Se connecter'} onClick=${() => ui.push({ name: 'account' })} />
    </${TopBar}>
    <div class="col pad">
      <div class="search"><${Icon} n="search" /><input placeholder="Chercher (titre, ingrédient, cuisine…)" value=${query} onInput=${e => setQuery(e.target.value)} aria-label="Chercher une recette" /></div>
      <div class="sort-seg"><${Segmented} options=${sorts} value=${sort} onChange=${setSort} /></div>
      ${(busy || items.length > 0 || query || error) && html`<div class="row wrap"><p class="small muted grow" style="margin:0;min-width:180px">Des recettes écrites par les autres utilisateurs.</p>${shareBtn}</div>`}
      ${error && html`<p class="err">${error}</p>`}
      ${!busy && !error && !items.length && (query ? html`<${Hint}>Rien trouvé. Essaie un mot plus simple.</${Hint}>` : html`<div class="card low empty">
        <${Badge} n="users" color=${C.teal} size=${64} />
        <div class="bold" style="font-size:18px">${sort === 'mine' ? "Tu n'as encore rien partagé" : 'Pas encore de recette ici'}</div>
        <p class="small muted">${sort === 'mine' ? 'Choisis une de tes recettes, puis « Publier » : elle apparaîtra ici.' : 'Fais découvrir un de tes plats : ta recette sera la première !'}</p>
        ${shareBtn}</div>`)}
    </div>
    <div class="shared-grid pad">${items.map(r => html`<div class="shared-card" key=${r.id} role="button" tabindex="0"
      onClick=${() => ui.push({ name: 'recipe', id: r.id })} onKeyDown=${e => e.key === 'Enter' && ui.push({ name: 'recipe', id: r.id })}>
      <div class="pic">${r.shared.photos[0] ? html`<${Img} src=${r.shared.photos[0]} alt="" />` : html`<${RecipeThumb} r=${r} size=${64} />`}
        ${r.shared.status !== 'published' && html`<span class="state">${{ draft: 'Brouillon', hidden: 'Masquée', removed: 'Retirée' }[r.shared.status]}</span>`}</div>
      <div class="body"><div class="t clamp2">${r.title}</div><div class="s">par ${r.shared.pseudo}${r.shared.mine ? ' (moi)' : ''} · ${ago(r.shared.at)}</div><${Stat} r=${r} /></div>
    </div>`)}</div>
    ${busy ? html`<div style="display:grid;place-items:center;padding:20px"><${Spinner} /></div>`
      : !end && items.length > 0 && html`<div class="center" style="padding:12px"><button class="btn text" onClick=${() => load(false)}>Voir plus</button></div>`}
  </div>`
}

/** Une recette partagée ouverte par un lien (#recette/c-…) : chargée depuis le serveur. */
export function useSharedRecipe(id) {
  const [state, setState] = useState(() => (id?.startsWith('c-') && !data.get(id) && community.available ? 'loading' : 'none'))
  useEffect(() => {
    if (state !== 'loading') return
    community.get(id.slice(2)).then(r => { if (r) data.extra.set(r.id, r); setState(r ? 'ok' : 'missing') }).catch(() => setState('missing'))
  }, [id])
  return state
}

// ---------------------------------------------------------------------------------------------- sous une recette partagée

export function SharedPanel({ r }) {
  const me = community.account
  const [s, setS] = useState(r.shared)
  const [comments, setComments] = useState(null)
  const [text, setText] = useState('')
  const [editing, setEditing] = useState(null)
  const [reporting, setReporting] = useState(null)   // { type, id }
  const [ask, setAsk] = useState(null)
  const [busy, setBusy] = useState(false)
  const canPost = me && !community.needsTerms && !me.banned
  const update = patch => { const n = { ...s, ...patch }; setS(n); r.shared = n }
  const loadComments = () => community.comments(s.id).then(setComments).catch(() => setComments([]))
  useEffect(() => { loadComments() }, [s.id])
  const needAccount = () => { ui.say('Crée un compte ou connecte-toi pour ça'); ui.push({ name: 'account' }) }

  const like = async () => {
    if (!me) return needAccount()
    const on = !s.liked; update({ liked: on, likes: s.likes + (on ? 1 : -1) })
    try { await community.like(s.id, on) } catch (e) { update({ liked: !on, likes: s.likes }); ui.say(e.message) }
  }
  const rate = async stars => {
    if (!me) return needAccount()
    const old = s
    const n = s.ratings - (s.myStars ? 1 : 0) + (stars ? 1 : 0)
    const sum = (s.rating || 0) * s.ratings - (s.myStars || 0) + (stars || 0)
    update({ myStars: stars, ratings: n, rating: n ? Math.round((sum / n) * 10) / 10 : null })
    try { await community.rate(s.id, stars); ui.say(stars ? 'Merci pour ta note !' : 'Note retirée') } catch (e) { setS(old); r.shared = old; ui.say(e.message) }
  }
  const send = async e => {
    e.preventDefault(); if (!text.trim() || busy) return
    setBusy(true)
    try {
      if (editing) await community.editComment(editing, text); else await community.comment(s.id, text)
      setText(''); setEditing(null); await loadComments(); update({ comments: (comments?.length ?? 0) + (editing ? 0 : 1) })
    } catch (err) { ui.say(err.message) }
    setBusy(false)
  }
  const removeComment = async c => {
    try { await community.deleteComment(c.id); setComments(comments.filter(x => x.id !== c.id)); update({ comments: Math.max(0, s.comments - 1) }) } catch (e) { ui.say(e.message) }
  }
  const run = async (f, ok, after) => { setBusy(true); try { await f(); ui.say(ok); setAsk(null); setReporting(null); after?.() } catch (e) { ui.say(e.message) } setBusy(false) }
  const copy = () => { store.saveOwn([{ ...r, id: 'ma-' + s.id, own: true, shared: undefined, image: s.photos[0] || null, source: null }]); data.refresh(); ui.say('Ajoutée à mes recettes') }

  return html`<section class="shared-panel">
    ${s.photos.length > 1 && html`<div class="hscroll gallery">${s.photos.map(p => html`<a href=${p} target="_blank" rel="noopener" key=${p}><img src=${p} alt="" loading="lazy" /></a>`)}</div>`}
    <div class="card low">
      <div class="row wrap" style="gap:10px">
        <${Badge} n="person" color=${C.teal} size=${36} />
        <div class="grow"><div class="bold">Partagée par ${s.pseudo}${s.mine ? ' (moi)' : ''}</div><div class="xsmall muted">${ago(s.at)}</div></div>
        <button class=${'btn ' + (s.liked ? 'tonal' : 'outline')} onClick=${like} aria-pressed=${s.liked}><${Icon} n="heart" size=${18} fill=${s.liked} />${s.likes || "J'aime"}</button>
      </div>
      <div class="row wrap" style="gap:12px;margin-top:12px">
        ${s.ratings > 0 ? html`<span class="row" style="gap:6px"><${Stars} value=${s.rating} /><span class="small"><b>${s.rating.toLocaleString('fr-FR')}</b> / 5 · ${s.ratings} note${s.ratings > 1 ? 's' : ''}</span></span>`
          : html`<span class="small muted">Pas encore notée</span>`}
        ${!s.mine && html`<span class="row grow" style="gap:6px;justify-content:flex-end"><span class="small muted">Ma note</span><${Stars} value=${s.myStars} onPick=${rate} size=${24} /></span>`}
      </div>
      <div class="row wrap" style="gap:8px;margin-top:12px">
        ${!s.mine && html`<button class="btn text" onClick=${copy}><${Icon} n="download" size=${18} />Ajouter à mes recettes</button>`}
        ${s.mine && html`<button class="btn text" style="color:var(--error)" onClick=${() => setAsk('remove')}><${Icon} n="trash" size=${18} />Retirer ma recette</button>`}
        ${me && !s.mine && html`<button class="btn text" style="color:var(--on-variant)" onClick=${() => setReporting({ type: 'recipe', id: s.id })}><${Icon} n="flag" size=${18} />Signaler</button>`}
        ${community.staff && html`<span class="grow"></span>
          ${s.status === 'published' ? html`<button class="btn outline" onClick=${() => run(() => community.moderate('recipe', s.id, 'hide', 'masquée depuis la recette'), 'Recette masquée', () => update({ status: 'hidden' }))}>Masquer (modération)</button>`
            : html`<button class="btn outline" onClick=${() => run(() => community.moderate('recipe', s.id, 'restore'), 'Recette rétablie', () => update({ status: 'published' }))}>Rétablir (${s.status})</button>`}`}
      </div>
    </div>

    <h2 style="font-size:20px;font-weight:600;margin:20px 0 8px">Commentaires${comments?.length ? ` (${comments.length})` : ''}</h2>
    ${comments == null ? html`<${Spinner} size=${22} />` : !comments.length && html`<p class="small muted">Aucun commentaire pour l'instant.</p>`}
    ${comments?.map(c => html`<div class="comment" key=${c.id}>
      <div class="row" style="gap:8px"><b class="small">${c.pseudo}</b><span class="xsmall muted grow">${ago(c.created_at)}${c.updated_at > c.created_at ? ' · modifié' : ''}${c.status !== 'visible' ? ' · ' + (c.status === 'hidden' ? 'masqué' : 'retiré') : ''}</span>
        ${me && c.author === me.id && html`<${IconBtn} n="edit" size=${18} label="Modifier" onClick=${() => { setEditing(c.id); setText(c.body) }} /><${IconBtn} n="trash" size=${18} label="Supprimer" onClick=${() => removeComment(c)} />`}
        ${me && c.author !== me.id && html`<${IconBtn} n="flag" size=${18} label="Signaler ce commentaire" onClick=${() => setReporting({ type: 'comment', id: c.id })} />`}
        ${community.staff && c.author !== me?.id && html`<${IconBtn} n="close" size=${18} label="Masquer (modération)" onClick=${() => run(() => community.moderate('comment', c.id, 'hide'), 'Commentaire masqué', loadComments)} />`}</div>
      <p>${c.body}</p></div>`)}
    ${canPost ? html`<form class="comment-form" onSubmit=${send}>
        <textarea rows="2" maxlength="1000" placeholder="Ton avis, une astuce, une variante…" value=${text} onInput=${e => setText(e.target.value)} aria-label="Commentaire"></textarea>
        <div class="row" style="gap:8px;justify-content:flex-end">${editing && html`<button type="button" class="btn text" onClick=${() => { setEditing(null); setText('') }}>Annuler</button>`}
          <button class="btn" disabled=${!text.trim() || busy}>${editing ? 'Enregistrer' : 'Commenter'}</button></div></form>`
      : !me ? html`<button class="btn text" onClick=${needAccount}><${Icon} n="person" size=${18} />Me connecter pour commenter</button>`
        : html`<p class="small muted">${me.banned ? 'Ton compte est suspendu : tu ne peux pas commenter pour le moment.' : 'Accepte les conditions (Mon compte) pour commenter.'}</p>`}

    ${reporting && html`<${ReportDialog} target=${reporting} onClose=${() => setReporting(null)} />`}
    ${ask === 'remove' && html`<${Dialog} alert title="Retirer ma recette ?" onClose=${() => setAsk(null)} actions=${html`
      <button class="btn text" onClick=${() => setAsk(null)}>Annuler</button>
      <button class="btn text" style="color:var(--error)" disabled=${busy} onClick=${() => run(() => community.remove(s.id), 'Recette retirée', () => ui.back())}>Retirer</button>`}>
      <p>Elle disparaît de la communauté avec ses photos, j'aime, notes et commentaires. Elle reste dans « Mes recettes » sur cet appareil.</p></${Dialog}>`}
  </section>`
}

function ReportDialog({ target, onClose }) {
  const REASONS = ["Ce n'est pas une recette", 'Contenu choquant ou insultant', 'Copie sans autorisation', 'Publicité ou spam', 'Autre']
  const [reason, setReason] = useState(REASONS[0]); const [more, setMore] = useState(''); const [busy, setBusy] = useState(false)
  const go = async () => {
    setBusy(true)
    try { await community.report(target.type, target.id, reason + (more.trim() ? ' : ' + more.trim() : '')); ui.say('Merci, c\'est signalé à la modération'); onClose() } catch (e) { ui.say(e.message) }
    setBusy(false)
  }
  return html`<${Dialog} title=${target.type === 'comment' ? 'Signaler ce commentaire' : 'Signaler cette recette'} onClose=${onClose} actions=${html`
    <button class="btn text" style="color:var(--error)" disabled=${busy} onClick=${go}>Signaler</button>`}>
    <div class="col" style="gap:4px">${REASONS.map(x => html`<label class="radio" key=${x}><input type="radio" name="reason" checked=${reason === x} onChange=${() => setReason(x)} /><div>${x}</div></label>`)}</div>
    <label class="field"><span class="lab">Précisions (facultatif)</span><input maxlength="200" value=${more} onInput=${e => setMore(e.target.value)} /></label>
    <p class="xsmall muted">Au bout de 3 signalements, elle est masquée en attendant qu'un modérateur la regarde.</p>
  </${Dialog}>`
}

// ---------------------------------------------------------------------------------------------- compte

/** Après le lien « mot de passe oublié » : la personne est connectée, elle choisit son nouveau mot de passe. */
function NewPasswordCard({ onDone, email = '' }) {
  const [password, setPassword] = useState(''); const [busy, setBusy] = useState(false); const [error, setError] = useState('')
  const save = async e => {
    e.preventDefault(); setBusy(true); setError('')
    try { await community.setPassword(password); ui.say('Mot de passe changé'); onDone() } catch (x) { setError(x.message) }
    setBusy(false)
  }
  return html`<form class="card" style="border:2px solid var(--primary-c)" onSubmit=${save}>
    <div class="bold">Choisis ton nouveau mot de passe</div>
    <input type="email" name="username" autocomplete="username" value=${email} readonly hidden />
    <label class="field" style="margin-top:10px"><span class="lab">Nouveau mot de passe (${PASSWORD_MIN} caractères min.)</span>
      <input type="password" autocomplete="new-password" value=${password} onInput=${e => setPassword(e.target.value)} /></label>
    ${error && html`<p class="small" style="color:var(--error);margin-bottom:0">${error}</p>`}
    <div class="row" style="justify-content:flex-end;gap:8px;margin-top:10px"><button type="button" class="btn text" onClick=${onDone}>Annuler</button><button class="btn" disabled=${password.length < PASSWORD_MIN || busy}>Enregistrer</button></div>
  </form>`
}

export function AccountScreen({ newPassword = false }) {
  const me = community.account
  const [, redraw] = useState(0)
  const [askPassword, setAskPassword] = useState(newPassword)
  useEffect(() => { const a = sync.subscribe(() => redraw(x => x + 1)); const b = store.subscribe(() => redraw(x => x + 1)); community.opened(); return () => { a(); b() } }, [])
  if (!me) return html`<div class="page"><${TopBar} title="Mon compte" onBack=${() => ui.back()} /><div class="pad narrow"><${SignIn} /></div></div>`
  return html`<div class="page wide">
    <${TopBar} title="Mon compte" onBack=${() => ui.back()} />
    <div class="account-grid pad">
      <div class="col">
        ${askPassword && html`<${NewPasswordCard} email=${me.email} onDone=${() => setAskPassword(false)} />`}
        <${ProfileCard} me=${me} onPassword=${() => setAskPassword(true)} />
        ${community.needsTerms && html`<${TermsCard} />`}
        ${me.banned && html`<div class="card" style="border:1px solid var(--error)"><div class="bold" style="color:var(--error)">Compte suspendu jusqu'au ${when(me.banned.until, 'long')}</div>
          ${me.banned.reason && html`<p class="small">Raison : ${me.banned.reason}</p>`}<p class="small muted" style="margin-bottom:0">Tu peux toujours lire les recettes et utiliser tes données, mais pas publier, noter ni commenter.</p></div>`}
        ${community.staff && html`<div class="card" style="padding:0"><${MenuRow} n="flag" color=${C.error} title=${community.admin ? 'Administration' : 'Modération'} subtitle=${community.admin ? 'Aperçu, signalements, contenus masqués, comptes et journal' : 'Signalements, contenus masqués et journal'} onClick=${() => ui.push({ name: 'moderation' })} /></div>`}
        <${MySuggestionsCard} />
        <${ConnectionsCard} />
      </div>
      <div class="col">
        <${SyncCard} />
        <${DangerZone} />
      </div>
    </div>
  </div>`
}

function ProfileCard({ me, onPassword }) {
  const [edit, setEdit] = useState(false); const [pseudo, setPseudo] = useState(me.pseudo); const [busy, setBusy] = useState(false); const [error, setError] = useState(null)
  const save = async e => {
    e.preventDefault(); setBusy(true); setError(null)
    try { await community.setPseudo(pseudo); setEdit(false); ui.say('Pseudo changé') } catch (err) { setError(err.message) }
    setBusy(false)
  }
  return html`<div class="card">
    <div class="row"><${Badge} n="person" color=${C.teal} /><div class="grow"><div class="bold">${me.pseudo}${me.role !== 'user' && html` <span class="role-tag">${me.role === 'admin' ? 'admin' : 'modération'}</span>`}</div><div class="small muted">${me.email}</div></div>
      <${IconBtn} n="edit" label="Changer de pseudo" onClick=${() => setEdit(!edit)} /></div>
    ${edit && html`<form class="col" style="margin-top:10px" onSubmit=${save}>
      <label class="field"><span class="lab">Nouveau pseudo</span><input value=${pseudo} maxlength="24" onInput=${e => setPseudo(e.target.value)} /></label>
      ${error && html`<p class="err small" style="margin:0">${error}</p>`}
      <div class="row" style="gap:8px;justify-content:flex-end"><button type="button" class="btn text" onClick=${() => setEdit(false)}>Annuler</button><button class="btn" disabled=${busy || pseudo.trim() === me.pseudo}>Enregistrer</button></div></form>`}
    <p class="xsmall muted">Ton e-mail n'est jamais affiché : seul ton pseudo apparaît sur tes recettes et commentaires.</p>
    <div class="row wrap" style="gap:8px"><button class="btn outline" onClick=${() => ui.push({ name: 'community' })}><${Icon} n="users" size=${18} />Communauté</button>
      <button class="btn text" onClick=${onPassword}><${Icon} n="lock" size=${18} />Changer de mot de passe</button>
      <button class="btn text" onClick=${async () => { await community.logout(); ui.say('Déconnecté') }}><${Icon} n="logout" size=${18} />Se déconnecter</button>
      <button class="btn text" onClick=${async () => { try { await community.logout(true); ui.say('Déconnecté de tous les appareils') } catch (e) { ui.say(e.message) } }}><${Icon} n="logout" size=${18} />Se déconnecter partout</button></div>
  </div>`
}

function TermsCard() {
  const [busy, setBusy] = useState(false)
  return html`<div class="card" style="border:1px solid var(--warn)">
    <div class="bold">Conditions d'utilisation mises à jour</div>
    <p class="small">Pour publier, noter et commenter, lis et accepte les <a href="confidentialite.html" target="_blank" rel="noopener">conditions et la politique de confidentialité</a>.</p>
    <button class="btn" disabled=${busy} onClick=${async () => { setBusy(true); try { await community.acceptTerms(); ui.say('Merci !') } catch (e) { ui.say(e.message) } setBusy(false) }}>J'accepte</button>
  </div>`
}

function ConnectionsCard() {
  const [list, setList] = useState(null); const [open, setOpen] = useState(false)
  useEffect(() => { if (open && !list) community.myConnections().then(setList).catch(e => { ui.say(e.message); setList([]) }) }, [open])
  const device = ua => !ua ? '' : /iPhone|iPad/.test(ua) ? 'iPhone/iPad' : /Android/.test(ua) ? 'Android' : /Mac OS/.test(ua) ? 'Mac' : /Windows/.test(ua) ? 'Windows' : /Linux/.test(ua) ? 'Linux' : 'Autre'
  return html`<div class="card">
    <div class="row"><${Badge} n="locate" color=${C.violet} /><div class="grow"><div class="bold">Historique des connexions</div><div class="xsmall muted">Pour vérifier que personne d'autre n'utilise ton compte : date, appareil, adresse IP (gardées 12 mois)</div></div>
      <button class="btn text" onClick=${() => setOpen(!open)}>${open ? 'Masquer' : 'Afficher'}</button></div>
    ${open && (list == null ? html`<${Spinner} size=${22} />` : !list.length ? html`<p class="small muted">Aucune connexion notée.</p>`
      : html`<div class="conn-list">${list.map((c, i) => html`<div class="conn" key=${i}><span>${when(c.created_at)}</span><span class="muted">${{ signup: 'inscription', login: 'connexion', open: 'ouverture' }[c.kind]}</span>
        <span class="mono">${c.ip || '—'}</span><span class="muted">${[c.client, device(c.user_agent)].filter(Boolean).join(' · ')}</span></div>`)}</div>
        <p class="xsmall muted" style="margin-bottom:0">Une connexion que tu ne reconnais pas ? Change ton mot de passe, puis touche « Se déconnecter partout » (boutons plus haut).</p>`)}
  </div>`
}

function SignIn() {
  const [mode, setMode] = useState('login')   // login | create | reset
  const [email, setEmail] = useState(''); const [password, setPassword] = useState(''); const [pseudo, setPseudo] = useState(''); const [terms, setTerms] = useState(false)
  const [busy, setBusy] = useState(false); const [error, setError] = useState(null); const [info, setInfo] = useState(null)
  const create = mode === 'create'
  const ok = /.+@.+\..+/.test(email) && (mode === 'reset' || password.length >= (create ? PASSWORD_MIN : 1)) && (!create || (pseudo.trim().length >= 3 && terms))
  const go = async e => {
    e.preventDefault(); if (!ok || busy) return
    setBusy(true); setError(null); setInfo(null)
    try {
      if (mode === 'reset') { await community.resetPassword(email.trim()); setInfo('Si un compte existe avec cette adresse, un lien pour choisir un nouveau mot de passe vient de partir.'); setMode('login'); setBusy(false); return }
      if (create) {
        const ready = await community.signUp(email.trim(), password, pseudo.trim())
        if (!ready) { setInfo('Compte créé : ouvre le lien reçu par e-mail, puis connecte-toi.'); setMode('login'); setBusy(false); return }
      } else await community.signIn(email.trim(), password)
      ui.say(`Bienvenue ${community.account?.pseudo ?? ''} !`)
    } catch (err) { setError(err.message) }
    setBusy(false)
  }
  const switchTo = m => { setMode(m); setError(null); setInfo(null) }
  return html`<form class="card col" onSubmit=${go} style="margin-top:8px">
    <div class="bold" style="font-size:18px">${create ? 'Créer un compte' : mode === 'reset' ? 'Mot de passe oublié' : 'Se connecter'}</div>
    ${mode !== 'reset' && html`<p class="small muted" style="margin:0">Facultatif : Nutrifood marche sans compte. Il sert à partager, aimer, noter et commenter des recettes, et si tu le veux, à retrouver tes données (placard, journal, poids…) sur un autre appareil.</p>`}
    <label class="field"><span class="lab">E-mail</span><input type="email" autocomplete="email" value=${email} onInput=${e => setEmail(e.target.value)} /></label>
    ${create && html`<label class="field"><span class="lab">Pseudo (visible par tous)</span><input autocomplete="nickname" maxlength="24" value=${pseudo} onInput=${e => setPseudo(e.target.value)} /></label>`}
    ${mode !== 'reset' && html`<label class="field"><span class="lab">Mot de passe${create ? ` (${PASSWORD_MIN} caractères min.)` : ''}</span><input type="password" autocomplete=${create ? 'new-password' : 'current-password'} value=${password} onInput=${e => setPassword(e.target.value)} /></label>`}
    ${create && html`<label class="check-row"><input type="checkbox" class="check" checked=${terms} onChange=${e => setTerms(e.target.checked)} />
      <span class="small">J'accepte les <a href="confidentialite.html" target="_blank" rel="noopener">conditions d'utilisation et la politique de confidentialité</a> (v${TERMS_VERSION}) : adresse IP de connexion gardée 12 mois, contenus publiés visibles par tous.</span></label>`}
    ${error && html`<p class="err small" style="margin:0">${error}</p>`}
    ${info && html`<p class="primary small" style="margin:0">${info}</p>`}
    <button class="btn" type="submit" disabled=${!ok || busy}>${busy ? html`<${Spinner} size=${18} />` : create ? 'Créer mon compte' : mode === 'reset' ? 'Envoyer le lien' : 'Me connecter'}</button>
    <div class="row wrap" style="justify-content:space-between;gap:4px">
      <button class="btn text" type="button" onClick=${() => switchTo(create ? 'login' : 'create')}>${create ? "J'ai déjà un compte" : 'Pas de compte ? En créer un'}</button>
      ${mode === 'login' && html`<button class="btn text" type="button" onClick=${() => switchTo('reset')}>Mot de passe oublié ?</button>`}
      ${mode === 'reset' && html`<button class="btn text" type="button" onClick=${() => switchTo('login')}>Retour</button>`}
    </div>
  </form>`
}

function SyncCard() {
  const [busy, setBusy] = useState(false)
  const [asking, setAsking] = useState(null)   // copie trouvée sur le serveur à l'activation
  const [explain, setExplain] = useState(false)
  const [history, setHistory] = useState(null)
  const [restoreAsk, setRestoreAsk] = useState(null)
  const toggle = async on => {
    if (!on) { sync.disable(); ui.say('Envoi arrêté : tes données restent sur cet appareil'); return }
    setExplain(true)
  }
  const enable = async () => {
    setExplain(false); setBusy(true)
    try { const r = await sync.enable(); if (r) setAsking(r); else ui.say('Tes données sont enregistrées sur ton compte') } catch (e) { ui.say(e.message); sync.disable() }
    setBusy(false)
  }
  const choose = async w => { setAsking(null); setBusy(true); try { await sync.choose(w); ui.say(w === 'server' ? 'Données du compte reprises' : 'Données de cet appareil envoyées') } catch (e) { ui.say(e.message) } setBusy(false) }
  const showHistory = async () => { if (history) { setHistory(null); return } try { setHistory(await sync.history()) } catch (e) { ui.say(e.message) } }
  const restore = async v => { setRestoreAsk(null); setBusy(true); try { await sync.restoreVersion(v.id); setHistory(null); ui.say('Version du ' + when(v.saved_at) + ' reprise') } catch (e) { ui.say(e.message) } setBusy(false) }
  return html`<div class="card">
    <div class="row"><${Badge} n="upload" color=${C.primary} /><div class="grow bold">Mes données sur mon compte</div></div>
    <p class="small muted">Placard, journal, courses, semaine, poids, profil et objectifs, produits scannés, favoris et tes recettes : copiés sur ton compte pour les retrouver sur le site, un autre téléphone ou un ordinateur, et suivre tes progrès partout.</p>
    <${Switch} checked=${sync.on} onChange=${toggle} title="Envoyer mes données" subtitle="Facultatif · arrêtable à tout moment" />
    ${sync.on && html`<div class="sync-state" style="margin-top:4px">
      <span class="dot" style=${`background:${sync.state === 'error' ? 'var(--error)' : sync.state === 'sending' ? 'var(--warn)' : 'var(--good)'}`}></span>
      ${sync.state === 'sending' ? 'Envoi…' : sync.state === 'error' ? 'Pas envoyé : ' + sync.error : sync.last ? 'À jour · ' + when(sync.last) : 'À jour'}</div>
      <div class="row wrap" style="gap:8px;margin-top:10px"><button class="btn outline" disabled=${busy} onClick=${() => sync.push()}>Envoyer maintenant</button>
        <button class="btn outline" disabled=${busy} onClick=${() => sync.pull()}>Reprendre la copie du compte</button>
        <button class="btn text" disabled=${busy} onClick=${showHistory}>${history ? 'Masquer les versions' : 'Versions précédentes'}</button></div>
      ${history && html`<div class="conn-list" style="margin-top:10px">${!history.length ? html`<p class="small muted">Aucune version précédente pour l'instant.</p>`
        : history.map(v => html`<div class="conn" key=${v.id}><span>${when(v.saved_at)}</span><span class="muted">${v.device || ''}</span><span></span>
          <button class="btn text" onClick=${() => setRestoreAsk(v)}>Reprendre</button></div>`)}
        <p class="xsmall muted" style="margin:6px 0 0">Le serveur garde les 5 dernières versions remplacées, si un appareil en a écrasé un autre.</p></div>`}`}
    ${busy && html`<div class="progress indet" style="margin-top:10px"><div></div></div>`}
    ${explain && html`<${Dialog} alert title="Envoyer mes données ?" onClose=${() => setExplain(false)} actions=${html`<button class="btn text" onClick=${() => setExplain(false)}>Annuler</button><button class="btn text" onClick=${enable}>Envoyer</button>`}>
      <p>Une copie de tes données (ce que tu manges, ton poids, ton profil…) sera gardée sur le serveur de Nutrifood (Supabase, en Europe), liée à ton compte.</p>
      <p class="small">Seul ton compte peut la lire par l'appli et le site. L'hébergeur du service peut techniquement y accéder : n'active pas si tu ne le souhaites pas.</p>
      <p class="small">Tu peux arrêter et effacer cette copie à tout moment, ici même.</p></${Dialog}>`}
    ${asking && html`<${Dialog} alert title="Des données sont déjà sur ton compte" onClose=${() => setAsking(null)} actions=${html`
      <button class="btn text" onClick=${() => choose('device')}>Garder celles de cet appareil</button><button class="btn" onClick=${() => choose('server')}>Reprendre celles du compte</button>`}>
      <p>Une copie envoyée le ${when(asking.updated_at, 'long')}${asking.device ? ` depuis ${asking.device}` : ''} existe déjà.</p>
      <p class="small muted">« Reprendre celles du compte » remplace les données de cet appareil (l'état actuel reste récupérable dans Profil › Sauvegarde). « Garder celles de cet appareil » remplace la copie du compte.</p></${Dialog}>`}
    ${restoreAsk && html`<${Dialog} alert title="Reprendre cette version ?" onClose=${() => setRestoreAsk(null)} actions=${html`
      <button class="btn text" onClick=${() => setRestoreAsk(null)}>Annuler</button><button class="btn" onClick=${() => restore(restoreAsk)}>Reprendre</button>`}>
      <p>Les données du ${when(restoreAsk.saved_at, 'long')}${restoreAsk.device ? ` (${restoreAsk.device})` : ''} remplacent celles de cet appareil puis du compte.</p>
      <p class="small muted">L'état actuel reste récupérable dans Profil › Sauvegarde › « Revenir à l'état d'avant ».</p></${Dialog}>`}
  </div>`
}

function DangerZone() {
  const [ask, setAsk] = useState(null)   // 'data' | 'account'
  const [busy, setBusy] = useState(false)
  const run = async () => {
    setBusy(true)
    try {
      if (ask === 'data') { await sync.erase(); ui.say('Tes données ont été effacées du serveur') }
      else { await sync.erase().catch(() => {}); await community.deleteAccount(); ui.say('Compte supprimé'); ui.back() }
      setAsk(null)
    } catch (e) { ui.say(e.message) }
    setBusy(false)
  }
  return html`<div class="card">
    <div class="bold">Effacer</div>
    <p class="small muted">Rien n'est effacé de cet appareil : seulement du serveur.</p>
    <div class="col"><button class="btn danger" onClick=${() => setAsk('data')}><${Icon} n="trash" size=${18} />Effacer mes données du serveur</button>
      <button class="btn danger" onClick=${() => setAsk('account')}><${Icon} n="trash" size=${18} />Supprimer mon compte</button></div>
    <div style="margin-top:10px"><a class="btn text" href="confidentialite.html" target="_blank" rel="noopener"><${Icon} n="file" size=${18} />Confidentialité et conditions</a></div>
    ${ask && html`<${Dialog} alert title=${ask === 'data' ? 'Effacer mes données du serveur ?' : 'Supprimer mon compte ?'} onClose=${() => !busy && setAsk(null)} actions=${html`
      <button class="btn text" disabled=${busy} onClick=${() => setAsk(null)}>Annuler</button>
      <button class="btn text" style="color:var(--error)" disabled=${busy} onClick=${run}>${busy ? 'Un instant…' : ask === 'data' ? 'Effacer' : 'Supprimer'}</button>`}>
      <p>${ask === 'data' ? "La copie de tes données sur le serveur (et ses versions précédentes) sera effacée et l'envoi arrêté. Tout reste sur cet appareil."
        : 'Ton compte, tes recettes publiées, leurs photos, tes j\'aime, notes, commentaires, connexions notées et la copie de tes données seront effacés du serveur. Tout reste sur cet appareil. Irréversible.'}</p></${Dialog}>`}
  </div>`
}

// ---------------------------------------------------------------------------------------------- administration

const ACTIONS = { hide: 'a masqué', restore: 'a rétabli', remove: 'a retiré', ban: 'a suspendu', unban: 'a levé la suspension de', role: 'a changé le rôle de', delete: 'a supprimé le compte' }
const TYPES = { recipe: 'la recette', comment: 'le commentaire', user: '' }
const ROLES = [['user', 'Membre'], ['moderator', 'Modérateur'], ['admin', 'Admin']]
const roleName = r => ROLES.find(x => x[0] === r)?.[1] || r
const STATUS = { published: 'publiée', visible: 'visible', hidden: 'masqué', removed: 'retiré', draft: 'brouillon' }
const banned = a => a.banned_until && new Date(a.banned_until) > new Date()

/** Panneau d'administration : aperçu, signalements, contenus masqués, comptes (admin), journal. */
export function AdminScreen({ tab: start = 'home' }) {
  const [tab, setTab] = useState(start)
  const [d, setD] = useState({})
  const [error, setError] = useState(null)
  const [busy, setBusy] = useState(false)
  const [ban, setBan] = useState(null)
  const [del, setDel] = useState(null)
  const [allSugg, setAllSugg] = useState(false)
  const load = async (which = tab) => {
    setBusy(true); setError(null)
    try {
      const get = { home: () => community.adminStats(), reports: () => community.adminReports(), hidden: () => community.adminHidden(),
        accounts: () => community.adminAccounts(), log: () => community.adminLog(), suggestions: () => community.adminSuggestions(allSugg) }[which]
      const [v, stats] = await Promise.all([get(), which === 'home' ? null : community.adminStats().catch(() => null)])
      setD(o => ({ ...o, [which]: v, ...(stats ? { home: stats } : {}) }))
    } catch (e) { setError(e.message) }
    setBusy(false)
  }
  useEffect(() => { if (community.staff) load(tab) }, [tab, allSugg])
  if (!community.staff) return html`<div class="page"><${TopBar} title="Administration" onBack=${() => ui.back()} /><div class="pad"><${Hint}>Réservé à la modération.</${Hint}></div></div>`
  const act = async (fn, msg) => { try { await fn(); ui.say(msg); load() } catch (e) { ui.say(e.message) } }
  const moderate = (type, id, action, msg) => act(() => community.moderate(type, id, action), msg)
  const st = d.home
  const tabs = [['home', 'Aperçu'], ['reports', 'Signalements' + (st?.reports ? ` (${st.reports})` : '')], ['suggestions', 'Propositions' + (st?.suggestions ? ` (${st.suggestions})` : '')], ['hidden', 'Masqués'],
    ...(community.admin ? [['accounts', 'Comptes']] : []), ['log', 'Journal']]
  const list = d[tab]
  return html`<div class="page wide admin">
    <${TopBar} title=${community.admin ? 'Administration' : 'Modération'} onBack=${() => ui.back()}>
      <${IconBtn} n="refresh" cls="glass" size=${21} label="Actualiser" onClick=${() => load()} /></${TopBar}>
    <div class="admin-wrap">
      <div class="admin-tabs"><${Segmented} options=${tabs} value=${tab} onChange=${setTab} /></div>
      ${error && html`<div class="card"><p class="err" style="margin:0">${error}</p></div>`}
      ${list == null ? (busy && html`<div class="center pad"><${Spinner} /></div>`)
        : tab === 'home' ? html`<${AdminHome} st=${list} go=${setTab} />`
        : tab === 'reports' ? html`<${AdminReports} list=${list} moderate=${moderate} onBan=${setBan} />`
        : tab === 'suggestions' ? html`<${AdminSuggestions} list=${list} reload=${() => load()} all=${allSugg} setAll=${setAllSugg} />`
        : tab === 'hidden' ? html`<${AdminHidden} list=${list} moderate=${moderate} onBan=${setBan} />`
        : tab === 'accounts' ? html`<${AdminAccounts} list=${list} act=${act} onBan=${setBan} onDelete=${setDel} />`
        : html`<${AdminLog} list=${list} />`}
    </div>
    ${ban && html`<${BanDialog} who=${ban} onClose=${changed => { setBan(null); if (changed) load() }} />`}
    ${del && html`<${DeleteDialog} who=${del} onClose=${changed => { setDel(null); if (changed) load() }} />`}
  </div>`
}

function Kpi({ n, label, sub, color = C.primary, icon, onClick }) {
  return html`<div class=${'card kpi' + (onClick ? ' click' : '')} onClick=${onClick} role=${onClick ? 'button' : null} tabindex=${onClick ? 0 : null}>
    <${Badge} n=${icon} color=${color} size=${38} /><div class="grow"><div class="kpi-n">${n ?? '–'}</div><div class="small">${label}</div>${sub && html`<div class="xsmall muted">${sub}</div>`}</div></div>`
}

function AdminHome({ st, go }) {
  return html`<div class="kpis">
    <${Kpi} icon="flag" color=${st.reports ? C.error : C.teal} n=${st.reports} label="Signalements en attente" sub=${st.reports ? 'À traiter' : 'Rien à traiter'} onClick=${() => go('reports')} />
    <${Kpi} icon="edit" color=${st.suggestions ? C.secondary : C.teal} n=${st.suggestions} label="Propositions de correction" sub=${`${st.overrides} recette${st.overrides > 1 ? 's' : ''} de base corrigée${st.overrides > 1 ? 's' : ''}`} onClick=${() => go('suggestions')} />
    <${Kpi} icon="users" n=${st.accounts} label="Comptes" sub=${`+${st.new_7d} cette semaine · ${st.active_7d} actifs en 7 j`} onClick=${community.admin ? () => go('accounts') : null} />
    <${Kpi} icon="book" color=${C.teal} n=${st.recipes} label="Recettes publiées" sub=${`+${st.recipes_7d} cette semaine`} />
    <${Kpi} icon="info" color=${C.teal} n=${st.comments} label="Commentaires visibles" />
    <${Kpi} icon="close" color=${C.berry} n=${st.recipes_hidden + st.comments_hidden} label="Contenus masqués ou retirés" sub=${`${st.recipes_hidden} recettes · ${st.comments_hidden} commentaires`} onClick=${() => go('hidden')} />
    <${Kpi} icon="person" color=${C.berry} n=${st.banned} label="Comptes suspendus" sub=${`${st.staff} membre${st.staff > 1 ? 's' : ''} de l'équipe`} />
    <${Kpi} icon="upload" color=${C.secondary} n=${st.synced} label="Comptes avec données synchronisées" />
  </div>`
}

/** Une recette ou un commentaire, avec son contenu et son auteur. */
function Target({ t, children, extra }) {
  const comment = t.target_type === 'comment'
  return html`<div class="card admin-item">
    <div class="row" style="align-items:flex-start"><${Badge} n=${comment ? 'info' : 'book'} color=${t.status === 'published' || t.status === 'visible' ? C.primary : C.berry} size=${36} />
      <div class="grow" style="min-width:0">
        <div class="bold clamp2">${comment ? 'Commentaire sur « ' + t.label + ' »' : t.label}</div>
        <div class="xsmall muted">par ${t.author_pseudo || 'compte supprimé'} · ${STATUS[t.status] || t.status}${extra ? ' · ' + extra : ''}</div>
      </div>
      <button class="btn text" onClick=${() => ui.push({ name: 'recipe', id: 'c-' + t.recipe_id })}>Voir</button></div>
    ${t.body && html`<p class=${'small admin-body' + (comment ? ' quote' : '')}>${t.body}</p>`}
    ${children}
  </div>`
}

function AdminReports({ list, moderate, onBan }) {
  if (!list.length) return html`<div class="card"><${Hint}>Aucun signalement en attente.</${Hint}></div>`
  return html`<div class="admin-list">${list.map(t => html`<${Target} key=${t.target_id} t=${t} extra=${`${t.n} signalement${t.n > 1 ? 's' : ''}, ${ago(t.last_at)}`}>
    <ul class="small admin-reasons">${t.reasons.map((r, i) => html`<li key=${i}>${r}</li>`)}</ul>
    <div class="row wrap admin-actions">
      <button class="btn outline" onClick=${() => moderate(t.target_type, t.target_id, 'restore', 'Signalement classé')}>Rien à redire</button>
      <button class="btn outline" onClick=${() => moderate(t.target_type, t.target_id, 'hide', 'Masqué')}>Masquer</button>
      <button class="btn danger" onClick=${() => moderate(t.target_type, t.target_id, 'remove', 'Retiré')}>Retirer</button>
      ${t.author && html`<button class="btn text" onClick=${() => onBan({ id: t.author, pseudo: t.author_pseudo })}>Suspendre ${t.author_pseudo}</button>`}
    </div></${Target}>`)}</div>`
}

function AdminHidden({ list, moderate, onBan }) {
  if (!list.length) return html`<div class="card"><${Hint}>Aucun contenu masqué ni retiré.</${Hint}></div>`
  return html`<div class="admin-list">${list.map(t => html`<${Target} key=${t.target_id} t=${t} extra=${ago(t.updated_at)}>
    <div class="row wrap admin-actions">
      <button class="btn outline" onClick=${() => moderate(t.target_type, t.target_id, 'restore', 'Rétabli')}>Rétablir</button>
      ${t.status === 'hidden' && html`<button class="btn danger" onClick=${() => moderate(t.target_type, t.target_id, 'remove', 'Retiré')}>Retirer</button>`}
      ${t.author && html`<button class="btn text" onClick=${() => onBan({ id: t.author, pseudo: t.author_pseudo })}>Suspendre ${t.author_pseudo}</button>`}
    </div></${Target}>`)}</div>`
}

function AdminAccounts({ list, act, onBan, onDelete }) {
  const [q, setQ] = useState('')
  const [filter, setFilter] = useState('all')
  const me = community.account?.id
  const shown = list.filter(a => (filter === 'all' || (filter === 'staff' ? a.role !== 'user' : filter === 'banned' ? banned(a) : a.reports_against > 0))
    && (!q || (a.pseudo + ' ' + (a.email || '')).toLowerCase().includes(q.toLowerCase())))
  return html`<div class="admin-list">
    <div class="card admin-filters">
      <label class="field" style="margin:0"><span class="lab">Chercher un pseudo ou un e-mail</span><input type="search" value=${q} onInput=${e => setQ(e.target.value)} /></label>
      <div class="admin-tabs"><${Segmented} options=${[['all', 'Tous'], ['staff', 'Équipe'], ['reported', 'Signalés'], ['banned', 'Suspendus']]} value=${filter} onChange=${setFilter} /></div>
      <div class="xsmall muted">${shown.length} compte${shown.length > 1 ? 's' : ''} sur ${list.length}</div>
    </div>
    ${shown.map(a => html`<div class="card admin-item" key=${a.id}>
      <div class="row" style="align-items:flex-start"><${Badge} n="person" color=${banned(a) ? C.error : a.role === 'user' ? C.primary : C.teal} size=${36} />
        <div class="grow" style="min-width:0">
          <div class="bold">${a.pseudo}${a.role !== 'user' && html` <span class="role-tag">${roleName(a.role)}</span>`}${a.id === me && html` <span class="xsmall muted">(toi)</span>`}</div>
          <div class="xsmall muted clip">${a.email}</div>
        </div></div>
      <dl class="admin-facts small">
        <dt>Inscrit</dt><dd>${when(a.created_at)}</dd>
        <dt>Dernière visite</dt><dd>${a.last_seen_at ? ago(a.last_seen_at) : 'jamais'}</dd>
        <dt>Contenus</dt><dd>${a.recipes} recette${a.recipes > 1 ? 's' : ''} · ${a.comments} commentaire${a.comments > 1 ? 's' : ''}</dd>
        <dt>Signalé</dt><dd>${a.reports_against ? a.reports_against + ' fois' : 'jamais'}</dd>
        <dt>IP</dt><dd>${a.signup_ip || '–'}${a.last_ip && a.last_ip !== a.signup_ip ? ' → ' + a.last_ip : ''}</dd>
        <dt>Données synchronisées</dt><dd>${a.synced ? 'oui' : 'non'}</dd>
        ${banned(a) && html`<dt style="color:var(--error)">Suspendu</dt><dd>jusqu'au ${when(a.banned_until)}${a.ban_reason ? ' · ' + a.ban_reason : ''}</dd>`}
      </dl>
      ${a.id !== me && html`<div class="row wrap admin-actions">
        <label class="admin-role small">Rôle <select value=${a.role} onChange=${e => act(() => community.setRole(a.id, e.target.value), `${a.pseudo} : ${roleName(e.target.value)}`)}>
          ${ROLES.map(([v, l]) => html`<option value=${v}>${l}</option>`)}</select></label>
        ${a.role !== 'admin' && html`
          ${banned(a) ? html`<button class="btn outline" onClick=${() => act(() => community.ban(a.id, null, null), `${a.pseudo} rétabli`)}>Lever la suspension</button>`
            : html`<button class="btn outline" onClick=${() => onBan({ id: a.id, pseudo: a.pseudo })}>Suspendre</button>`}
          <button class="btn danger" onClick=${() => onDelete(a)}>Supprimer le compte</button>`}
      </div>`}
    </div>`)}
  </div>`
}

function AdminLog({ list }) {
  if (!list.length) return html`<div class="card"><${Hint}>Aucune action pour l'instant.</${Hint}></div>`
  return html`<div class="card admin-log">${list.map((l, i) => html`<div class="admin-log-row" key=${i}>
    <div class="xsmall muted nowrap">${when(l.at, 'short')}</div>
    <div class="small"><b>${l.moderator_pseudo}</b> ${ACTIONS[l.action] || l.action} ${TYPES[l.target_type]} <b>${l.action === 'delete' ? '' : l.target_label}</b>${l.action === 'role' ? ' → ' + roleName(l.reason) : l.reason ? html` <span class="muted">· ${l.reason}</span>` : ''}</div>
  </div>`)}</div>`
}

function BanDialog({ who, onClose }) {
  const [days, setDays] = useState(7); const [reason, setReason] = useState('')
  const go = async () => { try { await community.ban(who.id, new Date(Date.now() + days * 86400000).toISOString(), reason); ui.say(`${who.pseudo} suspendu`); onClose(true) } catch (e) { ui.say(e.message) } }
  return html`<${Dialog} title=${`Suspendre ${who.pseudo}`} onClose=${() => onClose(false)} actions=${html`
    <button class="btn text" style="color:var(--error)" onClick=${go}>Suspendre</button>`}>
    <p class="small muted" style="margin-top:0">Pendant la suspension, la personne peut lire et garder ses données, mais ne peut plus publier, noter ni commenter.</p>
    <${Segmented} options=${[[1, '1 jour'], [7, '7 jours'], [30, '30 jours'], [3650, 'Définitif']]} value=${days} onChange=${setDays} />
    <label class="field"><span class="lab">Raison (visible par la personne)</span><input maxlength="300" value=${reason} onInput=${e => setReason(e.target.value)} /></label>
  </${Dialog}>`
}

function DeleteDialog({ who, onClose }) {
  const [typed, setTyped] = useState(''); const [reason, setReason] = useState('')
  const ok = typed.trim().toLowerCase() === who.pseudo.toLowerCase()
  const go = async () => { try { await community.deleteUser(who.id, reason); ui.say(`Compte ${who.pseudo} supprimé`); onClose(true) } catch (e) { ui.say(e.message) } }
  return html`<${Dialog} title=${`Supprimer le compte ${who.pseudo}`} onClose=${() => onClose(false)} actions=${html`
    <button class="btn text" style="color:var(--error)" disabled=${!ok} onClick=${go}>Supprimer définitivement</button>`}>
    <p class="small" style="margin-top:0">Le compte, ses ${who.recipes} recette${who.recipes > 1 ? 's' : ''}, ses ${who.comments} commentaire${who.comments > 1 ? 's' : ''}, ses notes et ses données synchronisées seront effacés. <b>C'est irréversible.</b> Pour un simple écart, préfère une suspension.</p>
    <label class="field"><span class="lab">Raison (pour le journal)</span><input maxlength="200" value=${reason} onInput=${e => setReason(e.target.value)} /></label>
    <label class="field"><span class="lab">Tape « ${who.pseudo} » pour confirmer</span><input value=${typed} onInput=${e => setTyped(e.target.value)} /></label>
  </${Dialog}>`
}

// ---------------------------------------------------------------------------------------------- propositions de correction

const linesToText = list => (list || []).map(l => (l && typeof l === 'object' ? (l.h != null ? '## ' + l.h : l.x ?? '') : String(l ?? ''))).join('\n')
const textToIng = t => t.split('\n').map(x => x.trim()).filter(Boolean).map(x => (x.startsWith('## ') ? { h: x.slice(3).trim() } : { x }))
const textToSteps = t => t.split('\n').map(x => x.trim()).filter(Boolean).map(x => (x.startsWith('## ') ? { h: x.slice(3).trim() } : x))
const FIELDS = { t: 'Titre', d: 'Présentation', i: 'Ingrédients', s: 'Préparation', tip: 'Conseils' }

/** Champs d'une recette au format de l'appli, pour comparer avant / après. */
function fieldsOf(r) { const o = encodeRecipe(r); return { t: o.t, d: o.d || '', i: o.i || [], s: o.s || [], tip: o.tip || [] } }
const asText = (k, v) => (k === 'i' || k === 's' ? linesToText(v) : k === 'tip' ? (v || []).join('\n') : v || '')

/** Proposer une correction du texte ou une photo, pour une recette de base ou de la communauté. */
export function SuggestScreen({ id }) {
  const r = data.get(id)
  const [mode, setMode] = useState('text')
  const orig = r ? fieldsOf(r) : null
  const [f, setF] = useState(() => orig && { t: orig.t, d: orig.d, i: linesToText(orig.i), s: linesToText(orig.s), tip: orig.tip.join('\n') })
  const [note, setNote] = useState('')
  const [file, setFile] = useState(null)
  const [preview, setPreview] = useState(null)
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState(null)
  useEffect(() => () => preview && URL.revokeObjectURL(preview), [preview])
  const back = html`<${TopBar} title="Proposer une correction" onBack=${() => ui.back()} />`
  if (!r || r.own) return html`<div class="page">${back}<div class="pad"><${Hint}>Cette recette ne peut pas être corrigée ici.</${Hint}></div></div>`
  if (!community.account) return html`<div class="page">${back}<div class="pad narrow"><div class="card"><p style="margin-top:0">Pour proposer une correction, connecte-toi ou crée un compte (gratuit, e-mail + pseudo).</p>
    <button class="btn" onClick=${() => ui.push({ name: 'account' })}>Mon compte</button></div></div></div>`
  const set = k => e => { const v = e.target.value; setF(prev => ({ ...prev, [k]: v })) }
  const changes = () => {
    const out = {}
    if (f.t.trim() && f.t.trim() !== orig.t) out.t = f.t.trim()
    if (f.d.trim() !== (orig.d || '').trim() && f.d.trim()) out.d = f.d.trim()
    if (f.i.trim() !== linesToText(orig.i).trim()) out.i = textToIng(f.i)
    if (f.s.trim() !== linesToText(orig.s).trim()) out.s = textToSteps(f.s)
    const tips = f.tip.split('\n').map(x => x.trim()).filter(Boolean)
    if (tips.join('\n') !== orig.tip.join('\n') && tips.length) out.tip = tips
    return out
  }
  const send = async () => {
    setErr(null)
    let payload
    if (mode === 'photo') { if (!file) return setErr('Choisis une photo.'); payload = { file, note } }
    else {
      const d = changes()
      if (!Object.keys(d).length) return setErr("Tu n'as rien changé.")
      if ((d.i && !d.i.some(l => l.x)) || (d.s && !d.s.some(x => typeof x === 'string'))) return setErr('Une recette doit garder au moins un ingrédient et une étape.')
      payload = { data: d, note }
    }
    setBusy(true)
    try { await community.suggest(r, payload); ui.say('Merci ! Ta proposition sera relue par la modération.'); ui.back() }
    catch (e) { setErr(e.message) }
    setBusy(false)
  }
  return html`<div class="page">
    ${back}
    <div class="pad suggest">
      <p class="small muted" style="margin-top:0">« ${r.title} » · ${r.shared ? 'recette de ' + r.shared.pseudo : 'recette de base'}. Ta proposition sera relue avant d'être appliquée${r.shared ? '' : ', pour tout le monde'}.</p>
      <${Segmented} options=${[['text', 'Corriger le texte'], ['photo', 'Proposer une photo']]} value=${mode} onChange=${setMode} />
      ${mode === 'text' ? html`
        <label class="field"><span class="lab">Titre</span><input maxlength="120" value=${f.t} onInput=${set('t')} /></label>
        <label class="field"><span class="lab">Présentation</span><textarea rows="3" maxlength="2000" value=${f.d} onInput=${set('d')}></textarea></label>
        <label class="field"><span class="lab">Ingrédients (un par ligne ; « ## » devant un intertitre)</span><textarea rows="10" value=${f.i} onInput=${set('i')}></textarea></label>
        <label class="field"><span class="lab">Préparation (une étape par ligne)</span><textarea rows="10" value=${f.s} onInput=${set('s')}></textarea></label>
        <label class="field"><span class="lab">Conseils (un par ligne)</span><textarea rows="3" value=${f.tip} onInput=${set('tip')}></textarea></label>`
      : html`
        <div class="card suggest-photo">
          ${preview ? html`<img src=${preview} alt="Photo proposée" />` : html`<p class="small muted" style="margin:0">Une photo du plat terminé, prise par toi (pas trouvée sur Internet : elle doit être libre de droits). Elle sera réduite à 1080 px.</p>`}
          <label class="btn outline" style="align-self:flex-start"><${Icon} n="camera" size=${18} />${file ? 'Changer de photo' : 'Choisir une photo'}
            <input type="file" accept="image/*" style="display:none" onChange=${e => { const x = e.target.files[0]; if (x) { setFile(x); setPreview(URL.createObjectURL(x)) } }} /></label>
        </div>`}
      <label class="field"><span class="lab">Un mot pour la modération (facultatif)</span><input maxlength="500" value=${note} onInput=${e => setNote(e.target.value)} placeholder="Ex. : la cuisson indiquée était trop longue" /></label>
      ${err && html`<p class="err">${err}</p>`}
      <div class="row" style="gap:8px;justify-content:flex-end;margin:8px 0 32px">
        <button class="btn text" onClick=${() => ui.back()}>Annuler</button>
        <button class="btn" disabled=${busy} onClick=${send}>${busy ? 'Envoi…' : 'Envoyer la proposition'}</button></div>
    </div>
  </div>`
}

/** Mes propositions et leur suite (dans Mon compte). */
function MySuggestionsCard() {
  const [list, setList] = useState(null)
  const load = () => community.mySuggestions().then(setList).catch(() => setList([]))
  useEffect(() => { load() }, [])
  if (!list?.length) return null
  const title = s => (s.base_recipe ? data.get(s.base_recipe)?.title || s.base_recipe : 'une recette de la communauté')
  const st = { pending: ['en attente', C.secondary], accepted: ['acceptée', C.primary], rejected: ['refusée', C.error] }
  return html`<div class="card"><h3 class="form-title" style="margin-top:0">Mes propositions de correction</h3>
    ${list.map(s => html`<div class="sugg-mine" key=${s.id}>
      <div class="grow" style="min-width:0"><div class="small bold clip">${s.kind === 'photo' ? 'Photo' : 'Correction'} · ${title(s)}</div>
        <div class="xsmall muted">${ago(s.created_at)} · <span style=${`color:${st[s.status][1]}`}>${st[s.status][0]}</span>${s.reply ? ' · « ' + s.reply + ' »' : ''}</div></div>
      ${s.status === 'pending' && html`<button class="btn text" onClick=${() => community.cancelSuggestion(s.id).then(load, e => ui.say(e.message))}>Retirer</button>`}
    </div>`)}</div>`
}

/** Onglet « Propositions » du panneau d'administration. */
function AdminSuggestions({ list, reload, all, setAll }) {
  return html`<div class="admin-list one">
    <div class="card admin-filters"><${Switch} checked=${all} onChange=${setAll} title="Afficher aussi les propositions traitées" /></div>
    ${!list.length && html`<div class="card"><${Hint}>Aucune proposition ${all ? '' : 'en attente'}.</${Hint}></div>`}
    ${list.map(sg => html`<${SuggestionCard} key=${sg.id} sg=${sg} reload=${reload} />`)}
  </div>`
}

function SuggestionCard({ sg, reload }) {
  const [reply, setReply] = useState('')
  const [busy, setBusy] = useState(false)
  const base = sg.base_recipe ? (data._original?.get(sg.base_recipe) || data.get(sg.base_recipe)) : null
  const current = base ? fieldsOf(data.get(sg.base_recipe) || base) : sg.recipe_data ? { t: sg.recipe_data.t, d: sg.recipe_data.d || '', i: sg.recipe_data.i || [], s: sg.recipe_data.s || [], tip: sg.recipe_data.tip || [] } : null
  const title = base ? (data.get(sg.base_recipe) || base).title : sg.recipe_title || '(recette supprimée)'
  const openId = sg.base_recipe ? sg.base_recipe : 'c-' + sg.recipe
  const go = async accept => {
    setBusy(true)
    try {
      await community.handleSuggestion(sg.id, accept, reply)
      if (accept && sg.base_recipe) { data.applyOverrides(await community.overrides()); data.refresh() }
      ui.say(accept ? 'Proposition acceptée et appliquée' : 'Proposition refusée'); reload()
    } catch (e) { ui.say(e.message) }
    setBusy(false)
  }
  const keys = sg.kind === 'text' ? Object.keys(sg.data || {}).filter(k => FIELDS[k]) : []
  return html`<div class="card admin-item">
    <div class="row" style="align-items:flex-start"><${Badge} n=${sg.kind === 'photo' ? 'image' : 'edit'} color=${sg.status === 'pending' ? C.secondary : sg.status === 'accepted' ? C.primary : C.berry} size=${36} />
      <div class="grow" style="min-width:0"><div class="bold clamp2">${title}</div>
        <div class="xsmall muted">${sg.kind === 'photo' ? 'Photo' : 'Correction'} proposée par ${sg.author_pseudo || 'compte supprimé'} · ${ago(sg.created_at)} · ${sg.base_recipe ? 'recette de base' : 'recette de la communauté'}${sg.status !== 'pending' ? ' · ' + (sg.status === 'accepted' ? 'acceptée' : 'refusée') : ''}</div></div>
      <button class="btn text" onClick=${() => ui.push({ name: 'recipe', id: openId })}>Voir</button></div>
    ${sg.note && html`<p class="small admin-body quote">${sg.note}</p>`}
    ${sg.kind === 'photo' ? html`<div class="sugg-photos">
        <figure><figcaption class="xsmall muted">Proposée</figcaption><img src=${community.photoUrl(sg.photo)} alt="Photo proposée" loading="lazy" /></figure>
        ${base && imageOf(data.get(sg.base_recipe) || base) && html`<figure><figcaption class="xsmall muted">Actuelle</figcaption><img src=${imageOf(data.get(sg.base_recipe) || base)} alt="Photo actuelle" loading="lazy" /></figure>`}
      </div>`
      : keys.map(k => html`<div class="sugg-field" key=${k}><div class="xsmall bold">${FIELDS[k]}</div>
        <${Diff} before=${current ? asText(k, current[k]) : ''} after=${asText(k, sg.data[k])} /></div>`)}
    ${sg.reply && html`<p class="xsmall muted" style="margin:0">Réponse : ${sg.reply}</p>`}
    ${sg.status !== 'pending' && community.admin && html`<div class="row wrap admin-actions"><button class="btn text" disabled=${busy} onClick=${async () => {
      setBusy(true); try { await community.deleteSuggestion(sg.id); ui.say('Proposition effacée de l\'historique'); reload() } catch (e) { ui.say(e.message) } setBusy(false)
    }}>Effacer de l'historique</button></div>`}
    ${sg.status === 'pending' && html`
      <label class="field" style="margin:0"><span class="lab">Réponse à l'auteur (facultatif)</span><input maxlength="300" value=${reply} onInput=${e => setReply(e.target.value)} /></label>
      <div class="row wrap admin-actions">
        <button class="btn" disabled=${busy} onClick=${() => go(true)}>Accepter et appliquer</button>
        <button class="btn outline" disabled=${busy} onClick=${() => go(false)}>Refuser</button></div>`}
  </div>`
}

const imageOf = r => imageUrl(r, 500)

/** Avant / après, ligne par ligne : retirées en rouge, ajoutées en vert. */
function Diff({ before, after }) {
  const a = before.split('\n'), b = after.split('\n')
  const inA = new Set(a), inB = new Set(b)
  return html`<div class="diff">
    <div><div class="xsmall muted">Avant</div>${before.trim() ? a.map((l, i) => html`<div key=${i} class=${inB.has(l) ? '' : 'del'}>${l || ' '}</div>`) : html`<div class="muted">(vide)</div>`}</div>
    <div><div class="xsmall muted">Après</div>${after.trim() ? b.map((l, i) => html`<div key=${i} class=${inA.has(l) ? '' : 'add'}>${l || ' '}</div>`) : html`<div class="muted">(vide)</div>`}</div>
  </div>`
}
