#!/usr/bin/env bash
# Respaldo de la base de la biblioteca (contenedor "db" de Docker Compose).
#   scripts/backup.sh                 → backups/biblioteca-AAAAMMDD-HHMMSS.sql
#   scripts/backup.sh archivo.sql     → a ese archivo
# El archivo contiene tus datos: guardalo fuera del repo (backups/ está en .gitignore).
set -euo pipefail
cd "$(dirname "$0")/.."

destino="${1:-backups/biblioteca-$(date +%Y%m%d-%H%M%S).sql}"
mkdir -p "$(dirname "$destino")"

if ! docker compose ps --status running --services 2>/dev/null | grep -qx db; then
  echo "La base no está corriendo. Levantala con: docker compose up -d db" >&2
  exit 1
fi

tmp="$destino.parcial"
# --single-transaction: copia consistente sin frenar la app. --hex-blob: las
# fotos del historial de análisis van en hexadecimal (binario seguro en el .sql).
# Sin --databases, así el respaldo se puede importar en una base con cualquier nombre.
docker compose exec -T db sh -c 'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" \
  --single-transaction --hex-blob --routines --triggers --no-tablespaces --default-character-set=utf8mb4 \
  "$MYSQL_DATABASE"' 2> >(grep -v "Using a password" >&2) > "$tmp"

if ! tail -n 1 "$tmp" | grep -q "Dump completed"; then
  echo "El respaldo quedó incompleto ($tmp). No se reemplazó nada." >&2
  exit 1
fi
mv "$tmp" "$destino"
echo "Respaldo guardado en $destino ($(du -h "$destino" | cut -f1))"
