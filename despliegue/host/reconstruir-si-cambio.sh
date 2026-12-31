#!/usr/bin/env bash
# shellcheck source-path=SCRIPTDIR
# Autodespliegue REAL de TEST: si `origin/test` avanzo, reconstruye SOLO las imagenes
# que ese commit toca —de a una— y recien entonces dispara el despliegue en Coolify.
#
# Por que no lo construye Coolify: al hacerlo, compilaba los 15 servicios a la vez
# (reescribe los Dockerfile para inyectar sus ARG, asi que no reusa cache) y con
# `-Xmx3g` por build eso son 45 GB de heap pedidos en una maquina de 23 GB que ademas
# sostiene Atlas. Se midio: 16 JVM, carga 49, rumbo al OOM.
#
# Por que un temporizador y no un puerto escuchando: no hace falta abrir nada nuevo al
# internet. El webhook de GitHub ya llega a Coolify; esto solo mira si la rama avanzo.
#
# Vive en el host en /opt/aportaya/bin/. Se versiona aca porque las tres fallas del
# 2026-09-21 estaban en este archivo y nadie podia verlas en revision. Instalar con:
#   install -m 755 despliegue/host/reconstruir-si-cambio.sh /opt/aportaya/bin/
set -uo pipefail
# Raiz del host. Solo se cambia en las pruebas (despliegue/host/pruebas/probar_reconstruir.sh).
RAIZ_HOST=${APORTAYA_RAIZ:-/opt/aportaya}
BIN=$RAIZ_HOST/bin

