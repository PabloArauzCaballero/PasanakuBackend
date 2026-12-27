#!/usr/bin/env bash
# Aprovisiona en TEST las CUENTAS DE SERVICIO con que grupos, entregas, inversiones, garantia, kyc y organizador entran a identidad.
#
# POR QUE EXISTE
#   Cada uno de esos servicios pide su credencial a identidad con POST /sesiones (CredencialPorLogin, comun-web):
#   telefono, clave y un segundo factor. Los roles SERVICIO_* son de ambito GLOBAL, asi que identidad los trata como
#   operador: exige un TOTP enrolado y confirmado (R-SEG-10). Desde #412 el codigo fijo `000000` ya no existe en ningun
#   perfil, asi que *_SERVICIO_FACTOR_FIJO no sirve mas. La unica forma es *_SERVICIO_TOTP_SEMILLA. Nadie aprovisionaba
#   esas cuentas en TEST: este guion las crea una vez, sin datos de personas.
#
# QUE HACE (y solo eso)
#   Para cada servicio pedido (por omision: grupos entregas inversiones garantia kyc organizador):
#   · Si el rol SERVICIO_<SERVICIO> no existe en identidad.rol, se salta (garantia llega con L1-M07; kyc con H4.S3.M4).
#   · Si NO existe la cuenta (codigo publico fijo, abajo) ni su archivo de secretos: genera una clave de 256 bits y una
#     semilla TOTP de 160 bits, escribe el archivo y crea, en UNA transaccion: el usuario (ACTIVO, telefono sintetico NO
#     ASIGNABLE), su credencial argon2id con la pimienta de identidad, la asignacion GLOBAL del rol y el TOTP ya
#     confirmado (cifrado con la llave vigente de identidad, formato `enc:v1:` de CifradorSimetrico).
#   · Si el archivo ya existe y falta algo en la base, lo completa CON LOS VALORES DEL ARCHIVO. Nunca pisa el archivo ni
#     reemplaza una credencial, un rol o un TOTP que ya esten.
#   · Si la cuenta existe y el archivo NO: no la toca (la clave no se puede recuperar de un hash). Lo informa.
#   · --resincronizar: ademas, si la clave o la semilla de la base no son las del archivo, deja las DEL ARCHIVO. No borra
#     nada, igual que la rotacion de identidad (CU-136 y RotarTotp): la clave anterior pasa a historial_credencial, el TOTP
#     anterior queda inactivo y las sesiones de esa cuenta se cierran. Sin archivo genera valores nuevos, y por eso ahi exige
#     nombrar el servicio: hasta cargarlos en Coolify y redesplegar, ese servicio no entra. Levanta tambien el bloqueo por
#     intentos fallidos (30 minutos): un servicio con la clave vieja reintenta solo y llega siempre a el.
#     Sin --confirmar solo dice que cambiaria. Con --confirmar exige --por <codigo publico de quien lo corre> y --motivo, y deja
#     el mismo evento que el panel (identidad.cuenta_servicio_credencial_rotada), que auditoria guarda en su bitacora. El actor es
#     SVCAPROVISIO: el guion no autentica a nadie, asi que quien lo corrio va como declarado, no como probado.
#   · --comprobar: pide un token de verdad por cada cuenta, como lo pide el servicio, y termina mal si falta uno. Que la
#     base diga clave=si no alcanza: puede ser OTRA clave. Por omision usa lo que recibio cada contenedor; con «coolify»
#     lee por la entrada lineas NOMBRE=<valor en base64>, para probar lo cargado antes de redesplegar.
#   La asignacion del rol la otorga una cuenta de aprovisionamiento propia (SVCAPROVISIO): SUSPENDIDA y sin credencial,
#   nunca puede abrir sesion; existe para que `otorgada_por` nombre al guion y no a una persona (la base exige que quien
#   otorga no sea quien recibe).
#   · L3 (2026-12-12): toda cuenta ACTIVA con su rol SERVICIO_* vigente queda ademas REGISTRADA en
#     identidad.cuenta_servicio (GU-18, CU-136), para que el panel «Cuentas de servicio» la gobierne: nombre
#     «Servicio <servicio>», vencimiento a 90 dias (la vigencia maxima por omision de identidad), creada_por =
#     SVCAPROVISIO. Tambien registra las que ya existian sin archivo (registrar no necesita la clave). Idempotente por
#     el indice unico uq_cuenta_servicio_usuario_id: ON CONFLICT (usuario_id) DO NOTHING; una cuenta ya registrada (o
#     revocada) no se toca. No emite el evento identidad.cuenta_servicio_alta: escribe directo en la base, igual que el
#     usuario, la credencial, el rol y el TOTP.
#
# LOS SECRETOS
#   Quedan SOLO en /opt/aportaya/secretos/<servicio>-cuenta-servicio-test.env (permiso 600, carpeta 700):
#     <PREFIJO>_SERVICIO_TELEFONO, <PREFIJO>_SERVICIO_CLAVE, <PREFIJO>_SERVICIO_TOTP_SEMILLA
#   El guion no los imprime nunca. Las llaves de identidad (MFA_LLAVES, MFA_LLAVE_VIGENTE, SEGURIDAD_PIMIENTA) se leen
#   del contenedor con `docker exec … printenv`, viajan por entorno (no por argumentos) y no se guardan.
#
# DESPUES DE CORRERLO (lo dice tambien al final)
#   En Coolify, por servicio, cargar las TRES variables del archivo (cat del archivo en el VPS, sin copiarlo a otro lado).
#   El servicio solo acepta TOTP; no se configura ningún factor fijo. Si el compose declara las variables de cuenta con
#   valor literal vacío, lo cargado en Coolify NO llega al contenedor: hay que pasarlas como ${VAR:-} en
#   scripts/generar_compose.py. El guion lo detecta y lo avisa.
#
# COMO SE CORRE (desde tu maquina)
#   ssh root@161.97.85.216 'bash -s'                            < despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh
#   ssh root@161.97.85.216 'bash -s -- grupos entregas'         < despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh
#   ssh root@161.97.85.216 'bash -s -- --estado'                < despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh
#   ssh root@161.97.85.216 'bash -s -- --comprobar'             < despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh
#   (con «--comprobar coolify» el guion va como archivo en el host: la entrada es de los valores)
#
# IDEMPOTENTE: la segunda corrida dice «creadas: 0 · completadas: 0 · registradas: 0».
#
# VARIABLES (opcionales)
#   PG_CONTENEDOR=aportaya-postgres  PG_ENV=/opt/aportaya/postgres/.env  PG_BASE=pasanaku
#   IDENTIDAD_CONTENEDOR=<nombre>    (por omision: el unico contenedor cuyo nombre empieza con «identidad-»)
#   SECRETOS_DIR=/opt/aportaya/secretos   PYTHON_BIN=python3   CRYPTO_PYLIB=<dir con cryptography y argon2-cffi>
#
# Fuera de TEST no sirve ni debe correrse: aborta si identidad no corre con el perfil `local`.

