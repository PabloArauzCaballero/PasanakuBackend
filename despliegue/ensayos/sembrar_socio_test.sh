#!/usr/bin/env bash
# Siembra en TEST UNA cuenta SINTETICA de socio comercial (SINT-E2E-SOC) para correr el E2E del portal del socio
# (apps/portal-socios, `yarn workspace @aportaya/portal-socios test:e2e:test-env`) con login real: correo + clave + TOTP.
# Misma forma que sembrar_test.sh (no lo edita ni lo reemplaza).
#
# QUE HACE (y solo eso)
#   · Aplica infra/seeders/dev/22-socio-e2e-sintetico.json (el SQL de abajo lo genera scripts/generar_semillas.py;
#     no se edita): el usuario, su rol ANUNCIANTE (permiso PORTAL_SOCIO), un TOTP MARCADOR que el guion desactiva (R-SEG-10 lo exige en el seed) y su vinculo ADMIN; el TOTP real lo siembra arrancar_totp_test.sh
#     con el socio demo «Aliado de demostracion 1» (c47a0000-…-0a1, de 21-catalogo-aliados-demo).
#   · Le pone credencial: Argon2id de `contrasena + pimienta`, igual que Argon2Hasheador. La pimienta se lee del entorno
#     del contenedor de identidad (docker exec ... printenv): no pasa por la linea de comandos, no se imprime ni se guarda.
#     La clave viene de la variable CUENTA_SOCIO_CLAVE (16+ caracteres), generada fuera del repositorio.
#   · No toca otra tabla, no crea billetera ni asientos (regla 91) y NO imprime credenciales.
#
# PRERREQUISITOS EN TEST: el 17 (otorgante SINT-E2E-0, via sembrar_test.sh) y el 21 (catalogo_aliados_test.sh) ya aplicados;
# si falta alguno el guion aborta sin escribir.
#
# COMO SE CORRE (desde tu maquina; la clave NO va en el repositorio)
#   { echo "CUENTA_SOCIO_CLAVE='<clave de 16+ caracteres>'"; cat despliegue/ensayos/sembrar_socio_test.sh; } | ssh root@161.97.85.216 'bash -s'
#   ssh root@161.97.85.216 'bash -s -- --estado'  < despliegue/ensayos/sembrar_socio_test.sh    # solo cuenta, no escribe
#   ssh root@161.97.85.216 'bash -s -- --retirar' < despliegue/ensayos/sembrar_socio_test.sh    # baja logica
#   (con `bash -s` el guion llega por la entrada estandar: todo el cuerpo esta dentro de main().)
#
# SEGUNDO FACTOR (TOTP) — lo pone el guion que ya existe, por argumento (codigo publico de 12 caracteres como maximo):
#   ssh root@161.97.85.216 'bash -s -- SINT-E2E-SOC' < despliegue/ensayos/arrancar_totp_test.sh
#   Muestra la semilla UNA vez en tu terminal: esa semilla es PORTAL_TEST_TOTP_SEMILLA del E2E. No la pegues en un chat.
#
# IDEMPOTENTE: ids estables + ON CONFLICT DO NOTHING; la credencial se pone solo si falta. Volver a correrlo no cambia
# nada («cambios: 0»). `--retirar` es una baja logica (revoca roles y sesiones, quita credencial y factores, revoca el
# vinculo con el socio y marca al usuario eliminado); correr el guion de nuevo lo reactiva.
#
# VARIABLES (todas opcionales)
#   PG_CONTENEDOR=aportaya-postgres  PG_ENV=/opt/aportaya/postgres/.env  PG_BASE=pasanaku
#   IDENTIDAD_CONTENEDOR=<nombre>    (por omision: el unico contenedor cuyo nombre empieza con «identidad-»)
#   PYTHON_BIN=python3  ARGON2_PYLIB=<dir con argon2-cffi>
#
# Fuera de TEST no sirve ni debe correrse: aborta si identidad no corre con el perfil `local`; no existe en produccion.

