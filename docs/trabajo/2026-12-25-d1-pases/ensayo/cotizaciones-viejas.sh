#!/usr/bin/env bash
# cotizaciones-viejas.sh <imagen de esquema vieja> <imagen de esquema nueva>
# #1034 sobre una base con cotizaciones anteriores: ninguna fila se pierde ni viola lo nuevo. PostgreSQL propio y descartable.
set -eu
N=d1cot-$$; R=$N-red
docker network create $R >/dev/null
docker run -d --name $N --network $R -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=sintetica -e POSTGRES_DB=pasanaku postgres:16 >/dev/null
trap 'docker stop -t 1 $N >/dev/null' EXIT
until docker exec $N psql -h 127.0.0.1 -U pasanaku -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
q() { docker exec $N psql -U pasanaku -X -tA -v ON_ERROR_STOP=1 -c "$1" 2>&1; }
aplicar() { docker run --name "$N-$2" --network $R -e PGHOST=$N -e PGUSER=pasanaku -e PGPASSWORD=sintetica -e PGDATABASE=pasanaku -e ROLES_CLAVE=sintetica "$1" 2>&1 | grep -E 'ERROR|esquema:' | tail -3 | tee /tmp/d1cot.ultimo; grep -q 'esquema: listo' /tmp/d1cot.ultimo || { echo 'FAIL el esquema no termino'; exit 1; }; }
huella() { q "select count(*)||' filas, huella '||md5(string_agg(id::text||referencia_id||clave_idempotencia||monto_total,'|' order by id)) from tarifas.cotizacion_comision"; }
insertar() { # cuenta referencia clave (cuenta - = como el codigo viejo, que no conoce la columna)
  local c='' v=''; [ "$1" = - ] || { c=', cotizada_por'; v=", '$1'"; }
  q "insert into tarifas.cotizacion_comision (concepto_tarifa_id, tarifario_id, referencia_tipo, referencia_id, monto_base, monto_comision, monto_impuesto, monto_total, moneda, desglose, valida_hasta, clave_idempotencia$c) select c.id, c.tarifario_id, 'PAGO', '$2', 100, 1, 0, 1, 'BOB', '{}', now(), '$3'$v from (select id, tarifario_id from tarifas.concepto_tarifa order by id limit 1) c" | grep -oE 'INSERT 0 1|unique constraint "[a-z_]+"' || true
}
echo "== esquema viejo"; aplicar "$1" viejo
q "insert into tarifas.cotizacion_comision (concepto_tarifa_id, tarifario_id, referencia_tipo, referencia_id, monto_base, monto_comision, monto_impuesto, monto_total, moneda, desglose, valida_hasta, clave_idempotencia)
  select c.id, c.tarifario_id, 'PAGO', md5((i/3)::text)::uuid, 100, 1, 0, 1, 'BOB', '{}', now(), 'clave-'||(i%3)||'-'||(i/2) from generate_series(1,5000) i, (select id, tarifario_id from tarifas.concepto_tarifa order by id limit 1) c" >/dev/null
A=$(huella); echo "antes:   $A"
echo "== esquema nuevo"; aplicar "$2" nuevo
D=$(huella); echo "despues: $D"; [ "$A" = "$D" ] && echo "PASS ninguna fila cambio" || echo "FAIL cambiaron filas"
q "select 'sin cuenta: '||count(*) filter (where cotizada_por is null)||', sin huella: '||count(*) filter (where huella_pedido is null) from tarifas.cotizacion_comision"
echo "indices: $(q "select string_agg(indexname||case when indisvalid then ' valido' else ' INVALIDO' end, ', ') from pg_indexes join pg_index on indexrelid=(schemaname||'.'||indexname)::regclass where tablename='cotizacion_comision' and indexname like 'uq%'")"
r=00000000-0000-4000-8000-00000000000a c1=00000000-0000-4000-8000-000000000001 c2=00000000-0000-4000-8000-000000000002
echo "codigo nuevo, cuenta 1:              $(insertar $c1 $r k)"
echo "codigo nuevo, cuenta 1 repite:       $(insertar $c1 $r k)"
echo "codigo nuevo, cuenta 2, misma clave: $(insertar $c2 $r k)"
echo "vuelta atras, codigo viejo:          $(insertar - $r k)"
echo "vuelta atras, codigo viejo repite:   $(insertar - $r k)"
echo "== segunda pasada del nuevo"; aplicar "$2" nuevo2
echo "== el esquema VIEJO sobre la base nueva"; aplicar "$1" viejo2