POR_OMISION=(grupos entregas inversiones garantia kyc organizador nucleo-financiero erp cumplimiento publicidad transparencia aportes notificaciones alarmas)
# Tiene cuenta, pero su contenedor no la recibe (el compose no declara sus variables): --comprobar no la pide si no se la nombra.
SIN_VARIABLES=(organizador)

# servicio -> codigo publico (<= 12) · telefono SINTETICO NO ASIGNABLE (en Bolivia ningun numero empieza con 0 despues
# del +591; cumple el patron ^\+591\d{8}$ del login) · prefijo de variables · rol.
cuenta_de() {
  case "$1" in
    grupos)      echo "SVCGRUPOS +59100009001 GRUPOS SERVICIO_GRUPOS" ;;
    entregas)    echo "SVCENTREGAS +59100009002 ENTREGAS SERVICIO_ENTREGAS" ;;
    inversiones) echo "SVCINVERSION +59100009003 INVERSIONES SERVICIO_INVERSIONES" ;;
    garantia)    echo "SVCGARANTIA +59100009004 GARANTIA SERVICIO_GARANTIA" ;;
    # H4.S3.M4: kyc le pide a identidad el titular del expediente y comprueba el correo del alta. El siguiente libre
    # del mismo rango sintetico. SERVICIO_IDENTIDAD no tiene cuenta: identidad se emite su propio token.
    kyc)         echo "SVCKYC +59100009005 KYC SERVICIO_KYC" ;;
    # R-UIF-09 (H4.S3.M4): organizador le pregunta a kyc por la diligencia reforzada de quien postula (CU-90).
    organizador) echo "SVCORGANIZA +59100009006 ORGANIZADOR SERVICIO_ORGANIZADOR" ;;
    # MKT Ola 2 (CU-148/149): nucleo-financiero le pregunta a publicidad quien representa a un socio. Sin cuenta, la
    # billetera del socio responde 503 AP-CU148-02 (falla cerrado). Siguiente telefono libre del rango sintetico.
    nucleo-financiero) echo "SVCNUCLEOFIN +59100009007 NUCLEO_FINANCIERO SERVICIO_NUCLEO_FINANCIERO" ;;
    # erp, cumplimiento y publicidad no arrancan sin su credencial de servicio (placeholder sin resolver). Siguientes telefonos
    # libres del rango sintetico.
    erp)         echo "SVCERP +59100009008 ERP SERVICIO_ERP" ;;
    cumplimiento) echo "SVCCUMPLIM +59100009009 CUMPLIMIENTO SERVICIO_CUMPLIMIENTO" ;;
    publicidad)  echo "SVCPUBLICID +59100009010 PUBLICIDAD SERVICIO_PUBLICIDAD" ;;
    # F4.L5.M52 (CU-72): transparencia le pide al mayor los hechos de un grupo y a aportes sus excepciones de
    # conciliacion abiertas. Siguiente telefono libre del rango sintetico.
    transparencia) echo "SVCTRANSPAR +59100009011 TRANSPARENCIA SERVICIO_TRANSPARENCIA" ;;
    # aportes le pide al mayor el saldo del pozo. La exige #1038: sin ella no arranca, y sin aportes no se paga ninguna cuota.
    # El 09012 es de alarmas (E6).
    aportes)     echo "SVCAPORTES +59100009013 APORTES SERVICIO_APORTES" ;;
    # ADR-086: antes de mandar un aviso comercial le pregunta a identidad quien lo permite hoy. Sin ella no sale ninguno.
    notificaciones) echo "SVCNOTIFICA +59100009014 NOTIFICACIONES SERVICIO_NOTIFICACIONES" ;;
    # E6: el evaluador de alarmas (servicio «alarmas» del compose) avisa en la campana con su cuenta. Solo puede emitir alertas.
    alarmas)     echo "SVCALARMAS +59100009012 ALARMAS SERVICIO_ALARMAS" ;;
    *) return 1 ;;
  esac
}
OTORGANTE_CODIGO=SVCAPROVISIO
OTORGANTE_TELEFONO=+59100009000

uso() {
  echo "uso: ssh <host> 'bash -s [-- SERVICIO ...]' < aprovisionar_cuentas_servicio_test.sh   crea o completa (idempotente)"
  echo "     ssh <host> 'bash -s -- --estado'      < aprovisionar_cuentas_servicio_test.sh   informa, no escribe"
  echo "     ... --resincronizar [SERVICIO ...]   dice que cuentas tienen otra clave o semilla que el archivo; no escribe"
  echo "     ... --resincronizar --confirmar --por CODIGO --motivo 'TEXTO' [SERVICIO ...]   deja en la base las del archivo"
  echo "     ... --comprobar [coolify] [SERVICIO ...]   pide un token por cada cuenta; termina mal si falta uno"
  echo "     SERVICIO: grupos | entregas | inversiones | garantia | kyc | organizador | nucleo-financiero | erp | cumplimiento | publicidad | transparencia | aportes | notificaciones | alarmas"
}

# Genera o reusa clave y semilla, y produce el hash y el cifrado. Todo entra por ENTORNO y sale por stdout como
# <clave>\t<semilla>\t<hash>\t<cifrado>. Comprueba la ida y vuelta (descifra y verifica) antes de devolver.
#   Hash: argon2id(clave + pimienta), t=3, m=65536 KiB, p=2: lo mismo que Argon2Hasheador de identidad.
#   Cifrado: llave AES = SHA-256(llave), IV de 12 bytes, GCM, "enc:v1:" + base64url sin relleno de (iv||cifrado||tag).
read -r -d '' PY_CUENTA <<'PYEOF' || true
import base64, hashlib, os, secrets
from argon2 import PasswordHasher
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
clave = os.environ.get("ENTRADA_CLAVE") or secrets.token_urlsafe(32)
semilla = os.environ.get("ENTRADA_SEMILLA") or base64.b32encode(secrets.token_bytes(20)).decode("ascii").rstrip("=")
pimienta = os.environ["ENTRADA_PIMIENTA"]
def misma_clave(guardado):
    try:
        return PasswordHasher().verify(guardado, clave + pimienta)
    except Exception:
        return False
