#!/usr/bin/env bash
# Importa una biblioteca existente (un .sql de mysqldump / MySQL Workbench) en
# la base de Docker, REEMPLAZANDO su contenido, y la migra al esquema nuevo.
#
#   scripts/importar.sh ../bibliotecapersonal_backup.sql
#
# Pasos: respalda lo que haya → detiene el backend → recrea la base vacía →
# importa → arranca el backend (Flyway toma el esquema viejo como versión 1 y
# aplica las migraciones nuevas) → muestra un resumen para verificar.
set -euo pipefail
cd "$(dirname "$0")/.."

archivo="${1:-}"
if [[ -z "$archivo" || ! -f "$archivo" ]]; then
  echo "Uso: scripts/importar.sh <respaldo.sql>" >&2
  exit 1
fi
if ! head -c 20000 "$archivo" | grep -qE "CREATE TABLE|INSERT INTO|MySQL dump"; then
  echo "$archivo no parece un respaldo SQL de MySQL." >&2
  exit 1
fi
if grep -qE "^(USE|CREATE DATABASE) " "$archivo"; then
  echo "El respaldo incluye 'USE'/'CREATE DATABASE' (se hizo con --databases)." >&2
  echo "Generalo sin esa opción, o quitá esas líneas, para importarlo en la base de la app." >&2
  exit 1
fi

echo "→ Levantando la base…"
docker compose up -d --wait db

tablas=$(docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -e "select count(*) from information_schema.tables where table_schema = \"$MYSQL_DATABASE\""' 2>/dev/null)
if [[ "$tablas" != "0" ]]; then
  echo "→ La base actual tiene datos: respaldo de seguridad antes de reemplazarla"
  scripts/backup.sh "backups/antes-de-importar-$(date +%Y%m%d-%H%M%S).sql"
fi

echo "→ Deteniendo backend y frontend durante la importación…"
docker compose stop backend web >/dev/null 2>&1 || true

echo "→ Recreando la base vacía e importando $archivo…"
docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "DROP DATABASE IF EXISTS \`$MYSQL_DATABASE\`; CREATE DATABASE \`$MYSQL_DATABASE\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"' 2>/dev/null
docker compose exec -T db sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 "$MYSQL_DATABASE"' 2>/dev/null < "$archivo"

echo "→ Arrancando la app (aplica las migraciones)…"
docker compose up -d --wait backend web

echo
echo "Listo. Resumen de la base migrada:"
docker compose exec -T db sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 -t "$MYSQL_DATABASE" -e "
  select version, description, type, success from flyway_schema_history order by installed_rank;
  select (select count(*) from libro) as libros, (select count(*) from biblioteca) as bibliotecas,
         (select count(*) from ubicacion) as estantes, (select count(*) from autor) as autores;
  select b.nombre as biblioteca, count(distinct u.id_ubicacion) as estantes, count(l.id_libro) as libros
    from biblioteca b join ubicacion u using (id_biblioteca) left join libro l using (id_ubicacion)
   group by b.id_biblioteca order by b.orden;"' 2>/dev/null
