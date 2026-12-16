/* Compte (facultatif) : recettes de la communauté (j'aime, notes, commentaires), mes données sur le serveur, modération. */
import { html, useState, useEffect } from '../vendor/preact-htm.js'
import { Icon, IconBtn, C, Badge, Hint, Dialog, Spinner, TopBar, RecipeThumb, Switch, Segmented, Img, MenuRow } from './kit.js'
import { ui } from '../app-state.js'
import { store } from '../store.js'
import { data } from '../data.js'
import { community, TERMS_VERSION } from '../community.js'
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
  return html`<div class="page wide">
    <${TopBar} title="Recettes de la communauté" onBack=${() => ui.back()}>
      ${community.staff && html`<${IconBtn} n="flag" label="Modération" onClick=${() => ui.push({ name: 'moderation' })} />`}
      <${IconBtn} n="person" cls=${me ? 'tint' : ''} label=${me ? 'Mon compte' : 'Se connecter'} onClick=${() => ui.push({ name: 'account' })} />
    </${TopBar}>
    <div class="col pad">
      <div class="search"><${Icon} n="search" /><input placeholder="Chercher (titre, ingrédient, cuisine…)" value=${query} onInput=${e => setQuery(e.target.value)} aria-label="Chercher une recette" /></div>
      <div class="sort-seg"><${Segmented} options=${sorts} value=${sort} onChange=${setSort} /></div>
      <p class="small muted" style="margin:0">${me ? `Connecté : ${me.pseudo}. Pour partager une de tes recettes : Mes recettes › la recette › « Publier ».`
        : html`Parcourir est libre. Pour publier, aimer, noter ou commenter, <a href="#" onClick=${e => { e.preventDefault(); ui.push({ name: 'account' }) }}>crée un compte</a> (e-mail + pseudo).`}</p>
      ${error && html`<p class="err">${error}</p>`}
      ${!busy && !error && !items.length && html`<${Hint}>${query ? 'Rien trouvé.' : sort === 'mine' ? "Tu n'as encore rien publié." : "Aucune recette partagée pour l'instant : sois le premier !"}</${Hint}>`}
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
      : html`<p class="small muted">${!me ? html`<a href="#" onClick=${e => { e.preventDefault(); needAccount() }}>Connecte-toi</a> pour commenter.`
        : me.banned ? 'Ton compte est suspendu : tu ne peux pas commenter pour le moment.' : 'Accepte les conditions (Mon compte) pour commenter.'}</p>`}

    ${reporting && html`<${ReportDialog} target=${reporting} onClose=${() => setReporting(null)} />`}
    ${ask === 'remove' && html`<${Dialog} title="Retirer ma recette ?" onClose=${() => setAsk(null)} actions=${html`
      <button class="btn text" onClick=${() => setAsk(null)}>Annuler</button>
      <button class="btn text" style="color:var(--error)" disabled=${busy} onClick=${() => run(() => community.remove(s.id), 'Recette retirée', () => ui.back())}>Retirer</button>`}>
      <p>Elle disparaît de la communauté avec ses photos, j'aime, notes et commentaires. Elle reste dans « Mes recettes » sur cet appareil.</p></${Dialog}>`}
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
    <button class="btn text" onClick=${onClose}>Annuler</button><button class="btn text" style="color:var(--error)" disabled=${busy} onClick=${go}>Signaler</button>`}>
    <div class="col" style="gap:4px">${REASONS.map(x => html`<label class="radio" key=${x}><input type="radio" name="reason" checked=${reason === x} onChange=${() => setReason(x)} /><div>${x}</div></label>`)}</div>
    <label class="field"><span class="lab">Précisions (facultatif)</span><input maxlength="200" value=${more} onInput=${e => setMore(e.target.value)} /></label>
    <p class="xsmall muted">Au bout de 3 signalements, elle est masquée en attendant qu'un modérateur la regarde.</p>
  </${Dialog}>`
}

// ---------------------------------------------------------------------------------------------- compte

