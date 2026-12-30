/*
 * Nutrifood hors connexion : le site, les recettes et la table Ciqual sont gardés dans le navigateur.
 * VERSION et FILES sont écrits par tools/build-data.mjs (à relancer après chaque modification du site).
 */
const VERSION = 'ce6401cb1480'
const FILES = ["./","confidentialite.html","css/app.css","data/ciqual.tsv.gz","data/facts.json.gz","data/recipes-alias.json","data/recipes.json.gz","icons/drapeaux.svg","icons/favicon.svg","icons/icon-180.png","icons/icon-192.png","icons/icon-512.png","js/aliases.gen.js","js/app-state.js","js/app.js","js/boot.js","js/community.js","js/config.js","js/core.js","js/cuisines.gen.js","js/data.js","js/dietwords.gen.js","js/phrase.gen.js","js/phrase.js","js/recipe-form.js","js/shortcuts.js","js/store.js","js/sync.js","js/theme.js","js/ui/community.js","js/ui/edit-recipe.js","js/ui/journal.js","js/ui/kit.js","js/ui/more.js","js/ui/recipes.js","js/ui/scan.js","js/ui/shopping.js","js/ui/stats.js","js/vendor/preact-htm.js","js/vendor/zxing.min.js","js/weights.gen.js","manifest.webmanifest"]
const SHELL = 'nutrifood-' + VERSION
const IMAGES = 'nutrifood-images-2'
const MAX_IMAGES = 400

self.addEventListener('install', e => {
  e.waitUntil(caches.open(SHELL).then(c => c.addAll(FILES)).then(() => self.skipWaiting()))
})

self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k.startsWith('nutrifood-') && k !== SHELL && k !== IMAGES).map(k => caches.delete(k))))
    .then(() => self.clients.claim()))
})

async function trim(cache) {
  const keys = await cache.keys()
  for (let i = 0; i < keys.length - MAX_IMAGES; i++) await cache.delete(keys[i])
}

self.addEventListener('fetch', e => {
  const req = e.request
  if (req.method !== 'GET') return
  const url = new URL(req.url)
  // Le site : depuis le cache (mis à jour à chaque nouvelle version), sinon le réseau
  if (url.origin === location.origin) {
    e.respondWith(caches.open(SHELL).then(async c => {
      const hit = await c.match(req, { ignoreSearch: true }) || (req.mode === 'navigate' ? await c.match('./') : null)
      if (hit) return hit
      return fetch(req)
    }))
    return
  }
  // Photos des recettes et des produits : gardées pour l'affichage sans réseau
  if (req.destination === 'image' && /(^|\.)(wikimedia\.org|openfoodfacts\.org|supabase\.co)$/.test(url.hostname)) {
    e.respondWith(caches.open(IMAGES).then(async c => {
      const hit = await c.match(req)
      if (hit) return hit
      try {
        // Réponse lisible (cors) : seule une vraie photo est gardée. Sinon un refus passager de Wikimedia
        // serait gardé comme une photo, et la recette resterait sans image.
        const res = await fetch(req.url, { mode: 'cors', credentials: 'omit' }).catch(() => fetch(req))
        if (res.ok) { c.put(req, res.clone()); trim(c) }
        return res
      } catch { return Response.error() }
    }))
  }
})