def misma_semilla(guardada, llave):
    try:
        crudo = base64.urlsafe_b64decode(guardada[7:] + "=" * (-len(guardada[7:]) % 4))
        return AESGCM(hashlib.sha256(llave.encode("utf-8")).digest()).decrypt(crudo[:12], crudo[12:], None).decode("utf-8") == semilla
    except Exception:
        return False
hasheador = PasswordHasher(time_cost=3, memory_cost=65536, parallelism=2)
hash_ = hasheador.hash(clave + pimienta)
assert hasheador.verify(hash_, clave + pimienta)
llave = hashlib.sha256(os.environ["ENTRADA_LLAVE"].encode("utf-8")).digest()
iv = secrets.token_bytes(12)
cifrado = "enc:v1:" + base64.urlsafe_b64encode(iv + AESGCM(llave).encrypt(iv, semilla.encode("utf-8"), None)).decode("ascii").rstrip("=")
crudo = base64.urlsafe_b64decode(cifrado[7:] + "=" * (-len(cifrado[7:]) % 4))
assert AESGCM(llave).decrypt(crudo[:12], crudo[12:], None).decode("utf-8") == semilla
print("\t".join([clave, semilla, hash_, cifrado,
                 "si" if misma_clave(os.environ.get("ENTRADA_HASH_ACTUAL", "")) else "no",
                 "si" if misma_semilla(os.environ.get("ENTRADA_SEMILLA_ACTUAL", ""), os.environ.get("ENTRADA_LLAVE_ACTUAL", "")) else "no"]))
PYEOF

# Pide un token por cuenta, como CredencialPorLogin: POST /sesiones con telefono, clave y TOTP. Entra por stdin
# «servicio<TAB>telefono<TAB>clave<TAB>semilla» y sale una linea por cuenta, sin secretos ni tokens. Identidad no acepta dos veces
# el mismo codigo: si el servicio acaba de entrar con el, se espera al siguiente y se prueba UNA vez mas.
read -r -d '' PY_TOKEN <<'PYEOF' || true
import base64, hmac, json, struct, sys, time, urllib.error, urllib.request
def codigo(semilla, paso):
    llave = base64.b32decode(semilla + "=" * (-len(semilla) % 8))
    h = hmac.new(llave, struct.pack(">Q", paso), "sha1").digest()
    i = h[-1] & 15
    return "%06d" % ((struct.unpack(">I", h[i:i + 4])[0] & 0x7FFFFFFF) % 1000000)
