#!/usr/bin/env bash
# Prueba kafka_estado.py contra un broker REAL y lo contrasta con kafka-consumer-groups (la via con JVM).
# Usa el broker que dejo medir_kafka.sh; al terminar lo detiene. No borra nada.
#   despliegue/host/pruebas/probar_kafka_estado.sh <directorio-de-trabajo>
set -euo pipefail
RAIZ=$(cd "$(dirname "$0")/../../.." && pwd)
TMP=${1:?falta el directorio de trabajo de medir_kafka.sh}
dc() { docker compose -f "$TMP/kafka.yml" "$@"; }
trap 'dc stop >/dev/null 2>&1' EXIT
dc up -d --wait >/dev/null 2>&1
C=$(dc ps -q kafka)
IP=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$C")
en() { docker exec -i "$C" "$@"; }
S=$(date +%s)
T="prueba.$S" ACTIVO="activo-$S" PARADO="parado-$S" FAM="instancia-$S-"
en kafka-topics --bootstrap-server kafka:9092 --create --topic "$T" --partitions 2 >/dev/null
producir() { seq "$1" | en kafka-console-producer --bootstrap-server kafka:9092 --topic "$T"; }
consumir() { en kafka-console-consumer --bootstrap-server kafka:9092 --topic "$T" --group "$1" --from-beginning --max-messages "$2" >/dev/null 2>&1; }
producir 10
consumir "$PARADO" 10
consumir "${FAM}vieja" 10
docker exec -d "$C" kafka-console-consumer --bootstrap-server kafka:9092 --topic "$T" --group "$ACTIVO"
docker exec -d "$C" kafka-console-consumer --bootstrap-server kafka:9092 --topic "$T" --group "${FAM}nueva"
sleep 12
revisar() { python3 "$RAIZ/despliegue/host/kafka_estado.py" --broker "$IP:9092" --estado "$TMP/estado-$S.json" --umbral 100 --corridas 2 --familia "$FAM" "$@" | grep -- "$S" || true; }
fallos=0
exigir() { # descripcion, patron, texto [no]
  local hay=no
  grep -qE "$2" <<<"$3" && hay=si
  if [ "$hay" = "${4:-si}" ]; then echo "PASS $1"; else echo "FAIL $1"; fallos=$((fallos + 1)); fi
}
echo "--- primera revision"
r=$(revisar --detalle)
echo "$r"
exigir "grupo detenido se avisa" "ALERTA.sin_consumidor.$PARADO" "$r"
exigir "grupo con consumidor no se avisa" "ALERTA.*$ACTIVO" "$r" no
exigir "instancia vieja de una familia viva no se avisa" "ALERTA.*$FAM" "$r" no
echo "--- contraste con kafka-consumer-groups (JVM)"
en kafka-consumer-groups --bootstrap-server kafka:9092 --describe --group "$PARADO" 2>&1 | grep -v '^$'
for _ in 1 2; do producir 80; sleep 6; r=$(revisar); echo "$r"; done
oraculo=$(en kafka-consumer-groups --bootstrap-server kafka:9092 --describe --group "$PARADO" 2>/dev/null | awk '$2 ~ /^prueba/ { s += $6 } END { print s }')
mio=$(revisar --detalle | awk -v g="$PARADO" '$2 == g { sub("atraso=", "", $5); print $5 }')
echo "atraso segun JVM=$oraculo, segun kafka_estado=$mio"
exigir "el atraso coincide con la herramienta oficial" "^$oraculo$" "$mio"
echo "--- atraso creciente en un grupo CON consumidor (pausado con SIGSTOP)"
en sh -c "for p in /proc/[0-9]*; do tr '\\0' ' ' < \$p/cmdline 2>/dev/null | grep -q -- '--group $ACTIVO' && grep -q '^java' \$p/comm && kill -STOP \${p#/proc/}; done; true"
for i in 1 2 3; do producir 120; r=$(revisar); echo "revision $i: ${r:-sin alertas}"; done
exigir "atraso creciente se avisa" "ALERTA.atraso.$ACTIVO" "$r"
echo "--- costo de una revision completa"
/usr/bin/env python3 - "$RAIZ/despliegue/host/kafka_estado.py" "$IP" "$TMP/estado-costo.json" <<'PY'
import resource, subprocess, sys, time
t = time.time()
for _ in range(20):
    subprocess.run([sys.executable, sys.argv[1], "--broker", sys.argv[2] + ":9092", "--estado", sys.argv[3]], stdout=subprocess.DEVNULL, check=True)
u = resource.getrusage(resource.RUSAGE_CHILDREN)
print(f"kafka_estado.py: {(u.ru_utime + u.ru_stime) / 20 * 1000:.0f} ms de CPU y {(time.time() - t) / 20 * 1000:.0f} ms de reloj por revision (n=20)")
PY
echo "--- broker inalcanzable"
rc=0
python3 "$RAIZ/despliegue/host/kafka_estado.py" --broker "$IP:9" --estado "$TMP/x.json" || rc=$?
exigir "sin broker sale con 2" '^2$' "$rc"
echo "fallos: $fallos"
[ "$fallos" = 0 ]
