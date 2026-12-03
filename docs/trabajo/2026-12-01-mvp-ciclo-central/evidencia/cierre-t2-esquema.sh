#!/usr/bin/env bash
# Reproduce el job `esquema` de boveda-y-esquema.yml sobre una base nueva en Postgres 16 local (5433).
set -u
DB=${1:-cierret2}
export PGHOST=127.0.0.1 PGPORT=5433 PGUSER=pasanaku PGPASSWORD=pasanaku
export PGOPTIONS="-c search_path=aportes,auditoria,cumplimiento,entregas,erp,garantia,grupos,identidad,notificaciones,nucleo_financiero,organizador,publicidad,tarifas,transparencia,catalogo,comun,public"
V=0
psql -d postgres -q -c "DROP DATABASE IF EXISTS $DB" -c "CREATE DATABASE $DB"
echo "Postgres 16 local (puerto 5433), base nueva $DB @ $(git rev-parse --short=9 HEAD)"
export PGDATABASE=$DB
for n in 1.ª 2.ª; do
  psql -v ON_ERROR_STOP=1 -q -f sql/aplicar.sql > /tmp/apl.log 2>&1; rc=$?
  echo "\$ psql -v ON_ERROR_STOP=1 -q -f sql/aplicar.sql  ($n) exit=$rc  ERROR:$(grep -c ERROR /tmp/apl.log)"; [ $rc -eq 0 ] || { V=1; tail -5 /tmp/apl.log; }
done
echo "tablas=$(psql -qtA -c "select count(*) from information_schema.tables where table_type='BASE TABLE' and table_schema not in ('pg_catalog','information_schema')")"
for n in 1.ª 2.ª; do
  psql -v ON_ERROR_STOP=1 -f sql/60_semillas/sembrar.sql > /tmp/sem.log 2>&1; rc=$?
  echo "\$ psql -v ON_ERROR_STOP=1 -f sql/60_semillas/sembrar.sql  ($n) exit=$rc  sentencias INSERT con n>0: $(grep -cE '^INSERT 0 [1-9]' /tmp/sem.log)"; [ $rc -eq 0 ] || { V=1; tail -5 /tmp/sem.log; }
done
if psql -v ON_ERROR_STOP=1 -q -f sql/61_dev/sembrar_dev.sql >/dev/null 2>&1; then echo "guarda dev: NO rechazó (FALLA)"; V=1; else echo "guarda dev: rechazó la siembra en base sin marcar (correcto)"; fi
psql -q -c "ALTER DATABASE $DB SET app.entorno = 'dev'"
psql -v ON_ERROR_STOP=1 -q -f sql/61_dev/sembrar_dev.sql > /tmp/dev.log 2>&1; rc=$?; echo "sembrar_dev exit=$rc"; [ $rc -eq 0 ] || V=1
psql -q -f sql/50_verificacion/prueba_humo.sql > /tmp/humo.txt 2>&1
f=$(grep -c FALLA /tmp/humo.txt); o=$(grep -c OK /tmp/humo.txt); echo "prueba de humo: $o OK, $f FALLA"; [ "$f" -eq 0 ] || { V=1; grep FALLA /tmp/humo.txt; }
grep 'append-only' /tmp/humo.txt | head -2
c=$(psql -qtA -c "SELECT count(*) FROM usuario u JOIN credencial_acceso c ON c.usuario_id=u.id WHERE u.codigo_publico IN ('USR000090','USR000091') AND c.hash_contrasena LIKE '\$argon2id\$%'")
echo "cuentas dev (USR000090/91) con argon2id: $c (esperado 2)"; [ "$c" = 2 ] || V=1
k=$(psql -qtA -c "SELECT count(*) FROM proveedor_mensajeria WHERE (codigo IN ('BANDEJA_INTERNA') AND NOT activo) OR (codigo IN ('WHATSAPP_BSP','SMS_LOCAL','VOZ_IVR') AND activo)")
echo "canales incoherentes (consulta literal del job esquema): $k (esperado 0)"; [ "$k" = 0 ] || V=1
[ $V -eq 0 ] && echo "RESULTADO: VERDE" || echo "RESULTADO: ROJO"
exit $V
