#!/usr/bin/env bash
# D39 (supuesto a confirmar con Pablo) · Siembra en TEST UN usuario interno con rol ADMIN_PLATAFORMA, correo VERIFICADO
# y SIN TOTP, para entrar al backoffice con correo y clave y recibir el segundo factor por correo (solo con
# IDENTIDAD_FACTOR_CORREO_OPERADOR=true en TEST; produccion sigue con TOTP, R-SEG-10).
#
# DATOS DE LA PERSONA: viven FUERA del repositorio, en /opt/aportaya/operador-pablo.txt (u OPERADOR_ARCHIVO), con
#   OPERADOR_CORREO=...  OPERADOR_NOMBRES=...  OPERADOR_APELLIDOS=...  OPERADOR_CLAVE=... (16 caracteres o mas)
# El archivo se LEE (nunca se ejecuta con `source`) y su contenido no se imprime.
#
# QUE HACE (y solo eso)
#   · Un usuario ACTIVO con id estable, `telefono_e164` y fecha de nacimiento SINTETICOS y declarados (+59170009104, 1990-01-01: el modelo los exige),
#     el rol ADMIN_PLATAFORMA otorgado por la cuenta de sistema SINT-E2E-0 (la misma de sembrar_test.sh, que debe correr antes).
#   · El correo queda VERIFICADO como lo exige CorreoDeAccesoRepositorio: un token VERIFICACION_CORREO CONSUMIDO con la
#     huella HMAC-SHA256(pimienta, "destino\0"+correo). La pimienta se lee del contenedor de identidad; no se imprime.
#   · Credencial Argon2id de `clave + pimienta` (mismos parametros que Argon2Hasheador). Sin factor TOTP ni SMS.
#
# COMO SE CORRE (en el servidor de TEST)
#   bash -s < despliegue/ensayos/sembrar_operador_test.sh                    siembra (idempotente)
#   bash -s -- --estado  < despliegue/ensayos/sembrar_operador_test.sh       cuenta, no escribe
#   bash -s -- --retirar < despliegue/ensayos/sembrar_operador_test.sh       baja logica
#
# IDEMPOTENTE: id estable + ON CONFLICT DO NOTHING; la credencial solo si falta. La 2.a corrida dice «cambios: 0».
# Aborta fuera del perfil de TEST (identidad con perfil `local`). VARIABLES opcionales: PG_CONTENEDOR=aportaya-postgres
#   PG_ENV=/opt/aportaya/postgres/.env  PG_BASE=pasanaku  IDENTIDAD_CONTENEDOR  PYTHON_BIN=python3  ARGON2_PYLIB
#   OPERADOR_ARCHIVO=/opt/aportaya/operador-pablo.txt  PIMIENTA_PRUEBA (solo ensayo local, ver abajo).

CODIGO="OPER-TEST-01"
USUARIO_ID="e2e00000-0000-4000-8000-0000000000d1"
ROL_ID="e2e00000-0000-4000-8000-0000000000d2"
TOKEN_ID="e2e00000-0000-4000-8000-0000000000d3"
TELEFONO_SINTETICO="+59170009104"
MOTIVO_RETIRO="retiro del operador de prueba D39"

uso() {
  echo "uso: bash -s < sembrar_operador_test.sh                 siembra (idempotente)"
  echo "     bash -s -- --estado  < sembrar_operador_test.sh    cuenta, no escribe"
  echo "     bash -s -- --retirar < sembrar_operador_test.sh    baja logica"
}

read -r -d '' PY_HASH <<'PYEOF' || true
import os, hmac, hashlib
from argon2 import PasswordHasher
ph = PasswordHasher(time_cost=3, memory_cost=65536, parallelism=2, hash_len=32, salt_len=16)
pim = os.environ["ENTRADA_PIMIENTA"]; clave = os.environ["ENTRADA_CLAVE"]; correo = os.environ["ENTRADA_CORREO"]
h = ph.hash(clave + pim); ph.verify(h, clave + pim)
huella = hmac.new(pim.encode(), ("destino\0" + correo.strip().lower()).encode(), hashlib.sha256).hexdigest()
print(h + "\t" + huella)
PYEOF

