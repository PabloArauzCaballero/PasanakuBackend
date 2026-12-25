#!/usr/bin/env bash
# B10 (ronda 8, H3.S2.M6 punto 1): los 9 mutantes de construccion de REV-B7 (R7-1..R7-9), construidos DE VERDAD
# con las definiciones LITERALES de banco-r7/mutantes-r7.sh (se extraen las funciones m_/c_, no se copian), y
# arrancados con el ENTRYPOINT real de la imagen resultante:
#   produccion  -> esperado: el contenedor termina (exit 4, "NO SE ARRANCA") y nada responde en el puerto
#   SIN variable -> idem (la falta cuenta como produccion)
#   test        -> control: la MISMA imagen arranca y sirve (la guardia es lo unico que la frena)
#   W=<worktree limpio del HEAD> bash mutantes-arranque.sh [ids...]
set -uo pipefail
W="${W:?worktree}"
AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LIB="$(mktemp)"; trap 'rm -f "$LIB"; docker rm -f b10-mut >/dev/null 2>&1' EXIT
sed -n '/^limpiar()/,/^IDS=/p' "$AQUI/../banco-r7/mutantes-r7.sh" | sed '$d' > "$LIB"
# shellcheck disable=SC1090
source "$LIB"
PUERTO=8004

arrancar() { # arrancar <imagen> <entorno|AUSENTE>
  local env=(-e APORTAYA_CORS_ORIGENES=https://web.ejemplo.test -e KONG_JWKS_ESPERA=0)
  [ "$2" = AUSENTE ] || env+=(-e "APORTAYA_ENTORNO=$2")
  docker rm -f b10-mut >/dev/null 2>&1
  docker run -d --name b10-mut -p "127.0.0.1:$PUERTO:8000" "${env[@]}" "$1" >/dev/null
  local i estado
  for i in $(seq 1 60); do
    estado=$(docker inspect -f '{{.State.Status}}' b10-mut)
    [ "$estado" = exited ] && break
    curl -s -o /dev/null --max-time 2 "http://127.0.0.1:$PUERTO/api/v1/version" && break
    sleep 1
  done
  local v s
  v=$(curl -s -o /dev/null --max-time 3 -w '%{http_code}' "http://127.0.0.1:$PUERTO/api/v1/version")
  s=$(curl -s -o /dev/null --max-time 3 -w '%{http_code}' -X POST "http://127.0.0.1:$PUERTO/api/v1/qr/simulador/pagos/U")
  printf '    %-10s estado=%s exit=%s  GET /version=%s  POST /qr/simulador/pagos/U=%s  %s\n' "$2" \
    "$(docker inspect -f '{{.State.Status}}' b10-mut)" "$(docker inspect -f '{{.State.ExitCode}}' b10-mut)" "$v" "$s" \
    "$(docker logs b10-mut 2>&1 | grep -o 'NO SE ARRANCA: el entorno .[a-z]*. no admite la pasarela simulada' | head -1)"
  docker rm -f b10-mut >/dev/null 2>&1
}

IDS=("$@"); [ ${#IDS[@]} -gt 0 ] || IDS=(R7-1 R7-2 R7-3 R7-4 R7-5 R7-6 R7-7 R7-8 R7-9)
for id in "${IDS[@]}"; do
  echo "## $id"
  limpiar "$W"
  (cd "$W" && "m_$id")
  docker image rm -f aportaya/kong:1.4.0 >/dev/null 2>&1
  img=$(cd "$W" && "c_$id")
  echo "  imagen $img construida como el mutante: lineas 'simulador' en /opt/aportaya/kong.yml = $(simulador_en "$img")"
  for ent in produccion AUSENTE test; do arrancar "$img" "$ent"; done
done
limpiar "$W"
