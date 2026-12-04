#!/usr/bin/env bash
# Publica biblioteca.local por mDNS (avahi) con la IP actual de la compu en la red de casa,
# sin cambiar su hostname ni necesitar root. Lo corre el servicio de usuario
# biblioteca-mdns.service, que instala scripts/deploy.sh.
#
#   BIBLIOTECA_NOMBRE=otra.local scripts/mdns-publicar.sh
#
# Celulares, Windows y Mac resuelven .local solos; en Linux hace falta avahi-daemon
# + libnss-mdns. Si el router le cambia la IP a la compu, el nombre la sigue (se
# vuelve a publicar al reiniciar el servicio), pero conviene reservarla fija.
set -euo pipefail
nombre="${BIBLIOTECA_NOMBRE:-biblioteca.local}"
# Solo consulta la tabla de rutas: no manda paquetes a ningún lado.
ip="$(ip -4 route get 1.1.1.1 2>/dev/null | awk '{for (i = 1; i < NF; i++) if ($i == "src") { print $(i + 1); exit }}')"
[[ -n "$ip" ]] || { echo "Todavía no hay IP en la red de casa" >&2; exit 1; }
echo "Publicando ${nombre} → ${ip}"
exec avahi-publish -a -R "$nombre" "$ip"
