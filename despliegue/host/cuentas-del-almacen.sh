#!/usr/bin/env bash
# Una cuenta del almacen de archivos por servicio, con permiso solo sobre lo suyo (ADR-034, regla 8).
#
#   cuentas-del-almacen.sh crear <archivo>      crea o repara las cuentas; las claves que falten las genera y las deja en <archivo>
#   cuentas-del-almacen.sh comprobar <archivo>  prueba cada cuenta contra cada carpeta: la propia anda, las ajenas no
#
# <archivo> tiene las variables que despues se cargan en Coolify, con permiso 600. Es un secreto: se borra al terminar. Volver a
# correr `crear` con el mismo archivo no cambia nada. No muestra claves. No borra cuentas ni archivos del almacen.
# Contenedor: ALMACEN_CONTENEDOR (aportaya-minio). Bucket: ARCHIVOS_BUCKET (aportaya-archivos).
set -euo pipefail

# servicio : sus carpetas, unidas con + : etiqueta de baja (solo quien la usa). Las carpetas, en CuentaDelAlmacen.CARPETAS.
CUENTAS="kyc:identidad: identidad:perfil: conversaciones:chat:s3:PutObjectTagging publicidad:paginas-de-enlaces+publicidad+socios:"
CARPETAS="chat comprobante identidad paginas-de-enlaces perfil publicidad reporte socios"
MINIO=${ALMACEN_CONTENEDOR:-aportaya-minio} BUCKET=${ARCHIVOS_BUCKET:-aportaya-archivos}
CENTINELA=comprobacion-de-acceso/centinela.txt

ORDEN=${1:-} ARCHIVO=${2:-}
case "$ORDEN" in crear | comprobar) [ -n "$ARCHIVO" ] ;; *) false ;; esac || { sed -n '4,5p' "$0"; exit 2; }

# mc <usuario> <clave> <orden...>: las credenciales van por el entorno del proceso, no por la linea de ordenes.
mc() {
  local u=$1 c=$2; shift 2
  U="$u" C="$c" docker exec -i -e U -e C "$MINIO" sh -c 'export MC_HOST_a="http://$U:$C@127.0.0.1:9000" MC_CONFIG_DIR=/tmp/mc-$$; mc --quiet "$@"' sh "$@"
}
RAIZ_U=$(docker exec "$MINIO" printenv MINIO_ROOT_USER) && RAIZ_C=$(docker exec "$MINIO" printenv MINIO_ROOT_PASSWORD) \
  || { echo "PARAR: no encuentro el almacen en el contenedor $MINIO"; exit 1; }
raiz() { mc "$RAIZ_U" "$RAIZ_C" "$@"; }
raiz ls "a/$BUCKET" >/dev/null || { echo "PARAR: no pude entrar al almacen, o no existe $BUCKET"; exit 1; }

variable() { echo "$(tr 'a-z-' 'A-Z_' <<< "$1")_ARCHIVOS_$2"; }
valor() { sed -n "s/^$1=//p" "$ARCHIVO" | tail -1; }

