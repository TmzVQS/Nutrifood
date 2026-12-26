#!/usr/bin/env bash
# Restaure une sauvegarde Nutrifood dans un projet Supabase (le même, ou un nouveau pour déménager).
#
#   scripts/supabase/restaurer-base.sh <Nutrifood-AAAA-MM-JJ_HHMM.tar.gz.enc> [--remplacer] [--sans-photos]
#
# - Projet vide : la structure est créée (schema.sql de la sauvegarde), puis comptes, recettes, données et photos.
# - Projet qui contient déjà des données : refusé, sauf avec --remplacer (tout ce qu'il contient est effacé avant).
# Les utilisateurs gardent leur mot de passe. Secrets lus dans le trousseau (voir tools/supabase/LISEZMOI.md) :
#   nutrifood-restauration-db       adresse de la base de destination (sinon : nutrifood-supabase-db)
#   nutrifood-sauvegarde            phrase de passe des archives
#   nutrifood-supabase-service      clé « service_role » du projet de destination (seulement pour renvoyer les photos)
# (ou NUTRIFOOD_DB_URL, NUTRIFOOD_BACKUP_PASS, NUTRIFOOD_SERVICE_KEY, NUTRIFOOD_SUPABASE_URL)
set -euo pipefail
export PATH="/opt/homebrew/opt/postgresql@17/bin:/opt/homebrew/bin:/usr/bin:/bin:/usr/sbin:/sbin:$PATH"

export PGSSLMODE="${PGSSLMODE:-require}"   # jamais en clair (essai sur une base locale : PGSSLMODE=disable)

ARCHIVE="${1:-}"; shift || true
REPLACE=0; PHOTOS=1
for a in "$@"; do case "$a" in --remplacer) REPLACE=1 ;; --sans-photos) PHOTOS=0 ;; *) echo "Option inconnue : $a" >&2; exit 1 ;; esac; done
[[ -f "$ARCHIVE" ]] || { echo "Usage : $0 <archive .tar.gz.enc> [--remplacer] [--sans-photos]" >&2; exit 1; }

secret() { security find-generic-password -s "$1" -a nutrifood -w 2>/dev/null || true; }
DB="${NUTRIFOOD_DB_URL:-$(secret nutrifood-restauration-db)}"; DB="${DB:-$(secret nutrifood-supabase-db)}"
PASS="${NUTRIFOOD_BACKUP_PASS:-$(secret nutrifood-sauvegarde)}"
[[ -n "$DB" ]] || { echo "Adresse de la base de destination absente du trousseau." >&2; exit 1; }
[[ -n "$PASS" ]] || { echo "Phrase de passe absente du trousseau (nutrifood-sauvegarde)." >&2; exit 1; }

WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
NUTRIFOOD_PASS="$PASS" openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -pass env:NUTRIFOOD_PASS -in "$ARCHIVE" | tar -C "$WORK" -xzf - \
  || { echo "Archive illisible : mauvaise phrase de passe ?" >&2; exit 1; }
DIR="$(echo "$WORK"/Nutrifood-*)"
cat "$DIR/LISEZMOI.txt"

HOST="$(sed -E 's#.*@([^:/?]+).*#\1#' <<<"$DB")"
EXISTING="$(psql "$DB" -XAtq -c "select case when to_regclass('public.profiles') is null then -1 else (select count(*) from auth.users) end")"
echo "Destination : $HOST (comptes déjà présents : ${EXISTING/-1/0, base vide})"
if [[ "$EXISTING" -gt 0 && $REPLACE -eq 0 ]]; then
  echo "La destination contient déjà des comptes. Relancer avec --remplacer pour tout effacer et restaurer." >&2; exit 1
fi
read -r -p "Restaurer cette sauvegarde sur $HOST ? Tape OUI : " ok
[[ "$ok" == "OUI" ]] || { echo "Annulé."; exit 1; }

# 1. Structure (crée ce qui manque, met à jour règles et fonctions)
psql "$DB" -Xq -v ON_ERROR_STOP=1 -f "$DIR/schema.sql" >/dev/null

# 2. Données : comptes puis tables de l'appli, d'un bloc (tout ou rien), déclencheurs coupés le temps de recopier
{
  if [[ $REPLACE -eq 1 ]]; then
    # Effacement d'abord, contrôles actifs (les sessions et identités des comptes partent avec eux)
    echo "truncate public.profiles, public.login_events, public.recipes, public.recipe_photos, public.recipe_likes, public.recipe_ratings,"
    echo "  public.recipe_comments, public.reports, public.moderation_log, public.user_data, public.user_data_history cascade;"
    echo "delete from auth.users;"
  fi
  echo "set session_replication_role = replica;"
  pg_restore -f - --data-only "$DIR/comptes.dump"
  pg_restore -f - --data-only --no-owner "$DIR/donnees.dump"
} | psql "$DB" -Xq -v ON_ERROR_STOP=1 --single-transaction >/dev/null
echo "Comptes et données restaurés."

# 3. Photos : renvoyées dans le stockage du projet (clé service_role nécessaire)
if [[ $PHOTOS -eq 1 && -s "$DIR/photos.txt" ]]; then
  KEY="${NUTRIFOOD_SERVICE_KEY:-$(secret nutrifood-supabase-service)}"
  SUPA="${NUTRIFOOD_SUPABASE_URL:-}"
  if [[ -z "$SUPA" ]]; then
    REF="$(sed -nE 's#.*://postgres\.([a-z0-9]+)[:@].*#\1#p; s#.*@db\.([a-z0-9]+)\.supabase\.co.*#\1#p' <<<"$DB" | head -1)"
    [[ -n "$REF" ]] && SUPA="https://$REF.supabase.co"
  fi
  if [[ -z "$KEY" || -z "$SUPA" ]]; then
    echo "Photos non renvoyées : clé service_role (nutrifood-supabase-service) ou adresse du projet manquante. Relancer avec les deux, ou --sans-photos."
  else
    N=0; F=0
    while IFS= read -r name; do
      [[ -n "$name" && -f "$DIR/photos/$name" ]] || continue
      if curl -fsS -X POST "$SUPA/storage/v1/object/photos/$name" -H "apikey: $KEY" -H "Authorization: Bearer $KEY" \
        -H "Content-Type: image/jpeg" -H "x-upsert: true" --data-binary "@$DIR/photos/$name" -o /dev/null; then N=$((N + 1)); else F=$((F + 1)); fi
    done < "$DIR/photos.txt"
    echo "Photos renvoyées : $N$( ((F)) && echo " ($F en échec)")"
  fi
fi
echo "Restauration terminée."
