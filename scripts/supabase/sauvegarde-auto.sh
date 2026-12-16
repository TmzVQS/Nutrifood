#!/usr/bin/env bash
# Sauvegarde automatique de la base Nutrifood chaque nuit sur ce Mac (vers le NAS).
#
#   scripts/supabase/sauvegarde-auto.sh installer [heure]   # par défaut 4 h 15 (après la sauvegarde du NAS)
#   scripts/supabase/sauvegarde-auto.sh retirer
#   scripts/supabase/sauvegarde-auto.sh etat
#
# Journal : ~/Library/Logs/Nutrifood-sauvegarde.log. Si le Mac dort ou est éteint à l'heure prévue,
# la sauvegarde se fait à son réveil.
set -euo pipefail
LABEL="com.tmzvqs.nutrifood.sauvegarde-base"
PLIST="$HOME/Library/LaunchAgents/$LABEL.plist"
LOG="$HOME/Library/Logs/Nutrifood-sauvegarde.log"
SCRIPT="$(cd "$(dirname "$0")" && pwd)/sauvegarde-base.sh"

case "${1:-etat}" in
  installer)
    H="${2:-4}"; M=15
    [[ "$H" =~ ^[0-9]{1,2}$ && "$H" -le 23 ]] || { echo "Heure invalide : $H" >&2; exit 1; }
    security find-generic-password -s nutrifood-supabase-db -a nutrifood >/dev/null 2>&1 \
      || echo "Attention : l'adresse de la base n'est pas encore dans le trousseau (voir tools/supabase/LISEZMOI.md)."
    security find-generic-password -s nutrifood-sauvegarde -a nutrifood >/dev/null 2>&1 \
      || echo "Attention : la phrase de passe des sauvegardes n'est pas encore dans le trousseau."
    mkdir -p "$HOME/Library/LaunchAgents" "$(dirname "$LOG")"
    cat > "$PLIST" <<PL
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>Label</key><string>$LABEL</string>
  <key>ProgramArguments</key><array><string>/bin/bash</string><string>$SCRIPT</string></array>
  <key>StartCalendarInterval</key><dict><key>Hour</key><integer>$H</integer><key>Minute</key><integer>$M</integer></dict>
  <key>StandardOutPath</key><string>$LOG</string>
  <key>StandardErrorPath</key><string>$LOG</string>
  <key>ProcessType</key><string>Background</string>
  <key>LowPriorityIO</key><true/>
</dict></plist>
PL
    launchctl bootout "gui/$(id -u)/$LABEL" 2>/dev/null || true
    launchctl bootstrap "gui/$(id -u)" "$PLIST"
    printf "Sauvegarde automatique installée : chaque nuit à %d h %02d.\nJournal : %s\nEssai tout de suite : launchctl kickstart gui/%s/%s\n" "$H" "$M" "$LOG" "$(id -u)" "$LABEL"
    ;;
  retirer)
    launchctl bootout "gui/$(id -u)/$LABEL" 2>/dev/null || true
    rm -f "$PLIST"; echo "Sauvegarde automatique retirée (les archives déjà faites restent sur le NAS)."
    ;;
  etat)
    if [[ -f "$PLIST" ]]; then echo "Installée ($PLIST)."; else echo "Pas installée."; fi
    [[ -f "$LOG" ]] && { echo "Dernières lignes du journal :"; tail -5 "$LOG"; }
    ;;
  *) echo "Usage : $0 installer [heure] | retirer | etat" >&2; exit 1 ;;
esac