main() {
  set -uo pipefail
  export MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL='*'
  local modo=sembrar
  case "${1:-}" in
    "") ;;
    --retirar) modo=retirar ;;
    --estado) modo=estado ;;
    -h|--help) uso; return 0 ;;
    *) echo "argumento desconocido: $1" >&2; return 2 ;;
  esac
  local PG="${PG_CONTENEDOR:-aportaya-postgres}" ENV_PG="${PG_ENV:-/opt/aportaya/postgres/.env}" BASE="${PG_BASE:-pasanaku}"
  local PY="${PYTHON_BIN:-python3}" ARCHIVO="${OPERADOR_ARCHIVO:-/opt/aportaya/operador-pablo.txt}"
  local tmp; tmp="$(mktemp -d)"; trap 'rm -rf "${tmp:-}"' RETURN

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

  # ---- sembrar ----
  # Guarda 1: solo TEST (identidad con el perfil `local`). PERFIL_PRUEBA solo lo usa el ensayo local sin contenedor de identidad.
  local idc="${IDENTIDAD_CONTENEDOR:-}" perfil pimienta
  if [ -n "${PIMIENTA_PRUEBA:-}" ] && [ -n "${PERFIL_PRUEBA:-}" ]; then
    perfil="$PERFIL_PRUEBA"; pimienta="$PIMIENTA_PRUEBA"
  else
    if [ -z "$idc" ]; then
      local candidatos; candidatos="$(docker ps --format '{{.Names}}' | grep -E '^identidad-' || true)"
      [ "$(printf '%s\n' "$candidatos" | grep -c .)" = 1 ] || { echo "ERROR: esperaba UN contenedor «identidad-…» en marcha y hay: $(printf '%s' "$candidatos" | tr '\n' ' ')" >&2; return 3; }
      idc="$candidatos"
    fi
    perfil="$(docker exec "$idc" printenv SPRING_PROFILES_ACTIVE 2>/dev/null)"
    pimienta="$(docker exec "$idc" printenv SEGURIDAD_PIMIENTA 2>/dev/null)"
  fi
  case ",$perfil," in *,local,*) ;; *) echo "ERROR: identidad corre con el perfil «${perfil:-<vacio>}», no con «local»: aca no se siembra el operador de prueba" >&2; return 5 ;; esac
  case ",$perfil," in *,production,*|*,produccion,*|*,prod,*) echo "ERROR: perfil productivo presente: no se siembra" >&2; return 5 ;; esac
  [ "${#pimienta}" -ge 8 ] || { echo "ERROR: no pude leer SEGURIDAD_PIMIENTA del contenedor de identidad" >&2; return 5; }

  # Guarda 2: el archivo con los datos (fuera del repo). Se lee linea a linea, sin ejecutarlo.
  [ -r "$ARCHIVO" ] || { echo "ERROR: no puedo leer $ARCHIVO (OPERADOR_CORREO, OPERADOR_NOMBRES, OPERADOR_APELLIDOS, OPERADOR_CLAVE)" >&2; return 2; }
  leer() { grep -E "^[[:space:]]*(export[[:space:]]+)?$1=" "$ARCHIVO" | head -1 | sed -E "s/^[^=]*=//; s/^[\"']//; s/[\"']\\s*\$//; s/\r\$//"; }
  local correo nombres apellidos clave
  correo="$(leer OPERADOR_CORREO)"; nombres="$(leer OPERADOR_NOMBRES)"; apellidos="$(leer OPERADOR_APELLIDOS)"; clave="$(leer OPERADOR_CLAVE)"
  [[ "$correo" =~ ^[^@\ \'\"\;]+@[^@\ \'\"\;]+\.[^@\ \'\"\;]+$ ]] || { echo "ERROR: OPERADOR_CORREO falta o no tiene forma de correo" >&2; return 2; }
  [ -n "$nombres" ] && [ -n "$apellidos" ] || { echo "ERROR: faltan OPERADOR_NOMBRES / OPERADOR_APELLIDOS" >&2; return 2; }
  [ "${#clave}" -ge 16 ] || { echo "ERROR: OPERADOR_CLAVE debe tener 16 caracteres o mas" >&2; return 2; }
  case "$nombres$apellidos" in *\'*|*\;*|*\\*) echo "ERROR: nombres y apellidos no admiten comillas, punto y coma ni barra" >&2; return 2;; esac
  local correo_n; correo_n="$(printf '%s' "$correo" | tr '[:upper:]' '[:lower:]')"

  # Guarda 3: la cuenta de sistema que otorga el rol y la politica de tokens de correo (las pone sembrar_test.sh / la base).
  psql_pg -tA -c "SELECT 1 FROM identidad.usuario WHERE codigo_publico = 'SINT-E2E-0'" | grep -q 1 \
    || { echo "ERROR: falta la cuenta de sistema SINT-E2E-0: corre sembrar_test.sh antes" >&2; return 5; }
  psql_pg -tA -c "SELECT 1 FROM identidad.politica_token WHERE proposito = 'VERIFICACION_CORREO' LIMIT 1" | grep -q 1 \
    || { echo "ERROR: falta identidad.politica_token VERIFICACION_CORREO" >&2; return 5; }

  local antes; antes="$(linea_de_conteos)"
  echo "[sembrar] antes:   $antes"

  # Credencial y huella: se calculan SOLO si falta alguna (la 2.a corrida no cambia nada).
  local hash="" huella="" falta_cred falta_tok
  falta_cred="$(psql_pg -tA -c "SELECT count(*) FROM identidad.credencial_acceso WHERE usuario_id = '$USUARIO_ID'")"
  falta_tok="$(psql_pg -tA -c "SELECT count(*) FROM identidad.token_verificacion WHERE id = '$TOKEN_ID'")"
  if [ "$falta_cred" = 0 ] || [ "$falta_tok" = 0 ]; then
    local salida; salida="$(hashear "$tmp" "$PY" "$pimienta" "$clave" "$correo_n")" \
      || { echo "ERROR: no pude calcular el hash Argon2id (ni con python3+argon2-cffi, ni con pip, ni con un contenedor python)" >&2; return 6; }
    IFS=$'\t' read -r hash huella <<<"${salida%$'\r'}"
    huella="${huella%$'\r'}"
    [[ "$hash" =~ ^\$argon2id\$v=19\$m=65536,t=3,p=2\$[A-Za-z0-9+/]+\$[A-Za-z0-9+/]+$ ]] || { echo "ERROR: el hash calculado no tiene la forma esperada; no se guarda nada" >&2; return 6; }
    [[ "$huella" =~ ^[0-9a-f]{64}$ ]] || { echo "ERROR: la huella del correo no tiene la forma esperada" >&2; return 6; }
  fi

  local salida_sql rc_sql
  salida_sql="$(psql_pg 2>&1 <<SQL
BEGIN;
INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, correo, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro, correo_verificado_en)
VALUES ('$USUARIO_ID', '$CODIGO', '$nombres', '$apellidos', '$TELEFONO_SINTETICO', '$correo_n', '1990-01-01', 'ACTIVO', 'BASICO', 'es-BO', 'America/La_Paz', now(), now())
ON CONFLICT (id) DO NOTHING;
UPDATE identidad.usuario SET estado = 'ACTIVO', eliminado_en = NULL WHERE id = '$USUARIO_ID' AND eliminado_en IS NOT NULL;
INSERT INTO identidad.asignacion_rol (id, usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en, vigente_hasta)
VALUES ('$ROL_ID', '$USUARIO_ID', (SELECT id FROM identidad.rol WHERE codigo = 'ADMIN_PLATAFORMA'), 'GLOBAL', NULL,
        (SELECT id FROM identidad.usuario WHERE codigo_publico = 'SINT-E2E-0'), now() - interval '1 minute', NULL)
ON CONFLICT (id) DO NOTHING;
UPDATE identidad.asignacion_rol SET revocada_en = NULL, motivo_revocacion = NULL WHERE id = '$ROL_ID' AND motivo_revocacion = '$MOTIVO_RETIRO';
COMMIT;
SQL
)"; rc_sql=$?
  printf '%s\n' "$salida_sql" | grep -v -e '^NOTICE' -e '^$' | sed -E 's/^/[sembrar] /' || true
  [ "$rc_sql" = 0 ] || { echo "ERROR: la siembra fallo (una sola transaccion)" >&2; return 4; }

  if [ -n "$huella" ]; then
    salida_sql="$(printf '%s\n' "BEGIN;" \
      "INSERT INTO identidad.token_verificacion (id, usuario_id, politica_id, tipo_token, proposito, hash_token, algoritmo_hash, canal_entrega, destino_enmascarado, estado, expira_en, max_intentos, reenvios, ip_origen, agente_usuario, correlation_id, clave_idempotencia, firma_hmac)" \
      "SELECT '$TOKEN_ID', '$USUARIO_ID', p.id, 'OTP', 'VERIFICACION_CORREO', gen_random_uuid()::text, 'HMAC-SHA256', 'CORREO', '***', 'CONSUMIDO', now() + interval '10 minutes', 5, 0, '127.0.0.1'::inet, 'sembrar_operador_test', gen_random_uuid(), 'sembrar-operador-test-d39', '$huella'" \
      "  FROM identidad.politica_token p WHERE p.proposito = 'VERIFICACION_CORREO' LIMIT 1 ON CONFLICT (id) DO NOTHING;" \
      "COMMIT;" | psql_pg 2>&1)"; rc_sql=$?
    [ "$rc_sql" = 0 ] || { printf '%s\n' "$salida_sql" | sed -E 's/[0-9a-f]{64}/<huella>/g' >&2; echo "ERROR: no pude guardar la verificacion del correo" >&2; return 4; }
  fi
  if [ -n "$hash" ]; then
    salida_sql="$(printf '%s\n' "BEGIN;" \
      "INSERT INTO identidad.credencial_acceso (usuario_id, hash_contrasena, algoritmo, parametros_kdf, requiere_cambio, cambiada_en)" \
      "VALUES ('$USUARIO_ID', '$hash', 'ARGON2ID', '{\"iteraciones\":3,\"memoriaKiB\":65536,\"paralelismo\":2}'::jsonb, FALSE, now()) ON CONFLICT (usuario_id) DO NOTHING;" \
      "COMMIT;" | psql_pg 2>&1)"; rc_sql=$?
    [ "$rc_sql" = 0 ] || { printf '%s\n' "$salida_sql" | sed -E 's/\$argon2[^ ,'"'"']*/<hash>/g' >&2; echo "ERROR: no pude guardar la credencial" >&2; return 4; }
  fi
  hash=""; clave=""

  local despues; despues="$(linea_de_conteos)"
  echo "[sembrar] despues: $despues"
  if [ "$antes" = "$despues" ]; then echo "[sembrar] cambios: 0 (idempotente)"; else echo "[sembrar] cambios: si (antes != despues)"; fi
  echo "[listo] operador de prueba sembrado (correo verificado, sin TOTP). Entra con IDENTIDAD_FACTOR_CORREO_OPERADOR=true; el codigo llega a su correo."
}

