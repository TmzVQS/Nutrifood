#!/usr/bin/env bash
# Sauvegarde complète de la base Nutrifood (Supabase) : comptes, recettes, photos, données des utilisateurs.
#
#   scripts/supabase/sauvegarde-base.sh [dossier de destination]
#
# Destination par défaut : le rôle SAUVEGARDE du NAS (~/NAS/nas.conf) + /Nutrifood, sinon ~/Sauvegardes/Nutrifood.
# L'archive est chiffrée (AES-256, phrase de passe du trousseau) : elle contient des données de santé et les
# mots de passe chiffrés des comptes. Rétention : 14 jours, 8 dimanches, 12 premiers du mois.
#
# Secrets lus dans le trousseau macOS (à créer une fois, voir tools/supabase/LISEZMOI.md) :
#   nutrifood-supabase-db   adresse de connexion à la base (Session pooler), avec son mot de passe
#   nutrifood-sauvegarde    phrase de passe de chiffrement des archives
# (ou les variables NUTRIFOOD_DB_URL et NUTRIFOOD_BACKUP_PASS)
set -euo pipefail
export PATH="/opt/homebrew/opt/postgresql@17/bin:/opt/homebrew/bin:/usr/bin:/bin:/usr/sbin:/sbin:$PATH"
cd "$(dirname "$0")/../.."
REPO="$(pwd)"
export PGSSLMODE=require   # jamais de connexion à la base en clair, même si le serveur la proposait

log() { echo "$(date '+%Y-%m-%d %H:%M:%S')  $*"; }
die() { log "ÉCHEC : $*"; exit 1; }
secret() { security find-generic-password -s "$1" -a nutrifood -w 2>/dev/null || true; }

DB="${NUTRIFOOD_DB_URL:-$(secret nutrifood-supabase-db)}"
PASS="${NUTRIFOOD_BACKUP_PASS:-$(secret nutrifood-sauvegarde)}"
[[ -n "$DB" ]] || die "adresse de la base absente du trousseau (nutrifood-supabase-db)"
[[ -n "$PASS" ]] || die "phrase de passe absente du trousseau (nutrifood-sauvegarde)"

DEST="${1:-}"
if [[ -z "$DEST" ]]; then
  SAUVEGARDE=""
  [[ -f "$HOME/NAS/nas.conf" ]] && SAUVEGARDE="$(bash -c 'source "$HOME/NAS/nas.conf" >/dev/null 2>&1; echo "$SAUVEGARDE"')"
  DEST="${SAUVEGARDE:+$SAUVEGARDE/Nutrifood}"
  DEST="${DEST:-$HOME/Sauvegardes/Nutrifood}"
fi
PARENT="$(dirname "$DEST")"
[[ -d "$PARENT" ]] || die "$PARENT introuvable (disque du NAS non branché ?)"
mkdir -p "$DEST"

# Adresse publique du projet (pour télécharger les photos) : variable, ou déduite de l'adresse de la base
SUPA="${NUTRIFOOD_SUPABASE_URL:-}"
if [[ -z "$SUPA" ]]; then
  REF="$(sed -nE 's#.*://postgres\.([a-z0-9]+)[:@].*#\1#p; s#.*@db\.([a-z0-9]+)\.supabase\.co.*#\1#p' <<<"$DB" | head -1)"
  [[ -n "$REF" ]] && SUPA="https://$REF.supabase.co"
fi

STAMP="$(date '+%Y-%m-%d_%H%M')"
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
OUT="$WORK/Nutrifood-$STAMP"; mkdir -p "$OUT/photos"

log "Sauvegarde de la base vers $DEST"
# Structure (pour lire ou repartir ailleurs), données de l'appli, comptes (e-mails, mots de passe chiffrés)
pg_dump "$DB" --schema=public --schema-only --no-owner --no-privileges -f "$OUT/structure.sql"
pg_dump "$DB" --schema=public --data-only --no-owner --no-privileges -Fc -f "$OUT/donnees.dump"
pg_dump "$DB" --data-only -Fc -t auth.users -t auth.identities -f "$OUT/comptes.dump"
cp "$REPO/tools/supabase/schema.sql" "$OUT/schema.sql"

# Photos (stockage « photos », public) : la liste vient de la base, les fichiers de leur adresse publique
psql "$DB" -XAtq -c "select name from storage.objects where bucket_id = 'photos' order by name" > "$OUT/photos.txt" || : > "$OUT/photos.txt"
N=0; FAIL=0
if [[ -n "$SUPA" ]]; then
  while IFS= read -r name; do
    [[ -n "$name" ]] || continue
    mkdir -p "$OUT/photos/$(dirname "$name")"
    if curl -fsS --retry 2 -o "$OUT/photos/$name" "$SUPA/storage/v1/object/public/photos/$name"; then N=$((N + 1)); else FAIL=$((FAIL + 1)); fi
  done < "$OUT/photos.txt"
fi

COUNTS="$(psql "$DB" -XAtq -F ' ' -c "select (select count(*) from auth.users), (select count(*) from public.recipes), (select count(*) from public.user_data)")"
read -r USERS RECIPES DATAS <<<"$COUNTS"
cat > "$OUT/LISEZMOI.txt" <<INFO
Sauvegarde Nutrifood du $(date '+%d/%m/%Y à %H:%M')
Comptes : $USERS · recettes : $RECIPES · données d'utilisateurs : $DATAS · photos : $N$( ((FAIL)) && echo " ($FAIL non téléchargées)")
Restaurer : scripts/supabase/restaurer-base.sh <cette archive>
INFO

FILE="$DEST/Nutrifood-$STAMP.tar.gz.enc"
tar -C "$WORK" -czf - "Nutrifood-$STAMP" | NUTRIFOOD_PASS="$PASS" openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt -pass env:NUTRIFOOD_PASS -out "$FILE.part"
mv "$FILE.part" "$FILE"
log "OK : $(basename "$FILE") ($(du -h "$FILE" | cut -f1 | xargs)) · $USERS comptes, $RECIPES recettes, $N photos"

# Rétention : les 14 dernières, plus un dimanche par semaine sur 8 semaines, plus un premier du mois sur 12 mois
keep=()
while IFS= read -r f; do keep+=("$f"); done < <(ls -1 "$DEST"/Nutrifood-*.tar.gz.enc 2>/dev/null | sort -r | head -14)
now=$(date +%s)
for f in "$DEST"/Nutrifood-*.tar.gz.enc; do
  [[ -e "$f" ]] || continue
  d="$(basename "$f" | sed -E 's/^Nutrifood-([0-9-]{10})_.*/\1/')"
  t=$(date -j -f '%Y-%m-%d' "$d" +%s 2>/dev/null || echo 0); age=$(( (now - t) / 86400 ))
  if [[ "$(date -j -f '%Y-%m-%d' "$d" +%u 2>/dev/null)" == 7 && $age -le 56 ]] || [[ "${d:8:2}" == 01 && $age -le 366 ]]; then keep+=("$f"); fi
done
for f in "$DEST"/Nutrifood-*.tar.gz.enc; do
  [[ -e "$f" ]] || continue
  [[ " ${keep[*]} " == *" $f "* ]] || { rm -f "$f"; log "Ancienne sauvegarde retirée : $(basename "$f")"; }
done
date '+%Y-%m-%d %H:%M:%S' > "$DEST/.derniere-sauvegarde"
