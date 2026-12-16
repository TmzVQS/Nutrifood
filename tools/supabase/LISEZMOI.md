# Comptes et recettes de la communauté (Supabase, offre gratuite)

## Mise en route (une fois)

1. Sur https://supabase.com : « Start your project », se connecter (GitHub ou e-mail), « New project »
   (nom : nutrifood, région : Europe (Paris ou Francfort), mot de passe de la base : le garder, voir « Sauvegardes »).
2. Database › Extensions : activer **pg_cron** (efface tout seul les connexions de plus de 12 mois).
3. SQL Editor › New query : coller tout `schema.sql`, puis « Run ». Il peut être relancé sans risque
   après chaque mise à jour (il ne recrée que ce qui manque et met à jour fonctions et règles).
4. Project Settings › API (ou « Connect ») : copier la **Project URL** et la clé **anon / publishable**.
   Ne jamais donner la clé `service_role` / secret.
5. Les mettre :
   - dans `gradle.properties` (appli Android) :
     `nutrifoodSupabaseUrl=https://xxxx.supabase.co` et `nutrifoodSupabaseKey=sb_publishable_…`
   - dans `web/js/config.js` (site) : `supabaseUrl` et `supabaseKey`.
6. Authentication › Providers › Email : laisser « Confirm email » activé (anti-spam, l'adresse est vérifiée).
   Authentication › URL Configuration : mettre l'adresse du site en « Site URL » (lien de validation et de
   mot de passe oublié). Authentication › Emails : traduire les modèles d'e-mails en français si besoin.
7. Se donner le rôle d'administrateur, après avoir créé son compte depuis l'appli ou le site :
   Table Editor › profiles › sa ligne › `role` = `admin` (ou dans SQL Editor :
   `update profiles set role = 'admin' where pseudo = 'MonPseudo';`). Un administrateur peut ensuite nommer
   des modérateurs (fonction `set_role`), et voir tous les comptes avec `select * from admin_accounts();`.
8. Compléter `web/confidentialite.html` (les passages surlignés : responsable, contact, hébergeur, date).

Offre gratuite : 500 Mo de base (des dizaines de milliers de recettes en texte), 1 Go de photos
(environ 6 000 photos à ~150 Ko), 50 000 comptes. Le projet se met en pause après 7 jours sans
aucune visite : la sauvegarde de chaque nuit (ci-dessous) suffit à le garder éveillé, sinon on le relance
d'un clic dans le tableau de bord.

## Ce que contient la base

