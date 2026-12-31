#!/usr/bin/env bash
# Prueba el guion REAL del autodespliegue y la vuelta atras, con Docker real, contra un repo de juguete.
# Dobles declarados: los guiones del host no versionados (construir.sh, generar-clientes.sh,
# construir-movil-web.sh, disparar-despliegue.sh), Coolify (un `php` falso) y los Dockerfile (alpine).
#
#   despliegue/host/pruebas/probar_reconstruir.sh <directorio-de-trabajo-nuevo>
#
# Re-etiqueta imagenes aportaya/*: NUNCA correr en un host con AportaYa de verdad. Exige alpine:3.20 y
# postgres:16 descargadas y que no haya otros contenedores `esquema-*`.
set -euo pipefail
RAIZ=$(cd "$(dirname "$0")/../../.." && pwd)
HOSTD=$RAIZ/despliegue/host
T=$(readlink -m "${1:?falta el directorio de trabajo}")
[ ! -e "$T/host" ] || { echo "$T/host ya existe: usar un directorio nuevo"; exit 2; }
H=$T/host ORIGEN=$T/origen
mkdir -p "$H/bin" "$H/logs" "$ORIGEN" "$T/coolify" "$T/flags"

# ------------------------------------------------------------- repo de juguete --
g() { git -C "$ORIGEN" -c user.name=prueba -c user.email=prueba@example.invalid -c commit.gpgsign=false "$@"; }
git -C "$ORIGEN" init -q -b test
mkdir -p "$ORIGEN"/{sql,despliegue/kong,apps/backoffice/docker,apps/web/docker,apps/portal-socios/docker,servicios/identidad,servicios/aportes}
printf 'FROM alpine:3.20\nCOPY sql /sql\nCMD ["true"]\n' >"$ORIGEN/despliegue/Dockerfile.esquema"
: >"$ORIGEN/despliegue/aplicar-esquema.sh"
printf 'ARG CONFIG\nFROM alpine:3.20\nRUN echo kong-1 >/v\nCMD ["sleep","1000000"]\n' >"$ORIGEN/despliegue/kong/Dockerfile"
for f in backoffice web portal-socios; do
  printf 'FROM alpine:3.20\nCOPY . /src\nCMD ["sleep","1000000"]\n' >"$ORIGEN/apps/$f/docker/Dockerfile.$f"
done
for s in identidad aportes; do
  printf 'FROM alpine:3.20\nCOPY version /v\nCMD ["sleep","1000000"]\n' >"$ORIGEN/servicios/$s/Dockerfile"
  echo "$s-1" >"$ORIGEN/servicios/$s/version"
done
echo "select 1;" >"$ORIGEN/sql/a.sql"
g add -A
g commit -qm uno
git clone -q "$ORIGEN" "$H/repo"

# ----------------------------------------------------------- dobles del host --
doble() { # nombre cuerpo
  printf '#!/usr/bin/env bash\nset -e\nF=%q\n%s\n' "$T/flags" "$2" >"$H/bin/$1"
  chmod +x "$H/bin/$1"
}
# shellcheck disable=SC2016  # el cuerpo se expande al correr el doble
{
  doble construir.sh '[ ! -e "$F/servicio-roto" ] || { echo "error: cannot find symbol"; exit 1; }
docker build -q -t "aportaya/$1:test" "servicios/$1"'
  doble generar-clientes.sh 'if [ -s "$F/lock" ] && [ "$(cat "$F/lock")" -gt 0 ]; then
  echo $(($(cat "$F/lock") - 1)) >"$F/lock"
  echo "Timeout waiting to lock journal cache (/root/.gradle/caches/journal-1)"; exit 1
fi
[ ! -e "$F/front-roto" ] || { echo "error: contrato invalido"; exit 1; }'
  # Con la marca `movil-sordo` el guion del host ignora PAGOS_DE_PRUEBA, como el que hay hoy.
  doble construir-movil-web.sh 't=""; [ -e "$F/movil-sordo" ] || [ "${PAGOS_DE_PRUEBA:-}" != true ] || t="Simular carga"
printf "FROM alpine:3.20\nRUN mkdir -p /usr/share/nginx/html && echo movil $t >/usr/share/nginx/html/main.dart.js\n" | docker build -q -t aportaya/movil-web:test -'
  doble disparar-despliegue.sh '[ ! -e "$F/disparo-roto" ] || exit 1
echo disparado >>"$F/disparos"'
}
cp "$HOSTD/reconstruir-si-cambio.sh" "$HOSTD/imagenes.sh" "$HOSTD/volver-a.sh" "$H/bin/"
chmod +x "$H/bin/"*.sh

