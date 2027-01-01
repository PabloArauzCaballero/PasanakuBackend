#!/usr/bin/env bash
# Siembra en TEST UNA tercera cuenta SINTETICA de participante (SINT-E2E-C). Un grupo exige al menos 3 integrantes: con A y B
# (sembrar_test.sh) no se puede iniciar ninguno. Misma forma que sembrar_tercero_test.sh; no lo reemplaza.
#
# QUE HACE (y solo eso)
#   · Aplica infra/seeders/dev/29-tercer-participante-e2e.json (el SQL de abajo lo genera scripts/generar_semillas.py; no se
#     edita): usuario, rol PARTICIPANTE, SMS marcador y billetera BOB en cero. No crea asientos (regla 91).
#   · Le pone credencial: Argon2id de `contrasena + pimienta`, igual que Argon2Hasheador. La pimienta se lee del contenedor de
#     identidad; la clave viene de CUENTA_C_CLAVE (16+ caracteres), generada fuera del repositorio. No imprime ninguna.
#
# PRERREQUISITO: el otorgante SINT-E2E-0 (sembrar_test.sh). Si falta, aborta sin escribir.
#
# COMO SE CORRE (en el servidor de TEST; la clave NO va en el repositorio)
#   CUENTA_C_CLAVE=... bash sembrar_tercero_test.sh        siembra (idempotente: la 2.a corrida dice «cambios: 0»)
#   bash sembrar_tercero_test.sh --estado                  solo cuenta, no escribe
#   bash sembrar_tercero_test.sh --retirar                 baja logica; correrlo de nuevo la reactiva
#   Segundo factor: arrancar_totp_test.sh con SINT-E2E-C.
#
# VARIABLES opcionales: PG_CONTENEDOR=aportaya-postgres PG_ENV=/opt/aportaya/postgres/.env PG_BASE=pasanaku
#   IDENTIDAD_CONTENEDOR=<nombre> PYTHON_BIN=python3 ARGON2_PYLIB=<dir con argon2-cffi>
# Fuera de TEST no debe correrse: aborta si identidad no corre con el perfil `local`.

CODIGOS=(SINT-E2E-C)
LISTA_SQL="'SINT-E2E-C'"
MOTIVO_RETIRO="retiro de la tercera cuenta sintetica de prueba"

uso() {
  echo "uso: { echo \"CUENTA_C_CLAVE='...'\"; cat sembrar_tercero_test.sh; } | ssh <host> 'bash -s'   siembra (idempotente)"
  echo "     ssh <host> 'bash -s -- --estado'  < sembrar_tercero_test.sh                              cuenta, no escribe"
  echo "     ssh <host> 'bash -s -- --retirar' < sembrar_tercero_test.sh                              baja logica"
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
UNION ALL SELECT 'billeteras=' || count(*) FROM nucleo_financiero.cuenta_billetera b JOIN identidad.usuario u ON u.id = b.usuario_id WHERE u.codigo_publico IN ($LISTA_SQL)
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
UPDATE identidad.usuario SET estado = 'ELIMINADO', eliminado_en = now()
 WHERE codigo_publico IN ($LISTA_SQL) AND eliminado_en IS NULL;
COMMIT;
SQL
    echo "[retirar] antes:   $antes"
    echo "[retirar] despues: $(linea_de_conteos)"
    echo "[retirar] listo. Los grupos y pagos de la prueba quedan como historial (no se borran)."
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
  local clave_c="${CUENTA_C_CLAVE:-}"
  if [ "${#clave_c}" -lt 16 ]; then
    echo "ERROR: falta CUENTA_C_CLAVE (16 caracteres o mas). Se pasa asi:" >&2
    echo "  { echo \"CUENTA_C_CLAVE='<clave>'\"; cat despliegue/ensayos/sembrar_tercero_test.sh; } | ssh root@161.97.85.216 'bash -s'" >&2
    return 2
  fi
  # Guarda 3: lo que el seed referencia tiene que existir (17); si no, abortar ANTES de escribir.
  local previos; previos="$(psql_pg -tA <<'SQL'
SELECT count(*) FROM identidad.usuario WHERE codigo_publico = 'SINT-E2E-0';
SQL
)"
  [ "$previos" = 1 ] || { echo "ERROR: falta el otorgante SINT-E2E-0. Corre antes sembrar_test.sh" >&2; return 3; }

  local antes; antes="$(linea_de_conteos)"
  echo "[sembrar] antes:   $antes"

  # 1) usuario, rol, factor y billetera (SQL generado)
