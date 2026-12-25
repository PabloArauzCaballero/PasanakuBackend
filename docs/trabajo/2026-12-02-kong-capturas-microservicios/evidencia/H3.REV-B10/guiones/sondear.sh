#!/usr/bin/env bash
# sondear.sh <config>: arranca Kong con la config y dispara los requests; cuenta lo que llega al eco
S=$(cd "$(dirname "$0")/.." && pwd); U=7d1c2e4a-0000-4000-8000-00000000abcd
echo "== $(basename $1 .yml)"; $S/bin/kong.sh "$1" || exit 0
for p in "/api/v1/qr/simulador/pagos/$U" "/api/v1/qr;x/simulador/pagos/$U" "/api/v1/qr/;/simulador/pagos/$U" "/api/v1/QR;x/Simulador/pagos/$U" \
         "/api/v1/cuentas-bancarias/$U/verificacion-de-prueba" "/api/v1/cuentas-bancarias;x/$U/verificacion-de-prueba" \
         "/api/v1/cuentas-bancarias/$U/;/verificacion-de-prueba" "/api/v1/cuentas-bancarias/;/$U/verificacion-de-prueba" \
         "/api/v1/cuentas-bancarias/$U/x/..;/verificacion-de-prueba" "/api/v1/aportes/..;/qr/simulador/pagos/$U" \
         "/api/v1/aportes/%2e%2e;/qr/simulador/pagos/$U" "/api/v1/aportes/..%2Fqr%2Fsimulador/pagos/$U" "/api/v1/qr/simulador%2Fpagos/$U" \
         "/api/v1/qr/simulador%3B/pagos/$U" "/api/v1/qr//simulador/pagos/$U" "/api/v1/qr/s%69mulador/pagos/$U" "/api/v1/qr/simulad%6fr/pagos/$U" \
         "/api/v1/qr/%73imulador/pagos/$U" "/api/v1/qr/simulador/../simulador/pagos/$U"; do
  : > $S/eco.log
  r=$(curl -s --path-as-is -X POST -H 'Host: a.example.test' -H 'Kong-Debug: 1' -D $S/hdr -o $S/resp -w '%{http_code}' "http://127.0.0.1:18000$p")
  sleep 0.2
  l=$(grep -v actuator $S/eco.log | head -1)
  rn=$(grep -i "^kong-route-name" $S/hdr | tr -d "\r" | cut -d" " -f2); printf "%-62s HTTP %s route=%-45s %s\n" "$p" "$r" "${rn:--}" "${l:-(eco: nada)}"
done
