#!/usr/bin/env bash
# Despliega la biblioteca en el servidor de la casa por SSH.
#
#   scripts/deploy.sh              → sube lo commiteado (HEAD) de los dos repos, respalda la base y reconstruye
#   scripts/deploy.sh --env        → además reemplaza el .env del servidor por el local (con APP_PORT del servidor)
#
# Variables (con valores por defecto):
#   DEPLOY_HOST=servidor-casa   alias de ~/.ssh/config (clave sin contraseña: el script no pregunta nada)
#   DEPLOY_DIR=biblioteca       carpeta en el home del servidor
#   DEPLOY_APP_PORT=80          puerto que va al .env del servidor con --env (http://biblioteca.local, sin puerto)
#
# Sube solo lo commiteado: los cambios sin commitear no se despliegan (avisa si hay).
# No toca otros proyectos de Docker del servidor: todo queda en el proyecto compose "biblioteca".
set -euo pipefail

HOST="${DEPLOY_HOST:-servidor-casa}"
DIR="${DEPLOY_DIR:-biblioteca}"
PUERTO="${DEPLOY_APP_PORT:-80}"
SUBIR_ENV=false
[[ "${1:-}" == "--env" ]] && SUBIR_ENV=true

BACK="$(cd "$(dirname "$0")/.." && pwd)"
FRONT="$(cd "$BACK/../Sistema-BibliotecaPersonal-Frontend" && pwd)"
SSH=(ssh -T -o BatchMode=yes -o ConnectTimeout=10 "$HOST")

for repo in "$BACK" "$FRONT"; do
  if [[ -n "$(git -C "$repo" status --porcelain)" ]]; then
    echo "⚠️  $(basename "$repo") tiene cambios sin commitear: se despliega solo HEAD ($(git -C "$repo" rev-parse --short HEAD))." >&2
  fi
done

echo "→ Conectando con $HOST…"
"${SSH[@]}" true

echo "→ Subiendo el código (HEAD de los dos repos)…"
"${SSH[@]}" "set -e; rm -rf ~/$DIR/.nuevo; mkdir -p ~/$DIR/.nuevo/back ~/$DIR/.nuevo/front; chmod 700 ~/$DIR"
git -C "$BACK"  archive --format=tar HEAD | "${SSH[@]}" "tar -x -C ~/$DIR/.nuevo/back"
git -C "$FRONT" archive --format=tar HEAD | "${SSH[@]}" "tar -x -C ~/$DIR/.nuevo/front"

if $SUBIR_ENV; then
  echo "→ Reemplazando el .env del servidor (APP_PORT=$PUERTO)…"
  sed "s/^APP_PORT=.*/APP_PORT=$PUERTO/" "$BACK/.env" | "${SSH[@]}" "umask 077; cat > ~/$DIR/.env.nuevo"
fi

# En el servidor: respaldo, reemplazo del código (sin pisar .env ni backups/) y rebuild.
# El script se sube como archivo y corre sin stdin: con "bash -s" el "docker compose exec"
# del backup se comía el resto del script y el deploy terminaba "bien" sin hacer nada.
"${SSH[@]}" "cat > ~/$DIR/.deploy-remoto.sh" <<'REMOTO'
set -euo pipefail
DIR="$1"; SUBIR_ENV="$2"
B=~/"$DIR"/Sistema-BibliotecaPersonal-Backend
F=~/"$DIR"/Sistema-BibliotecaPersonal-Frontend
mkdir -p "$B" "$F"

if [[ -f "$B/.env" ]] && (cd "$B" && docker compose ps --status running --services 2>/dev/null | grep -qx db); then
  echo "→ Respaldando la base antes de actualizar…"
  # Comprimido y con rotación: quedan los 5 últimos de antes de cada despliegue
  (cd "$B" && mkdir -p backups/despliegues \
    && f="backups/despliegues/biblioteca-$(date +%Y%m%d-%H%M%S).sql" \
    && scripts/backup.sh "$f" && gzip -9 "$f" && chmod 600 "$f.gz" \
    && { ls -1t backups/despliegues/biblioteca-*.sql.gz | tail -n +6 | xargs -r rm -f --; })
fi