# Kong no arranca sin origenes de CORS en NINGUN entorno (despliegue/kong/inyectar.lua, bloque
# CORS): ni con la variable vacia ni con '*'. El 2026-12-05 APORTAYA_CORS_ORIGENES existia VACIA en
# Coolify —con PERFIL_SPRING=local el gateway Spring la ignoraba—, el primer despliegue de Kong
# quedo reiniciandose en bucle y la API de TEST se cayo. Esto la valida ANTES de construir y de
# disparar el despliegue, cuando el gateway que corre todavia no se toco. Misma regla que el Lua:
# lista separada por comas, sin '*' y con al menos un origen no vacio.
validar_cors() {
  local o n=0 partes=()
  # `read -a` y no `for o in $crudos`: un '*' sin comillas se expandiria a los archivos del cwd.
  IFS=, read -r -a partes <<< "$1"
  for o in "${partes[@]+"${partes[@]}"}"; do
    o="${o#"${o%%[![:space:]]*}"}"; o="${o%"${o##*[![:space:]]}"}"
    [ "$o" = "*" ] && { echo "APORTAYA_CORS_ORIGENES contiene '*': Kong no arranca con CORS abierto"; return 1; }
    [ -n "$o" ] && n=$((n + 1))
  done
  [ "$n" -gt 0 ] || { echo "APORTAYA_CORS_ORIGENES vacia o ausente en Coolify: Kong no arranca sin origenes de CORS"; return 1; }
}
# El valor sale de donde lo toma el PROXIMO despliegue: la base de Coolify, no un contenedor en
# marcha (ese tiene el valor del despliegue anterior, y un arreglo cargado en Coolify nunca
# destrabaria). Misma via que el diagnostico de despliegue/TEST.md (tinker, aplicacion 13 =
# aportaya-api). Si no se puede leer, no se despliega: fail-closed.
# Cada llamada a docker de abajo tiene su propio limite: colgada, ningun tope corria y el candado quedaba tomado. Si
# ignora el TERM, a los 10 s va el KILL (137), que cuenta igual que el vencido (124). Vencido es FALLA, sin reintentar.
TOPE_DOCKER=${APORTAYA_TOPE_DOCKER:-60}
con_tope() {
  timeout -k 10 "$TOPE_DOCKER" "$@"
  local rc=$?
  [ "$rc" != 137 ] || rc=124
  return "$rc"
}
leer_cors_de_coolify() {
  local salida
  # Cortada a medias no vale: sin salida completa no se despliega.
  salida=$(con_tope docker exec coolify php artisan tinker --execute='$v=\App\Models\Application::find(13)?->environment_variables()->where("key","APORTAYA_CORS_ORIGENES")->first(); echo $v===null ? "AUSENTE" : "VALOR=".$v->value;' 2>/dev/null) || return
  printf '%s\n' "$salida"
}
# Disparar solo ENCOLA: «listo» recien cuando Coolify termino. El 2026-12-30 el guion dijo «listo» (y el pase, SEGUIR)
# con despliegues que despues fallaron. Se mira la cola de Coolify (la misma que mira vigia.sh): lo encolado despues del
# disparo y lo que siga en curso. `failed`, cancelado, vencido el tope, nada encolado o cola ilegible: FALLA.
TOPE_DESPLIEGUE=${APORTAYA_TOPE_DESPLIEGUE:-1800}
SONDEO_DESPLIEGUE=${APORTAYA_SONDEO_DESPLIEGUE:-15}
COOLIFY_APP=${COOLIFY_APP:-13}
# shellcheck disable=SC2016  # es PHP: los `$` no son de bash
APPS_DE_APORTAYA='\App\Models\Application::where("name","like","aportaya%")->pluck("id")->push('"$COOLIFY_APP"')->map(fn($i)=>(string)$i)'
ultimo_despliegue() { # ID del ultimo de la cola (0 si no hay ninguno); vacio si no se pudo leer
  con_tope docker exec coolify php artisan tinker --execute='echo "ULTIMO=".(int)\App\Models\ApplicationDeploymentQueue::max("id")."\n";' 2>/dev/null |
    sed -n 's/^ULTIMO=\([0-9][0-9]*\)$/\1/p'
}
# shellcheck disable=SC2016  # es PHP: los `$` no son de bash
despliegues_desde() { # id -> «D <id> <app> <estado> <uuid de la app>» por cada uno y una linea LEIDO al final
  con_tope docker exec coolify php artisan tinker --execute='foreach(\App\Models\ApplicationDeploymentQueue::whereIn("application_id",'"$APPS_DE_APORTAYA"')->where(fn($q)=>$q->where("id",">",'"$1"')->orWhereIn("status",["queued","in_progress"]))->orderBy("id")->get() as $d) echo "D ".$d->id." ".$d->application_id." ".$d->status." ".(\App\Models\Application::find($d->application_id)?->uuid ?: "-")."\n"; echo "LEIDO\n";' 2>/dev/null
}
# Una linea «nombre estado salud codigo politica» por contenedor de la aplicacion. La etiqueta es la que pone Coolify
# 4.7.13 (comprobado en el servidor el 2026-12-30): el uuid de la aplicacion, no su id.
contenedores_de() { # uuid_de_aplicacion
  local ids
  ids=$(con_tope docker ps -aq --filter "label=coolify.applicationUuid=$1" 2>/dev/null) || return
  [ -n "$ids" ] || return 0
  # shellcheck disable=SC2086  # un id por palabra
  con_tope docker inspect -f '{{.Name}} {{.State.Status}} {{if .State.Health}}{{.State.Health.Status}}{{else}}ninguna{{end}} {{.State.ExitCode}} {{.HostConfig.RestartPolicy.Name}}' $ids 2>/dev/null
}
# Sano: corriendo (y healthy si tiene healthcheck), o un trabajo de una vez (restart "no") que termino en 0.
# Deja en ENFERMOS lo que falta; sale 2 si un trabajo termino mal (no se arregla esperando), 124 si docker no contesto.
revisar_salud() { # uuids de aplicacion
  local app filas rc
  ENFERMOS=""
  for app in "$@"; do
    filas=$(contenedores_de "$app")
    rc=$?
    [ "$rc" != 124 ] || return 124
    if [ "$rc" != 0 ] || [ -z "$filas" ]; then
      ENFERMOS="${ENFERMOS}app $app: sin contenedores con su etiqueta coolify.applicationUuid;"
      continue
    fi
    ENFERMOS+=$(awk '!($2=="running" && ($3=="healthy" || $3=="ninguna")) && !($2=="exited" && $4==0 && $5=="no") {printf "%s: %s %s %s;", substr($1,2), $2, $3, $4}' <<<"$filas")
    if awk '$2=="exited" && $4!=0 && $5=="no" {m=1} END {exit !m}' <<<"$filas"; then return 2; fi
  done
  [ -z "$ENFERMOS" ]
}
# Sale 0 si todo lo encolado termino en `finished` y sus contenedores quedan sanos; si no, dice por que y sale 1.
esperar_despliegues() { # ultimo_id_previo
  local desde=$1 limite salida="" leido=0 pendientes="" malos="" n=0 rc
  ENFERMOS=""
  limite=$(($(date +%s) + TOPE_DESPLIEGUE))
  while :; do
    salida=$(despliegues_desde "$desde")
    [ $? != 124 ] || { echo "Coolify no contesto en ${TOPE_DOCKER} s"; return 1; }
    if grep -qx LEIDO <<<"$salida"; then
      leido=1
      n=$(grep -c '^D ' <<<"$salida")
      malos=$(awk '$1=="D" && $4!="finished" && $4!="queued" && $4!="in_progress" {print "app " $3 ": " $4}' <<<"$salida" | paste -sd';' -)
      pendientes=$(awk '$1=="D" && ($4=="queued" || $4=="in_progress") {print "app " $3 ": " $4}' <<<"$salida" | paste -sd';' -)
      [ -z "$malos" ] || { echo "Coolify termino mal ($malos)"; return 1; }
      if [ "$n" -gt 0 ] && [ -z "$pendientes" ]; then
        # shellcheck disable=SC2046  # uuids sin espacios
        revisar_salud $(awk '$1=="D" {print $5}' <<<"$salida" | sort -u)
        rc=$?
        case $rc in
          0) return 0 ;;
          2) echo "contenedores mal despues del despliegue (${ENFERMOS%;})"; return 1 ;;
          124) echo "docker no contesto en ${TOPE_DOCKER} s"; return 1 ;;
        esac
      fi
    else
      leido=0
    fi
    [ "$(date +%s)" -lt "$limite" ] || break
    sleep "$SONDEO_DESPLIEGUE"
  done
  if [ "$leido" = 0 ]; then
    echo "no se pudo leer la cola de Coolify en ${TOPE_DESPLIEGUE} s"
  elif [ "$n" -eq 0 ]; then
    echo "Coolify no encolo ningun despliegue"
  elif [ -n "$pendientes" ]; then
    echo "vencio el tope de ${TOPE_DESPLIEGUE} s ($pendientes)"
  else
    echo "vencio el tope de ${TOPE_DESPLIEGUE} s con contenedores sin sanar (${ENFERMOS%;})"
  fi
  return 1
}
# Corrida suelta de la espera, para las pruebas: `reconstruir-si-cambio.sh --esperar-despliegues <id>`.
if [ "${1:-}" = "--esperar-despliegues" ]; then
  [[ ${2:-} =~ ^[0-9]+$ ]] || { echo "uso: --esperar-despliegues <id del ultimo despliegue previo>"; exit 2; }
  esperar_despliegues "$2" || exit 1
  echo "despliegues terminados"
  exit 0
fi

