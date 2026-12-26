// Thème appliqué avant l'affichage (pas d'éclair blanc en mode sombre). Fichier à part : aucun script n'est permis
// dans la page elle-même (voir _headers), donc un texte piégé ne peut rien exécuter.
(function () { var t = localStorage.getItem('nutrifood-theme') || 'auto'
  var dark = t === 'dark' || (t === 'auto' && matchMedia('(prefers-color-scheme: dark)').matches)
  document.documentElement.dataset.theme = dark ? 'dark' : 'light' })()