| Table | Contenu |
|---|---|
| `auth.users` (Supabase) | e-mail, mot de passe chiffré, validation, dates |
| `profiles` | pseudo (unique, sans tenir compte des majuscules), rôle (user / moderator / admin), conditions acceptées (version, date), suspension (jusqu'à, raison), dernière visite |
| `login_events` | chaque inscription, connexion et ouverture (au plus 1 par heure) : IP (lue par le serveur), navigateur, appli ou site ; **effacées après 12 mois** |
| `recipes` | une recette par ligne : titre, description, personnes, durée, type, cuisine, étiquettes, ingrédients, étapes, conseils, source, état (brouillon / publiée / masquée / retirée), signalements, nombre de modifications, dates ; recherche en français (sans accents, pluriels) |
| `recipe_photos` | jusqu'à 6 photos par recette (fichier dans le stockage `photos`, ordre, taille) |
| `recipe_likes`, `recipe_ratings`, `recipe_comments` | j'aime, notes de 1 à 5 (pas sur sa propre recette), commentaires |
| `reports` | signalements (recette ou commentaire) ; 3 signalements = masqué en attendant la modération |
| `moderation_log` | qui a masqué, rétabli, retiré, suspendu quoi, et quand |
| `user_data` + `user_data_history` | copie facultative des données de l'appli (format du fichier de sauvegarde) + ses 5 versions précédentes |

Vue de lecture `recipe_cards` : une recette au format de l'appli, avec pseudo, photos, j'aime, note moyenne,
nombre de commentaires, et si moi je l'aime / ma note. Publication par `publish_recipe(data)` et
`update_recipe(id, data)` (la recette au format de l'appli, découpée en colonnes par le serveur).

Sécurité : chaque table est protégée par ligne (chacun ne modifie que ce qui est à lui ; e-mails, IP, rôles
et suspensions ne sont jamais lisibles par les autres). Le propriétaire du projet voit tout dans le tableau
de bord, y compris la copie des données que les utilisateurs ont choisi d'envoyer : c'est dit à
l'utilisateur avant qu'il l'active, et dans `web/confidentialite.html`.
Supprimer un compte efface tout ce qui lui est lié (recettes, photos, j'aime, notes, commentaires,
données, connexions).

## Sauvegardes (sur ce Mac, vers le NAS)

Scripts dans `scripts/supabase/`. Ils lisent deux secrets dans le trousseau du Mac (rien n'est écrit en clair).
À créer une fois, dans le Terminal :

    # Adresse de la base : Supabase › Connect › « Session pooler » (URI), avec le mot de passe de la base
    security add-generic-password -a nutrifood -s nutrifood-supabase-db -w 'postgresql://postgres.xxxx:MOTDEPASSE@aws-0-eu-west-3.pooler.supabase.com:5432/postgres'
    # Phrase de passe qui chiffre les archives (la noter aussi ailleurs : sans elle, pas de restauration)
    security add-generic-password -a nutrifood -s nutrifood-sauvegarde -w 'une longue phrase de passe'

- `sauvegarde-base.sh` : une sauvegarde complète tout de suite (comptes avec leurs mots de passe chiffrés,
  toutes les tables, photos), chiffrée (AES-256), dans `Sauvegarde/Nutrifood` du NAS (`~/NAS/nas.conf`).
  Garde les 14 dernières, un dimanche par semaine sur 8 semaines, un 1er du mois sur 12 mois.
- `sauvegarde-auto.sh installer` : la lance chaque nuit à 4 h 15 (après la sauvegarde du NAS ;
  `installer 5` pour 5 h 15). Si le Mac dort à cette heure-là, elle se fait à son réveil. Si le disque du NAS
  n'est pas branché, elle échoue proprement (journal : `~/Library/Logs/Nutrifood-sauvegarde.log`).
  `sauvegarde-auto.sh etat` pour voir la dernière, `retirer` pour l'arrêter.
- `restaurer-base.sh <archive>` : remet une sauvegarde, dans le même projet ou un **nouveau** (déménagement) :
  1. nouveau projet Supabase, activer pg_cron ;
  2. mettre son adresse dans le trousseau : `security add-generic-password -a nutrifood -s nutrifood-restauration-db -w 'postgresql://…'`
     (sinon le script utilise `nutrifood-supabase-db`) ;
  3. pour renvoyer les photos, sa clé **service_role** dans le trousseau, uniquement le temps de la restauration :
     `security add-generic-password -a nutrifood -s nutrifood-supabase-service -w 'sb_secret_…'`
     (ensuite : `security delete-generic-password -a nutrifood -s nutrifood-supabase-service`) ;
  4. `scripts/supabase/restaurer-base.sh "/Volumes/Save Disk MSI/Sauvegarde/Nutrifood/Nutrifood-….tar.gz.enc"`
     (`--remplacer` si le projet contient déjà des comptes, `--sans-photos` pour les ignorer).
  Les utilisateurs gardent leur mot de passe. Changer ensuite l'adresse et la clé dans l'appli et le site.
  Sur un PostgreSQL ordinaire (hors Supabase), seules les tables `public` sont utiles : les comptes
  dépendent du système de connexion de Supabase.

Testés sur une base locale : sauvegarde, restauration dans une base vide, restauration avec `--remplacer`,
mauvaise phrase de passe refusée, rétention.
