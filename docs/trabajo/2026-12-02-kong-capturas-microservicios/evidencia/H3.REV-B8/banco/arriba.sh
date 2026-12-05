#!/usr/bin/env bash
# REV-B8 §5b: banco de REV-B6 (versionado, sin cambios) + Kafka + grupos REAL en la red r6
source "$(dirname "$0")/env.sh"
mkdir -p /tmp/claude-0/r6
docker pull -q redis:7-alpine >/dev/null 2>&1
{
echo "# REV-B8 §5b banco arriba — $(date -u +%FT%TZ) — HEAD $(git rev-parse --short HEAD)"
echo '$ GRUPOS_REAL=1 CLAVES=/tmp/claude-0/r6/claves bash banco-r6/banco.sh arriba'
GRUPOS_REAL=1 CLAVES=/tmp/claude-0/r6/claves bash "$TR/evidencia/banco-r6/banco.sh" arriba 2>&1 | grep -v '^sha256'
docker network connect --alias postgres r6 revb8-pg
docker rm -f revb8-kafka revb8-grupos >/dev/null 2>&1
docker run -d --name revb8-kafka --network r6 --network-alias kafka -e KAFKA_NODE_ID=1 -e KAFKA_PROCESS_ROLES=broker,controller \
  -e KAFKA_CONTROLLER_QUORUM_VOTERS=1@kafka:9093 -e KAFKA_LISTENERS=PLAINTEXT://kafka:9092,CONTROLLER://kafka:9093 \
  -e KAFKA_ADVERTISED_LISTENERS=PLAINTEXT://kafka:9092 -e KAFKA_LISTENER_SECURITY_PROTOCOL_MAP=PLAINTEXT:PLAINTEXT,CONTROLLER:PLAINTEXT \
  -e KAFKA_CONTROLLER_LISTENER_NAMES=CONTROLLER -e KAFKA_INTER_BROKER_LISTENER_NAME=PLAINTEXT -e KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR=1 \
  -e KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR=1 -e KAFKA_TRANSACTION_STATE_LOG_MIN_ISR=1 -e KAFKA_AUTO_CREATE_TOPICS_ENABLE=false \
  apache/kafka:3.8.1 >/dev/null; echo "kafka exit=$?"
docker run -d --name revb8-grupos --network r6 --network-alias grupos -m 1g -v "$R/servicios/grupos/build/libs/grupos-1.0.0.jar:/app.jar:ro" \
  -e BD_URL=jdbc:postgresql://postgres:5432/pasanaku -e BD_CLAVE=revb8-sintetica -e KAFKA_URL=kafka:9092 \
  -e JWKS_URI=http://identidad:8080/.well-known/jwks.json eclipse-temurin:21-jre java -jar /app.jar >/dev/null; echo "grupos exit=$?"
for i in $(seq 1 120); do
  r=$(docker run --rm --network r6 python:3.12-alpine python3 -c "import urllib.request as u;print(u.urlopen('http://grupos:8080/actuator/health/readiness',timeout=2).read().decode())" 2>/dev/null)
  case "$r" in *UP*) break ;; esac
  [ "$(docker inspect -f '{{.State.Status}}' revb8-grupos)" = exited ] && { echo "grupos termino"; docker logs revb8-grupos 2>&1 | grep -iE 'error|caused|missing' | head -5; break; }
  sleep 2
done
echo "grupos readiness: $r (intento $i)"
} 2>&1 | tee "$EV/21-banco-arriba.txt"