CODIGOS=(SINT-E2E-SOC)
LISTA_SQL="'SINT-E2E-SOC'"
MOTIVO_RETIRO="retiro de cuenta sintetica de socio de prueba"

uso() {
  echo "uso: { echo \"CUENTA_SOCIO_CLAVE='...'\"; cat sembrar_socio_test.sh; } | ssh <host> 'bash -s'   siembra (idempotente)"
  echo "     ssh <host> 'bash -s -- --estado'  < sembrar_socio_test.sh                              cuenta, no escribe"
  echo "     ssh <host> 'bash -s -- --retirar' < sembrar_socio_test.sh                              baja logica"
}

# El hash lo calcula Python (argon2-cffi): la pimienta y las claves llegan por entorno, nunca por argumentos.
read -r -d '' PY_HASH <<'PYEOF' || true
import os, sys
from argon2 import PasswordHasher
# Los mismos parametros que Argon2Hasheador (3 iteraciones, 64 MiB, paralelismo 2, hash de 32 bytes).
ph = PasswordHasher(time_cost=3, memory_cost=65536, parallelism=2, hash_len=32, salt_len=16)
pimienta = os.environ["ENTRADA_PIMIENTA"]
for cod in sys.argv[1:]:
    clave = os.environ["ENTRADA_CLAVE_" + cod.replace("-", "_")]
    h = ph.hash(clave + pimienta)
    ph.verify(h, clave + pimienta)
    print(cod + "\t" + h)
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
  local PY="${PYTHON_BIN:-python3}"
  local tmp; tmp="$(mktemp -d)"; trap 'rm -rf "${tmp:-}"' RETURN

  # ---- la base: usuario y clave desde el .env del servidor, sin imprimirlos --------------------------
  valor_env() {   # KEY=valor, con o sin comillas; sin ejecutar nada del archivo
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

  conteos() {   # una linea con lo que esta guion maneja; sirve para probar «cambios: 0»
    psql_pg -tA -F ' ' <<SQL
SELECT 'usuarios=' || count(*) FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL)
UNION ALL SELECT 'activos=' || count(*) FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL) AND eliminado_en IS NULL
UNION ALL SELECT 'roles_vigentes=' || count(*) FROM identidad.asignacion_rol a JOIN identidad.usuario u ON u.id = a.usuario_id WHERE u.codigo_publico IN ($LISTA_SQL) AND a.revocada_en IS NULL
UNION ALL SELECT 'factores_activos=' || count(*) FROM identidad.factor_mfa f JOIN identidad.usuario u ON u.id = f.usuario_id WHERE u.codigo_publico IN ($LISTA_SQL) AND f.activo
UNION ALL SELECT 'vinculos_activos=' || count(*) FROM publicidad.representante_socio_comercial r JOIN identidad.usuario u ON u.id = r.usuario_id WHERE u.codigo_publico IN ($LISTA_SQL) AND r.estado = 'ACTIVO'
UNION ALL SELECT 'credenciales=' || count(*) FROM identidad.credencial_acceso c JOIN identidad.usuario u ON u.id = c.usuario_id WHERE u.codigo_publico IN ($LISTA_SQL);
SQL
  }
  linea_de_conteos() { conteos | tr '\n' ' '; }

  if [ "$modo" = estado ]; then
    echo "[estado] $(linea_de_conteos)"
    return 0
  fi

  if [ "$modo" = retirar ]; then
    local antes; antes="$(linea_de_conteos)"
    psql_pg <<SQL || { echo "ERROR: el retiro fallo; no quedo nada a medias (una sola transaccion)" >&2; return 4; }
BEGIN;
UPDATE identidad.sesion SET revocada_en = now(), motivo_revocacion = '$MOTIVO_RETIRO'
 WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL)) AND revocada_en IS NULL;
UPDATE identidad.asignacion_rol SET revocada_en = now(), motivo_revocacion = '$MOTIVO_RETIRO'
 WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL)) AND revocada_en IS NULL;
UPDATE identidad.factor_mfa SET activo = false
 WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL)) AND activo;
DELETE FROM identidad.credencial_acceso
 WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL));
