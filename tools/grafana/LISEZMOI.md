# Grafana de Nutrifood

Combien de comptes, combien de personnes se connectent, combien de recettes publiées : http://localhost:3031, sur ce Mac seulement.
Rien n'est ajouté au site ni à l'appli : les chiffres viennent de ce que la base Supabase garde déjà.

## Mise en route (une fois)

1. `tools/grafana/installer.sh sql` : prépare le texte et le met dans le presse-papiers.
2. Supabase › SQL Editor › New query : coller, puis Run.
3. `tools/grafana/installer.sh demarrer` : vérifie l'accès, lance Grafana et l'ouvre.
Aucune connexion à faire pour regarder. Pour modifier : compte `admin`, `tools/grafana/installer.sh mot-de-passe` copie le mot de passe.

Il se relance ensuite tout seul avec Docker (OrbStack). L'arrêter : `docker compose down` dans ce dossier.

## Bien lire les chiffres

- **Seuls les comptes sont comptés.** Nutrifood marche sans compte et sans pistage : les visiteurs non connectés n'apparaissent nulle part.
- **Actif** = a ouvert le site ou l'appli en étant connecté. **Connexion** = s'est connecté (rouvrir en restant connecté n'en est pas une).
- **Recettes** = celles publiées dans Communauté (par jour de création). Celles gardées sur l'appareil ne sont pas envoyées.
- Un compte supprimé disparaît aussi des chiffres passés. Les connexions de plus de 12 mois sont effacées : au-delà, les courbes de visites tombent à zéro.
- **Compter** (en haut) : « Sans l'équipe » retire les administrateurs et modérateurs.

## Ce que Grafana peut voir

Le compte de base `nutrifood_grafana` est en lecture seule et ne lit que le schéma `mesures` (`mesures.sql`) : des totaux par jour
et le titre des recettes publiées. Ni pseudo, ni e-mail, ni adresse IP, ni journal. Tout nouveau chiffre passe par une vue de ce schéma.
Les mots de passe sont dans `.env` (jamais dans Git) ; Supabase ne reçoit que l'empreinte de celui de la base.

Après un changement de `mesures.sql` ou de mot de passe : refaire les étapes 1 à 3.
Tout retirer : `drop schema mesures cascade; drop role nutrifood_grafana;` dans Supabase, puis `docker compose down -v` ici.

Essai sur une base locale : variables `BASE_ADRESSE`, `BASE_COMPTE`, `BASE_TLS` (voir `docker-compose.yml`).