def entra(servicio, telefono, clave, semilla):
    try:
        cuerpo = {"telefonoE164": telefono, "credencial": clave, "huellaDispositivo": "comprobacion-" + servicio,
                  "plataforma": "WEB", "factor": {"tipo": "TOTP", "valor": codigo(semilla, int(time.time()) // 30)}}
        pedido = urllib.request.Request(sys.argv[1] + "/sesiones", json.dumps(cuerpo).encode(),
                                        {"Content-Type": "application/json", "Accept": "application/json"})
        with abrir.open(pedido, timeout=10) as r:
            return "token" if json.load(r).get("tokenAcceso") else "sin token: identidad pide algo mas"
    except urllib.error.HTTPError as e:
        try:
            motivo = json.load(e).get("codigo", "")
        except ValueError:
            motivo = ""
        return "rechazada: %s %s" % (e.code, motivo)
    except Exception as e:
        return "no se pudo preguntar: " + type(e).__name__
abrir = urllib.request.build_opener(urllib.request.ProxyHandler({}))
cuentas = [l.rstrip("\n").split("\t") for l in sys.stdin if l.strip()]
salida, otra_vez = {}, []
for c in cuentas:
    salida[c[0]] = entra(*c) if len(c) == 4 and all(c) else "faltan variables"
    if salida[c[0]].endswith(" AP-CU04-04"):   # el segundo factor no coincide, o ese codigo ya se uso
        otra_vez.append(c)
if otra_vez:
    time.sleep(31 - time.time() % 30)
    for c in otra_vez:
        salida[c[0]] = entra(*c)
mal = [s for s, r in salida.items() if r != "token"]
for s, r in salida.items():
    print("[token] %s: %s" % (s, r))
print("SEGUIR: %d cuentas con token" % len(salida) if salida and not mal else "PARAR: sin token " + (", ".join(mal) or "(ninguna cuenta)"))
sys.exit(1 if mal or not salida else 0)
PYEOF

main() {
  set -uo pipefail
  export MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL='*'
  local modo=aprovisionar fuente=contenedor confirmado=no por="" motivo="" errores=0
  local -a servicios=()
  while [ "$#" -gt 0 ]; do
    case "$1" in
      --estado) modo=estado ;;
      --resincronizar) modo=resincronizar ;;
      --confirmar) confirmado=si ;;
      --por) por="${2:-}"; shift ;;
      --motivo) motivo="${2:-}"; shift ;;
      --comprobar) modo=comprobar; [ "${2:-}" = coolify ] && { fuente=coolify; shift; } ;;
      -h|--help) uso; return 0 ;;
      -*) echo "argumento desconocido: $1" >&2; return 2 ;;
      *) cuenta_de "$1" >/dev/null || { echo "ERROR: «$1» no es un servicio conocido" >&2; uso >&2; return 2; }
         servicios+=("$1") ;;
    esac
    shift
  done
  if [ "$confirmado" = si ]; then
    [ "$modo" = resincronizar ] || { echo "--confirmar va con --resincronizar" >&2; return 2; }
    [[ "$por" =~ ^[A-Z0-9-]{3,12}$ ]] || { echo "ERROR: falta --por con el codigo publico de quien lo corre" >&2; return 2; }
    [[ "$motivo" =~ ^[[:alnum:]\ .,:\;/#()áéíóúñÁÉÍÓÚÑ-]{5,200}$ ]] || { echo "ERROR: falta --motivo, de 5 a 200 letras, numeros o puntuacion simple" >&2; return 2; }
  fi
  # Antes que nada: el primer «docker exec -i» se lleva la entrada.
  local entrada=""; [ "$fuente" = coolify ] && entrada="$(cat)"
  local nombrados="${#servicios[@]}"
  [ "$nombrados" -gt 0 ] || servicios=("${POR_OMISION[@]}")
  if [ "$modo" = comprobar ] && [ "$nombrados" = 0 ]; then
    local -a pedidas=(); local n
    for n in "${servicios[@]}"; do [[ " ${SIN_VARIABLES[*]} " == *" $n "* ]] || pedidas+=("$n"); done
    servicios=("${pedidas[@]}")
  fi

  local PG="${PG_CONTENEDOR:-aportaya-postgres}" ENV_PG="${PG_ENV:-/opt/aportaya/postgres/.env}" BASE="${PG_BASE:-pasanaku}"
  local PY="${PYTHON_BIN:-python3}" DIR="${SECRETOS_DIR:-/opt/aportaya/secretos}"
  local tmp; tmp="$(mktemp -d)"; trap 'rm -rf "${tmp:-}"' RETURN

  valor_env() {
    [ -r "$ENV_PG" ] || return 0
    grep -E "^[[:space:]]*(export[[:space:]]+)?$1=" "$ENV_PG" | head -1 | sed -E "s/^[^=]*=//; s/^[\"']//; s/[\"']\$//"
  }
  docker inspect -f '{{.State.Running}}' "$PG" 2>/dev/null | grep -q true || { echo "ERROR: no encuentro el contenedor de Postgres «$PG» en marcha" >&2; return 3; }
  local pgu pgp
  pgu="$(valor_env POSTGRES_USER)"; pgp="$(valor_env POSTGRES_PASSWORD)"
  [ -n "$pgu" ] || pgu="$(docker exec "$PG" printenv POSTGRES_USER 2>/dev/null)"
  [ -n "$pgp" ] || pgp="$(docker exec "$PG" printenv POSTGRES_PASSWORD 2>/dev/null)"
  psql_pg() { PGPASSWORD="$pgp" docker exec -i -e PGPASSWORD "$PG" psql -X -q -v ON_ERROR_STOP=1 -U "$pgu" -d "$BASE" "$@"; }
  psql_pg -tA -c 'SELECT 1' >/dev/null 2>&1 || { echo "ERROR: no pude conectarme a la base «$BASE»" >&2; return 3; }

  # Guarda: solo TEST (identidad con el perfil `local`).
  local idc="${IDENTIDAD_CONTENEDOR:-}"
  if [ -z "$idc" ]; then
    local candidatos; candidatos="$(docker ps --format '{{.Names}}' | grep -E '^identidad-' || true)"
    [ "$(printf '%s\n' "$candidatos" | grep -c .)" = 1 ] || { echo "ERROR: esperaba UN contenedor «identidad-…» en marcha y hay: $(printf '%s' "$candidatos" | tr '\n' ' ')" >&2; return 3; }
    idc="$candidatos"
  fi
  local perfil; perfil="$(docker exec "$idc" printenv SPRING_PROFILES_ACTIVE 2>/dev/null)"
  case ",$perfil," in *,local,*) ;; *) echo "ERROR: identidad corre con el perfil «${perfil:-<vacio>}», no con «local»: este guion es solo para TEST" >&2; return 5 ;; esac

  if [ "$modo" = comprobar ]; then comprobar_tokens "$idc" "$fuente" "$PY" "${servicios[@]}" <<<"$entrada"; return; fi

  estado_de() { # servicio -> una linea, sin secretos
    local s="$1" cod tel pre rol
    read -r cod tel pre rol <<<"$(cuenta_de "$s")"
    local fila; fila="$(psql_pg -tA -F ' ' <<SQL
SELECT CASE WHEN EXISTS (SELECT 1 FROM identidad.rol WHERE codigo = '$rol') THEN 'rol=existe' ELSE 'rol=falta' END,
       CASE WHEN u.id IS NULL THEN 'cuenta=no' ELSE 'cuenta=si' END,
       CASE WHEN EXISTS (SELECT 1 FROM identidad.credencial_acceso c WHERE c.usuario_id = u.id) THEN 'clave=si' ELSE 'clave=no' END,
       CASE WHEN EXISTS (SELECT 1 FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id
                          WHERE a.usuario_id = u.id AND r.codigo = '$rol' AND a.revocada_en IS NULL) THEN 'asignado=si' ELSE 'asignado=no' END,
       CASE WHEN EXISTS (SELECT 1 FROM identidad.factor_mfa f WHERE f.usuario_id = u.id AND f.tipo = 'TOTP'
                          AND f.activo AND f.confirmado_en IS NOT NULL) THEN 'totp=si' ELSE 'totp=no' END,
       CASE WHEN EXISTS (SELECT 1 FROM identidad.cuenta_servicio c WHERE c.usuario_id = u.id) THEN 'registrada=si'
            ELSE 'registrada=no' END
  FROM (SELECT 1) uno LEFT JOIN identidad.usuario u ON u.codigo_publico = '$cod' AND u.eliminado_en IS NULL;
SQL
)"
    local arch=no; [ -f "$DIR/$s-cuenta-servicio-test.env" ] && arch=si
    echo "$s $cod $fila archivo=$arch"
  }

  # GU-18 (L3): registra en cuenta_servicio la cuenta ACTIVA que porta su rol vigente. Idempotente (ON CONFLICT).
  # Imprime cuantas filas inserto (0 o 1). Sin secretos: solo codigos publicos y el nombre del servicio.
  registrar_en_gobierno() {
    local s="$1" cod tel pre rol
    read -r cod tel pre rol <<<"$(cuenta_de "$s")"
    psql_pg -tA <<SQL | tail -1
WITH nueva AS (
  INSERT INTO identidad.cuenta_servicio (usuario_id, rol_id, nombre, estado, vence_en, creada_por, creada_en, credencial_rotada_en)
  SELECT u.id, r.id, 'Servicio $s', 'ACTIVA', now() + interval '90 days', o.id, now(), now()
    FROM identidad.usuario u
    JOIN identidad.asignacion_rol a ON a.usuario_id = u.id AND a.revocada_en IS NULL
                                   AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())
    JOIN identidad.rol r ON r.id = a.rol_id AND r.codigo = '$rol' AND r.retirado_en IS NULL
    JOIN identidad.usuario o ON o.codigo_publico = '$OTORGANTE_CODIGO'
   WHERE u.codigo_publico = '$cod' AND u.estado = 'ACTIVO' AND u.eliminado_en IS NULL
  ON CONFLICT (usuario_id) DO NOTHING
  RETURNING 1)