UPDATE publicidad.representante_socio_comercial SET estado = 'REVOCADO'
 WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL)) AND estado <> 'REVOCADO';
UPDATE identidad.usuario SET estado = 'ELIMINADO', eliminado_en = now()
 WHERE codigo_publico IN ($LISTA_SQL) AND eliminado_en IS NULL;
COMMIT;
SQL
    echo "[retirar] antes:   $antes"
    echo "[retirar] despues: $(linea_de_conteos)"
    echo "[retirar] listo. Los productos e importaciones que haya creado la prueba en el socio demo quedan como historial (no se borran)."
    return 0
  fi

  # ---- sembrar --------------------------------------------------------------------------------------
  # Guarda 1: el perfil. Estas cuentas son de TEST; donde no corre el perfil `local` no deben existir.
  local idc="${IDENTIDAD_CONTENEDOR:-}"
  if [ -z "$idc" ]; then
    local candidatos; candidatos="$(docker ps --format '{{.Names}}' | grep -E '^identidad-' || true)"
    [ "$(printf '%s\n' "$candidatos" | grep -c .)" = 1 ] || { echo "ERROR: esperaba UN contenedor «identidad-…» en marcha y hay: $(printf '%s' "$candidatos" | tr '\n' ' ')" >&2; return 3; }
    idc="$candidatos"
  fi
  local perfil; perfil="$(docker exec "$idc" printenv SPRING_PROFILES_ACTIVE 2>/dev/null)"
  case ",$perfil," in *,local,*) ;; *) echo "ERROR: identidad corre con el perfil «${perfil:-<vacio>}», no con «local»: aca no se siembran cuentas sinteticas" >&2; return 5 ;; esac
  # Guarda 2: las contrasenas (fuera del repositorio). Solo se valida el largo: nunca se imprimen.
  local clave_socio="${CUENTA_SOCIO_CLAVE:-}"
  if [ "${#clave_socio}" -lt 16 ]; then
    echo "ERROR: falta CUENTA_SOCIO_CLAVE (16 caracteres o mas). Se pasa asi:" >&2
    echo "  { echo \"CUENTA_SOCIO_CLAVE='<clave>'\"; cat despliegue/ensayos/sembrar_socio_test.sh; } | ssh root@161.97.85.216 'bash -s'" >&2
    return 2
  fi
  # Guarda 3: lo que el seed referencia tiene que existir (17 y 21); si no, abortar ANTES de escribir.
  local previos; previos="$(psql_pg -tA <<'SQL'
SELECT (SELECT count(*) FROM identidad.usuario WHERE codigo_publico = 'SINT-E2E-0')
    || ' ' || (SELECT count(*) FROM publicidad.socio_comercial WHERE id = 'c47a0000-0000-4000-8000-0000000000a1');
SQL
)"
  [ "$previos" = "1 1" ] || { echo "ERROR: faltan prerrequisitos (otorgante SINT-E2E-0 y socio demo c47a…a1: «$previos», esperaba «1 1»). Corre antes sembrar_test.sh y catalogo_aliados_test.sh" >&2; return 3; }

  local antes; antes="$(linea_de_conteos)"
  echo "[sembrar] antes:   $antes"

  # 1) usuario, rol, factor y vinculo con el socio (SQL generado)
# >>> SQL-GENERADO · no editar: lo escribe scripts/generar_semillas.py desde infra/seeders/dev/22-socio-e2e-sintetico.json
# search_path como el de los orquestadores: este guion corre en su propia sesion de psql.
IFS= read -r -d '' SEMILLA_SQL <<'SQL_SEMILLA_SOCIO_E2E' || true
SET search_path TO aportes, auditoria, conversaciones, cumplimiento, entregas, erp, garantia, grupos, identidad, inversiones, kyc, notificaciones, nucleo_financiero, organizador, publicidad, tarifas, transparencia, catalogo, comun, public;
-- Una cuenta SINTETICA de socio comercial para el E2E del portal del socio (apps/portal-socios) contra el backend real de TEST: un usuario vinculado como ADMIN al socio demo «Aliado de demostracion 1» (21), con el rol ANUNCIANTE que da el permiso PORTAL_SOCIO.
-- GENERADO desde infra/seeders/dev/22-socio-e2e-sintetico.json — no editar a mano.

