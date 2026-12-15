# NutriFood — notes pour reprendre

Appli Android (Compose), dépôt public TmzVQS/Nutrifood. Répondre en français. Commit + push + publier chaque version sans demander, signé TmzVQS, jamais de ligne Co-Authored-By.

## Commandes
- Publier : `JAVA_HOME=/opt/homebrew/opt/openjdk@21 scripts/release.sh X.Y.Z "notes"` (refuse si des fichiers ne sont pas commités).
- Tests : `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew -q :app:testDebugUnitTest --rerun`
  - `RecipesDiagTest` → `app/build/recipes-diag.txt` (kcal par recette ; variable `RECIPES=fichier.dat` pour tester un autre jeu).
  - `PantryTest` → `app/build/pantry.txt` (placard : « riz seul » ne doit rien proposer qui manque).
- Émulateur : AVD `monivie` (`~/Library/Android/sdk/emulator/emulator -avd monivie -no-window`), paquet debug `app.nutrifood.debug`. Arrêter Ollama avant (mémoire).

## État (15/12/2026) — dernière version publiée : 1.1.28
- Recettes (`app/src/main/assets/recipes.dat`, JSON gzip) : 6 590 recettes, toutes les étrangères (es/it/de/en) retraduites par IA locale, 350 doublons retirés (`recipes-alias.json` : ancien id → id gardé, utilisé par `RecipeStore.get` et les favoris).
  - Titres es/it/de : nom d'origine gardé en titre, traduction dans `at` (affichée « ≈ … », cherchable). Titres en : traduits.
  - Kcal fiables pour 4 860 recettes, médiane 414 kcal/part.
- Open Food Facts : ajout d'un produit inconnu + correction d'une fiche (depuis 1.1.20, `net/OffContribute.kt`, `ui/OffAdd.kt`). Jamais testé de bout en bout (il faut le compte OFF de l'utilisateur ; ne jamais saisir son mot de passe).
- Placard « uniquement ce que j'ai » (1.1.22) et retour arrière qui garde l'écran (1.1.23) : faits.

## En attente de l'utilisateur
- **Recettes communautaires (Supabase, gratuit)** : code prêt et poussé mais inactif (`net/Community.kt`, `ui/Community.kt`, schéma `tools/supabase/schema.sql`, mode d'emploi `tools/supabase/LISEZMOI.md`). Il faut que l'utilisateur crée le projet et donne **seulement** la Project URL + la clé anon/publishable (jamais la service_role/secret). Ensuite : les mettre dans `gradle.properties` (`nutrifoodSupabaseUrl`, `nutrifoodSupabaseKey`), appliquer le schéma, tester sur le vrai projet, publier.

## Chaîne de traduction des recettes
Dossier de travail durable : `~/Downloads/APPS/Nutrifood-recettes/work/` (copie des scripts dans `tools/recettes/`).
- `nf/parsed.json` : recettes Wikibooks découpées. Segments = clés `"lang\ttexte"`.
- `llm_tr.py [langues]` : traduction par Ollama + `mistral-nemo` (`ollama serve` doit tourner), sortie `nf/llm.json`, reprise possible (~20 s/recette).
- `llm_fix.py` (avec `FIX_OUT=nf/llm_fix.json`) : refait les recettes échouées ou avec « nous/on ».
- `llm_imper.py`, `llm_mixed.py` : réécrivent les étapes restées avec « nous » ou en anglais → `nf/llm_imper.json` (priorité maximale).
- `nf2/step_fix.json` : corrections d'étapes faites à la main (id, n° d'étape).
- `nf2/assemble.py` : fusionne tout (llm.json < llm_fix.json < llm_imper.json < traductions Apple d'avant), glossaire, retrait des pages modèles et doublons (3 passes sans enchaînement : titre, nom traduit, ingrédients), écrit `nf2/recipes.new.json` + `nf2/recipes-alias.json`.
- Installer : `gzip -9 -c nf2/recipes.new.json > ~/Downloads/APPS/Nutrifood/app/src/main/assets/recipes.dat` et copier `recipes-alias.json` dans les assets.

## Défauts connus restants
- Quelques recettes d'origine confuses restent mal traduites (ex. olives « sans casser l'os » = noyau).
- Certains noms traduits (`at`) sont approximatifs (ex. Ají de gallina « ≈ Pasteur de poulet »).
