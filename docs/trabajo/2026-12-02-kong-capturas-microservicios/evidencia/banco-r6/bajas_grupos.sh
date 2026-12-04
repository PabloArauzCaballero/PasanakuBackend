#!/usr/bin/env bash
# H3.S4.M5 ronda 5: las 6 bajas del MVP contra el servicio `grupos` REAL (bootJar de la tanda 2, con
# Postgres 16 + esquema de sql/ y Kafka reales) detras de Kong REAL, en los 3 artefactos. Cada peticion
# lleva un X-Request-Id propio y se busca en el log de grupos: asi se prueba QUIEN dio el 404.
set -uo pipefail
TOKEN="${TOKEN:?}"
U=00000000-0000-4000-8000-0000000000e6
bajas=("POST /grupos/$U/sorteo" "GET /grupos/$U/sorteo" "POST /grupos/$U/sorteo/revelacion" "GET /grupos/$U/sorteo/revelacion"
       "POST /turnos/permutas" "GET /turnos/permutas"
       "GET /grupos/$U/cupos/$U/subastabilidad" "POST /grupos/$U/cupos/$U/subastabilidad"
       "GET /grupos/$U/elegibilidad-para-subasta" "POST /grupos/$U/elegibilidad-para-subasta"
       "POST /grupos/$U/cupos/$U/traspasos-por-subasta" "GET /grupos/$U/cupos/$U/traspasos-por-subasta")
control=("GET /grupos/$U/detalle")
n=0
corrida=$(od -An -N3 -tx1 /dev/urandom | tr -d " \n")   # rid unico por corrida: el log no mezcla corridas
for puerto in 8000 8001 8002; do
  echo "### :$puerto"
  # Espera por condicion (regla 70.2.4): que Kong vea a grupos (su target sale de DNS_ERROR si grupos nacio despues).
  for _ in $(seq 1 60); do
    [ "$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $TOKEN" "http://127.0.0.1:$puerto/api/v1/grupos/$U/detalle")" != 503 ] && break
    sleep 1
  done
  for op in "${bajas[@]}" "${control[@]}"; do
    set -- $op; metodo=$1; camino=$2; n=$((n+1))
    rid=$(printf 'e6%s-0000-4000-8000-%012d' "$corrida" "$n")
    sin=$(curl -s -o /dev/null -w '%{http_code}' -X "$metodo" "http://127.0.0.1:$puerto/api/v1$camino")
    con=$(curl -s -o /tmp/claude-0/r6/g -w '%{http_code}' -X "$metodo" -H "Authorization: Bearer $TOKEN" -H "X-Request-Id: $rid" \
          -H 'Content-Type: application/json' --data-binary '{}' "http://127.0.0.1:$puerto/api/v1$camino")
    [ "$metodo" = GET ] && con=$(curl -s -o /tmp/claude-0/r6/g -w '%{http_code}' -H "Authorization: Bearer $TOKEN" -H "X-Request-Id: $rid" "http://127.0.0.1:$puerto/api/v1$camino")
    sleep 0.2
    en_grupos=$(docker logs r6-grupos 2>&1 | grep -c "$rid")
    cuerpo=$(tr -d '\n' < /tmp/claude-0/r6/g | head -c 140)
    printf '%-6s %-62s sin=%s con=%s log_grupos(rid)=%s cuerpo=%s\n' "$metodo" "$camino" "$sin" "$con" "$en_grupos" "$cuerpo"
  done
done