SELECT count(*) FROM nueva;
SQL
  }

  if [ "$modo" = estado ]; then
    local s; for s in "${servicios[@]}"; do estado_de "$s" | sed 's/^/[estado] /'; done
    avisar_compose "$PG"
    return 0
  fi

  # Llaves de identidad: validadas como LlavesDeFactor; nunca se imprimen.
  local llaves vigente llave="" pimienta par version_actual llave_actual
  llaves="$(docker exec "$idc" printenv MFA_LLAVES 2>/dev/null)"
  vigente="$(docker exec "$idc" printenv MFA_LLAVE_VIGENTE 2>/dev/null)"
  pimienta="$(docker exec "$idc" printenv SEGURIDAD_PIMIENTA 2>/dev/null)"
  [[ "$vigente" =~ ^[1-9][0-9]*$ ]] || { echo "ERROR: MFA_LLAVE_VIGENTE falta o no es un entero >= 1 en identidad" >&2; return 5; }
  local -a pares; IFS=',' read -r -a pares <<<"$llaves"
  for par in "${pares[@]}"; do
    par="${par#"${par%%[![:space:]]*}"}"
    [ "${par%%:*}" = "$vigente" ] && llave="${par#*:}"
  done
  [ "${#llave}" -ge 32 ] || { llave=""; echo "ERROR: MFA_LLAVES no trae una llave de 32+ caracteres para la version vigente $vigente" >&2; return 5; }
  [ -n "$pimienta" ] || { llave=""; echo "ERROR: SEGURIDAD_PIMIENTA falta en identidad" >&2; return 5; }

  if ! ( umask 077; mkdir -p "$DIR" ) || ! chmod 700 "$DIR"; then echo "ERROR: no pude preparar $DIR" >&2; return 4; fi

  if [ "$confirmado" = si ] && [ "$(psql_pg -tA -c "SELECT count(*) FROM identidad.usuario u WHERE u.codigo_publico = '$por' AND u.estado = 'ACTIVO' AND u.eliminado_en IS NULL
       AND EXISTS (SELECT 1 FROM identidad.usuario_interno i WHERE i.usuario_id = u.id)")" != 1 ]; then
    llave=""; llaves=""; pimienta=""; echo "ERROR: «$por» no es una persona activa del personal" >&2; return 5
  fi

  echo "[cuentas] antes:"; local s; for s in "${servicios[@]}"; do estado_de "$s" | sed 's/^/[cuentas]   /'; done
  local creadas=0 completadas=0 registradas=0 resincronizadas=0
  sumar_registro() { local n; n="$(registrar_en_gobierno "$1")" || { echo "ERROR: $1: la base rechazo el registro en cuenta_servicio" >&2; errores=$((errores + 1)); return 0; }
                     [ "$n" = 1 ] && { registradas=$((registradas + 1)); echo "[cuentas] $1: registrada en cuenta_servicio"; }; return 0; }
  for s in "${servicios[@]}"; do
    local cod tel pre rol archivo
    read -r cod tel pre rol <<<"$(cuenta_de "$s")"
    archivo="$DIR/$s-cuenta-servicio-test.env"
    if [ "$(psql_pg -tA -c "SELECT count(*) FROM identidad.rol WHERE codigo = '$rol'")" != 1 ]; then
      echo "[cuentas] $s: el rol $rol no existe todavia en identidad.rol; se salta"; continue
    fi
    local existe; existe="$(psql_pg -tA -c "SELECT count(*) FROM identidad.usuario WHERE codigo_publico = '$cod'")"
    # El codigo publico solo no prueba que la cuenta sea la de servicio: tambien el telefono sintetico y su rol o su registro.
    if [ "$existe" != 0 ] && [ "$(es_de_servicio "$cod" "$tel" "$rol")" != 1 ]; then
      echo "ERROR: $s: $cod existe pero no es la cuenta de servicio (otro telefono, o sin su rol ni su registro). No se toca" >&2
      errores=$((errores + 1)); continue
    fi
    local clave_ant="" semilla_ant=""
    if [ -f "$archivo" ]; then
      clave_ant="$(sed -n "s/^${pre}_SERVICIO_CLAVE=//p" "$archivo")"
      semilla_ant="$(sed -n "s/^${pre}_SERVICIO_TOTP_SEMILLA=//p" "$archivo")"
      [ -n "$clave_ant" ] && [ -n "$semilla_ant" ] || { echo "ERROR: $s: $archivo esta incompleto; no se toca" >&2; errores=$((errores + 1)); continue; }
    elif [ "$existe" != 0 ] && [ "$modo" = resincronizar ] && [ "$nombrados" -gt 0 ] && [ "$confirmado" = no ]; then
      echo "[cuentas] $s: no hay $archivo; con --confirmar recibiria clave y semilla nuevas"; continue
    elif [ "$existe" != 0 ] && ! { [ "$modo" = resincronizar ] && [ "$nombrados" -gt 0 ]; }; then
      echo "ERROR: $s: la cuenta $cod existe pero no hay $archivo: la clave no se puede recuperar. No se toca;" \
           "para darle valores nuevos: --resincronizar $s, cargarlos en Coolify y redesplegar." >&2
      errores=$((errores + 1))
      sumar_registro "$s"   # registrarla no necesita la clave: el panel la puede rotar
      continue
    fi
    local salida clave semilla hash cifrado hash_actual semilla_actual misma_clave misma_semilla
    IFS='|' read -r hash_actual version_actual semilla_actual <<<"$(psql_pg -tA -F '|' <<SQL
SELECT (SELECT c.hash_contrasena FROM identidad.credencial_acceso c WHERE c.usuario_id = u.id), f.version_llave, f.secreto_cifrado
  FROM identidad.usuario u
  LEFT JOIN LATERAL (SELECT m.version_llave, m.secreto_cifrado FROM identidad.factor_mfa m WHERE m.usuario_id = u.id AND m.tipo = 'TOTP'
                        AND m.activo AND m.confirmado_en IS NOT NULL ORDER BY m.es_principal DESC, m.confirmado_en DESC LIMIT 1) f ON TRUE
 WHERE u.codigo_publico = '$cod';