/** Après le lien « mot de passe oublié » : la personne est connectée, elle choisit son nouveau mot de passe. */
function NewPasswordCard({ onDone }) {
  const [password, setPassword] = useState(''); const [busy, setBusy] = useState(false); const [error, setError] = useState('')
  const save = async e => {
    e.preventDefault(); setBusy(true); setError('')
    try { await community.setPassword(password); ui.say('Mot de passe changé'); onDone() } catch (x) { setError(x.message) }
    setBusy(false)
  }
  return html`<form class="card" style="border:2px solid var(--primary-c)" onSubmit=${save}>
    <div class="bold">Choisis ton nouveau mot de passe</div>
    <label class="field" style="margin-top:10px"><span class="lab">Nouveau mot de passe (6 caractères min.)</span>
      <input type="password" autocomplete="new-password" value=${password} onInput=${e => setPassword(e.target.value)} /></label>
    ${error && html`<p class="small" style="color:var(--error);margin-bottom:0">${error}</p>`}
    <div class="row" style="justify-content:flex-end;margin-top:10px"><button class="btn" disabled=${password.length < 6 || busy}>Enregistrer</button></div>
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
        ${askPassword && html`<${NewPasswordCard} onDone=${() => setAskPassword(false)} />`}
        <${ProfileCard} me=${me} />
        ${community.needsTerms && html`<${TermsCard} />`}
        ${me.banned && html`<div class="card" style="border:1px solid var(--error)"><div class="bold" style="color:var(--error)">Compte suspendu jusqu'au ${when(me.banned.until, 'long')}</div>
          ${me.banned.reason && html`<p class="small">Raison : ${me.banned.reason}</p>`}<p class="small muted" style="margin-bottom:0">Tu peux toujours lire les recettes et utiliser tes données, mais pas publier, noter ni commenter.</p></div>`}
        ${community.staff && html`<div class="card" style="padding:0"><${MenuRow} n="flag" color=${C.error} title="Modération" subtitle="Signalements, recettes et commentaires masqués" onClick=${() => ui.push({ name: 'moderation' })} /></div>`}
        <${ConnectionsCard} />
      </div>
      <div class="col">
        <${SyncCard} />
        <${DangerZone} />
      </div>
    </div>
  </div>`
}

