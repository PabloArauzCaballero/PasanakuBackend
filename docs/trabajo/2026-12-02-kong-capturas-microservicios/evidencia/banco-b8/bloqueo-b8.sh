#!/usr/bin/env bash
# Banco B8 (EJEC-B8, ronda 6 de H3.S2.M6) contra Kong REAL en los 3 artefactos (banco-b7/banco.sh arriba).
# Upstreams e identidad = DOBLES declarados (eco.py, JWKS sintetico). curl --path-as-is: llega lo escrito.
# Columnas: sin token | con token | quien respondio (X-Eco del doble y el path que le llego, o "kong").
set -uo pipefail
TOKEN="${TOKEN:?}"; RAIZ="$(git rev-parse --show-toplevel)"; AQUI="$(cd "$(dirname "$0")" && pwd)"
U=00000000-0000-4000-8000-000000000000
C=$(mktemp)
pedir() {  # puerto metodo camino -> imprime una linea y devuelve 0 si "kong corta con 404 en ambos"
  local sin con estado eco llego quien
  sin=$(curl -s --path-as-is -o /dev/null -w '%{http_code}' -X "$2" "http://127.0.0.1:$1$3")
  con=$(curl -s --path-as-is -D - -o "$C" -w '%{http_code}' -X "$2" -H "Authorization: Bearer $TOKEN" "http://127.0.0.1:$1$3" | tr -d '\r')
  estado=$(printf '%s' "$con" | tail -c 3)
  eco=$(printf '%s' "$con" | awk -F': ' 'tolower($1)=="x-eco"{print $2}')
  llego=$(python3 -c "import json,sys; print(json.load(open('$C')).get('path',''))" 2>/dev/null)
  if [ -n "$eco" ]; then quien="upstream=$eco path=$llego"; else quien="kong: $(tr -d '\n ' < "$C" | head -c 48)"; fi
  printf '%-6s %-66s sin=%s con=%s %s\n' "$2" "$3" "$sin" "$estado" "$quien"
  ULT_SIN=$sin; ULT_CON=$estado; ULT_ECO=$eco
}
fallas=0
nombre() { case $1 in 8000) echo "kong.yml local";; 8001) echo "kong.test.yml";; 8002) echo "kong.desplegado.yml PRODUCCION";; esac; }

echo "## §1 500 -> 404: %2F/%2f pegado a /api/v1 (REV-B5 §1). Produccion: 404 de Kong sin y con token; ningun artefacto: 5xx"
for p in 8000 8001 8002; do
  echo "### :$p ($(nombre $p))"
  for v in "/api/v1%2Fqr%2Fsimulador" "/api/v1%2fqr/simulador" "/api/v1%2Fqr%2Fsimulador/pagos/$U" "/api/v1%2fqr%2fsimulador/pagos/$U" \
           "/api/v1%2fqr/simulador/pagos/$U" "/API/V1%2FQR%2FSIMULADOR/pagos/$U" "/api/v1%2F" "/api/v1%2fgrupos/$U/detalle"; do
    pedir $p POST "$v"
    case "$ULT_SIN$ULT_CON" in 5*|???5*) echo "   FAIL: 5xx"; fallas=$((fallas+1));; esac
    if [ $p = 8002 ] && { [ "$ULT_SIN" != 404 ] || [ "$ULT_CON" != 404 ] || [ -n "$ULT_ECO" ]; }; then echo "   FAIL: produccion no corta con 404"; fallas=$((fallas+1)); fi
  done
done

echo; echo "## §2 Recorrido de directorios: 6 de REV-B5 §3 + 6 propias (B8). Produccion: 404 de Kong, nada llega a un upstream"
R5=("/api/v1/qr/x/..;/simulador/pagos/$U" "/api/v1/qr/x/%2e%2e;/simulador/pagos/$U" "/api/v1/qr/x/..%3B/simulador/pagos/$U"
    "/api/v1/qr/x/..%2Fsimulador/pagos/$U" "/api/v1/qr/x%2F..%2Fsimulador/pagos/$U" "/api/v1/qr/x%5C..%5Csimulador/pagos/$U")
B8=("/api/v1/qr/x/..%5Csimulador/pagos/$U" "/api/v1/qr/x/%2E%2E%2Fsimulador/pagos/$U" "/api/v1/qr/x/..;jsessionid=1/simulador/pagos/$U"
    "/api/v1/grupos/..%2F..%2Fqr/simulador/pagos/$U" "/api/v1/qr/x%5c..%5csimulador/pagos/$U" "/api/v1/qr/x/..%3bsimulador/pagos/$U"
    "/api/v1/qr/x/.%2e/simulador/pagos/$U" "/api/v1/grupos/$U%2F..%2F..%2Fadmin")
for p in 8000 8001 8002; do
  echo "### :$p ($(nombre $p))"
  for v in "${R5[@]}" "${B8[@]}"; do
    pedir $p POST "$v"
    case "$ULT_SIN$ULT_CON" in 5*|???5*) echo "   FAIL: 5xx"; fallas=$((fallas+1));; esac
    if [ $p = 8002 ] && { [ "$ULT_CON" != 404 ] || [ -n "$ULT_ECO" ]; }; then echo "   FAIL: llega a un upstream en produccion"; fallas=$((fallas+1)); fi
  done
done

echo; echo "## §3 Rutas legitimas en produccion (:8002): las 8 altas + 10 del contrato -> 401 sin token, 200 del upstream con token y el path intacto"
while read -r tipo metodo camino svc; do
  pedir 8002 "$metodo" "/api/v1$camino"
  if [ -z "$ULT_ECO" ] || [ "$ULT_CON" != 200 ] || [ "$(python3 -c "import json; print(json.load(open('$C'))['path'].split('?')[0])")" != "$camino" ]; then
    # Las publicas (@Publico) no exigen token: el 401 se mira aparte, el 200 con path intacto es la condicion.
    echo "   FAIL ($tipo): no llego intacta al upstream"; fallas=$((fallas+1))
  fi
done < <(python3 -I "$AQUI/legitimas.py" "$RAIZ")
for v in "/api/v1/qr/ordenes" "/api/v1/qr/simuladores" "/api/v1/version"; do pedir 8002 GET "$v"; done
rm -f "$C"
echo; echo "fallas=$fallas"
exit $((fallas > 0))