SQL
)"
    llave_actual=""
    for par in "${pares[@]}"; do par="${par#"${par%%[![:space:]]*}"}"; [ "${par%%:*}" = "$version_actual" ] && llave_actual="${par#*:}"; done
    salida="$(ENTRADA_HASH_ACTUAL="$hash_actual" ENTRADA_SEMILLA_ACTUAL="$semilla_actual" ENTRADA_LLAVE_ACTUAL="$llave_actual" \
              calcular "$tmp" "$PY" "$llave" "$pimienta" "$clave_ant" "$semilla_ant")" \
      || { echo "ERROR: $s: no pude calcular hash y cifrado (falta python3 con cryptography y argon2-cffi, y docker)" >&2; errores=$((errores + 1)); continue; }
    IFS=$'\t' read -r clave semilla hash cifrado misma_clave misma_semilla <<<"$salida"; salida=""; llave_actual=""
    [ -n "$hash_actual" ] || misma_clave=falta          # sin credencial o sin TOTP lo completa la transaccion de abajo
    [ -n "$semilla_actual" ] || misma_semilla=falta
    if [ "$modo" = resincronizar ] && [ "$confirmado" = no ]; then   # solo mirar: de aca para abajo se escribe
      clave=""; semilla=""; hash=""; cifrado=""
      if [ "$misma_clave" = si ] && [ "$misma_semilla" = si ]; then echo "[cuentas] $s: igual que el archivo"
      else echo "[cuentas] $s: se resincronizaria (misma clave: $misma_clave · misma semilla: $misma_semilla). Para hacerlo: --confirmar"; fi
      continue
    fi
    if [ "$modo" != resincronizar ] && { [ "$misma_clave" = no ] || [ "$misma_semilla" = no ]; }; then
      echo "ERROR: $s: la base tiene otros valores que $archivo (misma clave: $misma_clave · misma semilla: $misma_semilla)." \
           "No se toca; para dejar los del archivo: --resincronizar $s" >&2
      errores=$((errores + 1))
    fi
    if [ ! -f "$archivo" ]; then
      # Archivo nuevo, sin pisar nada: noclobber + umask 077 en un subshell.
      if ! ( set -o noclobber; umask 077
             printf '# Cuenta de servicio de %s en TEST (aprovisionar_cuentas_servicio_test.sh). NO copiar fuera del VPS.\n%s_SERVICIO_TELEFONO=%s\n%s_SERVICIO_CLAVE=%s\n%s_SERVICIO_TOTP_SEMILLA=%s\n' \
               "$s" "$pre" "$tel" "$pre" "$clave" "$pre" "$semilla" > "$archivo" ) 2>/dev/null; then
        clave=""; semilla=""; echo "ERROR: $s: no pude escribir $archivo (¿lo creo otro a la vez?); no se toca la base" >&2; errores=$((errores + 1)); continue
      fi
      chmod 600 "$archivo"
    fi
    clave=""; semilla=""
    if [ "$modo" = resincronizar ] && { [ "$misma_clave" = no ] || [ "$misma_semilla" = no ]; }; then
      if [ "$(psql_pg -tA -c "SELECT count(*) FROM identidad.usuario u WHERE u.codigo_publico = '$cod' AND (u.estado <> 'ACTIVO' OR u.eliminado_en IS NOT NULL
                OR EXISTS (SELECT 1 FROM identidad.cuenta_servicio c WHERE c.usuario_id = u.id AND c.estado <> 'ACTIVA'))")" != 0 ]; then
        hash=""; cifrado=""; echo "ERROR: $s: la cuenta esta suspendida, revocada o dada de baja; no se resincroniza" >&2; errores=$((errores + 1)); continue
      fi
      resincronizar_en_la_base "$cod" "$vigente" "$hash" "$cifrado" "$misma_clave" "$misma_semilla" "$por" "$motivo" \
        || { hash=""; cifrado=""; echo "ERROR: $s: la base rechazo la resincronizacion; no quedo nada a medias (una transaccion)" >&2; errores=$((errores + 1)); continue; }
      resincronizadas=$((resincronizadas + 1))
      echo "[cuentas] $s: resincronizada (cambio la clave: $([ "$misma_clave" = no ] && echo si || echo no) · cambio la semilla: $([ "$misma_semilla" = no ] && echo si || echo no))"
    fi
    if [ "$confirmado" = si ] && [ "$(levantar_bloqueo "$cod" "$por" "$motivo")" = 1 ]; then echo "[cuentas] $s: levantado el bloqueo por intentos fallidos"; fi
    local antes despues
    antes="$(estado_de "$s")"
    psql_pg -tA >/dev/null <<SQL || { hash=""; cifrado=""; echo "ERROR: $s: la base rechazo el aprovisionamiento; no quedo nada a medias (una transaccion)" >&2; errores=$((errores + 1)); continue; }
