#!/usr/bin/env bash
# RETIRADO como siembra (2026-12-26): este guion YA NO CREA cuentas. Daba el cargo ADMIN_PLATAFORMA sin ficha de personal y
# sin autenticador. Para dar de alta a una persona del equipo, la siembra buena es la de identidad (ADR-092): crea la ficha,
# manda una invitacion y cada quien define su clave y su autenticador. Pasos: docs/operacion/ingreso-al-backoffice.md.
#
# QUE HACE TODAVIA, solo para las cuentas que haya dejado la version anterior (codigo OPER-TEST-01):
#   bash -s -- --estado  < despliegue/ensayos/sembrar_operador_test.sh       cuenta, no escribe
#   bash -s -- --retirar < despliegue/ensayos/sembrar_operador_test.sh       cierra sesiones, quita roles y clave, baja logica
# Sin argumentos se niega y no toca nada (sale con 7).
#
# VARIABLES opcionales: PG_CONTENEDOR=aportaya-postgres  PG_ENV=/opt/aportaya/postgres/.env  PG_BASE=pasanaku

CODIGO="OPER-TEST-01"
USUARIO_ID="e2e00000-0000-4000-8000-0000000000d1"
MOTIVO_RETIRO="retiro del operador de prueba D39"

uso() {
  echo "uso: bash -s -- --estado  < sembrar_operador_test.sh    cuenta, no escribe"
  echo "     bash -s -- --retirar < sembrar_operador_test.sh    baja logica"
}

negarse() {
  echo "ERROR: este guion ya no crea cuentas: daba ADMIN_PLATAFORMA sin ficha de personal ni autenticador." >&2
  echo "Usa la siembra de identidad (IDENTIDAD_SIEMBRA_OPERADORES): docs/operacion/ingreso-al-backoffice.md" >&2
  uso >&2
}

main() {
  set -uo pipefail
  export MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL='*'
  local modo
  case "${1:-}" in
    "") negarse; return 7 ;;
    --retirar) modo=retirar ;;
    --estado) modo=estado ;;
    -h|--help) uso; return 0 ;;
    *) echo "argumento desconocido: $1" >&2; return 2 ;;
  esac
  local PG="${PG_CONTENEDOR:-aportaya-postgres}" ENV_PG="${PG_ENV:-/opt/aportaya/postgres/.env}" BASE="${PG_BASE:-pasanaku}"

  valor_env() {
    [ -r "$ENV_PG" ] || return 0
    grep -E "^[[:space:]]*(export[[:space:]]+)?$1=" "$ENV_PG" | head -1 | sed -E "s/^[^=]*=//; s/^[\"']//; s/[\"']\$//"
  }
  docker inspect -f '{{.State.Running}}' "$PG" 2>/dev/null | grep -q true || { echo "ERROR: no encuentro el contenedor de Postgres «$PG» en marcha" >&2; return 3; }
  local pgu pgp
  pgu="$(valor_env POSTGRES_USER)"; [ -n "$pgu" ] || pgu="$(valor_env BD_USUARIO_ADMIN)"
  [ -n "$pgu" ] || pgu="$(docker exec "$PG" printenv POSTGRES_USER 2>/dev/null)"
  pgp="$(valor_env POSTGRES_PASSWORD)"; [ -n "$pgp" ] || pgp="$(valor_env BD_CLAVE_ADMIN)"
  [ -n "$pgu" ] || { echo "ERROR: no pude determinar el usuario administrador de la base" >&2; return 3; }
  psql_pg() { PGPASSWORD="$pgp" docker exec -i -e PGPASSWORD "$PG" psql -X -q -v ON_ERROR_STOP=1 -U "$pgu" -d "$BASE" "$@"; }
  psql_pg -tA -c 'SELECT 1' >/dev/null 2>&1 || { echo "ERROR: no pude conectarme a la base «$BASE»" >&2; return 3; }

  conteos() {
    psql_pg -tA -F ' ' <<SQL
SELECT 'usuario=' || count(*) FROM identidad.usuario WHERE codigo_publico = '$CODIGO'
UNION ALL SELECT 'activo=' || count(*) FROM identidad.usuario WHERE codigo_publico = '$CODIGO' AND eliminado_en IS NULL
UNION ALL SELECT 'admin_plataforma=' || count(*) FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id WHERE a.usuario_id = '$USUARIO_ID' AND a.revocada_en IS NULL AND r.codigo = 'ADMIN_PLATAFORMA'
UNION ALL SELECT 'correo_verificado=' || count(*) FROM identidad.token_verificacion WHERE usuario_id = '$USUARIO_ID' AND proposito = 'VERIFICACION_CORREO' AND estado = 'CONSUMIDO'
UNION ALL SELECT 'factores_activos=' || count(*) FROM identidad.factor_mfa WHERE usuario_id = '$USUARIO_ID' AND activo
UNION ALL SELECT 'credenciales=' || count(*) FROM identidad.credencial_acceso WHERE usuario_id = '$USUARIO_ID';
SQL
  }
  linea_de_conteos() { conteos | tr '\n' ' '; }

  if [ "$modo" = estado ]; then echo "[estado] $(linea_de_conteos)"; return 0; fi

  if [ "$modo" = retirar ]; then
    # El mismo id lo usa el socio sintetico (sembrar_socio_test.sh): solo se retira si la cuenta es la del operador.
    local es_operador
    es_operador="$(psql_pg -tA -c "SELECT count(*) FROM identidad.usuario WHERE id = '$USUARIO_ID' AND codigo_publico = '$CODIGO'")" \
      || { echo "ERROR: no pude leer la cuenta; no se toca nada" >&2; return 4; }
    if [ "$es_operador" != 1 ]; then
      echo "[retirar] no hay ninguna cuenta $CODIGO: no se toca nada. $(linea_de_conteos)"
      echo "[retirar] si admin_plataforma no es 0, ese cargo quedo en la cuenta del socio sintetico: revocalo desde el backoffice"
      return 0
    fi
    local antes; antes="$(linea_de_conteos)"
    psql_pg <<SQL || { echo "ERROR: el retiro fallo; no quedo nada a medias (una sola transaccion)" >&2; return 4; }
BEGIN;
UPDATE identidad.sesion SET revocada_en = now(), motivo_revocacion = '$MOTIVO_RETIRO' WHERE usuario_id = '$USUARIO_ID' AND revocada_en IS NULL;
UPDATE identidad.asignacion_rol SET revocada_en = now(), motivo_revocacion = '$MOTIVO_RETIRO' WHERE usuario_id = '$USUARIO_ID' AND revocada_en IS NULL;
DELETE FROM identidad.credencial_acceso WHERE usuario_id = '$USUARIO_ID';
UPDATE identidad.usuario SET estado = 'ELIMINADO', eliminado_en = now() WHERE id = '$USUARIO_ID' AND eliminado_en IS NULL;
COMMIT;
SQL
    echo "[retirar] antes:   $antes"
    echo "[retirar] despues: $(linea_de_conteos)"
    return 0
  fi
}

main "$@"