# >>> SQL-GENERADO · no editar: lo escribe scripts/generar_semillas.py desde infra/seeders/dev/29-tercer-participante-e2e.json
# search_path como el de los orquestadores: este guion corre en su propia sesion de psql.
IFS= read -r -d '' SEMILLA_SQL <<'SQL_SEMILLA_TERCERO_E2E' || true
SET search_path TO aportes, auditoria, conversaciones, cumplimiento, entregas, erp, garantia, grupos, identidad, inversiones, kyc, notificaciones, nucleo_financiero, organizador, publicidad, tarifas, transparencia, catalogo, comun, public;
-- Una tercera cuenta SINTETICA de participante (C). Un grupo exige al menos 3 integrantes: con A y B (17) no se puede iniciar ninguno, y el flujo principal (crear, unirse, iniciar, aportar) no se podia probar por la API en TEST.
-- GENERADO desde infra/seeders/dev/29-tercer-participante-e2e.json — no editar a mano.

-- SINTETICO · apto_produccion=false. Una persona inventada, tercer integrante de los grupos de prueba.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO usuario (id, codigo_publico, nombres, apellidos, telefono_e164, correo, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro) VALUES
      ('e2e00000-0000-4000-8000-0000000000e1', 'SINT-E2E-C', 'Cuenta C', 'Sintetica E2E (tercer integrante)', '+59170009107', 'sint-e2e-c@example.invalid', '1990-01-01', 'ACTIVO', 'BASICO', 'es-BO', 'America/La_Paz', now())
    ON CONFLICT (codigo_publico) DO NOTHING;
  END IF;
END $siembra$;

-- PARTICIPANTE, igual que B (17). Lo firma el otorgante sintetico SINT-E2E-0.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO asignacion_rol (id, usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en, vigente_hasta) VALUES
      ('e2e00000-0000-4000-8000-0000000000e2', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-C'), (SELECT id FROM rol WHERE codigo = 'PARTICIPANTE'), 'GLOBAL', NULL, (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-0'), now() - interval '1 hour', NULL)
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SMS MARCADOR, igual que B (17): no autentica nada. El TOTP real lo siembra arrancar_totp_test.sh.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO factor_mfa (id, usuario_id, tipo, secreto_cifrado, activo, es_principal, confirmado_en, version_llave) VALUES
      ('e2e00000-0000-4000-8000-0000000000e3', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-C'), 'SMS', 'enc:v1:sintetico-e2e-sms-c', TRUE, TRUE, now() - interval '1 hour', 1)
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- Billetera BOB en cero, con los valores de AperturaDeBilleteras: a una cuenta sembrada nadie le emite identidad.usuario_registrado.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO cuenta_billetera (id, numero_cuenta, tipo, usuario_id, moneda, estado, nivel_debida_diligencia, permite_saldo_negativo, fecha_apertura, politica_billetera_id) VALUES
      ('e2e00000-0000-4000-8000-0000000b0003', 'BOB-8000000000000003', 'USUARIO', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-C'), 'BOB', 'ACTIVA', 'SIMPLIFICADA', FALSE, now(), (SELECT id FROM politica_billetera WHERE codigo = 'GENERAL_BOB'))
    ON CONFLICT (numero_cuenta) DO NOTHING;
  END IF;
END $siembra$;
SQL_SEMILLA_TERCERO_E2E
# <<< SQL-GENERADO
  local salida_sql rc_sql
  salida_sql="$({ echo 'BEGIN;'; printf '%s\n' "$SEMILLA_SQL"; echo 'COMMIT;'; } | psql_pg 2>&1)"; rc_sql=$?
  printf '%s\n' "$salida_sql" | grep -v -e '^NOTICE' -e '^$' | sed -E 's/^/[sembrar] /' || true
  [ "$rc_sql" = 0 ] || { echo "ERROR: la siembra fallo (una sola transaccion: no quedo nada a medias)" >&2; return 4; }

  # 1b) si una corrida anterior las retiro, esta las reactiva (solo toca lo que el retiro cambio)
  psql_pg <<SQL || { echo "ERROR: no pude reactivar" >&2; return 4; }
BEGIN;
UPDATE identidad.usuario SET estado = 'ACTIVO', eliminado_en = NULL WHERE codigo_publico IN ($LISTA_SQL) AND eliminado_en IS NOT NULL;
UPDATE identidad.asignacion_rol SET revocada_en = NULL, motivo_revocacion = NULL
 WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL)) AND motivo_revocacion = '$MOTIVO_RETIRO';
