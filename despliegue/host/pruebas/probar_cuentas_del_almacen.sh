#!/usr/bin/env bash
# Prueba cuentas-del-almacen.sh contra un MinIO REAL: el paso de la cuenta principal a una por servicio, sin cortar el acceso a lo
# que ya estaba guardado.
#
#   IMAGEN_MINIO=<imagen con minio y mc> despliegue/host/pruebas/probar_cuentas_del_almacen.sh
#
# Levanta un contenedor propio (prueba-almacen-<pid>) y lo borra al terminar. No toca ningun otro.
set -euo pipefail
GUION=$(cd "$(dirname "$0")/.." && pwd)/cuentas-del-almacen.sh
IMAGEN=${IMAGEN_MINIO:-quay.io/minio/minio:RELEASE.2025-09-07T16-13-09Z}
export ALMACEN_CONTENEDOR=prueba-almacen-$$ ARCHIVOS_BUCKET=aportaya-archivos
T=$(mktemp -d)
trap 'docker rm -f "$ALMACEN_CONTENEDOR" "$ALMACEN_CONTENEDOR-servicio" >/dev/null 2>&1 || true; rm -rf "$T"' EXIT
FALLAS=0 HECHAS=0
exigir() { # nombre · orden...
  local nombre=$1; shift; HECHAS=$((HECHAS + 1))
  if "$@" >"$T/salida" 2>&1; then echo "  ok     $nombre"; else echo "  FALLA  $nombre"; tail -3 "$T/salida"; FALLAS=$((FALLAS + 1)); fi
}
no() { ! "$@"; }
dice() { local texto=$1; shift; "$@" >"$T/dice" 2>&1 || true; grep -qF -- "$texto" "$T/dice"; }

# Con signos: la clave principal del servidor no la elegimos aca. (mc no admite «:» en una clave; el guion para sin tocar nada.)
PRINCIPAL='cl@ve/sint_etica?#%41'
docker run -d --name "$ALMACEN_CONTENEDOR" --entrypoint sh -e MINIO_ROOT_USER=principal -e MINIO_ROOT_PASSWORD="$PRINCIPAL" "$IMAGEN" \
  -c 'mkdir -p /tmp/datos && exec minio server /tmp/datos' >/dev/null
como() { # usuario · clave · orden de mc
  local u=$1 c=$2; shift 2
  U="$u" C="$c" docker exec -i -e U -e C "$ALMACEN_CONTENEDOR" sh -c 'export MC_HOST_a="http://$U:$C@127.0.0.1:9000" MC_CONFIG_DIR=/tmp/mc-prueba; mc --quiet "$@"' sh "$@"
}
principal() { como principal "$PRINCIPAL" "$@"; }
for _ in $(seq 60); do principal ls a >/dev/null 2>&1 && break; sleep 0.5; done

B=a/$ARCHIVOS_BUCKET
principal mb "$B" >/dev/null; principal version enable "$B" >/dev/null
# Lo guardado ANTES del cambio, con la cuenta principal: un objeto por cada ruta donde hoy guarda un servicio.
declare -A PREVIO=([kyc]=identidad/u1/anverso-1.jpg [identidad]=perfil/u1/foto-1.jpg [conversaciones]=chat/c1/imagen-1.jpg)
PUBLICIDAD=(socios/s1/documentos/d1 socios/s1/productos/p1 socios/s1/catalogo/k1 publicidad/anuncios/a1)
for o in "${PREVIO[@]}" "${PUBLICIDAD[@]}"; do echo "previo $o" | principal pipe "$B/$o" >/dev/null; done
ENLACE=$(principal share download --json "$B/${PREVIO[kyc]}" | sed -n 's/.*"share":"\([^"]*\)".*/\1/p' | sed 's/\\u0026/\&/g')

