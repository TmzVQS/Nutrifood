#!/usr/bin/env bash
# Grafana de Nutrifood : voir LISEZMOI.md. Peut être relancé sans risque.
#   installer.sh sql         prépare le texte à coller dans Supabase › SQL Editor (aussi mis dans le presse-papiers)
#   installer.sh demarrer    vérifie l'accès à la base, puis lance Grafana et l'ouvre
#   installer.sh mot-de-passe   copie le mot de passe de Grafana dans le presse-papiers
set -euo pipefail
cd "$(dirname "$0")"
umask 077
export PATH="/opt/homebrew/opt/postgresql@17/bin:/opt/homebrew/bin:$PATH"

# Mots de passe créés une seule fois, dans .env (jamais dans Git)
touch .env
for nom in GRAFANA_MOT_DE_PASSE BASE_MOT_DE_PASSE; do
  grep -q "^$nom=" .env || echo "$nom=$(openssl rand -hex 24)" >> .env
done
set -a; . ./.env; set +a

case "${1:-}" in
  sql)
    # La base ne reçoit que l'empreinte du mot de passe (SCRAM) : il ne reste pas en clair dans l'historique de Supabase
    python3 - <<'PY'
import base64, hashlib, hmac, os
mdp, sel, tours = os.environ['BASE_MOT_DE_PASSE'].encode(), os.urandom(16), 4096
b = lambda x: base64.b64encode(x).decode()
cle = hashlib.pbkdf2_hmac('sha256', mdp, sel, tours)
client = hashlib.sha256(hmac.digest(cle, b'Client Key', 'sha256')).digest()
serveur = hmac.digest(cle, b'Server Key', 'sha256')
empreinte = f'SCRAM-SHA-256${tours}:{b(sel)}${b(client)}:{b(serveur)}'
sql = open('mesures.sql', encoding='utf-8').read()
assert sql.count('__MOT_DE_PASSE_CHIFFRE__') == 1
open('a-coller.sql', 'w', encoding='utf-8').write(sql.replace('__MOT_DE_PASSE_CHIFFRE__', empreinte))
PY
    if [[ -t 1 ]]; then LC_ALL=fr_FR.UTF-8 pbcopy < a-coller.sql; echo "Copié dans le presse-papiers."; fi
    echo "À coller dans Supabase › SQL Editor › New query › Run. Ensuite : $0 demarrer"
    ;;
  demarrer)
    adresse="${BASE_ADRESSE:-aws-1-eu-west-1.pooler.supabase.com:5432}"
    if ! erreur="$(PGPASSWORD="$BASE_MOT_DE_PASSE" PGSSLMODE="${BASE_TLS:-require}" PGCONNECT_TIMEOUT=10 psql -XAtqw \
        -h "${adresse%:*}" -p "${adresse##*:}" -U "${BASE_COMPTE:-nutrifood_grafana.gcuvdjpjqsmxuqhumnqb}" -d postgres \
        -c 'select count(*) from mesures.maintenant' 2>&1 >/dev/null)"; then
      echo "La base refuse l'accès. As-tu collé le texte de « $0 sql » dans Supabase ?" >&2
      echo "$erreur" >&2
      echo "(Attends une minute entre deux essais : Supabase bloque un moment après plusieurs refus.)" >&2
      exit 1
    fi
    docker compose up -d
    for _ in $(seq 60); do curl -fs http://localhost:3031/api/health >/dev/null && break; sleep 1; done
    echo "Grafana : http://localhost:3031 (compte admin ; « $0 mot-de-passe » copie le mot de passe)"
    if [[ -t 1 ]]; then open http://localhost:3031; fi
    ;;
  mot-de-passe)
    printf %s "$GRAFANA_MOT_DE_PASSE" | pbcopy; echo "Mot de passe copié (compte admin)."
    ;;
  *) sed -n '2,5s/^# \{0,1\}//p' "$0"; exit 1 ;;
esac
