#!/usr/bin/env bash
# Healthcheck de aportaya/kong (H3.S4.M7). `kong health` solo mira que el master de NGINX este vivo, y
# el status (:8100) lo atiende otro listener: con los workers del proxy muertos en bucle por OOM los dos
# seguian en verde mientras Traefik devolvia 502 (incidente en TEST del 2026-12-05). Este chequeo pide
# GET /api/v1/version al PROXY real y exige 200: esa respuesta la da Kong mismo (request-termination de
# la ruta gateway--version, scripts/generar_gateway.py), asi que no depende de ningun servicio de aplicacion.
# El puerto sale de KONG_PROXY_LISTEN (el primer listener), el mismo que usa Kong; sin ella, el de Kong: 8000.
# La imagen no trae curl ni wget: la peticion va por /dev/tcp de bash.
set -Eeuo pipefail

kong health >/dev/null

escucha="${KONG_PROXY_LISTEN:-0.0.0.0:8000}"
escucha="${escucha%%,*}"
escucha="${escucha%% *}"
puerto="${escucha##*:}"

exec 3<>"/dev/tcp/127.0.0.1/$puerto"
printf 'GET /api/v1/version HTTP/1.0\r\nHost: gateway\r\n\r\n' >&3
linea=""
IFS= read -r -t 2 linea <&3 || true
if [[ "$linea" != "HTTP/1.1 200"* ]]; then
  echo "proxy en :$puerto sin 200 en /api/v1/version: ${linea:-sin respuesta}" >&2
  exit 1
fi
