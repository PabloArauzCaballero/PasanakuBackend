#!/usr/bin/env bash
# Mide el costo de CPU del healthcheck viejo (JVM) y del nuevo (/dev/tcp) sobre un broker real, y demuestra
# que un broker colgado (SIGSTOP) pasa a unhealthy y vuelve. Usa el compose base con proyecto y red propios.
# Al terminar DETIENE su broker de prueba; no borra nada.
#   despliegue/host/pruebas/medir_kafka.sh <directorio-de-trabajo>
set -euo pipefail
RAIZ=$(cd "$(dirname "$0")/../../.." && pwd)
IMG=${IMAGEN_KAFKA:-confluentinc/cp-kafka:7.7.1}
TMP=${1:?falta el directorio de trabajo}
mkdir -p "$TMP"
python3 - "$RAIZ/despliegue/compose/base.yml" "$TMP/kafka.yml" "$IMG" <<'PY'
import sys, yaml
base = yaml.safe_load(open(sys.argv[1]))
k = base["services"]["kafka"]
k.pop("profiles"); k.pop("container_name")
k["image"] = sys.argv[3]; k["networks"] = ["n"]
yaml.safe_dump({"name": "prueba-n2-kafka", "networks": {"n": {}}, "services": {"kafka": k}}, open(sys.argv[2], "w"), sort_keys=False)
PY
dc() { docker compose -f "$TMP/kafka.yml" "$@"; }
trap 'dc stop >/dev/null 2>&1' EXIT
dc up -d --wait >/dev/null 2>&1
C=$(dc ps -q kafka)
salud() { docker inspect -f '{{.State.Health.Status}}' "$C"; }
echo "broker: $(salud)"
cpu_usec() { # microsegundos de CPU consumidos por el contenedor (cgroup v2 o v1)
  docker exec "$C" sh -c 'if [ -f /sys/fs/cgroup/cpu.stat ]; then grep usage_usec /sys/fs/cgroup/cpu.stat; else echo "ns $(cat /sys/fs/cgroup/cpuacct/cpuacct.usage)"; fi' | awk '$1 == "ns" { printf "%d\n", $2 / 1000; next } { print $2 }'
}
nuevo=$(python3 -c 'import sys,yaml; print(yaml.safe_load(open(sys.argv[1]))["services"]["kafka"]["healthcheck"]["test"][-1].replace("$$","$"))' "$TMP/kafka.yml")
medir() { # nombre comando...
  local nombre=$1 a b t0 r0 ms total n=20 i
  shift
  # se descuenta el consumo propio del broker en reposo durante el mismo tiempo
  sleep 20
  a=$(cpu_usec); sleep 30; b=$(cpu_usec); r0=$(( (b - a) / 30 ))
  a=$(cpu_usec); t0=$(date +%s%N)
  for ((i = 0; i < n; i++)); do docker exec "$C" "$@" >/dev/null 2>&1 || echo "  fallo la revision $nombre"; done
  b=$(cpu_usec); ms=$(( ($(date +%s%N) - t0) / 1000000 ))
  total=$(( b - a - r0 * ms / 1000 ))
  echo "$nombre: $(( total / n / 1000 )) ms de CPU y $(( ms / n )) ms de reloj por revision (n=$n; reposo $((r0 / 1000)) ms de CPU/s descontado)"
}
medir "viejo (kafka-broker-api-versions)" sh -c 'kafka-broker-api-versions --bootstrap-server kafka:9092 >/dev/null 2>&1'
medir "nuevo (bash /dev/tcp)" bash -c "$nuevo"
echo "--- broker colgado (SIGSTOP del proceso java)"
pid=$(docker inspect -f '{{.State.Pid}}' "$C")
t0=$(date +%s); kill -STOP "$pid"
until [ "$(salud)" = unhealthy ]; do
  sleep 3
  [ $(($(date +%s) - t0)) -lt 240 ] || { echo "NO detectado"; kill -CONT "$pid"; exit 1; }
done
echo "unhealthy a los $(($(date +%s) - t0)) s"
docker inspect -f '{{range .State.Health.Log}}exit={{.ExitCode}} {{end}}' "$C"
kill -CONT "$pid"; t0=$(date +%s)
until [ "$(salud)" = healthy ]; do
  sleep 3
  [ $(($(date +%s) - t0)) -lt 120 ] || { echo "no se recupero"; exit 1; }
done
echo "healthy otra vez a los $(($(date +%s) - t0)) s de continuar"
