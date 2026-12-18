# Publier Nutrifood sur IzzyOnDroid (et F-Droid)

## IzzyOnDroid (recommandé)
IzzyOnDroid reprend l'APK signé des releases GitHub (mêmes mises à jour que l'appli, même clé). Les fiches
(textes, captures, notes de version) sont lues dans `fastlane/metadata/android/`.

Demande à ouvrir avec TON compte GitLab : https://gitlab.com/IzzyOnDroid/repo/-/issues/new
(modèle « Inclusion request »). Texte prêt à coller :

> **App**: Nutrifood — https://github.com/TmzVQS/Nutrifood
> **License**: voir LICENSE du dépôt
> **APK**: GitHub Releases (`Nutrifood-x.y.z.apk`, signé, arm64-v8a)
> **Metadata**: fastlane (`fastlane/metadata/android/fr-FR`, `en-US`)
> **Description**: recettes, scanner Open Food Facts, journal alimentaire, menu de la semaine, vitamines et minéraux, widget, Santé Connect facultatif. Sans compte, sans publicité, sans pistage.
> **Libraries**: AndroidX/Compose, OkHttp, Coil, ZXing, ONNX Runtime (MIT), Tesseract4Android (Apache-2.0), Health Connect client (AndroidX). Aucune bibliothèque Google Play Services, Firebase ni pistage.
> **Anti-features à signaler**: NonFreeNet ? non (Open Food Facts, Wikimedia, Supabase facultatif : services libres ou facultatifs). L'appli peut se mettre à jour depuis GitHub, mais ne le fait plus d'elle-même quand elle a été installée par un magasin (F-Droid, Droid-ify, Neo Store…).

## F-Droid (dépôt principal)
Plus exigeant : F-Droid recompile tout depuis les sources et refuse les binaires précompilés. ONNX Runtime
(bibliothèque native fournie précompilée) et Tesseract4Android (JitPack) poseraient problème : il faudrait les
recompiler dans la recette F-Droid, ou proposer une variante sans photo du repas ni lecture du tableau. IzzyOnDroid
d'abord, donc.
