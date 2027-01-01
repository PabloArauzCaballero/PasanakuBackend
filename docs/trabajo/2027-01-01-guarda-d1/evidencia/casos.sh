#!/usr/bin/env bash
# Casos de la guarda D-1 contra una base desechable. Uso, desde la raiz del repo: PGHOST/PGPORT/PGUSER/PGPASSWORD puestos.
set -euo pipefail
RAIZ="$(git rev-parse --show-toplevel)"; BASE=guarda_d1_casos; TMP="$(mktemp -d)"
bloque() { awk -v m="-- GUARDA $1" '$0==m{f=1} f{print} f&&$0=="$$;"{exit}'; }
git -C "$RAIZ" show origin/dev:sql/60_semillas/10-roles-y-permisos.sql | bloque D-1 > "$TMP/antes.sql"
bloque D-1 < "$RAIZ/sql/60_semillas/10-roles-y-permisos.sql" > "$TMP/despues.sql"
trap 'psql -q -d postgres -c "DROP DATABASE IF EXISTS $BASE WITH (FORCE)"; rm -rf "$TMP"' EXIT
q() { psql -X -q -v ON_ERROR_STOP=1 -d "$BASE" "$@"; }
psql -q -d postgres -c "CREATE DATABASE $BASE TEMPLATE template0"
psql -q -d postgres -c "ALTER DATABASE $BASE SET search_path TO aportes, auditoria, conversaciones, cumplimiento, entregas, erp, garantia, grupos, identidad, inversiones, kyc, notificaciones, nucleo_financiero, organizador, publicidad, tarifas, transparencia, catalogo, comun, public"
( cd "$RAIZ/sql" && q -f aplicar.sql >/dev/null 2>"$TMP/ap.err" ) || { grep ERROR "$TMP/ap.err"; exit 1; }
foto() { q -Atc "SELECT md5(string_agg(r.codigo||' '||p.codigo, ',' ORDER BY 1)) || ' filas=' || count(*) FROM rol_permiso rp JOIN rol r ON r.id=rp.rol_id JOIN permiso p ON p.id=rp.permiso_id"; }
( cd "$RAIZ/sql/60_semillas" && q -f sembrar.sql >/dev/null 2>"$TMP/s1.err" ); F1="$(foto)"
( cd "$RAIZ/sql/60_semillas" && q -f sembrar.sql >/dev/null 2>"$TMP/s2.err" ); F2="$(foto)"
echo "siembra 1: $F1"; echo "siembra 2: $F2"; [ "$F1" = "$F2" ] && echo "siembra dos veces: IGUAL" || echo "siembra dos veces: CAMBIA"
psql -q -d postgres -c "ALTER DATABASE $BASE SET app.entorno TO 'dev'"
( cd "$RAIZ/sql/61_dev" && q -f sembrar_dev.sql >/dev/null 2>"$TMP/dev.err" )
echo "D-1 anotada tras sembrar: $(q -Atc "SELECT count(*) FROM decision_de_acceso WHERE codigo='D-1'")"
# Deja cargos y concesiones como antes de D-1, con $1 personas fijas y $2 con vencimiento en Seguridad.
preparar() {
  cat <<SQL
BEGIN;
SET LOCAL aportaya.semilla = 'si';
DELETE FROM decision_de_acceso WHERE codigo = 'D-1';
UPDATE asignacion_rol SET revocada_en = now(), motivo_revocacion = 'prueba'
 WHERE revocada_en IS NULL AND rol_id IN (SELECT id FROM rol WHERE codigo <> 'PARTICIPANTE');
INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r, permiso p WHERE r.codigo IN ('SUPER_ADMIN','ADMIN_PLATAFORMA')
   AND p.codigo IN ('SEGURIDAD_ACCESO_RESTABLECER','FONDO_ADMINISTRAR') ON CONFLICT DO NOTHING;
CREATE TEMP TABLE gente AS SELECT id, row_number() OVER (ORDER BY id) n FROM usuario WHERE estado = 'ACTIVO' LIMIT 10;
INSERT INTO asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en, vigente_hasta)
SELECT g.id, r.id, 'GLOBAL', (SELECT id FROM gente WHERE n = 10), now(),
       CASE WHEN g.n > $1 THEN now() + interval '30 days' END
  FROM gente g, rol r WHERE r.codigo = 'RESPONSABLE_SEGURIDAD' AND g.n <= $1 + $2;
INSERT INTO asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
SELECT g.id, r.id, 'GLOBAL', (SELECT id FROM gente WHERE n = 10), now()
  FROM gente g, rol r WHERE r.codigo = 'TESORERIA' AND g.n = 5;
INSERT INTO asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
SELECT g.id, r.id, 'GLOBAL', (SELECT id FROM gente WHERE n = 10), now()
  FROM gente g, rol r WHERE r.codigo = 'INTERNAL_IDENTITY_ADMIN' AND g.n IN (6, 7);
SQL
}
ESTADO="SELECT 'aplicada=' || (SELECT count(*) FROM decision_de_acceso WHERE codigo='D-1')
 || ' admin_conserva=' || (SELECT count(*) FROM rol_permiso rp JOIN rol r ON r.id=rp.rol_id JOIN permiso p ON p.id=rp.permiso_id
      WHERE r.codigo IN ('SUPER_ADMIN','ADMIN_PLATAFORMA') AND p.codigo IN ('SEGURIDAD_ACCESO_RESTABLECER','FONDO_ADMINISTRAR'))
 || ' dan_accesos=' || identidad.fn_seg_personas_que_dan_accesos(NULL, NULL);"
for v in antes despues; do
  echo "== guarda $v"
  for caso in "2 0 dos-fijas" "1 1 fija-y-temporal"; do
    read -r fijas temporales nombre <<<"$caso"
    echo "-- $nombre"
    { preparar "$fijas" "$temporales"; echo "$ESTADO"; cat "$TMP/$v.sql"; echo "$ESTADO"; echo "ROLLBACK;"; } | q -At 2>&1 | sed 's/^psql:<stdin>:[0-9]*: //'
  done
  echo "-- D-1 ya aplicada, con una fija y una temporal"
  { preparar 1 1; echo "INSERT INTO decision_de_acceso (codigo) VALUES ('D-1');"
    echo "DELETE FROM rol_permiso WHERE rol_id IN (SELECT id FROM rol WHERE codigo IN ('SUPER_ADMIN','ADMIN_PLATAFORMA')) AND permiso_id IN (SELECT id FROM permiso WHERE codigo IN ('SEGURIDAD_ACCESO_RESTABLECER','FONDO_ADMINISTRAR'));"
    echo "$ESTADO"; cat "$TMP/$v.sql"; echo "$ESTADO"; echo "ROLLBACK;"; } | q -At 2>&1 | sed 's/^psql:<stdin>:[0-9]*: //'
done