BEGIN;
INSERT INTO identidad.usuario (codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
VALUES ('$OTORGANTE_CODIGO', 'Aprovisionamiento', 'Cuentas de servicio', '$OTORGANTE_TELEFONO', '2000-01-01', 'SUSPENDIDO', 'NINGUNO', 'es', 'America/La_Paz', now())
ON CONFLICT (codigo_publico) DO NOTHING;
INSERT INTO identidad.usuario (codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
VALUES ('$cod', 'Servicio', '$s', '$tel', '2000-01-01', 'ACTIVO', 'NINGUNO', 'es', 'America/La_Paz', now())
ON CONFLICT (codigo_publico) DO NOTHING;
INSERT INTO identidad.credencial_acceso (usuario_id, hash_contrasena, algoritmo, parametros_kdf, requiere_cambio, cambiada_en)
SELECT id, '$hash', 'argon2id', '{"m": 65536, "t": 3, "p": 2}'::jsonb, FALSE, now() FROM identidad.usuario WHERE codigo_publico = '$cod'
ON CONFLICT (usuario_id) DO NOTHING;
INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en)
SELECT u.id, r.id, 'GLOBAL', NULL, o.id, now()
  FROM identidad.usuario u, identidad.rol r, identidad.usuario o
 WHERE u.codigo_publico = '$cod' AND r.codigo = '$rol' AND o.codigo_publico = '$OTORGANTE_CODIGO'
   AND NOT EXISTS (SELECT 1 FROM identidad.asignacion_rol a WHERE a.usuario_id = u.id AND a.rol_id = r.id AND a.revocada_en IS NULL);
INSERT INTO identidad.factor_mfa (usuario_id, tipo, secreto_cifrado, version_llave, activo, es_principal, confirmado_en)
SELECT u.id, 'TOTP', '$cifrado', $vigente, TRUE, TRUE, now() FROM identidad.usuario u
 WHERE u.codigo_publico = '$cod'
   AND NOT EXISTS (SELECT 1 FROM identidad.factor_mfa f WHERE f.usuario_id = u.id AND f.tipo = 'TOTP' AND f.activo AND f.confirmado_en IS NOT NULL);
COMMIT;
SQL
    hash=""; cifrado=""
    despues="$(estado_de "$s")"
    sumar_registro "$s"   # despues de medir: el registro se cuenta aparte, no como «completada»
    if [ "$antes" = "$despues" ]; then continue; fi
    if [ "$existe" = 0 ]; then creadas=$((creadas + 1)); else completadas=$((completadas + 1)); fi
  done
  llave=""; pimienta=""; llaves=""; pares=()
  echo "[cuentas] despues:"; for s in "${servicios[@]}"; do estado_de "$s" | sed 's/^/[cuentas]   /'; done
  echo "[cuentas] creadas: $creadas · completadas: $completadas · registradas: $registradas$([ "$modo" = resincronizar ] && echo " · resincronizadas: $resincronizadas")"
  echo "[cuentas] En Coolify, por servicio: cargar las 3 variables de $DIR/<servicio>-cuenta-servicio-test.env"
  echo "[cuentas]   (<PREFIJO>_SERVICIO_TELEFONO, _CLAVE y _TOTP_SEMILLA)."
  avisar_compose "$PG"
  [ "$errores" = 0 ] || { echo "PARAR: $errores con error" >&2; return 6; }
}

# Los valores del archivo reemplazan a los de la base, en una transaccion y sin borrar nada: lo mismo que hace identidad al
# rotar (CU-136: archiva el hash, reemplaza, cierra sesiones; RotarTotp: el factor nuevo queda activo y los otros inactivos).
resincronizar_en_la_base() { # codigo · version de llave · hash · cifrado · misma clave · misma semilla · por · motivo
  local cambio="clave y semilla"; [ "$5" = no ] || cambio=semilla; [ "$6" = no ] || cambio=clave
  psql_pg -tA >/dev/null <<SQL
BEGIN;
SELECT id FROM identidad.usuario WHERE codigo_publico = '$1' FOR UPDATE;
INSERT INTO identidad.historial_credencial (usuario_id, hash_contrasena, reemplazada_en)
SELECT c.usuario_id, c.hash_contrasena, now() FROM identidad.credencial_acceso c JOIN identidad.usuario u ON u.id = c.usuario_id
 WHERE u.codigo_publico = '$1' AND '$5' = 'no';
UPDATE identidad.credencial_acceso c SET hash_contrasena = '$3', algoritmo = 'argon2id', parametros_kdf = '{"m": 65536, "t": 3, "p": 2}'::jsonb,
       requiere_cambio = FALSE, cambiada_en = now()
  FROM identidad.usuario u WHERE u.id = c.usuario_id AND u.codigo_publico = '$1' AND '$5' = 'no';
UPDATE identidad.factor_mfa f SET activo = FALSE, es_principal = FALSE
  FROM identidad.usuario u WHERE u.id = f.usuario_id AND u.codigo_publico = '$1' AND f.tipo = 'TOTP' AND f.activo AND '$6' = 'no';
INSERT INTO identidad.factor_mfa (usuario_id, tipo, secreto_cifrado, version_llave, activo, es_principal, confirmado_en)
SELECT u.id, 'TOTP', '$4', $2, TRUE, TRUE, now() FROM identidad.usuario u WHERE u.codigo_publico = '$1' AND '$6' = 'no';
UPDATE identidad.sesion s SET revocada_en = now(), motivo_revocacion = 'Credencial de servicio resincronizada'
  FROM identidad.usuario u WHERE u.id = s.usuario_id AND u.codigo_publico = '$1' AND s.revocada_en IS NULL;
UPDATE identidad.cuenta_servicio c SET credencial_rotada_en = now()
  FROM identidad.usuario u WHERE u.id = c.usuario_id AND u.codigo_publico = '$1' AND c.estado = 'ACTIVA';
$(evento_de_rotacion "$1" "$7" "$8" "$cambio")
COMMIT;
SQL
}

# El mismo hecho que emite el panel al rotar (CU-136), en la misma transaccion y sin ningun valor. Una cuenta que todavia no esta
# en cuenta_servicio usa el usuario como agregado: el rastro no se pierde por eso.
evento_de_rotacion() { # codigo · por · motivo · que cambio
  cat <<SQL
WITH hecho AS (SELECT gen_random_uuid() AS correlacion)
INSERT INTO identidad.evento_dominio (tipo, version, agregado, agregado_id, payload, metadatos, correlation_id)
SELECT 'identidad.cuenta_servicio_credencial_rotada', '1', 'cuenta_servicio', coalesce(c.id, u.id),
       jsonb_build_object('version', '1', 'actorId', o.id, 'actorRol', 'APROVISIONAMIENTO', 'origen', 'SOPORTE_INTERNO',
                          'motivo', '$3', 'ocurridoEn', now(), 'declaradoPor', '$2', 'cambio', '$4', 'codigoPublico', '$1'),
       jsonb_build_object('tema', 'aportaya.identidad.cuenta_servicio_credencial_rotada', 'trace_id', hecho.correlacion), hecho.correlacion
  FROM hecho, identidad.usuario o, identidad.usuario u LEFT JOIN identidad.cuenta_servicio c ON c.usuario_id = u.id
 WHERE u.codigo_publico = '$1' AND o.codigo_publico = '$OTORGANTE_CODIGO';
SQL
}

es_de_servicio() { # codigo · telefono · rol -> 1 si es la cuenta de servicio
  psql_pg -tA <<SQL
SELECT count(*) FROM identidad.usuario u WHERE u.codigo_publico = '$1' AND u.telefono_e164 = '$2'
   AND (EXISTS (SELECT 1 FROM identidad.cuenta_servicio c JOIN identidad.rol r ON r.id = c.rol_id WHERE c.usuario_id = u.id AND r.codigo = '$3')
     OR EXISTS (SELECT 1 FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id WHERE a.usuario_id = u.id AND r.codigo = '$3'));
SQL
}

