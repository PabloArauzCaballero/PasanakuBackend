#!/usr/bin/env bash
# Ensayo EJEC-4: deja Postgres + Kafka + 8 servicios + cuentas sintéticas listos, en una base LOCAL DESCARTABLE.
#   ENSAYO_DIR=/tmp/ensayo-ejec4 bash levantar.sh
# Idempotente: lo que ya está arriba se reutiliza. Secretos solo en $ENSAYO_DIR (fuera del repo).
set -euo pipefail
cd "$(dirname "$0")"
RAIZ="$(cd ../../../.. && pwd)"
export ENSAYO_DIR="${ENSAYO_DIR:-/tmp/ensayo-ejec4}"
mkdir -p "$ENSAYO_DIR"
log() { echo "[ensayo] $*"; }
psqlf() { docker exec -i -e PGOPTIONS='-c client_min_messages=warning' aportaya-postgres psql -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f "/repo/$1" >/dev/null; log "$1 aplicado"; }

# 1 · Imágenes (Docker Hub limita: se toman del mirror y se etiquetan con el nombre que usa el compose).
docker image inspect postgres:16 >/dev/null 2>&1 || { docker pull -q mirror.gcr.io/library/postgres:16 && docker tag mirror.gcr.io/library/postgres:16 postgres:16; }
docker image inspect mirror.gcr.io/confluentinc/cp-kafka:7.7.1 >/dev/null 2>&1 || docker pull -q mirror.gcr.io/confluentinc/cp-kafka:7.7.1

# 2 · Postgres, esquema y semillas (la base de dev queda marcada por despliegue/compose/init).
if ! docker exec aportaya-postgres psql -U pasanaku -d pasanaku -Atc "SELECT 1 FROM grupos.grupo WHERE codigo_publico = 'GRP-DEMO-01'" 2>/dev/null | grep -q 1; then
  docker compose -f "$RAIZ/despliegue/compose/base.yml" up -d --wait postgres
  psqlf sql/aplicar.sql
  (cd "$RAIZ" && python3 scripts/generar_semillas.py >/dev/null)
  psqlf sql/60_semillas/sembrar.sql
  psqlf sql/61_dev/sembrar_dev.sql
else
  docker start aportaya-postgres >/dev/null; log "base ya sembrada: se reutiliza"
fi
(cd "$RAIZ" && python3 scripts/generar_compose.py >/dev/null)

# 3 · Kafka PUBLICADO en el host (127.0.0.1:9092). Sin él, cada servicio rechaza todo token con 401: el validador de
#     revocaciones falla cerrado mientras no lee el tema aportaya.identidad.revocacion (R4-04 de REV-4).
if ! docker ps --format '{{.Names}}' | grep -qx aportaya-kafka; then
  docker rm -f aportaya-kafka >/dev/null 2>&1 || true
  docker run -d --name aportaya-kafka -p 127.0.0.1:9092:9092 \
    -e CLUSTER_ID=MkU3OEVBNTcwNTJENDM2Qk -e KAFKA_NODE_ID=1 -e KAFKA_PROCESS_ROLES=broker,controller \
    -e KAFKA_CONTROLLER_QUORUM_VOTERS=1@localhost:9093 -e KAFKA_LISTENERS=PLAINTEXT://0.0.0.0:9092,CONTROLLER://localhost:9093 \
    -e KAFKA_ADVERTISED_LISTENERS=PLAINTEXT://127.0.0.1:9092 -e KAFKA_LISTENER_SECURITY_PROTOCOL_MAP=PLAINTEXT:PLAINTEXT,CONTROLLER:PLAINTEXT \
    -e KAFKA_CONTROLLER_LISTENER_NAMES=CONTROLLER -e KAFKA_INTER_BROKER_LISTENER_NAME=PLAINTEXT -e KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR=1 \
    -e KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR=1 -e KAFKA_TRANSACTION_STATE_LOG_MIN_ISR=1 -e KAFKA_AUTO_CREATE_TOPICS_ENABLE=true \
    -e KAFKA_HEAP_OPTS="-Xmx512m -Xms256m" mirror.gcr.io/confluentinc/cp-kafka:7.7.1 >/dev/null
fi
until docker exec aportaya-kafka kafka-topics --bootstrap-server 127.0.0.1:9092 --list >/dev/null 2>&1; do sleep 2; done
docker exec aportaya-kafka kafka-topics --bootstrap-server 127.0.0.1:9092 --create --if-not-exists \
  --topic aportaya.identidad.revocacion --partitions 1 --replication-factor 1 >/dev/null
log "kafka en 127.0.0.1:9092 con aportaya.identidad.revocacion"

# 4 · Cuentas sintéticas: operadores con TOTP nuevo y la cuenta de servicio de entregas.
python3 operadores.py >/dev/null && python3 cuenta_servicio.py >/dev/null && log "cuentas sintéticas en $ENSAYO_DIR"

# 5 · Servicios (bootJar si falta) con el entorno local de despliegue/compose/servicios.yml.
SERVICIOS="identidad aportes cumplimiento organizador grupos nucleo-financiero auditoria entregas"
for s in $SERVICIOS; do
  ls "$RAIZ/servicios/$s/build/libs/"*.jar >/dev/null 2>&1 || (cd "$RAIZ" && ./gradlew -q --no-daemon ":servicios:$s:bootJar")
done
S="$ENSAYO_DIR/servicio.json"
campo() { python3 -c "import json,sys;print(json.load(open(sys.argv[1]))[sys.argv[2]])" "$S" "$1"; }
for s in $SERVICIOS; do
  pid="$ENSAYO_DIR/logs/$s.pid"
  if [ -f "$pid" ] && kill -0 "$(cat "$pid")" 2>/dev/null; then continue; fi
  if [ "$s" = entregas ]; then
    # Enfriamiento de ensayo de 1 s (en el código: PT24H): la cuenta verificada se puede usar en la misma corrida.
    python3 lanzar.py entregas APORTAYA_CUENTAS_ENFRIAMIENTO=PT1S ENTREGAS_SERVICIO_TELEFONO="$(campo telefono)" \
      ENTREGAS_SERVICIO_CLAVE="$(campo clave)" ENTREGAS_SERVICIO_TOTP_SEMILLA="$(campo semilla)" >/dev/null
  else
    python3 lanzar.py "$s" >/dev/null
  fi
done
for p in 8081 8082 8083 8084 8085 8086 8087 8088; do
  until curl -s -m 2 "http://127.0.0.1:$p/actuator/health/readiness" | grep -q UP; do sleep 3; done
done
log "8 servicios con readiness UP"

# 6 · Artefactos generados que el portal necesita para compilar (gitignorados: en un clon limpio no están).
(cd "$RAIZ" && yarn workspace @aportaya/tokens build >/dev/null) && log "tokens generados"
CLIENTES=""
for d in "$RAIZ"/servicios/*/src/main/resources/openapi; do CLIENTES="$CLIENTES :servicios:$(basename "$(dirname "$(dirname "$(dirname "$(dirname "$d")")")")"):generarClienteAngular"; done
(cd "$RAIZ" && ./gradlew -q --no-daemon $CLIENTES) && log "clientes Angular en clientes/angular/"

# 7 · Proxy por prefijo para ng serve (sin gateway ni NGINX).
python3 generar_proxy.py