-- SINTETICO · apto_produccion=false. Una persona inventada que representa al socio demo en el portal.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO usuario (id, codigo_publico, nombres, apellidos, telefono_e164, correo, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro) VALUES
      ('e2e00000-0000-4000-8000-0000000000d1', 'SINT-E2E-SOC', 'Socio', 'Sintetico E2E (portal)', '+59170009104', 'sint-e2e-soc@example.invalid', '1990-01-01', 'ACTIVO', 'BASICO', 'es-BO', 'America/La_Paz', now())
    ON CONFLICT (codigo_publico) DO NOTHING;
  END IF;
END $siembra$;

-- ANUNCIANTE GLOBAL: trae el permiso PORTAL_SOCIO (entrar al portal). Lo firma el otorgante sintetico de 17 (nadie se asigna un rol a si mismo).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO asignacion_rol (id, usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en, vigente_hasta) VALUES
      ('e2e00000-0000-4000-8000-0000000000d2', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-SOC'), (SELECT id FROM rol WHERE codigo = 'ANUNCIANTE'), 'GLOBAL', NULL, (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-0'), now() - interval '1 hour', NULL)
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- MARCADOR de TOTP (no autentica nada): R-SEG-10 le exige TOTP a un rol operativo y scripts/verificar_seguridad.py exige que el seed de dev lo declare. El secreto es un literal de demostracion. sembrar_socio_test.sh lo DESACTIVA en TEST para que arrancar_totp_test.sh siembre el TOTP real (si no, lo saltaria como «ya tiene TOTP»).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO factor_mfa (id, usuario_id, tipo, secreto_cifrado, activo, es_principal, confirmado_en, version_llave) VALUES
      ('e2e00000-0000-4000-8000-0000000000d3', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-SOC'), 'TOTP', 'enc:v1:demo-totp-socio-e2e', TRUE, TRUE, now() - interval '1 hour', 1)
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · vinculo ADMIN con el socio demo «Aliado de demostracion 1» (21). Es el control a nivel de objeto de publicidad y nucleo-financiero: sin esta fila el portal responde 404.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO representante_socio_comercial (id, socio_comercial_id, usuario_id, estado, rol, registrado_por, creado_en) VALUES
      ('e2e00000-0000-4000-8000-0000000000d4', 'c47a0000-0000-4000-8000-0000000000a1', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-SOC'), 'ACTIVO', 'ADMIN', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-0'), now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;
SQL_SEMILLA_SOCIO_E2E
# <<< SQL-GENERADO
  local salida_sql rc_sql
  salida_sql="$({ echo 'BEGIN;'; printf '%s\n' "$SEMILLA_SQL"; echo 'COMMIT;'; } | psql_pg 2>&1)"; rc_sql=$?
  printf '%s\n' "$salida_sql" | grep -v -e '^NOTICE' -e '^$' | sed -E 's/^/[sembrar] /' || true
  [ "$rc_sql" = 0 ] || { echo "ERROR: la siembra fallo (una sola transaccion: no quedo nada a medias)" >&2; return 4; }

  # 1a) el TOTP marcador del seed (secreto «enc:v1:demo-…», no autentica nada) se desactiva: si quedara activo,
  #     arrancar_totp_test.sh saltaria la cuenta («ya tiene TOTP») y nunca habria una semilla real.
  psql_pg <<SQL || { echo "ERROR: no pude desactivar el TOTP marcador" >&2; return 4; }
UPDATE identidad.factor_mfa SET activo = false
 WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL))
   AND tipo = 'TOTP' AND activo AND secreto_cifrado LIKE 'enc:v1:demo-%';
SQL

  # 1b) si una corrida anterior las retiro, esta las reactiva (solo toca lo que el retiro cambio)
  psql_pg <<SQL || { echo "ERROR: no pude reactivar" >&2; return 4; }
