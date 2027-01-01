#!/usr/bin/env bash
# Despues de un reinicio del servidor, «aportaya-postgres» tiene IP fija en una red sin rango reservado: otro contenedor
# puede tomarla y la base no arranca («Address already in use»). La IP no se cambia: la usan los servicios y el
# constructor de imagenes. Lo corre aportaya-ip-de-la-base.service despues de docker.service.
#
# Solo si la base no corre Y otro contenedor en marcha ocupa su IP: detiene SOLO a ese, arranca la base, espera a que
# este sana y vuelve a arrancarlo. Sin choque no toca nada. Nunca borra contenedores ni volumenes. Se puede repetir.
set -uo pipefail

BASE=${APORTAYA_CONTENEDOR_BASE:-aportaya-postgres}
RED=${APORTAYA_RED:-aportaya-interna}
ESPERA=${APORTAYA_ESPERA_BASE:-300}   # segundos hasta que la base este sana
PAUSA=${APORTAYA_PAUSA_BASE:-2}

dice() { echo "[ip-de-la-base] $*"; }
estado() { docker inspect -f '{{.State.Running}}' "$1" 2>/dev/null; }
sana() {
  local s
  s=$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}sin-control{{end}}' "$BASE" 2>/dev/null)
  case $s in
    healthy) return 0 ;;
    sin-control) docker exec "$BASE" pg_isready -q >/dev/null 2>&1 ;;
    *) return 1 ;;
  esac
}

docker info >/dev/null 2>&1 || { dice "PARAR: Docker no contesta"; exit 1; }
corre=$(estado "$BASE") || { dice "PARAR: no existe el contenedor $BASE; no se toca nada"; exit 1; }
[ "$corre" != true ] || { dice "la base esta corriendo: no se hace nada"; exit 0; }

IP=$(docker inspect -f "{{with index .NetworkSettings.Networks \"$RED\"}}{{with .IPAMConfig}}{{.IPv4Address}}{{end}}{{end}}" "$BASE" 2>/dev/null)
[[ $IP =~ ^[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+$ ]] || { dice "PARAR: la base no tiene IP fija en $RED; no se toca nada"; exit 1; }

ocupan=()
for id in $(docker ps -q); do
  suya=$(docker inspect -f "{{with index .NetworkSettings.Networks \"$RED\"}}{{.IPAddress}}{{end}}" "$id" 2>/dev/null)
  [ "$suya" != "$IP" ] || ocupan+=("$id")
done
case ${#ocupan[@]} in
  0) dice "la base esta detenida y nadie ocupa $IP: no hay choque, no se hace nada"; exit 0 ;;
  1) ;;
  *) dice "PARAR: ${#ocupan[@]} contenedores dicen tener $IP; no se toca nada"; exit 1 ;;
esac

otro=${ocupan[0]}
nombre=$(docker inspect -f '{{.Name}}' "$otro" 2>/dev/null); nombre=${nombre#/}
[ "$nombre" != "$BASE" ] || { dice "PARAR: el que ocupa la IP es la propia base"; exit 1; }

# uno creado con --rm se borra al detenerlo y no habria como devolverlo
[ "$(docker inspect -f '{{.HostConfig.AutoRemove}}' "$otro" 2>/dev/null)" = false ] || { dice "PARAR: $nombre se borraria al detenerlo; no se toca nada"; exit 1; }

# pase lo que pase, lo que se detuvo vuelve a arrancar
devolver() {
  [ -n "$otro" ] || return 0
  local c=$otro; otro=""
  if docker start "$c" >/dev/null 2>&1; then dice "vuelve a correr: $nombre"; else dice "PARAR: no se pudo volver a arrancar $nombre"; return 1; fi
}
trap 'devolver' EXIT
trap 'exit 130' INT TERM

dice "choque: $nombre ocupa $IP y la base no corre. Se detiene solo ese"
docker stop "$otro" >/dev/null 2>&1 || { dice "PARAR: no se pudo detener $nombre"; exit 1; }
docker start "$BASE" >/dev/null 2>&1 || { dice "PARAR: la base no arranco aun con la IP libre"; exit 1; }

limite=$((SECONDS + ESPERA)); bien=0
while :; do
  if sana; then bien=1; break; fi
  [ "$SECONDS" -lt "$limite" ] || break
  sleep "$PAUSA"
done
devolver || exit 1
[ $bien = 1 ] || { dice "PARAR: la base arranco pero no quedo sana en ${ESPERA} segundos"; exit 1; }
dice "la base quedo sana"