# Coolify de mentira y el job de esquema del que se toman las credenciales (sinteticas).
# Contesta CORS siempre; las cuentas, con lo que haya en /cuentas (sin el archivo: Coolify no responde).
cat >"$T/coolify/php" <<'PHP'
#!/bin/sh
# La cola de despliegues contesta `finished`, salvo que exista /cola (entonces, lo que diga ese archivo).
case "$*" in
  *ULTIMO=*) echo "ULTIMO=5" ;;
  *DeploymentQueue*) if [ -e /cola ]; then cat /cola; else printf 'D 6 13 finished uuidapi\nLEIDO\n'; fi ;;
  *_SERVICIO_*) cat /cuentas ;;
  *) echo "VALOR=https://sitio.invalid" ;;
esac
PHP
if docker inspect coolify >/dev/null 2>&1; then docker start coolify >/dev/null; else docker run -d --name coolify --label coolify.applicationUuid=uuidapi --label coolify.managed=true --label coolify.type=application alpine:3.20 sleep 1000000 >/dev/null; fi
chmod +x "$T/coolify/php"
docker cp "$T/coolify/php" coolify:/usr/bin/php
docker network inspect aportaya-interna >/dev/null 2>&1 || docker network create aportaya-interna >/dev/null
docker create --name "esquema-prueba-$$" -e PGHOST=base-que-no-existe -e PGUSER=x -e PGPASSWORD=x -e PGDATABASE=x alpine:3.20 >/dev/null
fin() {
  docker stop -t 1 coolify >/dev/null 2>&1 || true
  docker ps -q --filter name=corre-aportes- | xargs -r docker stop -t 1 >/dev/null 2>&1 || true
}
trap fin EXIT

export APORTAYA_RAIZ=$H APORTAYA_REPO_URL=$ORIGEN APORTAYA_ESPERA_CONSTRUCCION=1 APORTAYA_CONSERVAR=2
REG=$H/logs/autodespliegue.log
FALLOS=0
exigir() { local d=$1; shift; if "$@"; then echo "PASS $d"; else echo "FAIL $d"; FALLOS=$((FALLOS + 1)); fi; }
igual() { [ "$1" = "$2" ]; }
distinto() { [ "$1" != "$2" ]; }
en_log() { grep -qE "$1" "$REG"; }
correr() { "$H/bin/reconstruir-si-cambio.sh" >/dev/null 2>&1 || true; }
caso() { echo; echo "=== $1"; : >"$REG"; }
commit() { # archivo contenido
  echo "$2" >"$ORIGEN/$1"
  g add -A
  g commit -qm "$2"
  SHA=$(g rev-parse HEAD)
}
version() { docker run --rm "aportaya/$1" cat /v; }
reintento() { cat "$H/ultimo-fallido.reintento"; }
adelantar_reloj() { read -r s n _ <"$H/ultimo-fallido.reintento"; echo "$s $n 1" >"$H/ultimo-fallido.reintento"; }

