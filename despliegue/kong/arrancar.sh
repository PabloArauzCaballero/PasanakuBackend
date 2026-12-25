#!/usr/bin/env bash
# Arranque de aportaya/kong (ADR-060): completa la config generada con la clave publica de
# identidad y los origenes de CORS del entorno, y la mantiene al dia (rotacion de clave,
# identidad que arranca despues que Kong). El resto es el entrypoint oficial de kong:3.9.1.
set -Eeo pipefail

BASE=/opt/aportaya/kong.yml
DIR=/tmp/kong-aportaya
mkdir -p "$DIR"

estado=0
resty --errlog-level error /opt/aportaya/inyectar.lua "$BASE" "$DIR/kong.json" "${KONG_JWKS_ESPERA:-60}" || estado=$?
# 3 = sin claves: se arranca igual (las protegidas dan 401). Cualquier otro error, no.
if [ "$estado" -ne 0 ] && [ "$estado" -ne 3 ]; then
  exit "$estado"
fi
export KONG_DECLARATIVE_CONFIG="$DIR/kong.json"

(
  while sleep "${KONG_JWKS_INTERVALO:-30}"; do
    resty --errlog-level error /opt/aportaya/inyectar.lua "$BASE" "$DIR/kong.sincronizada.json" 0 recargar || true
  done
) &

exec /docker-entrypoint.sh kong docker-start
