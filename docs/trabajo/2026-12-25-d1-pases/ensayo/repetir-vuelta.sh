#!/usr/bin/env bash
# Busca el reinicio de PostgreSQL visto una vez en la vuelta atras. Corre sobre el stack de stack.sh, con los servicios arriba.
#   repetir-vuelta.sh <sueltas> <completas> <salida> <orden de stack.sh vuelta...>
# sueltas: restaurar y cambiar el nombre con PgBouncer CONECTADO (el orden de la corrida que fallo). completas: la vuelta entera.
set -uo pipefail
N=$1; M=$2; SAL=$3; shift 3; P=aportaya-d3-infra-postgres-1; : > "$SAL"
pg() { docker exec -i -e PGUSER=pasanaku $P "$@"; }
for a in "log_connections=on" "log_disconnections=on" "log_line_prefix='%m [%p] %q%u@%d/%a/%h '"; do pg psql -qd postgres -c "ALTER SYSTEM SET ${a%%=*} = ${a#*=}"; done
pg psql -qd postgres -c 'select pg_reload_conf()' >/dev/null
caidas() { docker logs $P 2>&1 | grep -c 'server process .* exited with exit code\|was terminated by signal'; }
base=$(caidas)
for i in $(seq 1 "$N"); do
  pg dropdb --if-exists suelta >/dev/null 2>&1; pg createdb -T template0 suelta; pg pg_restore -d suelta --exit-on-error /tmp/pase.dump
  c=$(pg psql -tAd postgres -c "select count(*) from pg_stat_activity where datname='pasanaku'")
  r=$(pg psql -v ON_ERROR_STOP=1 -qd postgres -c 'ALTER DATABASE pasanaku RENAME TO pasanaku_x' 2>&1 | head -1)
  echo "[$(date -u +%T)] suelta $i: conexiones=$c caidas=$(( $(caidas)-base )) -> ${r:-cambio de nombre hecho}" | tee -a "$SAL"
  [ -n "$r" ] || pg psql -qd postgres -c 'ALTER DATABASE pasanaku_x RENAME TO pasanaku'
done
pg dropdb --if-exists suelta >/dev/null 2>&1
for i in $(seq 1 "$M"); do
  pg dropdb --if-exists pasanaku_pase >/dev/null 2>&1
  "$@" > "$SAL.completa-$i" 2>&1; echo "[$(date -u +%T)] completa $i: caidas=$(( $(caidas)-base )) $(grep -oE 'sanos: .*' "$SAL.completa-$i" | head -1) $(grep -E 'FALLA' "$SAL.completa-$i" | head -1)" | tee -a "$SAL"
done
echo "TOTAL caidas: $(( $(caidas)-base ))" | tee -a "$SAL"