function ProfileCard({ me }) {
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
      <button class="btn text" onClick=${() => { community.signOut(); ui.say('Déconnecté') }}><${Icon} n="logout" size=${18} />Se déconnecter</button></div>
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
    <div class="row"><${Badge} n="locate" color=${C.violet} /><div class="grow"><div class="bold">Mes connexions</div><div class="xsmall muted">Date, adresse IP et appareil · gardées 12 mois, pour la sécurité</div></div>
      <button class="btn text" onClick=${() => setOpen(!open)}>${open ? 'Masquer' : 'Voir'}</button></div>
    ${open && (list == null ? html`<${Spinner} size=${22} />` : !list.length ? html`<p class="small muted">Aucune connexion notée.</p>`
      : html`<div class="conn-list">${list.map((c, i) => html`<div class="conn" key=${i}><span>${when(c.created_at)}</span><span class="muted">${{ signup: 'inscription', login: 'connexion', open: 'ouverture' }[c.kind]}</span>
        <span class="mono">${c.ip || '—'}</span><span class="muted">${[c.client, device(c.user_agent)].filter(Boolean).join(' · ')}</span></div>`)}</div>
        <p class="xsmall muted" style="margin-bottom:0">Une connexion que tu ne reconnais pas ? Change ton mot de passe (Se déconnecter › Mot de passe oublié).</p>`)}
  </div>`
}

function SignIn() {
  const [mode, setMode] = useState('login')   // login | create | reset
  const [email, setEmail] = useState(''); const [password, setPassword] = useState(''); const [pseudo, setPseudo] = useState(''); const [terms, setTerms] = useState(false)
  const [busy, setBusy] = useState(false); const [error, setError] = useState(null); const [info, setInfo] = useState(null)
  const create = mode === 'create'
  const ok = /.+@.+\..+/.test(email) && (mode === 'reset' || password.length >= 6) && (!create || (pseudo.trim().length >= 3 && terms))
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
    ${mode !== 'reset' && html`<label class="field"><span class="lab">Mot de passe (6 caractères min.)</span><input type="password" autocomplete=${create ? 'new-password' : 'current-password'} value=${password} onInput=${e => setPassword(e.target.value)} /></label>`}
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
    ${explain && html`<${Dialog} title="Envoyer mes données ?" onClose=${() => setExplain(false)} actions=${html`<button class="btn text" onClick=${() => setExplain(false)}>Annuler</button><button class="btn text" onClick=${enable}>Envoyer</button>`}>
      <p>Une copie de tes données (ce que tu manges, ton poids, ton profil…) sera gardée sur le serveur de Nutrifood (Supabase, en Europe), liée à ton compte.</p>
      <p class="small">Seul ton compte peut la lire par l'appli et le site. L'hébergeur du service peut techniquement y accéder : n'active pas si tu ne le souhaites pas.</p>
      <p class="small">Tu peux arrêter et effacer cette copie à tout moment, ici même.</p></${Dialog}>`}
    ${asking && html`<${Dialog} title="Des données sont déjà sur ton compte" onClose=${() => setAsking(null)} actions=${html`
      <button class="btn text" onClick=${() => choose('device')}>Garder celles de cet appareil</button><button class="btn" onClick=${() => choose('server')}>Reprendre celles du compte</button>`}>
      <p>Une copie envoyée le ${when(asking.updated_at, 'long')}${asking.device ? ` depuis ${asking.device}` : ''} existe déjà.</p>
      <p class="small muted">« Reprendre celles du compte » remplace les données de cet appareil (l'état actuel reste récupérable dans Plus › Sauvegarde). « Garder celles de cet appareil » remplace la copie du compte.</p></${Dialog}>`}
    ${restoreAsk && html`<${Dialog} title="Reprendre cette version ?" onClose=${() => setRestoreAsk(null)} actions=${html`
      <button class="btn text" onClick=${() => setRestoreAsk(null)}>Annuler</button><button class="btn" onClick=${() => restore(restoreAsk)}>Reprendre</button>`}>
      <p>Les données du ${when(restoreAsk.saved_at, 'long')}${restoreAsk.device ? ` (${restoreAsk.device})` : ''} remplacent celles de cet appareil puis du compte.</p>
      <p class="small muted">L'état actuel reste récupérable dans Plus › Sauvegarde › « Revenir à l'état d'avant ».</p></${Dialog}>`}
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
    <p class="xsmall muted" style="margin-bottom:0"><a href="confidentialite.html" target="_blank" rel="noopener">Confidentialité et conditions</a></p>
    ${ask && html`<${Dialog} title=${ask === 'data' ? 'Effacer mes données du serveur ?' : 'Supprimer mon compte ?'} onClose=${() => !busy && setAsk(null)} actions=${html`
      <button class="btn text" disabled=${busy} onClick=${() => setAsk(null)}>Annuler</button>
      <button class="btn text" style="color:var(--error)" disabled=${busy} onClick=${run}>${busy ? 'Un instant…' : ask === 'data' ? 'Effacer' : 'Supprimer'}</button>`}>
      <p>${ask === 'data' ? "La copie de tes données sur le serveur (et ses versions précédentes) sera effacée et l'envoi arrêté. Tout reste sur cet appareil."
        : 'Ton compte, tes recettes publiées, leurs photos, tes j\'aime, notes, commentaires, connexions notées et la copie de tes données seront effacés du serveur. Tout reste sur cet appareil. Irréversible.'}</p></${Dialog}>`}
  </div>`
}

// ---------------------------------------------------------------------------------------------- modération

export function ModerationScreen() {
  const [reports, setReports] = useState(null)
  const [hidden, setHidden] = useState(null)
  const [error, setError] = useState(null)
  const [ban, setBan] = useState(null)
  const load = async () => {
    try {
      const [rep, hid] = await Promise.all([community.reports(), community.hiddenRecipes()])
      hid.forEach(r => data.extra.set(r.id, r))
      setReports(rep); setHidden(hid)
    } catch (e) { setError(e.message) }
  }
  useEffect(() => { load() }, [])
  if (!community.staff) return html`<div class="page"><${TopBar} title="Modération" onBack=${() => ui.back()} /><${Hint}>Réservé aux modérateurs.</${Hint}></div>`
  const act = async (type, id, action) => { try { await community.moderate(type, id, action); ui.say('Fait'); load() } catch (e) { ui.say(e.message) } }
  const groups = {}
  for (const r of reports || []) { const k = r.recipe ? 'recipe:' + r.recipe : 'comment:' + r.comment; (groups[k] ||= []).push(r) }
  return html`<div class="page wide">
    <${TopBar} title="Modération" onBack=${() => ui.back()}><${IconBtn} n="refresh" label="Actualiser" onClick=${load} /></${TopBar}>
    <div class="account-grid pad">
      <div class="col">
        <h2 class="form-title">Signalements en attente</h2>
        ${error && html`<p class="err">${error}</p>`}
        ${reports == null ? html`<${Spinner} />` : !reports.length && html`<${Hint}>Rien à traiter.</${Hint}>`}
        ${Object.entries(groups).map(([k, list]) => { const [type, id] = k.split(':'); return html`<div class="card" key=${k}>
          <div class="row"><${Badge} n=${type === 'recipe' ? 'book' : 'flag'} color=${C.error} size=${36} /><div class="grow"><div class="bold">${type === 'recipe' ? 'Recette' : 'Commentaire'} · ${list.length} signalement${list.length > 1 ? 's' : ''}</div>
            <div class="xsmall muted">${ago(list[0].created_at)}</div></div>
            ${type === 'recipe' && html`<button class="btn text" onClick=${() => ui.push({ name: 'recipe', id: 'c-' + id })}>Voir</button>`}</div>
          <ul class="small">${list.map(r => html`<li key=${r.id}>${r.reason || '(sans raison)'}</li>`)}</ul>
          <div class="row wrap" style="gap:8px"><button class="btn outline" onClick=${() => act(type, id, 'restore')}>Rien à redire</button>
            <button class="btn outline" onClick=${() => act(type, id, 'hide')}>Masquer</button><button class="btn danger" onClick=${() => act(type, id, 'remove')}>Retirer</button></div></div>` })}
      </div>
      <div class="col">
        <h2 class="form-title">Recettes masquées ou retirées</h2>
        ${hidden == null ? html`<${Spinner} />` : !hidden.length && html`<${Hint}>Aucune.</${Hint}>`}
        ${hidden?.map(r => html`<div class="card row" key=${r.id}><${RecipeThumb} r=${r} size=${48} /><div class="grow"><div class="bold clamp2">${r.title}</div>
          <div class="xsmall muted">par ${r.shared.pseudo} · ${r.shared.status === 'hidden' ? 'masquée' : 'retirée'}</div></div>
          <button class="btn text" onClick=${() => ui.push({ name: 'recipe', id: r.id })}>Voir</button>
          <button class="btn text" onClick=${() => act('recipe', r.shared.id, 'restore')}>Rétablir</button>
          <${IconBtn} n="person" label="Suspendre l'auteur" onClick=${() => setBan(r.shared)} /></div>`)}
      </div>
    </div>
    ${ban && html`<${BanDialog} who=${ban} onClose=${() => setBan(null)} />`}
  </div>`
}

function BanDialog({ who, onClose }) {
  const [days, setDays] = useState(7); const [reason, setReason] = useState('')
  const go = async until => { try { await community.ban(who.author, until, reason); ui.say(until ? `${who.pseudo} suspendu` : `${who.pseudo} rétabli`); onClose() } catch (e) { ui.say(e.message) } }
  return html`<${Dialog} title=${`Suspendre ${who.pseudo}`} onClose=${onClose} actions=${html`
    <button class="btn text" onClick=${() => go(null)}>Lever la suspension</button>
    <button class="btn text" style="color:var(--error)" onClick=${() => go(new Date(Date.now() + days * 86400000).toISOString())}>Suspendre</button>`}>
    <${Segmented} options=${[[1, '1 jour'], [7, '7 jours'], [30, '30 jours'], [3650, 'Définitif']]} value=${days} onChange=${setDays} />
    <label class="field"><span class="lab">Raison (visible par la personne)</span><input maxlength="300" value=${reason} onInput=${e => setReason(e.target.value)} /></label>
  </${Dialog}>`
}
