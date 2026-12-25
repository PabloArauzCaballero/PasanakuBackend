#!/usr/bin/env bash
# Condicion 43: todo topico con un oyente tiene su cola de error (<topico>.DLT). Se mira el broker, no el codigo: asi no se
# escapa un oyente que nombra su topico con una constante. Correr con los 17 servicios arriba.   colas-de-error.sh [contenedor]
set -euo pipefail
K=${1:-aportaya-d3-infra-kafka-1}; k() { docker exec -e KAFKA_HEAP_OPTS=-Xmx128m "$K" "$@" --bootstrap-server kafka:9092 2>/dev/null; }
todos=$(k kafka-topics --list | sort)
oidos=$(docker exec -e KAFKA_HEAP_OPTS=-Xmx128m "$K" kafka-consumer-groups --bootstrap-server kafka:9092 --describe --all-groups --members --verbose 2>/dev/null \
  | grep -oE 'aportaya\.[a-z_]+\.[a-z_]+' | sort -u)
faltan=$(comm -23 <(sed 's/$/.DLT/' <<< "$oidos" | sort) <(grep '\.DLT$' <<< "$todos"))
echo "topicos con oyente: $(grep -c . <<< "$oidos"); sin cola de error: $(grep -c . <<< "$faltan" || true)"; [ -z "$faltan" ] || { sed 's/^/  falta /' <<< "$faltan"; exit 1; }
