#!/usr/bin/env bash
# Mismo pago de prueba disparado dos veces sobre la misma orden: el segundo no acredita de nuevo.
set -u
B="http://127.0.0.1/api/v1"
TOK=$(curl -s -X POST $B/sesiones -H 'content-type: application/json' -H 'X-Request-Id: '$(cat /proc/sys/kernel/random/uuid) -d "{\"telefonoE164\":\"+59170009102\",\"credencial\":\"$CLAVE\",\"huellaDispositivo\":\"l13-web-ensayo\",\"plataforma\":\"WEB\"}" | python3 -c 'import sys,json;print(json.load(sys.stdin)["tokenAcceso"])')
ORD=$(docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc "select id from nucleo_financiero.orden_recarga where cuenta_billetera_id='e2e00000-0000-4000-8000-0000000b0002' order by solicitada_en desc limit 1")
sal() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc "select saldo_disponible from nucleo_financiero.cuenta_billetera where id='e2e00000-0000-4000-8000-0000000b0002'"; }
echo "orden=$ORD saldo antes=$(sal)"
for i in 1 2; do
  curl -s -o /tmp/p$i.json -w "intento $i: HTTP %{http_code}\n" -X POST $B/recargas-de-prueba/$ORD/pago -H "authorization: Bearer $TOK" -H 'X-Request-Id: '$(cat /proc/sys/kernel/random/uuid) -H 'Idempotency-Key: 5d0c2a58-2f41-4b7e-9a0e-13a1b2c3d4e5'
  python3 -c "import json;d=json.load(open('/tmp/p$i.json'));print('  cuerpo:',{k:d[k] for k in list(d)[:6]})"
done
echo "saldo despues=$(sal)"