# Corrida suelta del chequeo, sin lock ni git: `reconstruir-si-cambio.sh --verificar-cors '<valor>'`.
if [ "${1:-}" = "--verificar-cors" ]; then
  validar_cors "${2:-}" || exit 2
  echo "APORTAYA_CORS_ORIGENES valida"
  exit 0
fi

# Sin su cuenta de servicio, un servicio no arranca (EXIGIR_CUENTA_DE_SERVICIO) y frena a los que lo esperan: se comprueba
# ANTES de construir, de tocar la base y de bajar nada. La lista sale del compose del commit que se va a desplegar, para que
# un servicio nuevo no se quede afuera. De Coolify salen NOMBRES de variables con valor, nunca un valor.
leer_cuentas_de_coolify() { # sin su linea final (CUENTAS_LEIDAS), vencida o no, no se despliega
  con_tope docker exec coolify php artisan tinker --execute='foreach(\App\Models\Application::find(13)->environment_variables()->get() as $v){ $x=trim((string)$v->value); if($x!=="" && (str_contains($v->key,"_SERVICIO_") || str_contains($v->key,"_ARCHIVOS_"))) echo "CON_VALOR=".$v->key."\n"; if($v->key==="EXIGIR_CUENTA_DE_SERVICIO" && strtolower($x)==="false") echo "EXIGENCIA_APAGADA\n"; if($v->key==="PERFIL_SPRING" && in_array($x,["local","test"],true)) echo "PERFIL_DE_PRUEBA\n"; } echo "CUENTAS_LEIDAS\n";' 2>/dev/null
}
# Dice que falta y sale 1; callado y 0 si se puede desplegar. Si no se puede leer Coolify, no se despliega.
revisar_cuentas() { # compose
  local pedidas leidas faltan
  grep -q 'EXIGIR_CUENTA_DE_SERVICIO' "$1" 2>/dev/null || return 0
  pedidas=$(grep -oE '\$\{[A-Z_]+_(SERVICIO_(TELEFONO|CLAVE|TOTP_SEMILLA)|ARCHIVOS_(USUARIO|CLAVE))' "$1" | cut -c3- | sort -u)
  leidas=$(leer_cuentas_de_coolify)
  grep -qx 'CUENTAS_LEIDAS' <<< "$leidas" || { echo "no se pudieron leer de Coolify las cuentas de servicio"; return 1; }
  # Con otro perfil los servicios ignoran esa variable (CuentaDeServicioObligatoriaEnProduccion): saltear el control seria caer.
  if grep -qx 'EXIGENCIA_APAGADA' <<< "$leidas" && grep -qx 'PERFIL_DE_PRUEBA' <<< "$leidas"; then
    marca "AVISO: EXIGIR_CUENTA_DE_SERVICIO=false; se despliega sin comprobar las cuentas de servicio"
    pedidas=$(grep '_ARCHIVOS_' <<< "$pedidas" || true)
  fi
  faltan=$(comm -23 <(echo "$pedidas") <(sed -n 's/^CON_VALOR=//p' <<< "$leidas" | sort -u) | paste -sd' ')
  [ -z "$faltan" ] || { echo "faltan en Coolify variables de cuentas de servicio: $faltan"; return 1; }
}

# Una construccion a la vez. Hoy lo garantiza systemd —no arranca una segunda instancia
# del servicio mientras la primera corre—, pero este script tambien se corre a mano para
# forzar un despliegue, y dos construcciones simultaneas sobre el mismo arbol de trabajo
# se pisan: la segunda hace `git checkout` de otro commit debajo de la primera. El flock
# es no bloqueante a proposito: si ya hay una corriendo, esta se va y el temporizador la
# vuelve a llamar en dos minutos.
exec 9>"$RAIZ_HOST/reconstruir.lock"
if ! flock -n 9; then
  echo "[$(date +%FT%T)] ya hay una reconstruccion en curso; salgo" >> "$RAIZ_HOST/logs/autodespliegue.log"
  exit 0
fi

cd "$RAIZ_HOST/repo" || exit 1
REG=$RAIZ_HOST/logs/autodespliegue.log
marca() { echo "[$(date +%FT%T)] $*" >> "$REG"; }
# Avisa, NO instala: este guion corre como root en el host, y `test` no exige revision.
# Instalarse solo desde la rama le daria una consola root a cualquiera que empuje a
# `test` (revision de seguridad, 2026-10-28). La instalacion sigue siendo a mano; lo que
# ya no puede pasar es que la copia del host quede distinta sin que el log lo diga.
actualizar_guion() {
  local g nuevo actual
  for g in reconstruir-si-cambio.sh imagenes.sh volver-a.sh vigia.sh kafka_estado.py registrar-operacion.sh; do
    nuevo=$RAIZ_HOST/repo/despliegue/host/$g
    actual=$BIN/$g
    if [ -f "$nuevo" ] && [ -f "$actual" ] && ! cmp -s "$nuevo" "$actual"; then
      marca "AVISO: el guion del host difiere del de test ($g); instalar a mano (despliegue/host/README.md)"
    fi
  done
}

# Retencion por sha. Sin la biblioteca instalada se despliega igual, sin retencion, y el log lo dice.
if [ -r "$BIN/imagenes.sh" ]; then
  # shellcheck source=imagenes.sh
  . "$BIN/imagenes.sh"
else
  marca "AVISO: falta $BIN/imagenes.sh; no habra etiquetas por sha ni vuelta atras"
  etiquetar_sha() { :; }
  etiquetar_corriendo() { :; }
  restaurar_test() { :; }
  registrar_desplegado() { :; }
  retener() { :; }
fi