caso "primer despliegue"
UNO=$(g rev-parse HEAD)
correr
exigir "desplegado" igual "$(cat "$H/ultimo-construido")" "$UNO"
exigir "etiqueta sha ademas de :test" docker image inspect "aportaya/aportes:sha-${UNO:0:12}"
exigir "la app web de TEST recibe PAGOS_DE_PRUEBA" bash -c "docker run --rm aportaya/movil-web:test grep -q 'Simular carga' /usr/share/nginx/html/main.dart.js"
exigir "y no avisa nada" bash -c "! grep -q 'Simular carga' '$REG'"
exigir "ancla creada con coolify.managed=false" igual "$(docker ps -a --filter label=aportaya.ancla --format '{{.Label "coolify.managed"}}' | sort -u)" false

caso "cuentas de servicio: si falta una, no se construye ni se toca nada"
cuentas() { printf '%s\n' "$@" >"$T/coolify/cuentas"; docker cp "$T/coolify/cuentas" coolify:/cuentas >/dev/null; }
printf 'x: "${EXIGIR_CUENTA_DE_SERVICIO:-true}"\n' >"$ORIGEN/docker-compose.coolify.yml"
for v in TELEFONO CLAVE TOTP_SEMILLA; do
  printf 'a: "${APORTES_SERVICIO_%s:-}"\nb: "${ERP_SERVICIO_%s:-}"\n' "$v" "$v" >>"$ORIGEN/docker-compose.coolify.yml"
done
commit servicios/aportes/version aportes-1; CON_CUENTAS=$SHA
CASI=(CON_VALOR={APORTES,ERP}_SERVICIO_{TELEFONO,CLAVE}  CON_VALOR=APORTES_SERVICIO_TOTP_SEMILLA)
sin_tocar() {
  exigir "$1: no desplego" igual "$(cat "$H/ultimo-construido")" "$UNO"
  exigir "$1: ni construyo ni respaldo ni toco el esquema" bash -c "! grep -qE 'construyendo|respaldo|desplegando' '$REG'"
  exigir "$1: no queda como sha fallido" bash -c "[ ! -s '$H/ultimo-fallido' ]"
}
cuentas "${CASI[@]}" CUENTAS_LEIDAS; correr
exigir "nombra la que falta, y solo esa" en_log "cuentas de servicio: ERP_SERVICIO_TOTP_SEMILLA; no se toco"
sin_tocar "falta una"
: >"$REG"; cuentas "PHP Fatal error"; correr
exigir "si Coolify no contesta, lo dice" en_log "no se pudieron leer de Coolify"
sin_tocar "Coolify no contesta"
: >"$REG"; cuentas "${CASI[@]}" CON_VALOR=ERP_SERVICIO_TOTP_SEMILLA CUENTAS_LEIDAS; correr
exigir "con todas, la corrida siguiente despliega sola" igual "$(cat "$H/ultimo-construido")" "$CON_CUENTAS"
UNO=$CON_CUENTAS
: >"$REG"; cuentas EXIGENCIA_APAGADA CUENTAS_LEIDAS
commit servicios/identidad/version identidad-apagada; correr
exigir "apagada, pero con un perfil que no es de prueba: frena igual" en_log "SIN DESPLEGAR.*faltan en Coolify"
sin_tocar "apagada fuera de prueba"
: >"$REG"; cuentas EXIGENCIA_APAGADA PERFIL_DE_PRUEBA CUENTAS_LEIDAS
correr
exigir "con la exigencia apagada despliega y avisa" en_log "AVISO: EXIGIR_CUENTA_DE_SERVICIO=false"
exigir "y quedo desplegado" igual "$(cat "$H/ultimo-construido")" "$SHA"
UNO=$SHA
TODAS=("${CASI[@]}" CON_VALOR=ERP_SERVICIO_TOTP_SEMILLA)
printf 'u: "${KYC_ARCHIVOS_USUARIO}"\nc: "${KYC_ARCHIVOS_CLAVE}"\n' >>"$ORIGEN/docker-compose.coolify.yml"
: >"$REG"; cuentas "${TODAS[@]}" CON_VALOR=KYC_ARCHIVOS_USUARIO CUENTAS_LEIDAS
commit servicios/identidad/version identidad-archivos; correr
exigir "tambien exige la cuenta del almacen de archivos" en_log "cuentas de servicio: KYC_ARCHIVOS_CLAVE; no se toco"
sin_tocar "falta la del almacen"
: >"$REG"; cuentas EXIGENCIA_APAGADA PERFIL_DE_PRUEBA CON_VALOR=KYC_ARCHIVOS_USUARIO CUENTAS_LEIDAS; correr
sin_tocar "la del almacen se exige aunque la otra exigencia este apagada"
: >"$REG"; cuentas "${TODAS[@]}" CON_VALOR=KYC_ARCHIVOS_{USUARIO,CLAVE} CUENTAS_LEIDAS; correr
exigir "con la del almacen, despliega" igual "$(cat "$H/ultimo-construido")" "$SHA"
UNO=$SHA

