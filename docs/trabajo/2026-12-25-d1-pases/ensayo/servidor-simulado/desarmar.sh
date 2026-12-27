#!/usr/bin/env bash
# Borra el servidor simulado, y solo ese.
R=$(cat /opt/aportaya/sim/es-simulado 2> /dev/null) && [ "$(readlink -f /opt/aportaya)" = "$R" ] || { echo "PARAR: /opt/aportaya no es el simulado"; exit 1; }
docker compose -p pgserv -f "$R/pg/docker-compose.yml" down -v; docker rm -fv aportaya-minio > /dev/null 2>&1; rm /opt/aportaya; rm -rf "${R:?}"