UPDATE identidad.factor_mfa SET activo = true
 WHERE usuario_id IN (SELECT id FROM identidad.usuario WHERE codigo_publico IN ($LISTA_SQL)) AND NOT activo
   AND tipo = 'TOTP';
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
    local salida; salida="$(hashear "$tmp" "$PY" "$pimienta" "$clave_c" "${pendientes[@]}")" \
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

  # 3) prueba de punta a punta contra identidad con el MISMO campo de ingreso por correo; no imprime la clave.
  #    Sin TOTP sembrado puede entrar (http=200, abre una sesion de prueba) o pedir el factor (AP-CU04-03); con
  #    credencial incorrecta responde AP-CU04-01. Cualquiera de las dos primeras prueba que la credencial es la buena.
  sondear() {   # sondear <correo> <clave>
    local json req resp
    json="$(printf '{"correo":"%s","credencial":"%s","huellaDispositivo":"sembrar-tercero-test-sonda","plataforma":"WEB"}' "$1" "$2")"
    req="$(printf 'POST /sesiones HTTP/1.0\r\nHost: localhost\r\nContent-Type: application/json\r\nContent-Length: %s\r\nConnection: close\r\n\r\n%s' "${#json}" "$json")"
    resp="$(printf '%s' "$req" | docker exec -i "$idc" bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080; cat >&3; timeout 20 cat <&3' 2>/dev/null)"
    printf '%s' "$resp" | head -1 | tr -d '\r' | awk '{printf "http=%s ", $2}'
    printf '%s' "$resp" | grep -o '"codigo":"[^"]*"' | head -1
  }
  echo "[sonda] C: $(sondear "sint-e2e-c@example.invalid" "$clave_c")   (esperado: http=200, o http=422 con AP-CU04-03; NO AP-CU04-01)"
  echo "[listo] tercera cuenta SINTETICA sembrada (apto_produccion=false). Siguiente: arrancar_totp_test.sh con SINT-E2E-C para el TOTP."
}

# Reparte el calculo del hash: python local con argon2-cffi → pip a un directorio temporal → contenedor python.
# La pimienta y las claves viajan por entorno (builtin export): nunca por la linea de comandos.
hashear() {
  local tmp="$1" py="$2" pim="$3" cs="$4"; shift 4
  local -a cods=("$@")
  local out n="${#cods[@]}"
  corre_local() {
    ( export ENTRADA_PIMIENTA="$pim" ENTRADA_CLAVE_SINT_E2E_C="$cs"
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
  out="$( export ENTRADA_PIMIENTA="$pim" ENTRADA_CLAVE_SINT_E2E_C="$cs"
          docker run --rm -e ENTRADA_PIMIENTA -e ENTRADA_CLAVE_SINT_E2E_C python:3.12-slim \
            sh -c 'pip install -q argon2-cffi >/dev/null 2>&1; codigo="$1"; shift; exec python -c "$codigo" "$@"' sh "$PY_HASH" "${cods[@]}" 2>/dev/null )" || return 1
  [ "$(printf '%s\n' "$out" | grep -c .)" = "$n" ] || return 1
  printf '%s\n' "$out"
}

main "$@"
