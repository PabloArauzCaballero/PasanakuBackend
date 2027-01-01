#!/usr/bin/env bash
# El bloque de particiones mensuales de sql/10_tablas al cambiar de año, sobre una base que ya tiene las del año anterior.
#   PGHOST=... PGUSER=... PGPASSWORD=... bash scripts/ci/test_particiones_de_anio_nuevo.sh
# Caso real (TEST, 2027-01-01): los meses viejos cortaban a la medianoche de La Paz; el primero nuevo, en UTC, se solapaba.
set -euo pipefail
cd "$(dirname "$0")/../.."
BASE="particiones_anio_nuevo_$$"; fallas=0
trap 'dropdb --if-exists "$BASE" > /dev/null 2>&1' EXIT
sq() { psql -X -q -v ON_ERROR_STOP=1 -d "$BASE" -tA "$@"; }
bloque() { awk '/^DO \$\$$/{b=""; d=1} d{b=b $0 "\n"} /^END \$\$;$/&&d{d=0; if (b ~ /FOR i IN 0\.\.23/) printf "%s", b}' "$1" | sed "s/current_date/DATE '$2'/"; }
ver() { if [ "$2" = "$3" ]; then echo "bien  $1"; else echo "MAL   $1: se esperaba «$3» y dio «$2»"; fallas=$((fallas + 1)); fi; }

for archivo in 03_aportes_pagos_qr/webhook_pasarela 09_auditoria_reportes/bitacora_evento 09_auditoria_reportes/registro_acceso_datos; do
  f="sql/10_tablas/$archivo.sql"
  t=$(sed -n 's/^CREATE TABLE IF NOT EXISTS \([a-z_.]*\)_desborde$/\1/p' "$f")
  [ -n "$t" ] && [ -n "$(bloque "$f" 2027-01-01)" ] || { echo "MAL   $f: no se encontró la tabla o el bloque"; exit 1; }
  for zona in America/La_Paz UTC; do
    dropdb --if-exists "$BASE" 2> /dev/null; createdb "$BASE"
    sq -c "CREATE SCHEMA ${t%.*}; CREATE TABLE $t (f TIMESTAMPTZ NOT NULL) PARTITION BY RANGE (f); CREATE TABLE ${t}_desborde PARTITION OF $t DEFAULT;"
    # Los 24 meses de 2026 y 2027 como los dejó el año anterior, cortados en la hora de «zona».
    sq -c "DO \$\$ BEGIN FOR i IN 0..23 LOOP EXECUTE format('CREATE TABLE ${t}_%s PARTITION OF $t FOR VALUES FROM (%L) TO (%L)',
      to_char(DATE '2026-01-01' + make_interval(months => i), 'YYYYMM'),
      (DATE '2026-01-01' + make_interval(months => i)) AT TIME ZONE '$zona',
      (DATE '2026-01-01' + make_interval(months => i + 1)) AT TIME ZONE '$zona'); END LOOP; END \$\$;"
    for vez in 1 2; do
      if bloque "$f" 2027-01-01 | sq -f - 2> /tmp/$BASE.err; then r=corre; else r="falla: $(grep -m1 ERROR /tmp/$BASE.err || true)"; fi; rm -f "/tmp/$BASE.err"
      ver "$t, año viejo en $zona, corrida $vez" "$r" corre
    done
    ver "$t, $zona: 36 meses y el desborde" "$(sq -c "SELECT count(*) FROM pg_inherits WHERE inhparent = '$t'::regclass")" 37
    # Una fila cada hora de diciembre de 2027 a febrero de 2028: ninguna cae en el desborde, o sea que no quedó un hueco.
    sq -c "INSERT INTO $t SELECT generate_series('2027-12-30 00:00+00'::timestamptz, '2028-02-02 00:00+00', '1 hour')"
    ver "$t, $zona: sin hueco entre 2027 y 2028" "$(sq -c "SELECT count(*) FROM ${t}_desborde")" 0
  done
done
[ "$fallas" = 0 ] && echo "TODO BIEN" || { echo "$fallas MAL"; exit 1; }