REPO_URL=${APORTAYA_REPO_URL:-https://github.com/PabloArauzCaballero/PasanakuBackend.git}
REMOTO=$(git ls-remote "$REPO_URL" refs/heads/test | cut -f1)
[ -n "$REMOTO" ] || { marca "no se pudo leer la rama test"; exit 0; }
ANTERIOR=$(cat "$RAIZ_HOST/ultimo-construido" 2>/dev/null || echo "")
[ "$REMOTO" = "$ANTERIOR" ] && exit 0
# Un sha que fallo no pasa a ser el ANTERIOR: el 30/10 c3fd625 fallo en `grupos`, se marco como
# construido, test avanzo a d77dd21 (que no toca `grupos`) y se desplego la imagen VIEJA con «listo».
# Tampoco queda marcado para siempre (5b391ff: un lock de Gradle, 13 dias sin desplegar): se reintenta
# con tope y espera creciente. `ultimo-fallido.reintento` = «sha7 intentos proximo_epoch»; proximo 0 =
# agotado. Sin ese archivo (marca de una version anterior del guion) se reintenta una vez ya.
FALLIDO=$(cut -d: -f1 "$RAIZ_HOST/ultimo-fallido" 2>/dev/null || echo "")
INTENTOS=0
if [ -n "$FALLIDO" ] && [ "${REMOTO:0:7}" = "$FALLIDO" ]; then
  R_SHA="" R_N=1 R_PROXIMO=1
  [ -r "$RAIZ_HOST/ultimo-fallido.reintento" ] && read -r R_SHA R_N R_PROXIMO < "$RAIZ_HOST/ultimo-fallido.reintento"
  [ -z "$R_SHA" ] || [ "$R_SHA" = "$FALLIDO" ] || { R_N=1; R_PROXIMO=1; }
  { [ "$R_PROXIMO" != 0 ] && [ "$(date +%s)" -ge "$R_PROXIMO" ]; } || exit 0
  INTENTOS=$R_N
  marca "reintento $((INTENTOS + 1)) de ${REMOTO:0:7}"
fi

marca "test avanzo: ${ANTERIOR:0:7} -> ${REMOTO:0:7}"
# Antes de construir nada y sin marcar el sha como fallido: lo que falta es una variable de
# Coolify, no un commit. Cuando se carga, la corrida siguiente (dos minutos) despliega sola.
CORS_LEIDO=$(leer_cors_de_coolify)
case "$CORS_LEIDO" in
  VALOR=*) CORS_ERROR=$(validar_cors "${CORS_LEIDO#VALOR=}") ;;
  AUSENTE) CORS_ERROR=$(validar_cors "") ;;
  *) CORS_ERROR="no se pudo leer APORTAYA_CORS_ORIGENES de Coolify (docker exec coolify ... tinker)" ;;
esac
if [ -n "$CORS_ERROR" ]; then
  marca "SIN DESPLEGAR ${REMOTO:0:7} — $CORS_ERROR; el gateway en marcha no se toca (despliegue/TEST.md)"
  exit 1
fi
# Lo que corre ahora queda con etiqueta propia ANTES de que una construccion le quite `:test`.
EN_MARCHA=$ANTERIOR
VUELTA_ATRAS=""
if [ -s "$RAIZ_HOST/vuelta-atras" ]; then
  read -r VUELTA_ATRAS _ < "$RAIZ_HOST/vuelta-atras"
  EN_MARCHA=$VUELTA_ATRAS
fi
etiquetar_corriendo "$EN_MARCHA"
# El primer despliegue con este guion: lo que ya corria entra al historial, para poder volver a el.
[ -s "$RAIZ_HOST/desplegados" ] || [ -z "$EN_MARCHA" ] || registrar_desplegado "$EN_MARCHA"
git fetch -q --depth 50 origin test || { marca "fetch fallo"; exit 1; }
# El diff entre dos commits solo necesita los dos arboles, no la historia entre ellos. Con
# `--depth 50` el commit anterior puede quedar afuera si el salto es grande: el diff falla y
# CAMBIOS vale TODO. Se trae el anterior por su sha para no caer ahi sin necesidad.
if [ -n "$ANTERIOR" ] && ! git cat-file -e "${ANTERIOR}^{commit}" 2>/dev/null; then
  git fetch -q --depth 1 origin "$ANTERIOR" 2>/dev/null || marca "no se pudo traer ${ANTERIOR:0:7}; se reconstruye todo"
fi
CAMBIOS=$(git diff --name-only "${ANTERIOR:-HEAD}" "$REMOTO" 2>/dev/null || echo TODO)
[ -n "$CAMBIOS" ] || CAMBIOS=TODO
# Despues de una vuelta atras las imagenes no son las de ANTERIOR: construir solo lo que cambio
# mezclaria versiones.
[ -n "$VUELTA_ATRAS" ] && { marca "hubo una vuelta atras a ${VUELTA_ATRAS:0:7}: se reconstruye todo"; CAMBIOS=TODO; }
# `-f`: la generacion de clientes reescribe archivos versionados de `clientes/dart`, y con
# ellos modificados el checkout fallaba en silencio (sin `set -e`): se desplegaba el HEAD
# viejo y el log decia «listo en <sha nuevo>». Del 29 al 30/10 TEST quedo asi en 9f642eb.
# Este clon no es lugar de trabajo; lo que pisa `-f` se regenera en esta misma corrida.
if ! git checkout -q -f "$REMOTO" || [ "$(git rev-parse HEAD)" != "$REMOTO" ]; then
  marca "FALLA el checkout de ${REMOTO:0:7}; el arbol sigue en $(git rev-parse --short HEAD)"
  exit 1
fi
# Como CORS: falta una variable, no un commit. No se marca fallido y la corrida siguiente despliega sola al cargarla.
if ! CUENTAS_ERROR=$(revisar_cuentas docker-compose.coolify.yml); then
  marca "SIN DESPLEGAR ${REMOTO:0:7} — $CUENTAS_ERROR; no se toco nada de lo que corre (despliegue/TEST.md)"
  exit 1
