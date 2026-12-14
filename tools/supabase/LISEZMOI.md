# Recettes de la communauté (Supabase, offre gratuite)

1. Sur https://supabase.com : « Start your project », se connecter (GitHub ou e-mail), « New project »
   (nom : nutrifood, région : Europe (Paris ou Francfort), noter le mot de passe de la base quelque part).
2. SQL Editor › New query : coller tout `schema.sql`, puis « Run ».
3. Project Settings › API (ou « Connect ») : copier la **Project URL** et la clé **anon / publishable**.
   Ne jamais donner la clé `service_role` / secret.
4. Les mettre dans `gradle.properties` :
   nutrifoodSupabaseUrl=https://xxxx.supabase.co
   nutrifoodSupabaseKey=sb_publishable_…  (ou la clé anon « eyJ… »)
5. Facultatif : Authentication › Providers › Email › « Confirm email » : laisser activé (anti-spam)
   ou désactiver pour une inscription immédiate.

Offre gratuite : 500 Mo de base (des dizaines de milliers de recettes en texte), 1 Go de photos
(environ 6 000 photos à ~150 Ko), 50 000 comptes. Le projet se met en pause après 7 jours sans
aucune visite : il suffit de le relancer d'un clic dans le tableau de bord.
