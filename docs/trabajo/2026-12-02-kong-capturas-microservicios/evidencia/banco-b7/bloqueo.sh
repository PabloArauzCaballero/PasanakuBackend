#!/usr/bin/env bash
# H3.S2.M6 ronda 5: variantes del camino del simulador contra Kong REAL en los 3 artefactos.
# Salida: status sin token | status con token | quien respondio (X-Eco del doble, o "kong" si nadie).
# curl --path-as-is: el cliente no normaliza; lo que llega a Kong es lo escrito.
set -uo pipefail
TOKEN="${TOKEN:?}"
U=00000000-0000-4000-8000-000000000000
variantes=(
  "/api/v1/qr/simulador/pagos/$U"            "/api/v1/qr/simulador/pagos/$U/aviso"
  "/api/v1/qr/simulador/grupos/$U/pagos"     "/api/v1/qr/simulador"
  "/api/v1/qr/SIMULADOR/pagos/$U"            "/api/v1/qr/Simulador/pagos/$U/aviso"
  "/API/V1/QR/SIMULADOR/pagos/$U"            "/api/v1/QR/simulador/pagos/$U"
  "/api/v1/qr%2Fsimulador/pagos/$U"          "/api/v1/qr%2fsimulador/pagos/$U"
  "/api/v1/qr/simulador%2Fpagos%2F$U"        "/api/v1/qr/SIMULADOR%2fpagos/$U"
  "/api/v1/qr/%73imulador/pagos/$U"          "/api/v1/qr/%53IMULADOR/pagos/$U"
  "/api/v1/%71%72/%73%69%6d%75%6c%61%64%6f%72/pagos/$U"
  "/api/v1/qr//simulador/pagos/$U"           "/api/v1/qr/./simulador/pagos/$U"
  "/api/v1/qr/x/../simulador/pagos/$U"       "/api/v1/qr/simulador;x=1/pagos/$U"
  "/api/v1/qr/simulador.json"                "/api/v1/qr/%2573imulador/pagos/$U"
  "/api/v1/qr/%2553IMULADOR/pagos/$U"        "/api/v1/qr%252Fsimulador/pagos/$U"
  "/api/v1%2Fqr%2Fsimulador/pagos/$U"        "/api/v1%2fqr%2fsimulador/pagos/$U"
  "/api/v1%2fqr/simulador/pagos/$U"          "/API/V1%2FQR%2FSIMULADOR/pagos/$U"
  "/api/v1/qr/x/..;/simulador/pagos/$U"      "/api/v1/qr/x/%2e%2e;/simulador/pagos/$U"
  "/api/v1/qr/x/..%3B/simulador/pagos/$U"    "/api/v1/qr/x/..%2Fsimulador/pagos/$U"
  "/api/v1/qr/x%2F..%2Fsimulador/pagos/$U"   "/api/v1/qr/x%5C..%5Csimulador/pagos/$U"
  "/api/v1/qr/sim%75lador/pagos/$U"          "/api/v1/qr/simulado%72/pagos/$U"
  "/api/v1/qr/%25%37%33imulador/pagos/$U"    "/api/v1/%2E%2E/api/v1/qr/simulador/pagos/$U"
  "/api/v1/qr/ordenes"                       "/api/v1/qr/simuladores"
  "/api/v1/grupos/$U/detalle"                "/api/v1/grupos/x%2F..%2Fadmin"
)
for puerto in 8000 8001 8002; do
  echo "### :$puerto ($(case $puerto in 8000) echo kong.yml local;; 8001) echo kong.test.yml;; 8002) echo kong.desplegado.yml produccion;; esac))"
  for v in "${variantes[@]}"; do
    sin=$(curl -s --path-as-is -o /dev/null -w '%{http_code}' -X POST "http://127.0.0.1:$puerto$v")
    con=$(curl -s --path-as-is -D - -o /tmp/b7-cuerpo -w '%{http_code}' -X POST -H "Authorization: Bearer $TOKEN" "http://127.0.0.1:$puerto$v" | tr -d '\r')
    estado=$(printf '%s' "$con" | tail -c 3)
    eco=$(printf '%s' "$con" | awk -F': ' 'tolower($1)=="x-eco"{print $2}')
    llego=$(python3 -c "import json,sys; print(json.load(open('/tmp/b7-cuerpo')).get('path',''))" 2>/dev/null)
    if [ -n "$eco" ]; then quien="upstream=$eco path=$llego"; else quien="kong: $(tr -d '\n ' < /tmp/b7-cuerpo | head -c 50)"; fi
    printf '%-58s sin=%s con=%s %s\n' "$v" "$sin" "$estado" "$quien"
  done
done
