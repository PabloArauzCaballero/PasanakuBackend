#!/usr/bin/env bash
# repetidos.sh <esquema viejo> <esquema nuevo>: con dos entregas del mismo origen, la consulta las ve y el esquema nuevo falla (#1043)
set -eu; N=d1repe-$$; Q=$(dirname "$0")/movimientos-repetidos.sql
docker network create $N-r >/dev/null
docker run -d --name $N --network $N-r -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=sintetica -e POSTGRES_DB=pasanaku postgres:16 >/dev/null
trap 'docker stop -t 1 $N >/dev/null' EXIT
until docker exec $N psql -h 127.0.0.1 -U pasanaku -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
q() { docker exec -i $N psql -U pasanaku -X -v ON_ERROR_STOP=1; }
aplicar() { docker run --network $N-r -e PGHOST=$N -e PGUSER=pasanaku -e PGPASSWORD=sintetica -e PGDATABASE=pasanaku -e ROLES_CLAVE=sintetica "$1" 2>&1 | grep -E 'ERROR|DETAIL|esquema: listo' | cut -c1-200; }
echo "== viejo"; aplicar "$1"; echo "== sin repetidos"; q < "$Q"
q <<'E'
set session_replication_role = replica;
insert into nucleo_financiero.transaccion_billetera (tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal, clave_idempotencia, hash_registro)
 select 'ENTREGA_DE_FONDO', 'APLICADA', 'BOB', 10, 'AJUSTE', '00000000-0000-4000-8000-0000000000aa', 'API', 'sint-'||i, 'sint-'||i from generate_series(1, 2) i;
E
echo "== con dos del mismo origen"; q < "$Q"; echo "== nuevo"; aplicar "$2"
