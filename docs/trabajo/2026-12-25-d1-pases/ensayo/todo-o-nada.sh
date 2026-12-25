#!/usr/bin/env bash
# todo-o-nada.sh <carpeta con sql/ de main> <imagen de esquema> <carpeta con sql/ nuevo>: cada caso parte de la misma base de main y mira si, al frenar, algo cambio.
set -u; N=d1todo-$$; RED=${RED:-d1-ensayos}; docker network inspect $RED >/dev/null 2>&1 || docker network create --subnet 10.213.7.0/24 $RED >/dev/null
docker run -d --name $N --network $RED --tmpfs /var/lib/postgresql/data -v "$1/sql:/sql:ro" -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=sintetica -e POSTGRES_DB=molde postgres:16 >/dev/null
trap 'docker stop -t 1 $N >/dev/null' EXIT; IM=$2
until docker exec $N psql -h 127.0.0.1 -U pasanaku -d molde -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
q() { docker exec -i $N psql -U pasanaku -d "$1" -X -qtA -v ON_ERROR_STOP=1; }
echo "alter database molde set app.entorno='dev'" | q postgres
for f in aplicar.sql 60_semillas/sembrar.sql 61_dev/sembrar_dev.sql; do docker exec -w /sql $N psql -U pasanaku -d molde -X -q -v ON_ERROR_STOP=1 -f /sql/$f >/dev/null 2>&1 || { echo "molde: fallo $f"; exit 1; }; done
echo "set session_replication_role=replica; update nucleo_financiero.orden_retiro set estado='RECHAZADA' where estado='EN_REVISION'" | q molde
huella() { { docker exec $N pg_dump -U pasanaku -s --no-comments "$1" | grep -vE '^(--|\\(un)?restrict|$)'; q "$1" <<'Q'
select format('select %L, count(*) from %I.%I;', schemaname||'.'||tablename, schemaname, tablename) from pg_tables where schemaname not in ('pg_catalog','information_schema') order by 1 \gexec
Q
} | md5sum | cut -c1-12; }
i=0
caso() { # nombre · espera (0 o frena) · sql previo · [orden al correr]
  i=$((i+1)); local b=c$i a d r; docker exec $N createdb -U pasanaku -T molde $b; echo "$3" | q $b >/dev/null || { echo "MAL siembra: $1"; return; }
  a=$(huella $b)
  docker run --rm --name $N-e --network $RED -e PGHOST=$N -e PGUSER=${QUIEN:-pasanaku} -e PGPASSWORD=sintetica -e PGDATABASE=$b ${SQL:+-v "$SQL:/sql:ro"} "$IM" > /tmp/$N.$i 2>&1 & local p=$!
  [ -z "${4:-}" ] || eval "$4"
  wait $p; r=$?; d=$(huella $b)
  local v=MAL; if [ "$2" = 0 ]; then [ $r = 0 ] && v=bien; else [ $r != 0 ] && [ "$a" = "$d" ] && v=bien; fi
  echo "$v · $1 · salida $r · $([ "$a" = "$d" ] && echo 'la base no cambio' || echo 'la base cambio')"
  grep -E 'ERROR|FATAL|connection|NO ENTRA|FRENADO|AVISO|tipo ensanchado|columna obligatoria|deberia ser|no se pudo|no pude|esquema: listo' /tmp/$N.$i | cut -c1-190 | sort -u | sed 's/^/      /'
  docker exec $N dropdb -U pasanaku --force --if-exists ${b}_ref >/dev/null 2>&1
}

# copia del sql nuevo con restricciones plantadas en tablas que ya existen y tienen filas
planta() { # carpeta · archivo · restriccion ...
  local d; d=$(mktemp -d); cp -r "$NUEVO/sql/." "$d"; chmod -R a+rX "$d"
  while [ $# -ge 2 ]; do sed -i "0,/^  CONSTRAINT pk_/s//  CONSTRAINT $2,\n&/" "$d"/10_tablas/$1; grep -q "$2" "$d"/10_tablas/$1 || echo "no plante $2" >&2; shift 2; done; echo "$d"
}
NUEVO=$3; R="set session_replication_role=replica;"
U=01_identidad_usuarios/usuario.sql; P=01_identidad_usuarios/permiso.sql
[ -n "${SOLO_NUEVOS:-}" ] || {
caso "limpia, viene de main" 0 ""
SQL=$(planta $U "ck_d1_a CHECK (length(codigo_publico) > 99)" $P "ck_d1_b CHECK (length(codigo) > 99)") caso "dos restricciones nuevas que no se cumplen" frena ""
LENTO=$(planta $U "ck_d1_lento CHECK (pg_sleep(1) IS NOT NULL)")
espera_lento() { until [ "$(echo "select count(*) from pg_stat_activity where datname='$1' and wait_event='PgSleep'" | q postgres)" -gt 0 ]; do sleep 0.2; done; }
SQL=$LENTO caso "se corta la conexion al agregar restricciones" frena "" 'espera_lento $b; echo "select pg_terminate_backend(pid) from pg_stat_activity where datname='"'"'$b'"'"' and wait_event='"'"'PgSleep'"'"'" | q postgres >/dev/null'
SQL=$LENTO caso "matan al que aplica" frena "" 'espera_lento $b; docker kill $N-e >/dev/null; sleep 40'
caso "retiro EN_REVISION" frena "$R alter table nucleo_financiero.orden_retiro disable trigger all; update nucleo_financiero.orden_retiro set estado='EN_REVISION' where id=(select id from nucleo_financiero.orden_retiro limit 1)"
caso "tipo incompatible" frena "alter table notificaciones.lista_supresion alter column identificador type bytea using null"
caso "numero con menos enteros" 0 "alter table catalogo.tipo_cambio alter column tipo_cambio type numeric(9,6)"
caso "numero con menos decimales" frena "alter table catalogo.tipo_cambio alter column tipo_cambio type numeric(12,2)"
caso "columna mas ancha que el modelo" 0 "alter table notificaciones.lista_supresion alter column identificador type varchar(900)"
}
ROTO=$(planta $U "ck_d1_roto CHECK (columna_que_no_existe > 0)") 2>/dev/null
SQL=$ROTO caso "el esquema nuevo no aplica ni en una base vacia" frena ""
echo "create role sinbase login password 'sintetica' nosuperuser bypassrls nocreatedb" | q postgres
QUIEN=sinbase caso "quien aplica no puede crear bases" frena ""