hashear() {
  local tmp="$1" py="$2" pim="$3" clave="$4" correo="$5" out
  corre_local() {
    ( export ENTRADA_PIMIENTA="$pim" ENTRADA_CLAVE="$clave" ENTRADA_CORREO="$correo"
      [ -n "${ARGON2_PYLIB:-}" ] && export PYTHONPATH="$ARGON2_PYLIB${PYTHONPATH:+:$PYTHONPATH}"
      [ -n "${1:-}" ] && export PYTHONPATH="$1${PYTHONPATH:+:$PYTHONPATH}"
      "$py" -c "$PY_HASH" )
  }
  if command -v "$py" >/dev/null 2>&1; then
    if out="$(corre_local 2>/dev/null)" && [ -n "$out" ]; then printf '%s\n' "$out"; return 0; fi
    if "$py" -m pip --version >/dev/null 2>&1 \
       && "$py" -m pip install -q --target "$tmp/pylib" argon2-cffi >/dev/null 2>&1 \
       && out="$(corre_local "$tmp/pylib" 2>/dev/null)" && [ -n "$out" ]; then printf '%s\n' "$out"; return 0; fi
  fi
  command -v docker >/dev/null 2>&1 || return 1
  out="$( export ENTRADA_PIMIENTA="$pim" ENTRADA_CLAVE="$clave" ENTRADA_CORREO="$correo"
          docker run --rm -e ENTRADA_PIMIENTA -e ENTRADA_CLAVE -e ENTRADA_CORREO python:3.12-slim \
            sh -c 'pip install -q argon2-cffi >/dev/null 2>&1; exec python -c "$1"' sh "$PY_HASH" 2>/dev/null )" || return 1
  [ -n "$out" ] || return 1
  printf '%s\n' "$out"
}

main "$@"