politica() { # carpetas · permiso extra
  local c ver='' usar=''
  for c in ${1//+/ }; do ver+=", \"$c/*\""; usar+=", \"arn:aws:s3:::$BUCKET/$c/*\""; done
  cat <<J
{"Version": "2012-10-17", "Statement": [
  {"Effect": "Allow", "Action": ["s3:GetBucketLocation"], "Resource": ["arn:aws:s3:::$BUCKET"]},
  {"Effect": "Allow", "Action": ["s3:ListBucket"], "Resource": ["arn:aws:s3:::$BUCKET"], "Condition": {"StringLike": {"s3:prefix": [${ver:2}]}}},
  {"Effect": "Allow", "Action": ["s3:GetObject", "s3:PutObject"${2:+, \"$2\"}], "Resource": [${usar:2}]}
]}
J
}

crear() {
  local cuenta servicio propias carpeta extra u c
  (umask 077; touch "$ARCHIVO"); chmod 600 "$ARCHIVO"
  for cuenta in $CUENTAS; do
    IFS=: read -r servicio propias extra <<< "$cuenta"
    u=$(valor "$(variable "$servicio" USUARIO)"); c=$(valor "$(variable "$servicio" CLAVE)")
    if [ -z "$u" ]; then u="svc-$servicio"; echo "$(variable "$servicio" USUARIO)=$u" >> "$ARCHIVO"; fi
    if [ -z "$c" ]; then c=$(head -c 20 /dev/urandom | od -An -tx1 | tr -d ' \n'); echo "$(variable "$servicio" CLAVE)=$c" >> "$ARCHIVO"; fi
    [ "$u" != "$RAIZ_U" ] || { echo "PARAR: $servicio usa la cuenta principal del almacen"; exit 1; }
    politica "$propias" "$extra" | raiz admin policy create a "solo-$servicio" /dev/stdin >/dev/null
    printf '%s\n%s\n' "$u" "$c" | raiz admin user add a >/dev/null
    # `attach` sale distinto de cero si ya la tenia: lo que vale es como queda.
    raiz admin policy attach a "solo-$servicio" --user "$u" >/dev/null 2>&1 || true
    [ "$(raiz admin user info a "$u" --json | tr -d ' \n' | sed -n 's/.*"policyName":"\([^"]*\)".*/\1/p')" = "solo-$servicio" ] \
      || { echo "PARAR: $servicio tiene otros permisos ademas de solo-$servicio"; exit 1; }
    echo "bien  $servicio: solo ${propias//+/, }"
  done
  # Un archivo sin datos en cada carpeta, para poder probar que no se lee. Uno solo: no se reescribe.
  for carpeta in $CARPETAS; do
    raiz stat "a/$BUCKET/$carpeta/$CENTINELA" >/dev/null 2>&1 || echo "prueba de permisos" | raiz pipe "a/$BUCKET/$carpeta/$CENTINELA" >/dev/null
  done
}

comprobar() {
  local cuenta servicio propias carpeta extra u c otra suya lista lee escribe mal=0 n=0
  for carpeta in $CARPETAS; do
    raiz stat "a/$BUCKET/$carpeta/$CENTINELA" >/dev/null 2>&1 || { echo "PARAR: falta el archivo de prueba de $carpeta/; correr «crear»"; exit 1; }
  done
  for cuenta in $CUENTAS; do
    IFS=: read -r servicio propias extra <<< "$cuenta"
    u=$(valor "$(variable "$servicio" USUARIO)"); c=$(valor "$(variable "$servicio" CLAVE)")
    [ -n "$u" ] && [ -n "$c" ] || { echo "PARAR: faltan las variables de $servicio en $ARCHIVO"; exit 1; }
    for otra in $CARPETAS; do
      n=$((n + 1)); lista=no lee=no escribe=no suya=no
      [[ "+$propias+" == *"+$otra+"* ]] && suya=si
      mc "$u" "$c" ls "a/$BUCKET/$otra/" >/dev/null 2>&1 && lista=si
      mc "$u" "$c" cat "a/$BUCKET/$otra/$CENTINELA" >/dev/null 2>&1 && lee=si
      # Escribir en lo propio no se prueba: el almacen no borra, y quedaria un archivo por corrida.
      if [ "$suya" = no ]; then echo x | mc "$u" "$c" pipe "a/$BUCKET/$otra/comprobacion-de-acceso/no-deberia" >/dev/null 2>&1 && escribe=si; fi
      case "$suya:$lista$lee$escribe" in
        si:sisino | no:nonono) ;;
        si:*) echo "MAL   $servicio no alcanza su carpeta $otra/"; mal=1 ;;
        *) echo "MAL   $servicio alcanza $otra/ (lista=$lista lee=$lee escribe=$escribe)"; mal=1 ;;
      esac
    done
    mc "$u" "$c" ls "a/$BUCKET/" >/dev/null 2>&1 && { echo "MAL   $servicio ve la lista de todo el almacen"; mal=1; }
  done
  [ "$mal" = 0 ] || { echo PARAR; exit 1; }
  echo "SEGUIR: $n combinaciones, cada servicio alcanza solo lo suyo"
}
"$ORDEN"