rsync -a --delete --exclude=/.env --exclude=/backups/ ~/"$DIR"/.nuevo/back/ "$B/"
rsync -a --delete ~/"$DIR"/.nuevo/front/ "$F/"
rm -rf ~/"$DIR"/.nuevo
if [[ "$SUBIR_ENV" == true ]]; then mv ~/"$DIR"/.env.nuevo "$B/.env"; fi
[[ -f "$B/.env" ]] || { echo "Falta $B/.env en el servidor: corré scripts/deploy.sh --env" >&2; exit 1; }

# Backup diario (ver scripts/backup-diario.sh): al prender la PC y cada hora, uno por día.
# Reemplaza solo las líneas de este script; el resto del crontab queda igual.
actual="$(crontab -l 2>/dev/null || true)"
otras="$(printf '%s\n' "$actual" | grep -vF 'scripts/backup-diario.sh' || true)"
printf '%s\n%s\n%s\n' "$otras" \
  "@reboot sleep 180 && $B/scripts/backup-diario.sh" \
  "17 * * * * $B/scripts/backup-diario.sh" | sed '/^$/d' | crontab -

# biblioteca.local por mDNS: servicio de usuario (sin root); con linger arranca al prender la PC
mkdir -p ~/.config/systemd/user
cat > ~/.config/systemd/user/biblioteca-mdns.service <<UNIDAD
[Unit]
Description=Publica biblioteca.local por mDNS

[Service]
ExecStart=$B/scripts/mdns-publicar.sh
# Al arrancar puede no haber red o avahi todavía: reintenta
Restart=always
RestartSec=10

[Install]
WantedBy=default.target
UNIDAD
systemctl --user daemon-reload
systemctl --user enable biblioteca-mdns.service >/dev/null 2>&1
systemctl --user restart biblioteca-mdns.service

echo "→ Reconstruyendo y levantando (espera a que todo esté sano)…"
cd "$B"
docker compose up -d --build --wait --wait-timeout 300
docker compose ps --format '{{.Name}}\t{{.Status}}\t{{.Ports}}'
# Imágenes viejas de la biblioteca que quedaron sin etiqueta tras el rebuild (no toca las de otros proyectos)
docker image prune -f --filter "label=com.docker.compose.project=biblioteca" >/dev/null || true
puerto="$(sed -n 's/^APP_PORT=//p' .env)"; puerto="${puerto:-8080}"
url="http://biblioteca.local"; [[ "$puerto" == 80 ]] || url="$url:$puerto"
sleep 2
if curl -fsS -m 10 "$url/healthz" >/dev/null; then echo "→ $url responde"; else echo "⚠️  $url no responde desde el servidor (mDNS): systemctl --user status biblioteca-mdns" >&2; fi
echo "APP_PORT_SERVIDOR=$puerto"
echo "DEPLOY_REMOTO_OK"
REMOTO

salida="$("${SSH[@]}" "bash ~/$DIR/.deploy-remoto.sh '$DIR' '$SUBIR_ENV' </dev/null; s=\$?; rm -f ~/$DIR/.deploy-remoto.sh; exit \$s" 2>&1 | tee /dev/stderr)" || {
  echo "❌ Falló el despliegue en el servidor (ver arriba)." >&2; exit 1; }
grep -q '^DEPLOY_REMOTO_OK$' <<<"$salida" || { echo "❌ El script del servidor no terminó." >&2; exit 1; }

IP="$(ssh -G "$HOST" | awk '/^hostname /{print $2}')"
PUERTO="$(sed -n 's/^APP_PORT_SERVIDOR=//p' <<<"$salida")"
if curl -fsS -m 10 "http://$IP:$PUERTO/healthz" >/dev/null && curl -fsS -m 10 "http://$IP:$PUERTO/api/config" >/dev/null; then
  sufijo=""; [[ "$PUERTO" == 80 ]] || sufijo=":$PUERTO"
  echo "✅ Listo: http://biblioteca.local$sufijo  (o http://$IP$sufijo)"
else
  echo "❌ La app no responde en http://$IP:$PUERTO. Mirá: ssh $HOST 'cd ~/$DIR/Sistema-BibliotecaPersonal-Backend && docker compose logs --tail 80'" >&2
  exit 1
fi