# Solo el bloqueo automatico: uno puesto por una persona o por seguridad no se toca. Imprime 1 si habia.
levantar_bloqueo() { # codigo · por · motivo
  local habia
  habia="$(psql_pg -tA -c "SELECT least(count(*), 1) FROM identidad.bloqueo_cuenta b JOIN identidad.usuario u ON u.id = b.usuario_id
    WHERE u.codigo_publico = '$1' AND b.motivo = 'INTENTOS_FALLIDOS' AND b.liberada_en IS NULL AND b.desbloquea_en > now()")"
  [ "$habia" = 1 ] || { echo 0; return; }
  psql_pg -tA <<SQL | tail -1
BEGIN;
$(evento_de_rotacion "$1" "$2" "$3" "bloqueo por intentos levantado")
WITH libre AS (
  UPDATE identidad.bloqueo_cuenta b SET liberada_en = now(), liberada_por = o.id
    FROM identidad.usuario u, identidad.usuario o
   WHERE u.id = b.usuario_id AND u.codigo_publico = '$1' AND o.codigo_publico = '$OTORGANTE_CODIGO'
     AND b.motivo = 'INTENTOS_FALLIDOS' AND b.liberada_en IS NULL AND b.desbloquea_en > now()
  RETURNING 1)
SELECT least(count(*), 1) FROM libre;
COMMIT;
SQL
}

# Un token por cuenta. Las credenciales viajan por la entrada del proceso, nunca por argumentos.
comprobar_tokens() { # contenedor de identidad · fuente · python · servicios...
  local idc="$1" fuente="$2" py="$3" ip s pre c v; shift 3
  ip="$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' "$idc" | awk '{print $1}')"
  [ -n "$ip" ] || { echo "PARAR: no encuentro la direccion de identidad" >&2; return 3; }
  local -A cargado=()
  if [ "$fuente" = coolify ]; then
    while read -r v; do c="${v%%=*}"; [[ "$c" =~ ^[A-Z_]+_SERVICIO_(TELEFONO|CLAVE|TOTP_SEMILLA)$ ]] && cargado[$c]="$(base64 -d <<<"${v#*=}" 2>/dev/null)"; done
  fi
  for s in "$@"; do
    pre="$(cuenta_de "$s" | awk '{print $3}')"
    printf '%s' "$s"
    c="$(docker ps --format '{{.Names}}' | grep -E "^${s}-[a-z0-9]{20,}" | head -1)"
    for v in TELEFONO CLAVE TOTP_SEMILLA; do
      if [ "$fuente" = coolify ]; then printf '\t%s' "${cargado[${pre}_SERVICIO_$v]:-}"
      else printf '\t%s' "$([ -n "$c" ] && docker exec "$c" printenv "${pre}_SERVICIO_$v" 2>/dev/null)"; fi
    done
    printf '\n'
  done | "$py" -c "$PY_TOKEN" "http://$ip:8080"
}

# El compose de Coolify puede declarar las variables con valor literal vacio: entonces lo cargado en Coolify no llega.
avisar_compose() {
  local s c pre
  for s in "${POR_OMISION[@]}"; do
    pre="$(cuenta_de "$s" | awk '{print $3}')"
    for c in $(docker ps --format '{{.Names}}' | grep -E "^${s}-[a-z0-9]{20,}" || true); do
      for v in TELEFONO CLAVE TOTP_SEMILLA; do
        if [ -z "$(docker exec "$c" printenv "${pre}_SERVICIO_${v}" 2>/dev/null)" ]; then
          echo "[aviso] $s: el contenedor NO recibe ${pre}_SERVICIO_${v}. Si docker-compose.coolify.yml no la declara como" \
               "\${${pre}_SERVICIO_${v}:-}, cargarla en Coolify no alcanza: corregir scripts/generar_compose.py."
        fi
      done
    done
  done
}

# Python local con las dos librerias → pip a un directorio temporal → contenedor python. Todo por entorno.
# SC2030/SC2031: el export vive A PROPOSITO solo dentro del subshell: los secretos no quedan en el entorno del guion.
# shellcheck disable=SC2030,SC2031
calcular() {
  local tmp="$1" py="$2" ll="$3" pim="$4" cl="$5" se="$6" out
  corre_local() {
    ( export ENTRADA_LLAVE="$ll" ENTRADA_PIMIENTA="$pim" ENTRADA_CLAVE="$cl" ENTRADA_SEMILLA="$se"
      [ -n "${CRYPTO_PYLIB:-}" ] && export PYTHONPATH="$CRYPTO_PYLIB${PYTHONPATH:+:$PYTHONPATH}"
      [ -n "${1:-}" ] && export PYTHONPATH="$1${PYTHONPATH:+:$PYTHONPATH}"
      "$py" -c "$PY_CUENTA" )
  }
  if command -v "$py" >/dev/null 2>&1; then
    if out="$(corre_local 2>/dev/null)" && [ -n "$out" ]; then printf '%s' "$out"; return 0; fi
    if "$py" -m pip --version >/dev/null 2>&1 \
       && "$py" -m pip install -q --target "$tmp/pylib" cryptography argon2-cffi >/dev/null 2>&1 \
       && out="$(corre_local "$tmp/pylib" 2>/dev/null)" && [ -n "$out" ]; then
      printf '%s' "$out"; return 0
    fi
  fi
  command -v docker >/dev/null 2>&1 || return 1
  out="$( export ENTRADA_LLAVE="$ll" ENTRADA_PIMIENTA="$pim" ENTRADA_CLAVE="$cl" ENTRADA_SEMILLA="$se"
          docker run --rm -e ENTRADA_LLAVE -e ENTRADA_PIMIENTA -e ENTRADA_CLAVE -e ENTRADA_SEMILLA \
            -e ENTRADA_HASH_ACTUAL -e ENTRADA_SEMILLA_ACTUAL -e ENTRADA_LLAVE_ACTUAL python:3.12-slim \
            sh -c 'pip install -q cryptography argon2-cffi >/dev/null 2>&1; exec python -c "$1"' sh "$PY_CUENTA" 2>/dev/null )" || return 1
  [ -n "$out" ] || return 1
  printf '%s' "$out"
}

main "$@"
