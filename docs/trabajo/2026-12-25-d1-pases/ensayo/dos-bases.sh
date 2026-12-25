#!/usr/bin/env bash
# dos-bases.sh <esquema viejo> <esquema de test hoy> <esquema de dev>
# TEST puede estar en cualquiera de las dos versiones: los dos caminos tienen que terminar en el mismo esquema y sin perder filas.
set -eu; N=d1dos-$$
RED=${RED:-d1-ensayos}; docker network inspect $RED >/dev/null 2>&1 || docker network create --subnet 10.213.7.0/24 $RED >/dev/null
docker run -d --name $N --network $RED --tmpfs /var/lib/postgresql/data -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=sintetica -e POSTGRES_DB=directo postgres:16 >/dev/null
trap 'docker stop -t 1 $N >/dev/null' EXIT
until docker exec $N psql -h 127.0.0.1 -U pasanaku -d directo -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
q() { docker exec -i $N psql -U pasanaku -d "$1" -X -tA -v ON_ERROR_STOP=1; }
aplicar() { echo -n "$1 <- $2: "; docker run --rm --network $RED -e PGHOST=$N -e PGUSER=pasanaku -e PGPASSWORD=sintetica -e PGDATABASE=$1 -e ROLES_CLAVE=sintetica "$2" > /tmp/$N.log 2>&1 && tail -1 /tmp/$N.log || { grep ERROR /tmp/$N.log; exit 1; }; }
filas() { q "$1" <<'E' | sort
select format('select %L||'' ''||count(*) from %I.%I;', schemaname||'.'||tablename, schemaname, tablename) from pg_tables where schemaname not in ('pg_catalog','information_schema') order by 1 \gexec
E
}
forma() { docker exec $N pg_dump -U pasanaku -d "$1" -s --no-owner | grep -vE '^(--|$|\\(un)?restrict)' | sort | md5sum; }
aplicar directo "$1"
q directo >/dev/null <<'E'
insert into tarifas.cotizacion_comision (concepto_tarifa_id, tarifario_id, referencia_tipo, referencia_id, monto_base, monto_comision, monto_impuesto, monto_total, moneda, desglose, valida_hasta, clave_idempotencia)
 select c.id, c.tarifario_id, 'PAGO', md5((i/3)::text)::uuid, 100, 1, 0, 1, 'BOB', '{}', now(), 'clave-'||(i%3)||'-'||(i/2) from generate_series(1,5000) i, (select id, tarifario_id from tarifas.concepto_tarifa order by id limit 1) c;
E
q postgres <<< "create database dossaltos template directo" >/dev/null
filas directo > /tmp/$N.antes
aplicar directo "$3"; aplicar dossaltos "$2"; aplicar dossaltos "$3"; aplicar dossaltos "$3"
filas directo > /tmp/$N.d; filas dossaltos > /tmp/$N.s
echo "forma directo:    $(forma directo)"; echo "forma dos saltos: $(forma dossaltos)"
cmp -s /tmp/$N.d /tmp/$N.s && echo "PASS mismas filas en las dos ($(wc -l < /tmp/$N.d) tablas)" || { echo "FAIL filas distintas"; diff /tmp/$N.d /tmp/$N.s; }
echo "tablas con menos filas que antes:"; join <(sort /tmp/$N.antes) <(sort /tmp/$N.d) | awk '$3<$2'