BEGIN;
UPDATE identidad.usuario SET estado = 'ACTIVO', eliminado_en = NULL WHERE codigo_publico IN ($LISTA_SQL) AND eliminado_en IS NOT NULL;
UPDATE identidad.asignacion_rol SET revocada_en = NULL, motivo_revocacion = NULL
 WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL)) AND motivo_revocacion = '$MOTIVO_RETIRO';
UPDATE identidad.factor_mfa SET activo = true
 WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL)) AND NOT activo
   AND secreto_cifrado NOT LIKE 'enc:v1:demo-%';
UPDATE publicidad.representante_socio_comercial SET estado = 'ACTIVO'
 WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL)) AND estado = 'REVOCADO';
COMMIT;
SQL

  # 2) credencial, solo si no la tiene: la pimienta sale del contenedor de identidad
  local faltan; faltan="$(psql_pg -tA <<SQL
SELECT u.codigo_publico FROM identidad.usuario u LEFT JOIN identidad.credencial_acceso c ON c.usuario_id = u.id
 WHERE u.codigo_publico IN ($LISTA_SQL) AND c.id IS NULL ORDER BY 1;
SQL
)"
  if [ -n "$faltan" ]; then
    local pimienta; pimienta="$(docker exec "$idc" printenv SEGURIDAD_PIMIENTA 2>/dev/null)"
    [ "${#pimienta}" -ge 8 ] || { echo "ERROR: no pude leer SEGURIDAD_PIMIENTA del contenedor de identidad" >&2; return 5; }
    local -a pendientes; mapfile -t pendientes <<<"$faltan"
    local salida; salida="$(hashear "$tmp" "$PY" "$pimienta" "$clave_socio" "${pendientes[@]}")" \
      || { echo "ERROR: no pude calcular el hash Argon2id (ni con python3+argon2-cffi, ni con pip, ni con un contenedor python)" >&2; return 6; }
    local cod h
    while IFS=$'\t' read -r cod h; do
      # Python en Windows imprime CRLF y un \r pegado al hash lo invalida para Java (se midio: AP-CU04-01 a la cuenta A).
      cod="${cod%$'\r'}"; h="${h%$'\r'}"
      [ -n "$cod" ] || continue
      # Solo se guarda lo que tiene la forma exacta de un hash de Argon2Hasheador (id, v19, 64 MiB, 3 pasadas, p=2).
      [[ "$h" =~ ^\$argon2id\$v=19\$m=65536,t=3,p=2\$[A-Za-z0-9+/]+\$[A-Za-z0-9+/]+$ ]] \
        || { echo "ERROR: el hash calculado para $cod no tiene la forma esperada; no se guarda nada" >&2; return 6; }
      salida_sql="$(printf '%s\n' "BEGIN;" \
        "INSERT INTO identidad.credencial_acceso (usuario_id, hash_contrasena, algoritmo, parametros_kdf, requiere_cambio, cambiada_en)" \
        "SELECT id, '$h', 'ARGON2ID', '{\"iteraciones\":3,\"memoriaKiB\":65536,\"paralelismo\":2}'::jsonb, FALSE, now()" \
        "  FROM identidad.usuario WHERE codigo_publico = '$cod' ON CONFLICT (usuario_id) DO NOTHING;" \
        "COMMIT;" | psql_pg 2>&1)"; rc_sql=$?
      if [ "$rc_sql" != 0 ]; then
        # Nada de lo que psql repita del SQL puede llevar el hash a la pantalla.
        printf '%s\n' "$salida_sql" | sed -E 's/\$argon2[^ ,'"'"']*/<hash>/g' >&2
        echo "ERROR: no pude guardar la credencial de $cod" >&2; return 4
      fi
    done <<<"$salida"
    echo "[sembrar] credencial puesta a: $(printf '%s ' "${pendientes[@]}")"
    pimienta=""; salida=""
  else
    echo "[sembrar] la cuenta ya tenia credencial: no se tocaron (cambia la contrasena con el flujo normal si hace falta)"
  fi

  local despues; despues="$(linea_de_conteos)"
  echo "[sembrar] despues: $despues"
  if [ "$antes" = "$despues" ]; then echo "[sembrar] cambios: 0 (idempotente)"; else echo "[sembrar] cambios: si (antes != despues)"; fi

  # 3) prueba de punta a punta contra identidad con el MISMO campo que manda el portal (`correo`); no imprime la clave.
  #    Sin TOTP sembrado puede entrar (http=200, abre una sesion de prueba) o pedir el factor (AP-CU04-03); con
  #    credencial incorrecta responde AP-CU04-01. Cualquiera de las dos primeras prueba que la credencial es la buena.
  sondear() {   # sondear <correo> <clave>
    local json req resp
    json="$(printf '{"correo":"%s","credencial":"%s","huellaDispositivo":"sembrar-socio-test-sonda","plataforma":"WEB"}' "$1" "$2")"
    req="$(printf 'POST /sesiones HTTP/1.0\r\nHost: localhost\r\nContent-Type: application/json\r\nContent-Length: %s\r\nConnection: close\r\n\r\n%s' "${#json}" "$json")"
    resp="$(printf '%s' "$req" | docker exec -i "$idc" bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080; cat >&3; timeout 20 cat <&3' 2>/dev/null)"
    printf '%s' "$resp" | head -1 | tr -d '\r' | awk '{printf "http=%s ", $2}'
    printf '%s' "$resp" | grep -o '"codigo":"[^"]*"' | head -1
  }
  echo "[sonda] socio: $(sondear "sint-e2e-soc@example.invalid" "$clave_socio")   (esperado: http=200, o http=422 con AP-CU04-03; NO AP-CU04-01)"
  echo "[listo] cuenta SINTETICA de socio sembrada (apto_produccion=false). Siguiente: arrancar_totp_test.sh con SINT-E2E-SOC para el TOTP."
}

