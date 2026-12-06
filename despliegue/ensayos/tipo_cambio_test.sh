#!/usr/bin/env bash
# Siembra en TEST UN tipo de cambio BOB -> USD SINTETICO, para que «Simular pago» de una recarga (y toda acreditacion
# de billetera de una persona) deje de fallar al confirmar con R-UIF-04 («no hay tipo de cambio BOB -> USD»).
#
# POR QUE (CORR-A H1, 2026-12-04): la base de TEST tiene el esquema y los catalogos minimos, sin semillas de dev
# (despliegue/TEST.md §La base). El unico tipo de cambio del repo vive en infra/seeders/dev/01, asi que catalogo.tipo_cambio
# esta vacio, y el disparador diferido tg_movimiento_umbrales_uif rechaza el COMMIT de toda transaccion de billetera de
# una persona (fn_fx_a_usd, sql/40_reglas/restricciones.sql). Reproducido contra PostgreSQL real:
# docs/trabajo/2026-12-04-corr-a-recarga-cuenta/evidencia/h1-rojo-uif.txt.
#
# QUE HACE (y solo eso)
#   · Aplica infra/seeders/dev/20-tipo-cambio-test.json (el SQL de abajo lo genera scripts/generar_semillas.py; no se edita):
#     UNA fila BOB -> USD, fecha 2026-01-01, 0.143678, fuente MANUAL, id estable. Es el MISMO valor sintetico que ya
#     usan las semillas de desarrollo; NO es una cotizacion del BCB. fn_fx_a_usd toma la ultima fila con fecha <= la de
#     la operacion, asi que una sola fila cubre toda operacion posterior.
#   · No toca otra tabla, no maneja secretos ni imprime ninguno.
#
# COMO SE CORRE (desde tu maquina)
#   ssh root@161.97.85.216 'bash -s -- --estado'  < despliegue/ensayos/tipo_cambio_test.sh   # solo lee
#   ssh root@161.97.85.216 'bash -s'              < despliegue/ensayos/tipo_cambio_test.sh   # aplica (idempotente)
#   ssh root@161.97.85.216 'bash -s -- --retirar' < despliegue/ensayos/tipo_cambio_test.sh   # borra SOLO esa fila
#
# IDEMPOTENTE: id estable + ON CONFLICT DO NOTHING; la segunda corrida imprime «cambios: 0».
#
# GUARDAS (abortan sin escribir nada; `--estado` y `--retirar` no las aplican)
#   1. Perfil: el contenedor nucleo-financiero debe correr con el perfil `local` (el de TEST), nunca uno de produccion.
#   2. Marca de entorno de la base: si `app.entorno` esta definida, no puede ser de produccion.
#
# bash 3.2 (macOS) con UTF-8: toda variable pegada a un caracter no ASCII («») va con llaves (REV-A R-A-07).
#
# VARIABLES (opcionales): PG_CONTENEDOR=aportaya-postgres  PG_ENV=/opt/aportaya/postgres/.env  PG_BASE=pasanaku
#   NUCLEO_CONTENEDOR=<nombre>  OMITIR_GUARDA_DE_PERFIL=1 (SOLO para un ensayo local con un Postgres desechable)
#   PSQL_LOCAL="psql -h 127.0.0.1 -p 55433 -U pasanaku" (SOLO ensayo local: usa ese psql en vez de docker exec)

ID_FILA="7c3e0f2a-5d1b-4b8e-9a64-20261204c0a1"

