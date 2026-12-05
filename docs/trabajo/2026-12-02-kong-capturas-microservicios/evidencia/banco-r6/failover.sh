#!/usr/bin/env bash
# REV-B6 regresion H3.S3.M3/M4: docker stop REAL de r6-aportes-2 con carga (4 clientes, ~80 ms, sin reintentos), 50 GET
# con la replica caida, docker start y espera POR CONDICION a HEALTHY. :8000 (kong.yml, 2 targets de aportes).
set -uo pipefail
sanos(){ curl -s http://127.0.0.1:8100/upstreams/aportes.upstream/health | python3 -c "import json,sys; print(sum(t['health']=='HEALTHY' for t in json.load(sys.stdin)['data']))"; }
 AQUI="$(cd "$(dirname "$0")" && pwd)"; T=$(cat /tmp/claude-0/r6/token)
for n in 1 2; do
  until [ "$(sanos)" = 2 ]; do sleep 1; done   # arranca solo con los 2 targets HEALTHY (por condicion)
  echo "### corrida $n"; antes=$(docker logs r6-kong-local 2>&1 | wc -l)
  python3 -I "$AQUI/carga.py" "$T" 30 > /tmp/claude-0/r6/carga-$n.txt & pid=$!
  sleep 3   # la caida ocurre a t+3 s de carga (como en REV-B2..B5)
  docker stop r6-aportes-2 >/dev/null; echo "docker stop r6-aportes-2 -> exit $?"
  wait $pid; cat /tmp/claude-0/r6/carga-$n.txt
  d=$(for i in $(seq 50); do curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $T" http://127.0.0.1:8000/api/v1/pagos/proveedores; done | sort | uniq -c | tr '\n' ' ')
  echo "50 GET con aportes-2 caida: $d"
  echo "salud: $(curl -s http://127.0.0.1:8100/upstreams/aportes.upstream/health | python3 -c "import json,sys; print([(t['target'],t['health']) for t in json.load(sys.stdin)['data']])")"
  docker start r6-aportes-2 >/dev/null; s=$(date +%s)
  until [ "$(sanos)" = 2 ]; do sleep 1; done
  echo "HEALTHY de nuevo a t+$(( $(date +%s) - s )) s"
  echo "log de Kong en la corrida: 5xx=$(docker logs r6-kong-local 2>/dev/null | tail -n +$antes | grep -cE '" 5[0-9]{2} ') binaryheap=$(docker logs r6-kong-local 2>&1 | tail -n +$antes | grep -c binaryheap)"
done