fi
# L6 (2026-12-12): registro del despliegue y del respaldo en auditoria (/plataforma). Registrar es evidencia, no un
# paso del despliegue: registrar-operacion.sh nunca falla, y sin configurar no envia nada (despliegue/host/README.md).
INICIO=$(date -u +%FT%TZ)
REGISTRAR=$BIN/registrar-operacion.sh
[ -x "$REGISTRAR" ] || REGISTRAR=$RAIZ_HOST/repo/despliegue/host/registrar-operacion.sh
AUTOR=$(git log -1 --format=%an "$REMOTO" 2>/dev/null | tr -cd '[:alnum:] ._-' | cut -c1-80)
registrar_despliegues() {
  local resultado="$1" servicios="$2" fin s
  fin=$(date -u +%FT%TZ)
  for s in ${servicios:-plataforma}; do
    "$REGISTRAR" despliegues "$(printf '{"claveEvento":"despliegue:%s:%s:%s","emitidoEn":"%s","servicio":"%s","sha":"%s","entorno":"test","iniciadoEn":"%s","terminadoEn":"%s","resultado":"%s","desplegadoPor":"%s","origen":"AUTODESPLIEGUE"}' \
      "${REMOTO:0:12}" "$s" "$INICIO" "$fin" "$s" "$REMOTO" "$INICIO" "$fin" "$resultado" "autodespliegue (${AUTOR:-sin autor})")" 2>> "$REG"
  done
}
# pg_dump (formato custom) ANTES de tocar el esquema, con el entorno del job de esquema (mismo origen de credenciales
# que aplicar_esquema). Un respaldo que falla se registra FALLIDO y NO frena el despliegue: hoy no habia respaldo
# automatico y frenarlo es una decision pendiente (docs/trabajo/2026-12-12-l6-despliegues-respaldos-incidentes/).
respaldar() {
  local job env archivo tamano sha resultado=EXITOSO ahora
  mkdir -p "$RAIZ_HOST/respaldos"
  archivo="$RAIZ_HOST/respaldos/aportaya-${REMOTO:0:7}-$(date -u +%Y%m%dT%H%M%SZ).dump"
  job=$(docker ps -a --format '{{.Names}}' | grep '^esquema-' | head -n1)
  env=$(mktemp); chmod 600 "$env"
  if [ -n "$job" ]; then
    docker inspect "$job" --format '{{range .Config.Env}}{{println .}}{{end}}' \
      | grep -E '^(PGHOST|PGUSER|PGPASSWORD|PGDATABASE|PGPORT)=' > "$env"
    docker run --rm --network aportaya-interna --env-file "$env" -v "$RAIZ_HOST/respaldos:/respaldos" \
      postgres:16 sh -c "pg_dump -Fc -f /respaldos/$(basename "$archivo")" || resultado=FALLIDO
  else
    marca "respaldo: no hay job de esquema del que tomar el entorno"; resultado=FALLIDO
  fi
  rm -f "$env"
  if [ -s "$archivo" ]; then
    chmod 600 "$archivo"
    tamano=$(stat -c %s "$archivo"); sha=$(sha256sum "$archivo" | cut -d' ' -f1)
  else
    resultado=FALLIDO; tamano=0; sha=$(printf '' | sha256sum | cut -d' ' -f1)
  fi
  marca "respaldo $resultado: $(basename "$archivo") (${tamano} bytes)"
  ahora=$(date -u +%FT%TZ)
  "$REGISTRAR" respaldos "$(printf '{"claveEvento":"respaldo:%s","emitidoEn":"%s","tipo":"RESPALDO","origen":"despliegue-test","archivo":"%s","tamanoBytes":%s,"sha256":"%s","resultado":"%s","ocurridoEn":"%s","registradoPor":"autodespliegue"}' \
    "$(basename "$archivo")" "$ahora" "$(basename "$archivo")" "$tamano" "$sha" "$resultado" "$ahora")" 2>> "$REG"
  return 0
}

