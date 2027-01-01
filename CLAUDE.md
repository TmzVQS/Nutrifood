# NutriFood — notes pour reprendre

Appli Android (Compose), dépôt public TmzVQS/Nutrifood. Répondre en français. Commit + push + publier chaque version sans demander, signé TmzVQS, jamais de ligne Co-Authored-By.

## Commandes
- Publier : `JAVA_HOME=/opt/homebrew/opt/openjdk@21 scripts/release.sh X.Y.Z "notes"` (refuse si des fichiers ne sont pas commités).
- Tests : `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew -q :app:testDebugUnitTest --rerun`
  - `RecipesDiagTest` → `app/build/recipes-diag.txt` (kcal par recette ; variable `RECIPES=fichier.dat` pour tester un autre jeu).
  - `PantryTest` → `app/build/pantry.txt` (placard : « riz seul » ne doit rien proposer qui manque).
- Tests de bout en bout sans toucher au vrai serveur : copie locale de Supabase (`brew install supabase/tap/supabase`, Docker OrbStack). Dans un dossier temporaire : `supabase init`, puis dans `supabase/config.jsonc` : port API 55321 (54321 est pris par CleanMyMac), `enable_confirmations` true, crochet `before_user_created` → `pg-functions://postgres/public/hook_before_user_created` ; `supabase start -x edge-runtime,vector,logflare` ; charger `tools/supabase/schema.sql` (psql port 54322). Appli : `assembleDebug -PnutrifoodSupabaseUrl=http://127.0.0.1:55321 -PnutrifoodSupabaseKey=<clé publishable locale>`, `adb reverse tcp:55321 tcp:55321` (le http local n'est permis qu'en debug : `app/src/debug`). E-mails lus dans Mailpit (http://127.0.0.1:54324). Comptes de test créés là seulement. À la fin : `supabase stop --no-backup`.
- Émulateur : AVD `monivie` (`~/Library/Android/sdk/emulator/emulator -avd monivie -no-window`), paquet debug `app.nutrifood.debug`. Arrêter Ollama avant (mémoire).

## État (30/12/2026) — dernière version publiée : 2.4.0
- Recettes (`app/src/main/assets/recipes.dat`, JSON gzip) : 6 572 recettes (18 retirées en 1.1.49 : placenta, cannabis, tortue, aileron de requin, chien…), toutes les étrangères (es/it/de/en) retraduites par IA locale, 350 doublons retirés (`recipes-alias.json` : ancien id → id gardé, utilisé par `RecipeStore.get` et les favoris).
  - Titres es/it/de : nom d'origine gardé en titre, traduction dans `at` (affichée « ≈ … », cherchable). Titres en : traduits.
  - Kcal fiables pour 4 466 recettes, médiane 325 kcal/part (un ingrédient principal sans quantité = pas de chiffres plutôt que des chiffres faux).
- Open Food Facts : ajout d'un produit inconnu + correction d'une fiche (depuis 1.1.20, `net/OffContribute.kt`, `ui/OffAdd.kt`). Jamais testé de bout en bout (il faut le compte OFF de l'utilisateur ; ne jamais saisir son mot de passe).
- Placard « uniquement ce que j'ai » (1.1.22) et retour arrière qui garde l'écran (1.1.23) : faits.

- **Idées du jour** (`Advice.recipes`, `data/Advice.kt` et `core.js`, à garder identiques) : réserve des 60 à 300 recettes les plus adaptées, tirage selon jour + graine de l'appareil (`reglages/idees`, `nutrifood-idees` sur le site). Même liste toute la journée, une autre le lendemain, différente d'une personne à l'autre. Pas de dessert, sauce, boisson ni pain.
- **Mots des allergènes et régimes** : une seule table, `data/DietWords.kt` (copiée vers `web/js/dietwords.gen.js` par `build-data.mjs`). Un oubli peut être dangereux pour une personne allergique : dans le doute, signaler. Après un changement : augmenter `CALC_VERSION`, `MAJ_VALEURS=1` + `*ValeursTest`, `node web/tools/build-data.mjs`.

## Nutrifood 2.0 (18/12/2026)
- **Vitamines et minéraux** : 11 micronutriments (`Micro` dans `data/Food.kt`, clé JSON `"m"` des valeurs). `ciqual.dat` a 11 colonnes de plus, refaites par `tools/ciqual/ajoute-vitamines.py <ciqual-anses-2020.json> <ciqual.dat d'origine> <sortie>` (données : API publique `https://ciqual.anses.fr/esearch/aliments/_search`, POST `{"from":0,"size":4000}` ; copie dans `~/Downloads/APPS/Nutrifood-recettes/ciqual-anses-2020.json`). Le site ANSES était encore en 2020 ; l'entrepôt de la version suivante (doi:10.57745/RDMHWY) était en maintenance : à refaire quand il rouvre. Les lignes cassées de la source (moins de 12 colonnes) restent telles quelles. Micros des recettes précalculés sur le Mac : `assets/micros.dat` (`ValeursTest.microsLivresAJour`, `MAJ_VALEURS=1`). Repères ANSES et analyse : `data/Micros.kt` ; écran `ui/MicrosScreen.kt`, aussi dans le relevé PDF.
- **Menu de la semaine** : `data/MenuPlanner.kt` (filtre : plats et soupes fiables 200–1100 kcal, allergies, régime, temps ; score : calories et protéines visées, placard, manques en micronutriments, tirage ; variété : pas la même recette ni le même plat, pas le même premier mot ni le même « principal » (viande, poisson, lentilles, pois chiches, œufs, tofu…) deux jours de suite, 3 fois au plus par semaine). Exemple écrit par `V2Test.sampleMenu` dans `app/build/menu.txt`. Courses qui suivent le menu : réglage `semaineCourses`, lignes « Semaine du … · titre ».
- **Widgets** (`widget/DayWidget.kt`, RemoteViews sans Glance, depuis 2.0.1 : Eau 1×1 `WaterWidget`, Calories 1×1–2×2 `RingWidget`, Raccourcis 4×1 `BarWidget`, Mon jour 4×2 `DayWidget`, Ma journée 4×4 `BigWidget` avec repas du jour et repas prévu ; base commune `NutriWidget`, `DayWidgets.ids` = tous les modèles ; titre du repas prévu pris dans les recettes si déjà chargées, sinon dernier titre retenu (préférences `widget`), jamais de chargement des recettes pour un widget) : `updatePeriodMillis=0`, redessiné par `AppViewModel.changed()` et `Goals.set()`, alarme RTC non réveillante juste après minuit. Ne jamais ajouter de mise à jour périodique.
- **Santé Connect** (`data/Health.kt`) : écriture des repas (jours changés seulement, empreinte par jour dans les préférences `sante`, 5 s après un changement), activité lue au plus toutes les 15 min appli ouverte ; bonus = moitié de l'activité au-delà du niveau habituel, 800 kcal au plus. L'écran de Santé Connect n'affiche pas la ligne « Protéines » d'un repas, mais elles sont bien enregistrées : `HealthWriteTest` (instrumenté, autorisation de lecture dans `app/src/debug` seulement) écrit un repas puis le relit (protéines, glucides, lipides, énergie, fer, B12).
- **Repas habituels, « comme hier », eau** : tables `habit` et `water` (base v3). Sauvegarde **v2** (`Backup.VERSION`), lit toujours la v1 ; le site (`web/js/store.js`) garde ces tables telles quelles (`store.extra`) pour la synchro.
- **Tableau nutritionnel en photo** : Tesseract4Android (JitPack, Apache-2.0) + `assets/tessdata/fra.traineddata` (tessdata_fast). `ocr/LabelReader.kt` (moteur créé puis libéré pour chaque photo), analyse du texte `data/NutritionLabel.kt` (tests `NutritionLabelTest`, et `LabelReaderTest` instrumenté sur l'émulateur : ~0,25 s). Attention : `connectedDebugAndroidTest` désinstalle l'appli debug (données de l'émulateur perdues).
- **IzzyOnDroid / F-Droid** : fiches dans `fastlane/metadata/android/` (changelog `changelogs/<versionCode>.txt`, versionCode = a×10000+b×100+c) ; mode d'emploi et texte de demande dans `fastlane/INCLUSION.md` (la demande se fait avec le compte GitLab de l'utilisateur). Installée par un magasin libre, l'appli ne vérifie plus GitHub d'elle-même (`Updater.fromStore`).

## En attente de l'utilisateur
- **Demande d'inclusion IzzyOnDroid** : voir `fastlane/INCLUSION.md`.
- **Comptes et recettes communautaires (Supabase, gratuit)** : EN SERVICE depuis 1.1.33. Projet « TmzVQS's Project » (id `gcuvdjpjqsmxuqhumnqb`, Irlande), adresse + clé publishable dans `gradle.properties` et `web/js/config.js`. Schéma v2 `tools/supabase/schema.sql` appliqué (avec la liste des messageries acceptées `allowed_email_domains`, le crochet « Before User Created » activé, et les fonctions du panneau d'administration `admin_*`) (relançable ; il accorde explicitement les droits des tables car les nouveaux projets Supabase n'en donnent plus par défaut). Auth : Site URL = adresse du site, liens d'e-mail gérés par le site (`community.readLink`, nouveau mot de passe dans Mon compte). Mode d'emploi : `tools/supabase/LISEZMOI.md`.
  - Ne jamais utiliser ni demander la clé service_role/secret (sauf restauration, faite par l'utilisateur).
  - E-mails : SMTP Brevo (compte sur l'adresse d'expéditeur, clé SMTP « Supabase » sans expiration, collée par l'utilisateur), expéditeur « Nutrifood Apps » sur une adresse hotmail.com dédiée (pas Proton : DMARC strict), modèles d'e-mails traduits en français. Ne jamais activer le blocage IP des clés SMTP chez Brevo.
  - Panneau d'administration sur le site (Profil › Mon compte › Administration, écran `moderation` = `AdminScreen`) : aperçu, signalements, masqués, comptes (admin), journal. TmzVQS est admin.
  - Propositions de correction (site et appli, bouton crayon sur une recette qu'on n'a pas écrite) : table `suggestions`, relues dans Administration › Propositions. Acceptées : recette de base → `base_overrides` (appliquée au démarrage par le site `data.applyOverrides` et l'appli `RecipeStore.setOverrides`, fichier `corrections.json`) ; recette partagée → modifiée directement. Avant une version : `python3 scripts/supabase/integrer-corrections.py` (les inscrit dans recipes.dat) puis `node web/tools/build-data.mjs`.
  - Reste à l'utilisateur : mot de passe de la base dans le trousseau pour les sauvegardes.
  - Sauvegardes sur le Mac vers le NAS : `scripts/supabase/sauvegarde-base.sh`, `restaurer-base.sh`, `sauvegarde-auto.sh installer` (LaunchAgent `com.tmzvqs.nutrifood.sauvegarde-base`, 4 h 15). Secrets dans le trousseau (créés par l'utilisateur, ne jamais lancer `security find-generic-password` soi-même).
  - Synchro des données personnelles (`user_data`) : site (`web/js/sync.js`) et appli (`data/Sync.kt`, depuis 1.1.31 : reprise à l'ouverture, envoi 4 s après un changement et en quittant). Testée en 1.1.51 sur une copie locale de Supabase : site ↔ site, site ↔ appli (émulateur), hors ligne puis retour, horloge en retard, effacer mes données, supprimer le compte. Pour tester le site en local : copie de `web/` avec `config.js` sur `http://127.0.0.1:55321` et `community.available` autorisant `http:` (copie seulement). Corrigé en 1.1.51 : la date de la copie vient de l'horloge de l'appareil, donc on compare l'égalité (`Sync.changedElsewhere`), jamais l'ordre. Pas encore testée contre le vrai serveur.
- **Grafana** (`tools/grafana/`, mode d'emploi dans son `LISEZMOI.md`) : sur ce Mac, http://localhost:3031. Lit seulement les totaux du schéma `mesures` (`mesures.sql`, collé dans Supabase par l'utilisateur) avec le compte `nutrifood_grafana` ; tout nouveau chiffre = une vue dans ce schéma, jamais un droit direct sur une table.
- **Site web (PWA)** dans `web/`, en ligne sur Cloudflare Pages : https://nutrifood-p8m.pages.dev (projet `nutrifood`, envoi direct : zip du contenu de `web/` sans `tools/` ni `LISEZMOI.md`, glissé dans Workers & Pages › nutrifood › Create deployment). `web/confidentialite.html` : complétée (responsable TmzVQS, contact = adresse d expédition Nutrifood). Après toute modification du site : `node web/tools/build-data.mjs` (liste du cache hors connexion), puis republier. Réveil Supabase tous les 3 jours par GitHub Actions (`.github/workflows/supabase-ping.yml`, variables du dépôt SUPABASE_URL et SUPABASE_KEY = clé publishable).

## Chaîne de traduction des recettes
Dossier de travail durable : `~/Downloads/APPS/Nutrifood-recettes/work/` (copie des scripts dans `tools/recettes/`).
- `nf/parsed.json` : recettes Wikibooks découpées. Segments = clés `"lang\ttexte"`.
- `llm_tr.py [langues]` : traduction par Ollama + `mistral-nemo` (`ollama serve` doit tourner), sortie `nf/llm.json`, reprise possible (~20 s/recette).
- `llm_fix.py` (avec `FIX_OUT=nf/llm_fix.json`) : refait les recettes échouées ou avec « nous/on ».
- `llm_imper.py`, `llm_mixed.py` : réécrivent les étapes restées avec « nous » ou en anglais → `nf/llm_imper.json` (priorité maximale).
- `nf2/step_fix.json` : corrections d'étapes faites à la main (id, n° d'étape).
- `nf2/assemble.py` : fusionne tout (llm.json < llm_fix.json < llm_imper.json < traductions Apple d'avant), glossaire, retrait des pages modèles et doublons (3 passes sans enchaînement : titre, nom traduit, ingrédients), écrit `nf2/recipes.new.json` + `nf2/recipes-alias.json`.
- Installer : `gzip -9 -c nf2/recipes.new.json > ~/Downloads/APPS/Nutrifood/app/src/main/assets/recipes.dat` et copier `recipes-alias.json` dans les assets.

## Photos des recettes sans image (1.1.35)
Dossier `~/Downloads/APPS/Nutrifood-recettes/work/img/` (copie des scripts dans `tools/recettes/`) : `dishes.py` (plats Wikidata avec image, par SPARQL) → `match.py` (titre ↔ nom du plat) → `fetch_thumbs.py` (vignettes upload.wikimedia.org) → `classify.swift` (étiquettes Vision de macOS, compiler avec `swiftc -O`) → `select.py` (garde le plat reconnu ; variantes partielles seulement si les mots en plus sont des qualificatifs ; `block.json` = refusées à la relecture ; planche `review.html`). 125 photos ajoutées, relues une à une ; les correspondances partielles donnaient trop d'erreurs (variante différente, bouteilles de marque).

## Une photo pour chaque recette (1.1.44)
Dossier `~/Downloads/APPS/Nutrifood-recettes/work/img2/` (copie des scripts dans `tools/recettes/photos/`). 4 150 recettes n'avaient pas de photo dans les livres d'origine.
- `search.py` (recherche Commons, lente : une seule copie à la fois, sinon 429) et `fetch.py pool|cands` (vignettes) → `embed.py` (empreintes SigLIP2) → `match2.py` (nom, ingrédients et type de plat ↔ photo) → `choix.json` ; `sheet.py` = planches de relecture ; `corrections.py` puis `corr2.py`, `corr3.py` (les 4 150 relues une à une) = remplacements décidés à l’œil ; `apply.py` écrit `recipes.dat`.
- 1.1.50 : tri automatique « est-ce de la nourriture ? » (SigLIP, textes « carte, bâtiment, tableau, personne… ») sur toutes les photos, 55 photos fausses remplacées (beaucoup venaient des pages d'origine). Test `AuditTest.photosShowFood`.
- Champ `ill: 1` (`similar` dans le code) = photo d'un plat semblable : la fiche l'écrit sous la photo. Ne jamais retirer cette mention.
- Photos chargées directement sur `thumb.wikimedia.org` (tailles permises : 250, 500, 960, 1280), repli sur Special:FilePath.
- Après tout changement de `recipes.dat` : `MAJ_VALEURS=1 … --tests "*ValeursTest"`, puis `node web/tools/build-data.mjs`.

## Audit « vrais utilisateurs » (1.1.49)
- Tests sur les vraies données : `app/src/test/…/AuditTest.kt` (idées et aliments conseillés pour chaque régime et chacune des 14 allergies, étiquettes jamais contradictoires, textes propres, valeurs plausibles, objectifs recalculés à la main). Côté site : `web/tools/verif-site.mjs`, lancé par `build-data.mjs` (mêmes cas en JavaScript).
- Textes des recettes : `tools/recettes/photos/textes/` (copie de `~/Downloads/APPS/Nutrifood-recettes/work/img2/textes/`), appliqués par `apply.py` (lancé depuis son dossier) : `regles.txt` (remplacements), `lignes-main5.txt` (`id|iN|ancien=>nouveau`, `id|sN|=texte entier`, `id|p|` pour l'astuce), `ajouts.txt` (ingrédients oubliés, dont les allergènes cités seulement dans les étapes : on les AJOUTE à la liste, l'appli ne lit pas les étapes), `suites.txt` (étapes perdues), `titres-*.txt`, `divers.json` (types ; « Base » = préparation de base, jamais proposée en idée).
- Poids des unités et pièces : `data/Weights.kt` seulement (copié dans `web/js/weights.gen.js`).
- Objectifs : « perdre » ne dépasse jamais la dépense, pas de régime avant 18 ans, protéines au poids de référence (IMC 25) en cas de surpoids.

## Phrases et ticket de caisse (branche ia-locale, sans modèle ajouté)
- **Une seule table de mots** : `data/PhraseWords.kt` (copiée vers `web/js/phrase.gen.js` par `build-data.mjs`). Logique jumelle : `data/RecipePhrase.kt` + `data/MealPhrase.kt` ↔ `web/js/phrase.js`, à garder identiques.
- Parité : phrases dans `web/tools/phrases-recettes.txt` et `phrases-repas.txt`, référence `phrases-ref.json` écrite par `MAJ_PHRASES=1 … --tests "*PhraseParityTest"`, puis relue par `build-data.mjs`. Après tout changement de table, de logique ou de `recipes.dat` : relire les différences de la référence, puis la refaire.
- **Recherche par phrase** (Recettes › Par nom) : les résultats par nom restent en premier, inchangés. Trois réponses par demande (oui, non, pas précisé) : « pas précisé » va dans « À vérifier », jamais affirmé. Allergènes : `Dietary` + nom traduit + étapes, dans le doute exclus ; un « sans … » pas compris est signalé en rouge.
- **`assets/etapes.dat`** : ce que disent les étapes (four, chaud, durée, allergènes), lu d'avance sur le Mac ; refait par la même commande `MAJ_PHRASES=1` (`stepsUpToDate`), à relancer après tout changement de `recipes.dat` ou `DietWords`. Une recette modifiée est relue sur place. `Text.norm` est écrit à la main : les expressions régulières répétées sont très lentes sur Android (la 1re phrase prenait plus de 10 s). `PhraseSpeedTest` le surveille sur l'émulateur.
- **Repas en une phrase** (Ajouter un aliment) : écran `MealCheck`, rien d'enregistré avant validation ; aliment inconnu ou sans quantité = montré, pas compté.
- **Ticket de caisse** (appli, Mon placard) : `LabelReader.text(receipt = true)` (bloc unique : sinon Tesseract sépare la colonne des prix) puis `data/Receipt.kt`. Coché seulement si sûr ; photo effacée après lecture. Tests : `ReceiptTest`, et `ReceiptReaderTest` sur l'émulateur (tickets inventés).

## Organisation des écrans (refonte 2.0.3, appli et site identiques)
- **Une chose = un seul endroit.** Recettes : raccourcis Ma semaine, Mes recettes, Mon placard, Communauté. Profil : compte, santé, aide et réglages seulement (ne rien y remettre de la cuisine).
- **Mon compte** est une page à part (`ui/Account.kt`, `Screen.Account(thenBack)`), jamais une fenêtre au-dessus de Communauté. `thenBack` : retour d'où l'on vient après connexion (publier, noter, commenter, corriger).
- **Communauté** : liste gardée dans `vm.shared` (retour sans recharger), fiche en pleine page `Screen.SharedRecipe`. Vide sur le vrai serveur au 24/12/2026.
- **Journal** : résumé, repas, eau, conseils. « Prévu : … » note le repas de Ma semaine en un geste.
- **Ajouter un aliment** : un seul champ (produits scannés, aliments, recettes fiables) ; `Screen.ScanFor(jour, repas)` scanne pour ce repas puis `vm.closeScan()` revient au journal. Pièces proposées : `data/Portions.kt`.
- Écrans avec compte testables sans Supabase : petit faux serveur HTTP local + `-PnutrifoodSupabaseUrl=http://127.0.0.1:<port>`.

## Allure de l'appli Android : la même que le site (2.2.0)
- Briques dans `ui/Bricks.kt` (boutons, `AlertDialog` = feuille du bas, `Alert` = petite confirmation centrée, `Stepper`, `Choices`, `GroupRow`, `MoreMenu`, `TitledList`, champs), `ui/Kit.kt` (couleurs, `NutriCard`, `MenuCard`, `MenuRow`, `SwitchRow`, `Segmented`) et `ui/Shell.kt` (barre flottante en verre, colonne à partir de 840 dp, messages).
- Elles portent les noms de Material exprès : ne jamais importer `Button`, `AlertDialog`, `TopAppBar`, `Switch`, `TextButton`… depuis `androidx.compose.material3`.
- Onglets : listes dans `TitledList` (place laissée en bas par `LocalBottomPad`). Actions secondaires d'une recette (corriger, publier, modifier, supprimer) dans le menu •••.
- Thème : `vm.theme` (« auto », « light », « dark », préférence `theme`), aussi suivi par `CarnetTheme`. Widgets : `values*/widget_colors.xml` reprend les couleurs de `Kit.kt`.
- Icônes et polices libres seulement. Dans les textes publics, décrire l'allure (grands titres, cartes, barre flottante), jamais par comparaison à une marque. L'aperçu caméra met environ 3 s à apparaître sur l'émulateur (noir avant) : normal.

## Cuisines du monde (2.3.0, appli et site identiques)
- **Une seule table** : `data/Cuisines.kt` (nom dans les recettes | code du pays | nom affiché | couleur de tuile), copiée vers `web/js/cuisines.gen.js`. Région ou tradition = code vide, globe, jamais dans les 6 tuiles. Toute nouvelle cuisine dans `recipes.dat` doit y être (`CuisinesTest`).
- **Drapeaux dessinés** (`assets/drapeaux.txt`, Twemoji CC BY 4.0, crédit dans À propos) faits par `tools/drapeaux/convertir.py`, copiés vers `web/icons/drapeaux.svg`. Pas d'émojis : Windows ne les affiche pas.
- 6 pays (5 recettes au moins) tirés à chaque ouverture, puis fixes. 2 ou 4 colonnes, jamais 3 : 6 + une tuile double = 8 cases.

## Ajouter une recette (2.4.0, appli et site identiques)
- Parcours guidé pour quelqu'un qui n'y connaît rien : une question par page (plat, ingrédients, préparation, vérifier), une fenêtre par ingrédient ou étape. Jamais de code à connaître (« # », une ligne = …) ni de bouton gris sans explication : un message dit ce qui manque.
- Écrans : `ui/EditRecipe.kt` ↔ `web/js/ui/edit-recipe.js`. Phrases : `data/RecipeForm.kt` ↔ `web/js/recipe-form.js`, jumeaux, mêmes cas dans `RecipeFormTest` et `verif-site.mjs`.
- **Format des recettes inchangé** : le minuteur choisi s'écrit dans l'étape (« Mettre au four (35 min). »), relu par `Quantities.durations` en cuisine et séparé de la phrase à la modification.
- Brouillon gardé à chaque changement (préférences `brouillon` / `localStorage` `nutrifood-brouillon`, `:id` pour une modification), repris par « Finir ma recette ».

## Allure du site (25/12/2026)
- Onglets : Journal, Recettes, Courses, Profil, et Scanner à part (barre flottante sur téléphone, colonne à partir de 900 px). « Profil » remplace « Plus » : compte, santé, réglages ; la cuisine reste dans Recettes (`Library`). Retoucher Recettes en haut de page ramène à son accueil (`ui.onRoot`).
- Briques dans `web/js/ui/kit.js` : `ScreenTitle` (grand titre qui se replie), `TopBar`, `Menu` (•••), `Stepper`, `MenuRow`, `Segmented`, `Dialog` (feuille ; `alert` = petite confirmation centrée). Icônes dessinées par nous.
- `css/app.css` : jamais de `backdrop-filter` ni de `transform` sur `.topbar`, `.navbar`, `.page` ou un parent de menu ou de fenêtre (`position: fixed` serait cassé) : le flou est sur `::before`.
- Safari n'envoie pas `focusout` quand un champ disparaît avec sa fenêtre : `app.js` remet lui-même la barre d'onglets (`html.typing`).

## Ce qui se touche doit se voir
Pas de phrase cliquable nue : appli `TextButton` (`ui/Bricks.kt`), `LinkButton`/`LinkCard` (`ui/Kit.kt`), jamais ceux de Material, site `.btn.text`, `LinkBtn`, `.link-row`. Fenêtre de bienvenue au premier lancement (`WelcomeDialog`), relue depuis le « ? » du site ou Profil › Aide.

## Sécurité (audit du 26/12/2026, 2.3.1)
- **Session** : jetons chiffrés par le Keystore (`data/Vault.kt`), un seul renouvellement à la fois, déconnexion seulement sur un vrai refus (400, 401, 403), « Se déconnecter » ferme aussi la session sur le serveur, « partout » ferme tous les appareils. Testé par `SessionTest` (compiler avec `-PnutrifoodSupabaseUrl=http://127.0.0.1:55399 -PnutrifoodSupabaseKey=essai`, installer les deux APK, `am instrument`).
- **Synchro liée au compte** qui l'a activée (`uid`) : ne jamais l'envoyer vers un autre compte.
- **Site** : `web/_headers` (politique de sécurité du navigateur). Aucun script dans une page (`js/boot.js`), tout nouveau service appelé s'ajoute à `connect-src`. `_headers` ne doit jamais entrer dans la liste du cache de `sw.js`.
- Nouveau mot de passe : 6 caractères au moins, choix de l'utilisateur (26/12/2026 ; 10 jugé trop long). Même valeur à trois endroits : `PASSWORD_MIN` (appli et site) et Supabase › Authentication › Email.

## Défauts connus restants
- Quelques recettes d'origine confuses restent mal traduites (ex. olives « sans casser l'os » = noyau).
- Certains noms traduits (`at`) sont approximatifs (ex. Ají de gallina « ≈ Pasteur de poulet »).

## Photo et allergies : deux pièges à ne pas refaire
- **« oeuf » / « œuf » et fautes** (« ouef », « eufs », « beuf ») : corrigés à la source par `Text.egg` (`Text.norm` et `Weights.soft`, appli et `core.js`). Toute nouvelle recherche passe par `Text.norm`, jamais `lowercase()` seul. Testé par `OeTest` et `verif-site.mjs`.
- **Prendre une photo** : toujours `rememberCamera` (`ui/Camera.kt`), jamais `TakePicture` seul. L'appli déclare l'autorisation caméra : sans l'avoir demandée, Android la fait planter (défaut présent jusqu'en 2.0.3).
- **Phrase d'allergie** (`ALARM`/`alarmWords` dans `phrase.js` et `RecipePhrase.kt`) : un allergène cité est toujours exclu, jamais demandé. Tournures testées en masse par `PhraseAllergyTest` ; ajouter toute nouvelle tournure là et dans `web/tools/phrases-recettes.txt`, puis `MAJ_PHRASES=1`.