main() {
  set -uo pipefail
  export MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL='*'
  local modo=aplicar
  case "${1:-}" in
    "") ;;
    --retirar) modo=retirar ;;
    --estado) modo=estado ;;
    -h|--help) echo "uso: ssh <host> 'bash -s [-- --estado|--retirar]' < tipo_cambio_test.sh"; return 0 ;;
    *) echo "argumento desconocido: $1" >&2; return 2 ;;
  esac

  local PG="${PG_CONTENEDOR:-aportaya-postgres}" ENV_PG="${PG_ENV:-/opt/aportaya/postgres/.env}" BASE="${PG_BASE:-pasanaku}"
  if [ -n "${PSQL_LOCAL:-}" ]; then
    psql_pg() { $PSQL_LOCAL -X -q -v ON_ERROR_STOP=1 -d "$BASE" "$@"; }
  else
    valor_env() {   # KEY=valor, con o sin comillas; sin ejecutar nada del archivo
      [ -r "$ENV_PG" ] || return 0
      grep -E "^[[:space:]]*(export[[:space:]]+)?$1=" "$ENV_PG" | head -1 | sed -E "s/^[^=]*=//; s/^[\"']//; s/[\"']\$//"
    }
    docker inspect -f '{{.State.Running}}' "$PG" 2>/dev/null </dev/null | grep -q true || { echo "ERROR: no encuentro el contenedor de Postgres «${PG}» en marcha" >&2; return 3; }
    local pgu pgp
    pgu="$(valor_env POSTGRES_USER)"; [ -n "$pgu" ] || pgu="$(valor_env BD_USUARIO_ADMIN)"
    [ -n "$pgu" ] || pgu="$(docker exec "$PG" printenv POSTGRES_USER 2>/dev/null </dev/null)"
    pgp="$(valor_env POSTGRES_PASSWORD)"; [ -n "$pgp" ] || pgp="$(valor_env BD_CLAVE_ADMIN)"
    [ -n "$pgu" ] || { echo "ERROR: no pude determinar el usuario administrador de la base" >&2; return 3; }
    psql_pg() { PGPASSWORD="$pgp" docker exec -i -e PGPASSWORD "$PG" psql -X -q -v ON_ERROR_STOP=1 -U "$pgu" -d "$BASE" "$@"; }
  fi
  psql_pg -tA -c 'SELECT 1' </dev/null >/dev/null 2>&1 || { echo "ERROR: no pude conectarme a la base «${BASE}»" >&2; return 3; }

# >>> SQL-GENERADO · no editar: lo escribe scripts/generar_semillas.py desde infra/seeders/dev/20-tipo-cambio-test.json
# search_path como el de los orquestadores: este guion corre en su propia sesion de psql.
IFS= read -r -d '' SEMILLA_SQL <<'SQL_SEMILLA_TIPO_CAMBIO' || true
SET search_path TO aportes, auditoria, conversaciones, cumplimiento, entregas, erp, garantia, grupos, identidad, inversiones, kyc, notificaciones, nucleo_financiero, organizador, publicidad, tarifas, transparencia, catalogo, comun, public;
-- Tipo de cambio BOB -> USD SINTETICO para DEV y TEST: sin una fila, toda acreditacion de billetera de una persona (la recarga con «Simular pago», un aporte desde el saldo) falla al confirmar con R-UIF-04 y la app solo ve un error.
-- GENERADO desde infra/seeders/dev/20-tipo-cambio-test.json — no editar a mano.

-- SINTETICO · apto_produccion=false. Una sola fila con id estable; el conflicto es la clave natural (uq_tipo_cambio_moneda_destino_fecha_moneda_origen, REV-A R-A-08): si ya hay una cotizacion BOB->USD de esa fecha, no se inserta nada y la siembra no aborta.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en) VALUES
      ('7c3e0f2a-5d1b-4b8e-9a64-20261204c0a1', 'BOB', 'USD', '2026-01-01', 0.143678, 'MANUAL', '2026-12-04T00:00:00Z')
    ON CONFLICT (moneda_destino, fecha, moneda_origen) DO NOTHING;
  END IF;
