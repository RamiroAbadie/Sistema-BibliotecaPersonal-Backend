#!/usr/bin/env bash
# Backup diario y comprimido de la base, para una PC que no está siempre prendida.
#
#   scripts/backup-diario.sh          → si hoy todavía no hay backup, hace uno en backups/diarios/
#
# Pensado para cron (crontab -e del usuario, sin sudo):
#   @reboot  sleep 180 && <repo>/scripts/backup-diario.sh
#   17 * * * *            <repo>/scripts/backup-diario.sh
# Así, aunque la PC se prenda solo un rato, el primer intento del día lo hace
# (al arrancar o en la hora siguiente) y los demás ven que ya hay uno y salen.
#
# Guarda como máximo BACKUPS_MAX (5) backups .sql.gz: el más viejo se borra
# solo después de que el nuevo quedó completo. Log en backups/diarios/backup.log.
set -euo pipefail
cd "$(dirname "$0")/.."

DIR=backups/diarios
MAX="${BACKUPS_MAX:-5}"
LOG="$DIR/backup.log"
mkdir -p "$DIR"

log() { echo "$(date '+%F %T') $*" >> "$LOG"; }

# Un solo backup a la vez (el de @reboot y el de la hora pueden coincidir)
exec 9> "$DIR/.lock"
flock -n 9 || exit 0

hoy="$(date +%Y%m%d)"
if compgen -G "$DIR/biblioteca-$hoy-*.sql.gz" > /dev/null; then
  exit 0   # ya hay backup de hoy
fi

# Al arrancar la PC la base tarda en estar lista: si no está, se reintenta en la próxima hora
if ! docker compose ps --status running --services 2>/dev/null | grep -qx db; then
  log "La base no está corriendo; se reintenta en la próxima hora."
  exit 0
fi

archivo="$DIR/biblioteca-$(date +%Y%m%d-%H%M%S).sql"
if ! salida="$(scripts/backup.sh "$archivo" 2>&1)"; then
  log "ERROR: $salida"
  rm -f "$archivo" "$archivo.parcial"
  exit 1
fi
gzip -9 "$archivo"
chmod 600 "$archivo.gz"
log "OK $archivo.gz ($(du -h "$archivo.gz" | cut -f1))"

# Rotación: quedan los MAX más nuevos
ls -1t "$DIR"/biblioteca-*.sql.gz | tail -n +"$((MAX + 1))" | while read -r viejo; do
  rm -f -- "$viejo"
  log "Borrado $viejo (quedan $MAX)"
done

# El log no crece sin límite
tail -n 200 "$LOG" > "$LOG.tmp" && mv "$LOG.tmp" "$LOG"