caso "lock de Gradle pasajero: se espera y reintenta sin marcar nada"
docker run -d --name "corre-aportes-$$" aportaya/aportes:test >/dev/null   # "lo que esta corriendo"
EN_MARCHA=$(docker inspect -f '{{.Image}}' "corre-aportes-$$")
echo 2 >"$T/flags/lock"
commit servicios/aportes/version aportes-2; DOS=$SHA
mkdir -p "$ORIGEN/apps/web"; commit apps/web/cambio dos; DOS=$SHA
correr
exigir "espero el lock" en_log "fallo pasajero en .*generar-clientes"
exigir "y desplego" igual "$(cat "$H/ultimo-construido")" "$DOS"
exigir ":test es la nueva" igual "$(version aportes:test)" aportes-2
exigir "la anterior conserva su etiqueta" igual "$(version "aportes:sha-${UNO:0:12}")" aportes-1

caso "falla un front: no se toca el esquema ni se construyen servicios"
touch "$T/flags/front-roto"
commit sql/a.sql "select 2;"
mkdir -p "$ORIGEN/servicios/aportes"; commit servicios/aportes/version aportes-3
commit apps/web/cambio tres; TRES=$SHA
correr
exigir "no desplego" igual "$(cat "$H/ultimo-construido")" "$DOS"
exigir "no aplico el esquema" bash -c "! grep -qE 'construyendo aplicar_esquema|respaldo ' '$REG'"
exigir "no construyo servicios" bash -c "! grep -qE 'construir.sh aportes' '$REG'"
exigir "programado un reintento (error no pasajero: 2 en total)" bash -c "awk '\$2 == 1 && \$3 > 0 {ok=1} END {exit !ok}' '$H/ultimo-fallido.reintento'"
caso "antes de que venza la espera no reintenta"
correr
exigir "no hizo nada" igual "$(wc -c <"$REG")" 0
caso "vencida la espera reintenta, y agotado el tope queda avisado"
adelantar_reloj; correr
exigir "segundo intento" en_log "reintento 2 de ${TRES:0:7}"
exigir "avisa que no insiste mas" en_log "ALERTA ${TRES:0:7} fallo 2 veces"
: >"$REG"; correr
exigir "agotado: ya no reintenta" igual "$(wc -c <"$REG")" 0
mv "$T/flags/front-roto" "$T/flags/front-arreglado"

caso "falla un servicio DESPUES del esquema: queda dicho y :test vuelve a lo desplegado"
touch "$T/flags/servicio-roto"
commit servicios/aportes/version aportes-4
correr
exigir "esquema marcado como adelantado" test -s "$H/esquema-adelantado"
exigir ":test sigue siendo lo que corre" igual "$(version aportes:test)" aportes-2
exigir "no desplego" igual "$(cat "$H/ultimo-construido")" "$DOS"
mv "$T/flags/servicio-roto" "$T/flags/servicio-arreglado"