# Reparte el calculo del hash: python local con argon2-cffi → pip a un directorio temporal → contenedor python.
# La pimienta y las claves viajan por entorno (builtin export): nunca por la linea de comandos.
hashear() {
  local tmp="$1" py="$2" pim="$3" cs="$4"; shift 4
  local -a cods=("$@")
  local out n="${#cods[@]}"
  corre_local() {
    ( export ENTRADA_PIMIENTA="$pim" ENTRADA_CLAVE_SINT_E2E_SOC="$cs"
      [ -n "${ARGON2_PYLIB:-}" ] && export PYTHONPATH="$ARGON2_PYLIB${PYTHONPATH:+:$PYTHONPATH}"
      [ -n "${1:-}" ] && export PYTHONPATH="$1${PYTHONPATH:+:$PYTHONPATH}"
      "$py" -c "$PY_HASH" "${cods[@]}" )
  }
  if command -v "$py" >/dev/null 2>&1; then
    if out="$(corre_local 2>/dev/null)" && [ "$(printf '%s\n' "$out" | grep -c .)" = "$n" ]; then printf '%s\n' "$out"; return 0; fi
    if "$py" -m pip --version >/dev/null 2>&1 \
       && "$py" -m pip install -q --target "$tmp/pylib" argon2-cffi >/dev/null 2>&1 \
       && out="$(corre_local "$tmp/pylib" 2>/dev/null)" && [ "$(printf '%s\n' "$out" | grep -c .)" = "$n" ]; then
      printf '%s\n' "$out"; return 0
    fi
  fi
  command -v docker >/dev/null 2>&1 || return 1
  out="$( export ENTRADA_PIMIENTA="$pim" ENTRADA_CLAVE_SINT_E2E_SOC="$cs"
          docker run --rm -e ENTRADA_PIMIENTA -e ENTRADA_CLAVE_SINT_E2E_SOC python:3.12-slim \
            sh -c 'pip install -q argon2-cffi >/dev/null 2>&1; codigo="$1"; shift; exec python -c "$codigo" "$@"' sh "$PY_HASH" "${cods[@]}" 2>/dev/null )" || return 1
  [ "$(printf '%s\n' "$out" | grep -c .)" = "$n" ] || return 1
  printf '%s\n' "$out"
}

main "$@"
