#!/usr/bin/env bash
# Deja el montaje como antes del pase: base del respaldo tomado al cerrar, version vieja arriba y la guia pedida instalada.
#   S=<carpeta> bash reiniciar.sh <sha-viejo> <sha-nuevo> <sha-de-la-guia>
set -uo pipefail; AQUI=$(cd "$(dirname "$0")" && pwd); B=$S/base-antes-del-pase.dump
[ -s "$B" ] || cp "$(ls -t /opt/aportaya/respaldos/antes-del-pase-*.dump | head -1)" "$B"
touch /opt/aportaya/vigia/mantenimiento; . "$S/servidor/ambiente.sh"; deshacer
docker ps -aq --filter label=com.docker.compose.project=aportaya-d3 | xargs -r docker rm -f >/dev/null; docker stop aportaya-pgbouncer >/dev/null
P() { docker exec -i aportaya-postgres psql -U pasanaku -d postgres -tAc "$1"; }
for b in $(P "select datname from pg_database where datname like 'pasanaku%' or datname like 'ensayo%'"); do docker exec aportaya-postgres dropdb -U pasanaku --force "$b"; done
docker exec aportaya-postgres createdb -U pasanaku -T template0 pasanaku; docker exec -i aportaya-postgres pg_restore -U pasanaku -d pasanaku --exit-on-error < "$B" || exit 1
docker start aportaya-pgbouncer >/dev/null; for i in esquema kong $(ls /opt/aportaya/repo/servicios); do docker tag "aportaya/$i:s1-$(git rev-parse "$1^{commit}" | cut -c1-12)" "aportaya/$i:test"; done
git -C /opt/aportaya/repo fetch -q origin test; git -C /opt/aportaya/repo checkout -q -f FETCH_HEAD; bash /opt/aportaya/bin/disparar-despliegue.sh > "$S/reinicio.log" 2>&1; echo "despliegue de la vieja: $?"
bash "$AQUI/armar.sh" "$1" "$2" "$3" 2>&1 | tail -3; bash "$AQUI/variables-y-hora.sh"
