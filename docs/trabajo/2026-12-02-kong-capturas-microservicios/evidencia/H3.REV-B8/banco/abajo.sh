#!/usr/bin/env bash
source "$(dirname "$0")/env.sh"
docker rm -f revb8-grupos revb8-kafka revb8-pg revb8-k >/dev/null 2>&1
CLAVES=/tmp/claude-0/r6/claves bash "$TR/evidencia/banco-r6/banco.sh" abajo
docker compose -p revb8 -f docker-compose.coolify.yml down -v >/dev/null 2>&1
docker compose -p revb8 -f "$SB/compose.produccion.yaml" down -v >/dev/null 2>&1
docker image rm -f aportaya/kong:revb8 aportaya/kong:revb8-test aportaya/kong:revb8-local aportaya/kong:revb8-mut aportaya/kong:revb8-gmut \
  aportaya/kong:ci r6/kong:sinargs r6/kong:local r6/kong:test r6/kong:antes python:3.12-alpine eclipse-temurin:21-jre redis:7-alpine >/dev/null 2>&1
docker image prune -f >/dev/null 2>&1
docker builder prune -f --filter until=2h >/dev/null 2>&1
rm -rf /tmp/claude-0/r6
pkill -f 'banco-r6/eco.py' 2>/dev/null
echo "contenedores revb8/r6: $(docker ps -a --format '{{.Names}}' | grep -cE '^(revb8|r6)-')"
echo "redes r6/revb8: $(docker network ls --format '{{.Name}}' | grep -cE '^(r6|revb8)')"
echo "volumenes revb8: $(docker volume ls --format '{{.Name}}' | grep -c revb8)"
echo "imagenes revb8/r6: $(docker images --format '{{.Repository}}:{{.Tag}}' | grep -cE 'revb8|^r6/')"
echo "eco.py: $(pgrep -fl 'eco.py' | wc -l | tr -d ' ') · gradle: $(pgrep -fl GradleWrapperMain | wc -l | tr -d ' ')"
df -h /System/Volumes/Data | tail -1
