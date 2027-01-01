# bash pase/pase.sh restaurar respaldos/ARCHIVO.dump : la base pasa a tener los DATOS de ese respaldo. Solo cuando la orquestadora lo diga.
# No borra nada: antes respalda lo que hay, y la base que se reemplaza queda guardada con otro nombre. Deja los servicios detenidos.
# No vuelve a la version de antes: eso es «volver», y con el esquema nuevo ya aplicado no se puede.
PG=aportaya-postgres
f=${1:-}
if [ ! -s "$f" ]; then
  echo "PARAR: decir que respaldo, por ejemplo: bash pase/pase.sh restaurar respaldos/previo-....dump. Los que hay:"
  ls -l --time-style=+%d/%m-%H:%MZ respaldos/*.dump 2> /dev/null | awk '{print "  " $6, $5 " bytes", $NF}'; exit 1
fi
f=$(realpath "$f")
U=$(docker exec $PG printenv POSTGRES_USER) || { echo "PARAR: la base no contesta. Avisar a la orquestadora"; exit 1; }
p() { docker exec -i $PG psql -U "$U" -d postgres -v ON_ERROR_STOP=1 -qtA "$@"; }
hay() { [ "$(p -c "select 1 from pg_database where datname = '$1'" < /dev/null)" = 1 ]; }
# un corte justo entre los dos cambios de nombre: la base nueva ya estaba completa, se termina de poner
if ! hay pasanaku && hay pasanaku_restaurada; then p -c 'alter database pasanaku_restaurada rename to pasanaku' < /dev/null && echo "Habia quedado a medias: se termino de poner el respaldo. SEGUIR"; exit; fi
hay pasanaku || { echo "PARAR: no existe la base «pasanaku». Avisar a la orquestadora"; exit 1; }
cuenta() { docker exec -i $PG psql -U "$U" -d "$1" -tAc "select (select count(*) from identidad.usuario) || ' personas, ' || (select count(*) from nucleo_financiero.movimiento_contable) || ' movimientos'" < /dev/null; }

# lugar para la base aparte y para el respaldo de lo que hay: vez y media lo que ocupa hoy
libre=$(docker exec $PG df -Pk /var/lib/postgresql/data < /dev/null | awk 'NR==2 {print $4}'); hace=$(p -c "select pg_database_size('pasanaku') / 1024 * 3 / 2" < /dev/null)
[ "${libre:-0}" -gt "${hace:-999999999999}" ] || { echo "PARAR: no hay lugar en el disco: libres ${libre:-?} KB, hacen falta ${hace:-?}. No se cambio nada"; exit 1; }
echo "Se arma una base aparte con el respaldo, y se revisa antes de cambiar nada..."
p -c 'drop database if exists pasanaku_restaurada' -c 'create database pasanaku_restaurada template template0' < /dev/null || { echo "PARAR: no se pudo crear la base aparte"; exit 1; }
docker exec -i $PG pg_restore -U "$U" -d pasanaku_restaurada --exit-on-error < "$f" || { echo "PARAR: el respaldo no se pudo restaurar. No se cambio nada"; exit 1; }
# permisos y ajustes de la base misma (no van con los datos)
docker exec -i $PG pg_restore --create -s -f - < "$f" | grep -E '^(ALTER DATABASE|GRANT [A-Z, ]+ ON DATABASE|REVOKE [A-Z, ]+ ON DATABASE|ALTER ROLE .* IN DATABASE)' \
  | sed -E 's/DATABASE "?pasanaku"?( |;)/DATABASE pasanaku_restaurada\1/' | p || { echo "PARAR: no se pudieron poner los permisos de la base. No se cambio nada"; exit 1; }
# con el codigo nuevo ya desplegado, un respaldo del esquema de antes dejaria servicios que no coinciden con la base, y «desplegar» no lo volveria a aplicar
nueva=$(docker exec -i $PG psql -U "$U" -d pasanaku_restaurada -tAc "select to_regclass('grupos.solicitud_sustitucion') is not null" < /dev/null)
if [ "$nueva" != t ] && git -C repo diff --quiet "$PASE" "$(cat ultimo-construido 2> /dev/null)" -- . ':!docs' 2> /dev/null; then
  p -c 'drop database pasanaku_restaurada' < /dev/null; echo "PARAR: lo desplegado es el codigo nuevo y ese respaldo es del esquema de antes. No se cambio nada. Avisar a la orquestadora"; exit 1; fi

echo; echo "La base tiene hoy: $(cuenta pasanaku)"; echo "El respaldo tiene:  $(cuenta pasanaku_restaurada) (es de $(TZ=America/La_Paz date -r "$f" '+%d/%m %H:%M'), hora de Bolivia)"
echo "Se detienen los servicios y TEST queda sin andar. Lo cargado despues del respaldo deja de verse (queda guardado)."
read -rp "Escribir RESTAURAR para seguir: " r; [ "$r" = RESTAURAR ] || { p -c 'drop database pasanaku_restaurada' < /dev/null; echo "No se hizo nada."; exit 1; }

# como al volver atras: el vigia y el despliegue automatico volverian a levantar lo que se detiene
systemctl disable --now aportaya-autodespliegue.timer; systemctl disable --now aportaya-vigia.timer 2> /dev/null; mkdir -p vigia && touch vigia/mantenimiento
docker ps --format '{{.Names}}' | grep -E "^($(ls repo/servicios | paste -sd'|')|gateway|alarmas)-" | xargs -r docker stop > /dev/null
a=respaldos/antes-de-restaurar-$(date -u +%Y%m%dT%H%M%SZ).dump
( umask 077; docker exec $PG pg_dump -U "$U" -Fc pasanaku > "$a" ) < /dev/null && docker exec -i $PG pg_restore -l < "$a" > /dev/null || { echo "PARAR: no se pudo respaldar lo que hay hoy. No se cambio la base"; exit 1; }
v=pasanaku_reemplazada_$(date -u +%Y%m%d%H%M%S)
p -c 'alter database pasanaku allow_connections false' -c "select count(pg_terminate_backend(pid)) from pg_stat_activity where datname = 'pasanaku'" < /dev/null > /dev/null
sleep 2
if ! p -c "alter database pasanaku rename to $v" < /dev/null; then p -c 'alter database pasanaku allow_connections true' < /dev/null; echo "PARAR: no se pudo apartar la base de hoy. No se cambio nada"; exit 1; fi
p -c 'alter database pasanaku_restaurada rename to pasanaku' < /dev/null || { echo "PARAR: repetir este mismo comando: termina de poner el respaldo"; exit 1; }
p -c "alter database $v allow_connections true" < /dev/null # lo apartado tiene que poder leerse
# lo anotado del pase ya no corresponde a esta base
rm -f pase/estado/*; [ ! -e respaldos/pase-en-curso.txt ] || mv respaldos/pase-en-curso.txt respaldos/pase-restaurado.txt
echo "SEGUIR: la base tiene los datos del respaldo: $(cuenta pasanaku)"
echo "Lo que habia quedo en la base «$v» y en $a."
echo "El vigia y el despliegue automatico quedan en pausa."
echo "Los servicios quedan detenidos. Correr «bash pase/pase.sh mirar» y mandarlo a la orquestadora antes de seguir."
