#!/usr/bin/env bash
# sondear.sh <config> [env docker extra...]: Kong real + requests de borde; muestra que route gana y que llega al eco
G=$(cd "$(dirname "$0")" && pwd); U=7d1c2e4a-0000-4000-8000-00000000abcd; LOG=$G/../eco.log
echo "== $(basename $1 .yml)"; : > $LOG; $G/kong.sh "$@" || exit 0
for p in "POST /api/v1/qr/simulador/pagos/$U" "GET /api/v1/qr/simulador/pagos/$U" "POST /api/v1/qr/simulador/avisos-de-pago" \
         "POST /api/v1/cuentas-bancarias/$U/verificacion-de-prueba" "POST /api/v1/qr/s%69mulador/pagos/$U" "POST /api/v1/QR/Simulador/pagos/$U" \
         "POST /api/v1/qr;x/simulador/pagos/$U" "POST /api/v1/aportes/..;/qr/simulador/pagos/$U" "POST /api/v1/aportes/%2e%2e/qr/simulador/pagos/$U" \
         "POST /api/v1/entregas/..;/cuentas-bancarias/$U/verificacion-de-prueba" \
         "POST /api/v1/pagos/webhooks/..%2F..%2Fqr%2Fsimulador%2Fpagos%2F$U" "POST /api/v1/aportes/x"; do
  m=${p%% *}; q=${p#* }; : > $LOG.p
  r=$(curl -s --path-as-is -X $m -H 'Kong-Debug: 1' -D $G/hdr -o $G/resp -w '%{http_code}' "http://127.0.0.1:18000$q")
  sleep 0.3
  l=$(grep -v actuator $LOG | tail -n +$(( $(cat $G/n 2>/dev/null || echo 0) + 1 )) | head -1); wc -l < <(grep -v actuator $LOG) > $G/n
  rn=$(grep -i "^kong-route-name" $G/hdr | tr -d "\r" | cut -d" " -f2); printf "%-4s %-72s HTTP %s route=%-44s %s\n" "$m" "${q//$U/<uuid>}" "$r" "${rn:--}" "$(echo "${l:-(eco: nada)}" | sed "s/$U/<uuid>/g")"
done
sleep 3; echo "-- eco, todo lo recibido en la corrida (agrupado):"; sed "s/$U/<uuid>/g" $LOG | sort | uniq -c | sed 's/^/   /'
rm -f $G/n
