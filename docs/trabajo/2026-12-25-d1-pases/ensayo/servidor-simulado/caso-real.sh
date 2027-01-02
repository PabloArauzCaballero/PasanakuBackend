#!/usr/bin/env bash
# El caso de TEST desde el 1/1/2027, sobre copias de la base recien armada. Uso: caso-real.sh <codigo que ya no sirve> <codigo del pase>
. /opt/aportaya/sim/entorno; REPO=$(cd "$(dirname "$0")" && git rev-parse --show-toplevel); P=aportaya-postgres
q() { docker exec $P psql -U pasanaku -d "$1" -tAc "$2"; }
echo "   fecha de la base: $(q pasanaku "select current_date")"
echo "   ultimos meses: $(q pasanaku "select pg_get_expr(relpartbound, oid) from pg_class where oid = to_regclass('comun.bitacora_evento_202712')")"
aplicar() { # codigo · nombre de la copia
  q postgres "drop database if exists $2" > /dev/null; q postgres "create database $2 template pasanaku" > /dev/null
  local d; d=$(mktemp -d); git -C "$REPO" archive "$1" sql despliegue | tar -x -C "$d"; docker exec $P rm -rf /tmp/c; docker cp "$d" $P:/tmp/c; rm -rf "$d"
  correr /tmp/c "$2"; }
correr() { # carpeta del codigo en el contenedor · base. Deja en sim/pico el maximo de candados que vio a la vez
  ( m=0; while [ ! -e "$SIM/fin" ]; do n=$(q postgres 'select count(*) from pg_locks'); [ "${n:-0}" -le "$m" ] || { m=$n; echo $m > "$SIM/pico"; }; /usr/bin/sleep 0.2; done ) & local s=$! r
  docker exec $P bash -c "ln -sfn $1/sql /sql && PGUSER=pasanaku PGPASSWORD=ensayo PGHOST=127.0.0.1 PGDATABASE=$2 ROLES_CLAVE=ensayo bash $1/despliegue/aplicar-esquema.sh" > "$SIM/caso-$2.log" 2>&1; r=$?
  touch "$SIM/fin"; wait $s; rm -f "$SIM/fin"; return $r; }
aplicar "$1" caso_viejo; r=$?; m=MAL; [ $r != 0 ] && grep -q 'would overlap partition' "$SIM/caso-caso_viejo.log" && m=bien
echo "$m $1 sobre la base como TEST: salida $r · $(grep -m1 'ERROR' "$SIM/caso-caso_viejo.log" | cut -c1-200)"
aplicar "$2" caso_nuevo; r=$?; m=MAL; [ $r = 0 ] && m=bien
echo "$m $2 sobre la misma base: salida $r · meses de 2028: $(q caso_nuevo "select count(*) from pg_class where relname ~ '_2028[0-9]{2}\$' and relkind = 'r'")"
[ $r = 0 ] || tail -5 "$SIM/caso-caso_nuevo.log"
q postgres "drop database if exists caso_vuelta" > /dev/null; q postgres "create database caso_vuelta template pasanaku" > /dev/null
correr /t/vuelta caso_vuelta; r=$?; m=MAL; [ $r = 0 ] && m=bien
echo "$m el codigo de antes con los tres archivos del arreglo (la vuelta atras) sobre la misma base: salida $r"; [ $r = 0 ] || tail -5 "$SIM/caso-caso_vuelta.log"
q postgres "drop database caso_vuelta" > /dev/null
q postgres "drop database caso_viejo" > /dev/null; q postgres "drop database caso_nuevo" > /dev/null
echo "   candados a la vez, maximo visto: $(cat "$SIM/pico") · caben $(q postgres "select current_setting('max_connections')::int * current_setting('max_locks_per_transaction')::int")"
docker exec $P ln -sfn /t/antes/sql /sql