END $siembra$;
SQL_SEMILLA_TIPO_CAMBIO
# <<< SQL-GENERADO
  local SP; SP="$(printf '%s\n' "$SEMILLA_SQL" | grep -m1 '^SET search_path')"
  [ -n "$SP" ] || { echo "ERROR: el SQL generado no trae el search_path; correr scripts/generar_semillas.py" >&2; return 2; }

  estado() {   # una linea con lo que este guion maneja; sirve para probar «cambios: 0»
    psql_pg -tA -F ' ' <<SQL | tr '\n' ' '
$SP
SELECT 'fila_sintetica=' || count(*) FROM catalogo.tipo_cambio WHERE id = '$ID_FILA'
UNION ALL SELECT 'bob_usd_total=' || count(*) FROM catalogo.tipo_cambio WHERE moneda_origen = 'BOB' AND moneda_destino = 'USD'
UNION ALL SELECT 'convierte_hoy=' || CASE WHEN EXISTS (SELECT 1 FROM catalogo.tipo_cambio WHERE moneda_origen = 'BOB'
              AND moneda_destino = 'USD' AND fecha <= current_date) THEN 'si' ELSE 'no' END;
SQL
  }

  if [ "$modo" = estado ]; then echo "[estado] $(estado)"; return 0; fi

  if [ "$modo" = retirar ]; then
    local antes; antes="$(estado)"
    psql_pg <<SQL || { echo "ERROR: el retiro fallo; no quedo nada a medias" >&2; return 4; }
BEGIN;
DELETE FROM catalogo.tipo_cambio WHERE id = '$ID_FILA';
COMMIT;
SQL
    echo "[retirar] antes:   $antes"; echo "[retirar] despues: $(estado)"
    return 0
  fi

  # Guarda 1: el perfil de nucleo-financiero.
  if [ "${OMITIR_GUARDA_DE_PERFIL:-}" != 1 ]; then
    local c candidatos perfil; c="${NUCLEO_CONTENEDOR:-}"
    if [ -z "$c" ]; then
      candidatos="$(docker ps --format '{{.Names}}' </dev/null | grep -E '^nucleo-financiero-' || true)"
      [ "$(printf '%s\n' "$candidatos" | grep -c .)" = 1 ] \
        || { echo "ERROR: esperaba UN contenedor «nucleo-financiero-…» en marcha y hay: $(printf '%s' "$candidatos" | tr '\n' ' ')" >&2; return 3; }
      c="$candidatos"
    fi
    perfil="$(docker exec "$c" printenv SPRING_PROFILES_ACTIVE 2>/dev/null </dev/null)"
    case ",$perfil," in
      *,prod,*|*,production,*|*,produccion,*) echo "ERROR: nucleo-financiero corre con el perfil «${perfil}», de produccion: aca no se siembra un tipo de cambio sintetico" >&2; return 5 ;;
    esac
    case ",$perfil," in
      *,local,*) ;;
      *) echo "ERROR: nucleo-financiero corre con el perfil «${perfil:-<vacio>}», no con «local»: aca no se siembra" >&2; return 5 ;;
    esac
  fi
  # Guarda 2: la marca de entorno de la base.
  local marca; marca="$(psql_pg -tA -c "SELECT coalesce(current_setting('app.entorno', true), '')" </dev/null 2>/dev/null)"
  case "$marca" in
    prod|production|produccion) echo "ERROR: la base esta marcada app.entorno=«${marca}»: aca no se siembra" >&2; return 5 ;;
  esac

  local antes; antes="$(estado)"; echo "[tc] antes:   $antes"
  local salida rc
  salida="$({ echo 'BEGIN;'; printf '%s\n' "$SEMILLA_SQL"; echo 'COMMIT;'; } | psql_pg 2>&1)"; rc=$?
  printf '%s\n' "$salida" | grep -v -e '^NOTICE' -e '^$' | sed -E 's/^/[tc] /' || true
  [ "$rc" = 0 ] || { echo "ERROR: la siembra fallo (una sola transaccion: no quedo nada a medias)" >&2; return 4; }
  local despues; despues="$(estado)"; echo "[tc] despues: $despues"
  if [ "$antes" = "$despues" ]; then echo "[tc] cambios: 0 (idempotente)"; else echo "[tc] cambios: si (antes != despues)"; fi
  echo "[listo] tipo de cambio BOB->USD SINTETICO en TEST (no es del BCB). Retirar: --retirar."
}

main "$@"