A=$T/cuentas.env
echo "== antes de crearlas"
exigir "comprobar sin haber creado: PARAR" dice PARAR bash "$GUION" comprobar "$A"
echo "== crear, dos veces"
exigir "crea las cuatro" bash "$GUION" crear "$A"
exigir "el archivo solo lo lee su duenio" test "$(stat -c %a "$A")" = 600
exigir "deja ocho variables" test "$(grep -cE '^(KYC|IDENTIDAD|CONVERSACIONES|PUBLICIDAD)_ARCHIVOS_(USUARIO|CLAVE)=.' "$A")" = 8
cp "$A" "$T/primera"
exigir "la segunda vez no falla" bash "$GUION" crear "$A"
exigir "y no cambia ninguna clave" cmp "$A" "$T/primera"
exigir "comprobar: SEGUIR" dice SEGUIR bash "$GUION" comprobar "$A"
exigir "no muestra claves" no grep -qF "$(sed -n 's/^KYC_ARCHIVOS_CLAVE=//p' "$A")" "$T/dice"

de() { local s=$1 p; shift; p=${s^^}; como "$(sed -n "s/^${p}_ARCHIVOS_USUARIO=//p" "$A")" "$(sed -n "s/^${p}_ARCHIVOS_CLAVE=//p" "$A")" "$@"; }
echo "== lo que ya estaba guardado se sigue leyendo, por los dos lados"
for s in "${!PREVIO[@]}"; do exigir "$s lee ${PREVIO[$s]}" dice "previo ${PREVIO[$s]}" de "$s" cat "$B/${PREVIO[$s]}"; done
for o in "${PUBLICIDAD[@]}"; do exigir "publicidad lee $o" dice "previo $o" de publicidad cat "$B/$o"; done
exigir "la cuenta principal sigue leyendo: lo que corre no se corta" dice previo principal cat "$B/${PREVIO[kyc]}"
exigir "un enlace armado antes sigue sirviendo" dice previo docker exec "$ALMACEN_CONTENEDOR" curl -fsS "$ENLACE"
echo "== y lo nuevo tambien lo lee la version anterior, por si hay que volver"
echo nuevo | de kyc pipe "$B/identidad/u2/anverso-2.jpg" >/dev/null
exigir "la principal lee lo que guardo la cuenta nueva" dice nuevo principal cat "$B/identidad/u2/anverso-2.jpg"
echo "== nadie alcanza lo ajeno, ni borra lo suyo"
for s in identidad conversaciones publicidad; do exigir "$s no lee un documento de identidad" no de "$s" cat "$B/${PREVIO[kyc]}"; done
exigir "kyc no lee un adjunto" no de kyc cat "$B/${PREVIO[conversaciones]}"
exigir "kyc no borra el suyo" no de kyc rm "$B/${PREVIO[kyc]}"
exigir "ni lo borra version por version" no de kyc rm --versions --force "$B/${PREVIO[kyc]}"
exigir "conversaciones marca de baja el suyo" de conversaciones tag set "$B/${PREVIO[conversaciones]}" "baja=si"
exigir "kyc no marca" no de kyc tag set "$B/${PREVIO[kyc]}" "baja=si"
echo "== un permiso de mas se nota"
principal admin policy attach a readwrite --user svc-kyc >/dev/null
exigir "crear se niega" dice "PARAR: kyc tiene otros permisos" bash "$GUION" crear "$A"
exigir "comprobar dice a donde llega" dice "MAL   kyc alcanza chat/" bash "$GUION" comprobar "$A"
principal admin policy detach a readwrite --user svc-kyc >/dev/null
exigir "sin el permiso de mas vuelve a SEGUIR" dice SEGUIR bash "$GUION" comprobar "$A"

echo "== crear con OTRO archivo no pisa las cuentas en uso"
exigir "para y dice cual" dice "MAL   svc-kyc ya existe y" bash "$GUION" crear "$T/otro.env"
exigir "sale distinto de cero" no bash "$GUION" crear "$T/otro.env"
exigir "no deja un archivo con claves que no sirven" no test -e "$T/otro.env"
exigir "las que estaban siguen andando" dice SEGUIR bash "$GUION" comprobar "$A"
sed 's/^KYC_ARCHIVOS_CLAVE=.*/KYC_ARCHIVOS_CLAVE=0000000000/' "$A" >"$T/mala.env"
exigir "tampoco con una clave que no es la suya" dice "PARAR: no se cambio nada" bash "$GUION" crear "$T/mala.env"
grep -v PUBLICIDAD "$A" >"$T/falta.env"; cp "$T/falta.env" "$T/falta.antes"
exigir "ni si falta una sola" dice "MAL   svc-publicidad ya existe y" bash "$GUION" crear "$T/falta.env"
exigir "y el archivo queda como estaba" cmp "$T/falta.env" "$T/falta.antes"
exigir "las que estaban siguen andando" dice SEGUIR bash "$GUION" comprobar "$A"

echo "== un corte en el primer «crear» se termina corriendolo de nuevo"
for u in svc-kyc svc-identidad svc-conversaciones svc-publicidad; do principal admin user remove a "$u" >/dev/null; done
mkdir "$T/bin"; DOCKER=$(command -v docker)
# Corta el guion en la llamada numero $CORTE al almacen, antes de hacerla.
printf '%s\n' '#!/usr/bin/env bash' 'n=$(($(cat "$CUENTA") + 1)); echo "$n" >"$CUENTA"; [ "$n" -lt "$CORTE" ] || { kill -9 "$PPID"; exit 1; }' "exec $DOCKER \"\$@\"" >"$T/bin/docker"
chmod +x "$T/bin/docker"; export CUENTA="$T/llamadas"
cortes=0 mal=''
for CORTE in $(seq 3 28); do
  export CORTE; echo 0 >"$CUENTA"; rm -f "$T/corte.env"
  { PATH="$T/bin:$PATH" bash "$GUION" crear "$T/corte.env"; } >/dev/null 2>&1 || cortes=$((cortes + 1))
  # La segunda la termina; la tercera comprueba que las cuatro claves del archivo sean las de sus cuentas.
  { bash "$GUION" crear "$T/corte.env" && bash "$GUION" crear "$T/corte.env"; } >"$T/salida" 2>&1 || mal+=" $CORTE"
  for u in svc-kyc svc-identidad svc-conversaciones svc-publicidad; do principal admin user remove a "$u" >/dev/null 2>&1 || true; done
done
exigir "cortado en $cortes lugares distintos, siempre se pudo terminar" test -z "$mal" -a "$cortes" -ge 20
rm -f "$A"; bash "$GUION" crear "$A" >/dev/null
exigir "y de punta a punta: SEGUIR" dice SEGUIR bash "$GUION" comprobar "$A"

echo "== rotar: cuentas nuevas sin cortar las que estan en uso"
N=$T/nuevas.env
exigir "no acepta el archivo que ya se usa" dice "PARAR" bash "$GUION" rotar "$A"
exigir "rotar" bash "$GUION" rotar "$N"
exigir "el archivo solo lo lee su duenio" test "$(stat -c %a "$N")" = 600
cp "$N" "$T/nuevas.antes"
exigir "repetirlo no cambia nada" bash "$GUION" rotar "$N"
exigir "ni el archivo" cmp "$N" "$T/nuevas.antes"
exigir "las nuevas: SEGUIR" dice SEGUIR bash "$GUION" comprobar "$N"
exigir "las de antes: SEGUIR" dice SEGUIR bash "$GUION" comprobar "$A"
docker run -d --name "$ALMACEN_CONTENEDOR-servicio" --entrypoint sleep -e ARCHIVOS_USUARIO=svc-kyc "$IMAGEN" 600 >/dev/null
exigir "retirar para si un servicio en marcha usa una de antes" dice "PARAR: svc-kyc la usa" bash "$GUION" retirar "$N"
exigir "y no apaga ninguna" dice SEGUIR bash "$GUION" comprobar "$A"
docker rm -f "$ALMACEN_CONTENEDOR-servicio" >/dev/null
exigir "retirar" bash "$GUION" retirar "$N"
exigir "las de antes ya no entran" no bash "$GUION" comprobar "$A"
exigir "las nuevas siguen" dice SEGUIR bash "$GUION" comprobar "$N"
exigir "crear con las apagadas para" dice "PARAR: no se cambio nada" bash "$GUION" crear "$A"
exigir "vuelta atras: reactivar" bash "$GUION" reactivar
exigir "las de antes entran otra vez" dice SEGUIR bash "$GUION" comprobar "$A"
echo "pruebas: $HECHAS, fallas: $FALLAS"
[ "$FALLAS" = 0 ]
