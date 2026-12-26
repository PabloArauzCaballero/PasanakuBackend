: "${S:?falta S}"; P=$S/pase; D1=$S/d1/docs/trabajo/2026-12-25-d1-pases; G=$D1/GUIA-DEL-PASE.md; ENVF=$P/d3/entorno.env; K=aportaya-d3-infra-kafka-1; R=$P/respaldos; mkdir -p $R
export D3_DIR=$P/d3 D1_PYTHON=$P/venv/bin/python
clave() { grep "^$1=" "$ENVF" | cut -d= -f2-; }
sql() { docker exec -i -e PGUSER=pasanaku -e PGPASSWORD="$(clave BD_CLAVE_ADMIN)" aportaya-d3-infra-postgres-1 psql -d pasanaku -v ON_ERROR_STOP=1 "$@"; }
stk() { local v=$1 n=$2; shift 2; bash $D1/ensayo/stack.sh $P/$v $P/$n $P/salida "$@"; }
app() { local a=$1; shift; (cd $P/$a && export D3_PUERTO_PG=5444 D3_PUERTO_PGBOUNCER=6444 D3_PUERTO_GATEWAY=18080 D3_XMX=256m D3_MEM=512m; docker compose -p aportaya-d3 --env-file $ENVF -f docker-compose.coolify.yml -f despliegue/ensayos/arranque/servicios.override.yml -f $D1/ensayo/identidad.override.yml "$@"); }
sin_publicar() { sql -XtA < $D1/consultas/eventos-sin-publicar.sql | grep '|'; }
eval "$(grep -E '^bajando\(\)' $G)"
de_guia() { sed -n "/^$1() {/,/^}/p" $G | sed -E 's/\^\$s-/aportaya-d3-$s-/g; s/\^nucleo-financiero-/aportaya-d3-nucleo-financiero-/g'; }
eval "$(de_guia apagados)"; eval "$(de_guia gateway_ve)"
canales() { { python3 $P/$1/scripts/listar_topicos.py; echo aportaya.identidad.revocacion; } | sort -u > $R/canales-esperados.txt
 docker exec -e KAFKA_HEAP_OPTS=-Xmx128m $K kafka-topics --bootstrap-server kafka:9092 --list | sort -u > $R/canales-existentes.txt
 wc -l < $R/canales-esperados.txt; comm -23 $R/canales-esperados.txt $R/canales-existentes.txt > $R/canales-que-faltan.txt
 if [ "$(wc -l < $R/canales-esperados.txt)" -gt 100 ] && [ ! -s $R/canales-que-faltan.txt ]; then echo SEGUIR; else head -20 $R/canales-que-faltan.txt; echo PARAR; fi; }
h() { echo "[$(date -u +%T)] $*"; }
cta() { (cd $P/w-nuevo && mkdir -p -m 700 $P/secretos && PG_CONTENEDOR=aportaya-d3-infra-postgres-1 PG_ENV=/dev/null IDENTIDAD_CONTENEDOR=aportaya-d3-identidad-1 SECRETOS_DIR=$P/secretos PYTHON_BIN=$P/venv/bin/python CRYPTO_PYLIB=$P/d3/pylib bash despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh "$@"); }
cargar_ctas() { sed -i -E '/^[A-Z_]+_SERVICIO_(TELEFONO|CLAVE|TOTP_SEMILLA)=/d' $ENVF; cat $P/secretos/*.env | grep -E '^[A-Z_]+_SERVICIO_(TELEFONO|CLAVE|TOTP_SEMILLA)=' >> $ENVF; }
b64() { grep -E '_SERVICIO_(TELEFONO|CLAVE|TOTP_SEMILLA)=' $ENVF | while IFS='=' read -r k v; do echo "$k=$(printf %s "$v" | base64 -w0)"; done; }
pone() { grep -q "^$1=" $ENVF && sed -i "s|^$1=.*|$1=$2|" $ENVF || echo "$1=$2" >> $ENVF; }
d1c() { sql -X "${@:2}" < $D1/consultas/$1.sql; }
impuestos() { sql -qtA -F'|' < $D1/consultas/impuestos-vigentes.sql | awk -F'|' -v arregla=$([ "$1" = antes ] && echo 1 || echo 0) '{print} /^vigentes/ {n++; if ($2<1 || ($2>1 && !arregla)) m++; else if ($2>1) a++} /^codigos distintos/ {d++; if ($2!=0) m++} /por revisar/ {c++; if ($2!=0) a++} END {print (!n || d!=1 || c!=2 || m) ? "PARAR" : a ? "AVISAR" : "SEGUIR"}'; }
q_en() { docker exec -i -e PGUSER=pasanaku -e PGPASSWORD="$(clave BD_CLAVE_ADMIN)" aportaya-d3-infra-postgres-1 psql -XqtA -v ON_ERROR_STOP=1 "$@"; }
huella() { q_en -d "$1" -c "create table if not exists public.d1_columnas as select table_schema s, table_name t, array_agg(column_name::text order by ordinal_position) c from information_schema.columns join information_schema.tables using (table_schema, table_name) where table_type='BASE TABLE' and table_schema !~ '^(pg_|information_schema)' group by 1,2"; q_en -d "$1" < $D1/ensayo/huella.sql | sort > "$P/salida/$2"; q_en -d "$1" -c 'drop table public.d1_columnas'; }
