# Nutrifood sur le web (iPhone, ordinateur)

Le même Nutrifood que l'appli Android, dans un navigateur : recettes (recherche par nom, par ingrédients,
placard), fiche recette et mode cuisine avec minuteurs, journal et objectifs, scanner de codes-barres
(caméra) et fiches Open Food Facts, courses et magasins proches, semaine, profil, conseils, statistiques,
relevé imprimable, sauvegarde (même fichier que l'appli), recettes de la communauté et, avec un compte,
ses données sur le serveur (facultatif). Fonctionne hors connexion une fois ouvert.

Pas d'étape de compilation : des fichiers statiques (Preact + htm et ZXing sont dans `js/vendor`).

## Mettre à jour les données
Après un changement des recettes, de `Aliases.kt`, de la table Ciqual ou de n'importe quel fichier du site :

    node web/tools/build-data.mjs

(copie les données de l'appli, calcule les valeurs des recettes, met à jour la liste et la version du cache
hors connexion dans `sw.js`).

## Héberger
Le dossier `web/` tel quel, sur n'importe quel hébergement statique en **https** (la caméra et le mode hors
connexion l'exigent) : GitHub Pages, Cloudflare Pages…
- Cloudflare Pages : « Create a project » › dépôt GitHub › répertoire de sortie `web`, sans commande de build.
- GitHub Pages : publier le dossier `web` (action « Deploy static content » avec `path: web`).

## Comptes (facultatif)
Renseigner `js/config.js` avec l'adresse du projet Supabase et sa clé **publique** (anon / publishable),
les mêmes que l'appli. Voir `tools/supabase/LISEZMOI.md`. Le réveil tous les 3 jours se fait par
`.github/workflows/supabase-ping.yml` dès que les variables du dépôt `SUPABASE_URL` et `SUPABASE_KEY` existent.

## Tester en local
    cd web && python3 -m http.server 8765   →  http://localhost:8765

## Ce qui reste propre à l'appli Android
Reconnaissance d'un plat en photo, import depuis un lien (les sites de recettes bloquent la lecture par un
autre site), ajout d'un produit à Open Food Facts (ici : lien vers leur site), Santé Connect, sauvegarde
automatique dans un dossier, envoi chiffré du relevé.
