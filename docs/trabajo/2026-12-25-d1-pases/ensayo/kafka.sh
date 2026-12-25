#!/usr/bin/env bash
# Actualiza el broker del ensayo con los 17 servicios arriba, sobre los MISMOS datos, y vuelve atras.
#   kafka.sh <carpeta de todo.sh> <infra.yml con la imagen nueva>
set -uo pipefail
S=$1; NUEVA=$2; AQUI=$(cd "$(dirname "$0")" && pwd); K=aportaya-d3-infra-kafka-1; ENVF=$S/d3/entorno.env
export D3_PUERTO_PG=5444 D3_PUERTO_PGBOUNCER=6444 D3_IMAGEN_MINIO=d1-minio:local D3_DIR=$S/d3
k() { docker exec -e KAFKA_HEAP_OPTS=-Xmx128m $K "$@" 2>/dev/null; }
foto() { # topicos con su ultimo mensaje, y posicion de cada lector con posicion guardada
  k kafka-get-offsets --bootstrap-server kafka:9092 | sort > "$S/k-$1-mensajes.txt"
  k kafka-consumer-groups --bootstrap-server kafka:9092 --describe --all-groups --offsets | awk '$4 ~ /^[0-9]+$/ {print $1,$2,$3,$4}' | sort > "$S/k-$1-lectores.txt"
  echo "   $1: topicos $(cut -d: -f1 "$S/k-$1-mensajes.txt" | sort -u | wc -l), mensajes $(awk -F: '{s+=$3} END {print s+0}' "$S/k-$1-mensajes.txt"), posiciones $(wc -l < "$S/k-$1-lectores.txt")"
}
retro() { awk -v FS="$3" -v n="$4" 'NR==FNR {k=$1; for(i=2;i<n;i++) k=k FS $i; a[k]=$n; next} {k=$1; for(i=2;i<n;i++) k=k FS $i; b[k]=$n} END {for (k in a) if (!(k in b) || b[k]+0 < a[k]+0) c++; print c+0}' "$1" "$2"; }
sanos() { docker ps --filter label=com.docker.compose.project=aportaya-d3 --filter health=healthy --format x | wc -l; }
cambiar() { # etiqueta infra.yml foto-previa
  local t0 t; t0=$(date +%s); docker compose -p aportaya-d3-infra --env-file "$ENVF" -f "$2" up -d --no-deps kafka 2>&1 | tail -1
  until [ "$(docker inspect -f '{{.State.Health.Status}}' $K)" = healthy ]; do t=$(( $(date +%s)-t0 )); [ $t -gt 150 ] && { echo "   NO quedo sano"; docker logs $K 2>&1 | tail -5; return 1; }; sleep 2; done
  echo "[$(date -u +%T)] $1: $(docker inspect -f '{{.Config.Image}}' $K), sano en $(( $(date +%s)-t0 ))s"; sleep 45; foto "$1"
  echo "   topicos que retroceden: $(retro "$S/k-$3-mensajes.txt" "$S/k-$1-mensajes.txt" : 3); lectores que retroceden: $(retro "$S/k-$3-lectores.txt" "$S/k-$1-lectores.txt" ' ' 4); contenedores sanos: $(sanos)"
  "$S/venv/bin/python" "$AQUI/ejercicio.py" "$S/w-nuevo" "$1" | grep -E 'MAL|operaciones mal'
}
bash "$AQUI/colas-de-error.sh" $K; foto antes
cambiar nueva "$NUEVA" antes && cambiar vuelta "$S/w-nuevo/despliegue/ensayos/arranque/infra.yml" nueva && cambiar nueva-otra-vez "$NUEVA" vuelta
echo "reinicios de servicios: $(docker ps -aq --filter label=com.docker.compose.project=aportaya-d3 | xargs docker inspect -f '{{.RestartCount}}' | awk '{s+=$1} END {print s}')"
echo "eventos de las bandejas de salida, por estado:"
docker exec aportaya-d3-infra-postgres-1 psql -U pasanaku -d pasanaku -tAc "select string_agg(format('select estado::text e, count(*) n from %I.evento_dominio group by 1', table_schema), ' union all ') from information_schema.tables where table_name = 'evento_dominio'" \
  | sed 's/^/select e, sum(n) from (/; s/$/) x group by 1/' | docker exec -i aportaya-d3-infra-postgres-1 psql -U pasanaku -d pasanaku -tA | sed 's/^/   /'
