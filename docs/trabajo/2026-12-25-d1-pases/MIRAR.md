# Mirar cómo está TEST (solo lee)

Se copia **todo** el bloque, se pega en el servidor y se manda lo que muestra a la orquestadora. No detiene, no arranca y no escribe en la base: solo descarga el código de `test`. No muestra claves ni datos de personas. Termina en `CAMINO 1`, `2` o `3`.

```bash
cd /opt/aportaya && PASE=d6810d712707027fb6ecd7dba69a93f25dd2deac SOLO_MIRAR=1 bash <<'FIN_MIRAR'
# Paso 0: como esta TEST antes de tocar nada. SOLO LEE: no detiene, no arranca y no escribe en la base; fuera de pase/ no escribe nada.
# Lo corre «bash pase/pase.sh mirar», tambien con la base caida. No muestra claves ni datos de personas.
ANTES=a2d579fdc6e2585cb0e08f421d2a30d436cdfb26
PG=aportaya-postgres
titulo() { printf '\n== %s\n' "$*"; }
corto() { cut -c1-200; }

git -C repo fetch -q origin test < /dev/null 2> /dev/null # solo descarga el codigo, para comparar
titulo "Hora en Bolivia"; TZ=America/La_Paz date '+%d/%m %H:%M'
titulo "Despliegue automatico y vigia"
for u in aportaya-autodespliegue.timer aportaya-autodespliegue.service aportaya-vigia.timer; do echo "$u: $(systemctl is-active $u 2> /dev/null || true)"; done
grep -E '^\[[0-9]{4}-|^esquema: ' logs/autodespliegue.log 2> /dev/null | tail -n 12 | corto
titulo "Version desplegada"
echo "ultimo construido: $(cut -c1-9 ultimo-construido 2> /dev/null || echo 'no se lee')"
for f in ultimo-fallido esquema-adelantado; do [ ! -s $f ] || echo "$f: $(head -1 $f | corto)"; done
echo "desplegados (los ultimos): $(tail -n 3 desplegados 2> /dev/null | cut -c1-9 | paste -sd' ')"
echo "test en GitHub: $(git -C repo ls-remote origin refs/heads/test 2> /dev/null | cut -c1-9)"
echo "este pase lleva: ${PASE:0:9}"
titulo "Contenedores (nombre, estado)"
docker ps -a --format '{{.Names}} {{.Status}}' 2> /dev/null | grep -E "^(aportaya-|gateway-|alarmas-|esquema|$(ls repo/servicios | paste -sd'|')-)" | sed -E 's/-[a-z0-9]{24}-[0-9]+ / /' | sort
titulo "Imagenes guardadas de la version desplegada"
v=$(cut -c1-12 ultimo-construido 2> /dev/null); n=0; t=0
for s in $(ls repo/servicios) kong; do t=$((t + 1)); docker image inspect "aportaya/$s:sha-$v" > /dev/null 2>&1 && n=$((n + 1)); done
echo "$n de $t con la etiqueta sha-$v"
titulo "Disco y memoria"; df -BG /var/lib/docker 2> /dev/null | tail -n 1; free -m 2> /dev/null | sed -n 2p
titulo "Respaldos que hay en el servidor"
ls -l --time-style=+%d/%m-%H:%MZ respaldos/*.dump 2> /dev/null | awk '{print $6, $5 " bytes", $NF}' | tail -n 6

titulo "Base de datos"
q() { docker exec $PG psql -U "$(docker exec $PG printenv POSTGRES_USER)" -d pasanaku -tAc "$1" 2> /dev/null; }
echo "contenedor: $(docker inspect -f '{{.State.Status}} (reinicios {{.RestartCount}})' $PG 2> /dev/null || echo 'no existe')"
if [ "$(q 'select 1')" != 1 ]; then
  docker logs --tail 40 $PG 2>&1 | grep -E 'FATAL|PANIC|ERROR' | sed -E 's/(DETAIL|STATEMENT).*//' | tail -n 5 | corto
  echo; echo "CAMINO 3 · la base no contesta. PARAR: no seguir y avisar a la orquestadora con todo lo de arriba"; exit 1
fi
echo "contesta. Tablas: $(q "select count(*) from pg_tables where schemaname not in ('pg_catalog','information_schema')")"
# las tablas que este pase agrega sobre la version que corria: ninguna = esquema de antes; todas = el nuevo
tablas() { git -C repo ls-tree -r --name-only "$1" sql/10_tablas | sed -n 's|.*/\([a-z0-9_]*\)\.sql$|\1|p' | sort -u; }
nuevas=$(comm -13 <(tablas $ANTES) <(tablas "$PASE")); total=$(grep -c . <<< "$nuevas")
[ "$total" -gt 0 ] || { echo "PARAR: no se pudieron comparar las tablas de las dos versiones (falta el codigo en repo/)"; exit 1; }
hay=$(q "select count(*) from pg_tables where tablename = any(string_to_array('$(paste -sd, <<< "$nuevas")', ',')) and schemaname not in ('pg_catalog','information_schema')")
echo "tablas que trae este pase: $hay de $total"
echo "indices a medio crear: $(q 'select count(*) from pg_index where not indisvalid')"
echo "conexiones de la aplicacion: $(q "select count(*) from pg_stat_activity where datname='pasanaku' and usename like 'svc\_%'")"
q "select 'trabajo de esquema corriendo ahora' from pg_stat_activity where datname like 'pasanaku%' and query ilike '%aplicar.sql%' and pid <> pg_backend_pid() limit 1"

if [ "$hay" = 0 ]; then camino="CAMINO 1 · la base esta sana con el esquema de antes: seguir con la hoja corta"
else
  camino="CAMINO 2 · el esquema nuevo ya esta aplicado, entero o en parte ($hay de $total): se sigue con la hoja corta y el pase lo vuelve a aplicar. Volver a ${ANTES:0:9} con el respaldo de hoy NO sirve (ver «Si algo sale mal» de la hoja): avisar a la orquestadora"
fi
if [ -z "${SOLO_MIRAR:-}" ]; then
# Solo se anota antes de empezar el pase: despues, lo que hay es obra del propio pase.
if [ ! -e pase/estado/base-tocada ] && [ ! -e pase/estado/cerrar ] && [ ! -e respaldos/pase-en-curso.txt ]; then
  if [ "$hay" = 0 ]; then rm -f pase/estado/esquema-ya-nuevo; else date > pase/estado/esquema-ya-nuevo; fi
  sanos=$(docker ps --filter health=healthy --format '{{.Names}}' | grep -cE "^(gateway|$(ls repo/servicios | paste -sd'|'))-")
  esperados=$(($(ls repo/servicios | wc -l) + 1))
  if [ "$sanos" = "$esperados" ]; then rm -f pase/estado/caido; else date > pase/estado/caido; echo "TEST esta caido: $sanos de $esperados sanos (los servicios y la entrada). El pase no le va a exigir que este andando"; fi
fi
fi
echo; echo "$camino"
FIN_MIRAR
```