# TODO tiene que alcanzar a todo, no solo a los servicios: cada condicion de abajo lo mira.
# `<<<` y no `echo | grep -q`: con `pipefail`, `grep -q` sale en la primera coincidencia, `echo`
# recibe SIGPIPE y la tuberia FALLA. Con una lista larga (69fa42b, PR #684: 1735 archivos) daba
# «no» con la coincidencia en la linea 333, y Kong, los clientes, los fronts y el movil no se
# reconstruyeron (docs/trabajo/2026-12-06-autodespliegue-pipefail/).
TODO_O() { [ "$CAMBIOS" = "TODO" ] || grep -qE "$1" <<< "$CAMBIOS"; }
# Una imagen que no esta en el host se reconstruye aunque el commit no la toque: el compose
# las pide con `pull_policy: never`, y una faltante deja ese servicio caido despues del
# despliegue. El 2026-10-29 la limpieza de Coolify borro backoffice y web entre el build y el
# despliegue; nada las reponia y el despliegue fallo con «No such image».
falta() { ! docker image inspect "$1" >/dev/null 2>&1; }
lista_servicios() { local d; for d in servicios/*/; do basename "$d"; done; }

# Una falla de construccion NO puede pasar inadvertida: antes se marcaba y el script
# seguia igual hasta `desplegando`, asi que el log decia «listo en <sha>» mientras
# Coolify levantaba las imagenes viejas. El 2026-09-21 los tres fronts fallaron y las
# cuatro superficies contestaron 200 con codigo de dias atras.
FALLAS=0
FALLIDAS=""
NO_PASAJERAS=0
# Fallos que se arreglan solos: el lock de la cache de Gradle (otra construccion o un daemon colgado)
# y la red. Se esperan y reintentan aca mismo; un error de compilacion no.
PASAJERO='Timeout waiting to lock|Could not (GET|HEAD)|Connection (reset|timed out)|Read timed out|TLS handshake timeout|toomanyrequests|429 Too Many Requests|Temporary failure in name resolution|i/o timeout'
# Solo para el esquema: el cambio de la base puede chocar con un servicio viejo que todavia consulta. PostgreSQL deshace la
# transaccion entera, asi que la base queda como estaba y se puede repetir.
CHOQUE_DEL_ESQUEMA='ERROR: +deadlock detected'
TOPE_CONSTRUCCION=${APORTAYA_TOPE_CONSTRUCCION:-3}
ESPERA_CONSTRUCCION=${APORTAYA_ESPERA_CONSTRUCCION:-60}
construir() {
  local que="$*" n desde pasajero=$PASAJERO
  [ "$1" != aplicar_esquema ] || pasajero="$PASAJERO|$CHOQUE_DEL_ESQUEMA"
  for ((n = 1; n <= TOPE_CONSTRUCCION; n++)); do
    marca "construyendo $que"
    desde=$(($(stat -c %s "$REG") + 1))
    "$@" >> "$REG" 2>&1 && return 0
    # `< <(...)` y no tuberia: con `pipefail`, `grep -q` rompe la tuberia y da «no» con coincidencia.
    if ! grep -qE "$pasajero" < <(tail -c "+$desde" "$REG"); then
      NO_PASAJERAS=$((NO_PASAJERAS + 1))
      break
    fi
    [ "$n" -lt "$TOPE_CONSTRUCCION" ] || break
    marca "fallo pasajero en $que: espero $((ESPERA_CONSTRUCCION * n))s y reintento"
    sleep $((ESPERA_CONSTRUCCION * n))
  done
  marca "FALLA construyendo $que"
  FALLAS=$((FALLAS + 1))
  FALLIDAS="$FALLIDAS $que"
  return 1
}

# El esquema se aplica ANTES de compilar los servicios: la construccion genera las clases de
# jOOQ introspeccionando la base VIVA (construir.sh), asi que una columna nueva tiene que estar
# ya en la base. El 30/10 `acuerdo.entrante_participante_id` llegaba recien con el despliegue,
# `grupos` no compilaba sin ella y el despliegue nunca llegaba: huevo y gallina. Es el mismo
# aplicar-esquema.sh del job de Coolify (solo expande; ver despliegue/TEST.md), con el entorno
# de ese job: las credenciales no viven en este guion y el archivo temporal es 600.
aplicar_esquema() {
  local job env r
  job=$(docker ps -a --format '{{.Names}}' | grep '^esquema-' | head -n1)
  [ -n "$job" ] || { echo "no hay un job de esquema del que tomar el entorno"; return 1; }
  env=$(mktemp); chmod 600 "$env"
  docker inspect "$job" --format '{{range .Config.Env}}{{println .}}{{end}}' \
    | grep -E '^(PGHOST|PGUSER|PGPASSWORD|PGDATABASE|PGPORT|ROLES_CLAVE)=' > "$env"
  docker run --rm --network aportaya-interna --env-file "$env" aportaya/esquema:test; r=$?
  rm -f "$env"
  return $r
}

# El esquema viaja con el despliegue, pero su imagen lleva sql/ adentro.
#
# La segunda condicion no es defensiva de mas: los quince servicios la piden con
# `pull_policy: never` y `condition: service_completed_successfully`, asi que si el tag
# no esta en el host Coolify para los contenedores viejos, falla al crear los nuevos
# («No such image») y el backend queda en CERO. Reconstruirla solo cuando el commit toca
# sql/ hacia que no se recuperara sola nunca. Medido dos veces: 2026-09-17 y 2026-09-21.
ESQUEMA_LISTO=1
# Lleva adentro tambien las alarmas y los archivos de Grafana (despliegue/Dockerfile.esquema).
if TODO_O '^(sql/|despliegue/aplicar-esquema.sh|despliegue/Dockerfile.esquema|despliegue/alertas/|despliegue/observabilidad/grafana/)' \
    || falta aportaya/esquema:test; then
  construir docker build -f despliegue/Dockerfile.esquema --label coolify.managed=true -t aportaya/esquema:test . \
    || ESQUEMA_LISTO=0
fi

# El gateway es Kong (ADR-060), sin modulo Gradle: su imagen es la config GENERADA de despliegue/kong/
# sobre kong:3.9.1. Se rehace cuando cambia esa carpeta o cuando falta en el host.
if TODO_O '^despliegue/kong/' || falta aportaya/kong:test; then
  construir docker build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml --label coolify.managed=true \
    -t aportaya/kong:test despliegue/kong
fi
# Todo workspace nuevo del monorepo se agrega ACA y en los dos Dockerfile: si falta en
# el Dockerfile, `yarn install --immutable` se cae en getWorkspaceByDescriptor; si falta
# aca, un commit que toque solo ese paquete no reconstruye ningun front.
FRONT_ANGULAR='^(packages/ui/|packages/tokens/|packages/tutoriales/|packages/simulado/|packages/dominio-cliente/|clientes/angular/)'
# Los dos Dockerfile copian `clientes/angular`, que no se versiona (ADR-016): sin
# regenerarlo, un cambio de contrato construye el front contra el cliente de la corrida
# anterior. Se regenera una vez, antes de cualquiera de los dos.
CONTRATO='^servicios/[^/]+/src/main/resources/openapi/'
FALTA_BACKOFFICE=0; falta aportaya/backoffice:test && FALTA_BACKOFFICE=1
FALTA_WEB=0; falta aportaya/web:test && FALTA_WEB=1
FALTA_PORTAL=0; falta aportaya/portal-socios:test && FALTA_PORTAL=1
# El portal suma el paquete del chat, que ningun otro front usa.
PORTAL="^apps/portal-socios/|^packages/chat-socios/|$FRONT_ANGULAR|$CONTRATO"
if TODO_O "^apps/backoffice/|^apps/web/|$PORTAL" || [ $FALTA_BACKOFFICE = 1 ] || [ $FALTA_WEB = 1 ] || [ $FALTA_PORTAL = 1 ]; then
  construir "$BIN/generar-clientes.sh"
fi
{ TODO_O "^apps/backoffice/|$FRONT_ANGULAR|$CONTRATO" || [ $FALTA_BACKOFFICE = 1 ]; } && \
  construir docker build -f apps/backoffice/docker/Dockerfile.backoffice --build-arg CONF_NGINX=apps/backoffice/docker/nginx.desplegado.conf --label "aportaya.commit=$REMOTO" --label coolify.managed=true -t aportaya/backoffice:test .
{ TODO_O "^apps/web/|$FRONT_ANGULAR|$CONTRATO" || [ $FALTA_WEB = 1 ]; } && \
  construir docker build -f apps/web/docker/Dockerfile.web --label "aportaya.commit=$REMOTO" --label coolify.managed=true -t aportaya/web:test .
{ TODO_O "$PORTAL" || [ $FALTA_PORTAL = 1 ]; } && \
  construir docker build -f apps/portal-socios/docker/Dockerfile.portal-socios --build-arg CONF_NGINX=apps/portal-socios/docker/nginx.desplegado.conf --label "aportaya.commit=$REMOTO" --label coolify.managed=true -t aportaya/portal-socios:test .

# TEST tiene que ofrecer «Simular carga». Este guion solo mira la rama `test`, asi que la bandera no puede
# llegar a produccion desde aca; ademas la app no arranca con ella contra un host de produccion
# (`validarGateway`). `construir-movil-web.sh` no esta en el repositorio: si no se la pasa
# al Dockerfile, la imagen sale sin el boton y nadie se entera. Se mira la imagen y se
# avisa; no frena el despliegue, porque la app funciona igual.
avisar_sin_pagos_de_prueba() {
  docker run --rm --network none --entrypoint sh aportaya/movil-web:test \
    -c 'grep -q "Simular carga" /usr/share/nginx/html/main.dart*.js' >/dev/null 2>&1 \
    || marca "AVISO: la app web quedo SIN «Simular carga»; construir-movil-web.sh tiene que pasarle PAGOS_DE_PRUEBA al Dockerfile (despliegue/TEST.md)"
}
# El movil va por su guion, NO por `docker build` pelado: el Dockerfile trae los clientes
# con `COPY clientes/dart clientes/dart` desde el clon, y esa carpeta no esta versionada
# —la genera Gradle sin cache, que es lo que hace construir-movil-web.sh antes de
# construir—. Con el docker build pelado el temporizador metia siempre los clientes de la
# ultima corrida a mano: del 17 al 21 de septiembre la app movil fallaba con
# `Type 'ContratoVigente' not found` y se desplegaba la imagen vieja sin avisar.
# Tambien lo dispara un cambio de contrato, que es lo que deja viejo al cliente generado.
{ TODO_O '^(apps/movil/|packages/diseno_flutter/|packages/tokens/|servicios/[^/]+/src/main/resources/openapi/)' \
    || falta aportaya/movil-web:test; } && \
  construir env PAGOS_DE_PRUEBA=true "$BIN/construir-movil-web.sh" && avisar_sin_pagos_de_prueba

# Lo troncal (plataforma, esquema, gradle) obliga a rehacer los quince servicios.
TRONCAL='^(plataforma/(comun-|$)|buildSrc/|gradle|settings.gradle|build.gradle|despliegue/Dockerfile$)'
if [ "$CAMBIOS" = "TODO" ] || grep -qE "$TRONCAL" <<< "$CAMBIOS"; then
  SERVICIOS=$(lista_servicios)
else
  SERVICIOS=$(echo "$CAMBIOS" | grep -oE '^servicios/[^/]+' | cut -d/ -f2 | sort -u)
fi
for s in $(lista_servicios); do
  falta "aportaya/$s:test" && SERVICIOS="${SERVICIOS:-} $s"
done
SERVICIOS=$(tr -s ' ' '\n' <<< "${SERVICIOS:-}" | grep . | sort -u)

# El esquema se toca RECIEN cuando todo lo que no depende de el ya construyo (esquema, kong, clientes,
# fronts y movil): el 5b391ff fallo en los clientes con el esquema ya aplicado. Los servicios van
# despues porque jOOQ introspecciona la base viva. Si aun asi uno falla, queda `esquema-adelantado`
# (el vigia lo avisa a los 30 min) y el reintento; el esquema solo expande, asi que el codigo viejo
# sigue funcionando. APORTAYA_ESQUEMA_PRIMERO=1 vuelve al orden anterior (si generar-clientes.sh del
# host llegara a necesitar el esquema nuevo).
if [ "$FALLAS" -eq 0 ] && [ "$ESQUEMA_LISTO" = 1 ]; then
  # El respaldo va antes de cualquier cambio de esquema (regla 97.3.6).
  respaldar
  if TODO_O '^(sql/|despliegue/aplicar-esquema.sh)'; then
    construir aplicar_esquema && echo "${REMOTO:0:7} $(date +%s)" > "$RAIZ_HOST/esquema-adelantado"
  fi
fi
if [ "$FALLAS" -eq 0 ]; then
  for s in ${SERVICIOS:-}; do construir "$BIN/construir.sh" "$s" servicios; done
else
  marca "no se aplica el esquema ni se construyen servicios: ya hay $FALLAS falla(s)"
fi

# No se despliega un sha cuyas imagenes no construyeron todas: desplegar igual es lo que
# hacia que el log dijera «listo» sobre imagenes viejas.
# Una construccion «exitosa» no prueba que la imagen sea la de este commit: el
# 2026-10-27 el log dijo «listo en 608cdf1» con aportaya/backoffice:test de dos dias
# antes. Cada front construido aca lleva la etiqueta aportaya.commit; si se pidio
# reconstruirlo y la etiqueta no es este sha, cuenta como falla y no se despliega.
verificar_imagen() {
  local imagen="$1" etiqueta
  etiqueta=$(docker image inspect -f '{{index .Config.Labels "aportaya.commit"}}' "$imagen" 2>/dev/null || echo "")
  if [ "$etiqueta" != "$REMOTO" ]; then
    marca "FALLA $imagen quedo en '${etiqueta:0:7}', no en ${REMOTO:0:7}"
    FALLAS=$((FALLAS + 1))
    FALLIDAS="$FALLIDAS $imagen"
  fi
}
{ TODO_O "^apps/backoffice/|$FRONT_ANGULAR|$CONTRATO" || [ $FALTA_BACKOFFICE = 1 ]; } && verificar_imagen aportaya/backoffice:test
{ TODO_O "^apps/web/|$FRONT_ANGULAR|$CONTRATO" || [ $FALTA_WEB = 1 ]; } && verificar_imagen aportaya/web:test
{ TODO_O "$PORTAL" || [ $FALTA_PORTAL = 1 ]; } && verificar_imagen aportaya/portal-socios:test
# Y antes de desplegar, que esten TODAS: una que falta tira su servicio aunque el resto este bien.
for imagen in aportaya/kong:test aportaya/esquema:test aportaya/backoffice:test aportaya/web:test \
              aportaya/portal-socios:test \
              aportaya/movil-web:test $(lista_servicios | sed 's|.*|aportaya/&:test|'); do
  if falta "$imagen"; then
    marca "FALLA $imagen no esta en el host"
    FALLAS=$((FALLAS + 1))
    FALLIDAS="$FALLIDAS $imagen"
  fi
done

# Marca el sha como fallido y programa el reintento: 3 intentos en total si el fallo fue pasajero
# (10 y 20 min), 2 si no lo parecio (30 min). El aviso: registrar_despliegues y el vigia.
marcar_fallido() { # pasajero(0|1)
  local n=$((INTENTOS + 1)) tope=2 proximo=0
  [ "$1" = 1 ] && tope=3
  if [ "$n" -lt "$tope" ]; then
    if [ "$1" = 1 ]; then proximo=$(($(date +%s) + 600 * n)); else proximo=$(($(date +%s) + 1800)); fi
  fi
  echo "${REMOTO:0:7}:$FALLIDAS" > "$RAIZ_HOST/ultimo-fallido"
  echo "${REMOTO:0:7} $n $proximo" > "$RAIZ_HOST/ultimo-fallido.reintento"
  if [ "$proximo" = 0 ]; then
    marca "ALERTA ${REMOTO:0:7} fallo $n veces y no se reintenta mas: corregir y empujar un commit nuevo"
  else
    marca "el sha ${REMOTO:0:7} se reintenta despues de $(date -d "@$proximo" +%T) (intento $n de $tope)"
  fi
  registrar_despliegues FALLIDO "${SERVICIOS:-}"
}

if [ "$FALLAS" -gt 0 ]; then
  marca "SIN DESPLEGAR — $FALLAS construccion(es) fallaron:$FALLIDAS"
  # `:test` vuelve a ser lo que esta corriendo: un redespliegue a mano no mezcla versiones.
  restaurar_test "$EN_MARCHA"
  marcar_fallido "$([ "$NO_PASAJERAS" = 0 ] && echo 1 || echo 0)"
  actualizar_guion
  exit 1
fi

marca "desplegando"
PREVIO=$(ultimo_despliegue)
if [ -z "$PREVIO" ] || ! "$BIN/disparar-despliegue.sh" >> "$REG" 2>&1; then
  [ -n "$PREVIO" ] || marca "no se pudo leer la cola de Coolify: no se dispara"
  FALLIDAS=" disparar-despliegue"
  marca "FALLA el disparo del despliegue de ${REMOTO:0:7}"
  marcar_fallido 1
  actualizar_guion
  exit 1
fi
marca "despliegue encolado; se espera a que Coolify termine (tope ${TOPE_DESPLIEGUE} s)"
if ! MOTIVO=$(esperar_despliegues "$PREVIO"); then
  FALLIDAS=" despliegue"
  marca "FALLA el despliegue de ${REMOTO:0:7}: $MOTIVO"
  marcar_fallido 0
  actualizar_guion
  exit 1
fi
echo "$REMOTO" > "$RAIZ_HOST/ultimo-construido"
rm -f "$RAIZ_HOST/ultimo-fallido" "$RAIZ_HOST/ultimo-fallido.reintento"
: > "$RAIZ_HOST/esquema-adelantado"
: > "$RAIZ_HOST/vuelta-atras"
etiquetar_sha "$REMOTO"
registrar_desplegado "$REMOTO"
retener
marca "listo en ${REMOTO:0:7}"
registrar_despliegues EXITOSO "${SERVICIOS:-}"

# Si la copia del host quedo distinta de la versionada, el log lo dice (el 2026-10-27
# corria otra version y nadie lo sabia).
actualizar_guion