caso "falla el disparo del despliegue: no se da por desplegado"
touch "$T/flags/disparo-roto"
commit servicios/aportes/version aportes-5
correr
exigir "no se marca como construido" igual "$(cat "$H/ultimo-construido")" "$DOS"
exigir "queda para reintentar como pasajero" bash -c "awk '\$3 > 0 {ok=1} END {exit !ok}' '$H/ultimo-fallido.reintento'"
mv "$T/flags/disparo-roto" "$T/flags/disparo-arreglado"
adelantar_reloj; correr; CINCO=$(g rev-parse HEAD)
exigir "el reintento despliega" igual "$(cat "$H/ultimo-construido")" "$CINCO"
exigir "se limpia la marca de esquema adelantado" igual "$(wc -c <"$H/esquema-adelantado")" 0

caso "Coolify termina en failed: no se anuncia «listo» ni queda desplegado"
printf 'D 6 13 failed uuidapi\nLEIDO\n' >"$T/coolify/cola"
docker cp "$T/coolify/cola" coolify:/cola >/dev/null
commit servicios/aportes/version aportes-fallido
correr
exigir "dice FALLA con el motivo" en_log "FALLA el despliegue de ${SHA:0:7}: Coolify termino mal"
exigir "no dice listo" bash -c "! grep -q 'listo en' '$REG'"
exigir "no queda como desplegado" distinto "$(cat "$H/ultimo-construido")" "$SHA"
docker exec coolify rm /cola

caso "retencion: los 2 ultimos y lo que corre"
commit servicios/aportes/version aportes-6; correr; SEIS=$SHA
exigir "estan los dos ultimos" bash -c "docker image inspect aportaya/aportes:sha-${SEIS:0:12} aportaya/aportes:sha-${CINCO:0:12} >/dev/null"
exigir "uno viejo que nadie usa (aportes-2) ya no esta" bash -c "! docker image inspect aportaya/aportes:sha-${DOS:0:12} >/dev/null 2>&1"
exigir "el viejo que SI esta corriendo (aportes-1) se conserva" igual "$(version "aportes:sha-${UNO:0:12}")" aportes-1
exigir "la imagen que corre conserva una etiqueta" bash -c "[ \$(docker image inspect -f '{{len .RepoTags}}' '$EN_MARCHA') -ge 1 ]"
docker image prune -af --filter label=nada >/dev/null
docker image prune -f >/dev/null
exigir "sobrevive a docker image prune" docker image inspect "aportaya/aportes:sha-${CINCO:0:12}"

caso "vuelta atras con un comando"
echo "disparos antes: $(wc -l <"$T/flags/disparos")"
"$H/bin/volver-a.sh" --listar
"$H/bin/volver-a.sh" "${CINCO:0:7}"
exigir ":test es la anterior" igual "$(version aportes:test)" aportes-5
exigir "disparo un despliegue" en_log "despliegue disparado"
commit servicios/identidad/version identidad-7
: >"$REG"; correr
exigir "el siguiente commit reconstruye todo" en_log "se reconstruye todo"
exigir "y aportes vuelve a la del commit" igual "$(version aportes:test)" aportes-6
exigir "no queda la marca de vuelta atras" igual "$(wc -c <"$H/vuelta-atras")" 0
exigir "un sha que no esta se rechaza" bash -c "! '$H/bin/volver-a.sh' ffffff >/dev/null 2>&1"

echo
caso "el guion del host ignora PAGOS_DE_PRUEBA: despliega igual y lo avisa"
touch "$T/flags/movil-sordo"
mkdir -p "$ORIGEN/apps/movil"; commit apps/movil/cambio sordo; SORDO=$SHA
correr
exigir "desplego" igual "$(cat "$H/ultimo-construido")" "$SORDO"
exigir "el log lo dice" en_log "AVISO: la app web quedo SIN «Simular carga»"

echo "fallos: $FALLOS"
[ "$FALLOS" = 0 ]
