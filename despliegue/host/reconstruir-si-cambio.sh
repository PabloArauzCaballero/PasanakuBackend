#!/usr/bin/env bash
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
leer_cors_de_coolify() {
  docker exec coolify php artisan tinker --execute='$v=\App\Models\Application::find(13)?->environment_variables()->where("key","APORTAYA_CORS_ORIGENES")->first(); echo $v===null ? "AUSENTE" : "VALOR=".$v->value;' 2>/dev/null
}
# Corrida suelta del chequeo, sin lock ni git: `reconstruir-si-cambio.sh --verificar-cors '<valor>'`.
if [ "${1:-}" = "--verificar-cors" ]; then
  validar_cors "${2:-}" || exit 2
  echo "APORTAYA_CORS_ORIGENES valida"
  exit 0
fi

# Una construccion a la vez. Hoy lo garantiza systemd —no arranca una segunda instancia
# del servicio mientras la primera corre—, pero este script tambien se corre a mano para
# forzar un despliegue, y dos construcciones simultaneas sobre el mismo arbol de trabajo
# se pisan: la segunda hace `git checkout` de otro commit debajo de la primera. El flock
# es no bloqueante a proposito: si ya hay una corriendo, esta se va y el temporizador la
# vuelve a llamar en dos minutos.
exec 9>/opt/aportaya/reconstruir.lock
if ! flock -n 9; then
  echo "[$(date +%FT%T)] ya hay una reconstruccion en curso; salgo" >> /opt/aportaya/logs/autodespliegue.log
  exit 0
fi

cd /opt/aportaya/repo
REG=/opt/aportaya/logs/autodespliegue.log
marca() { echo "[$(date +%FT%T)] $*" >> "$REG"; }
# Avisa, NO instala: este guion corre como root en el host, y `test` no exige revision.
# Instalarse solo desde la rama le daria una consola root a cualquiera que empuje a
# `test` (revision de seguridad, 2026-10-28). La instalacion sigue siendo a mano; lo que
# ya no puede pasar es que la copia del host quede distinta sin que el log lo diga.
actualizar_guion() {
  local nuevo=/opt/aportaya/repo/despliegue/host/reconstruir-si-cambio.sh
  local actual=/opt/aportaya/bin/reconstruir-si-cambio.sh
  if [ -f "$nuevo" ] && ! cmp -s "$nuevo" "$actual"; then
    marca "AVISO: el guion del host difiere del de test; instalar a mano (despliegue/host/README.md)"
  fi
}

REMOTO=$(git ls-remote https://github.com/PabloArauzCaballero/PasanakuBackend.git refs/heads/test | cut -f1)
[ -n "$REMOTO" ] || { marca "no se pudo leer la rama test"; exit 0; }
ANTERIOR=$(cat /opt/aportaya/ultimo-construido 2>/dev/null || echo "")
[ "$REMOTO" = "$ANTERIOR" ] && exit 0
# Un sha que ya fallo no se reintenta cada dos minutos, pero tampoco pasa a ser el ANTERIOR:
# el 30/10 c3fd625 fallo en `grupos`, se marco como construido, test avanzo a d77dd21 (que no
# toca `grupos`) y se desplego la imagen VIEJA de `grupos` con «listo». El proximo commit se
# compara contra el ultimo que SI se desplego, y lo que fallo se vuelve a construir.
FALLIDO=$(cut -d: -f1 /opt/aportaya/ultimo-fallido 2>/dev/null || echo "")
[ -n "$FALLIDO" ] && [ "${REMOTO:0:7}" = "$FALLIDO" ] && exit 0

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
git fetch -q --depth 50 origin test || { marca "fetch fallo"; exit 1; }
# El diff entre dos commits solo necesita los dos arboles, no la historia entre ellos. Con
# `--depth 50` el commit anterior puede quedar afuera si el salto es grande: el diff falla y
# CAMBIOS vale TODO. Se trae el anterior por su sha para no caer ahi sin necesidad.
if [ -n "$ANTERIOR" ] && ! git cat-file -e "${ANTERIOR}^{commit}" 2>/dev/null; then
  git fetch -q --depth 1 origin "$ANTERIOR" 2>/dev/null || marca "no se pudo traer ${ANTERIOR:0:7}; se reconstruye todo"
fi
CAMBIOS=$(git diff --name-only "${ANTERIOR:-HEAD}" "$REMOTO" 2>/dev/null || echo TODO)
[ -n "$CAMBIOS" ] || CAMBIOS=TODO
# `-f`: la generacion de clientes reescribe archivos versionados de `clientes/dart`, y con
# ellos modificados el checkout fallaba en silencio (sin `set -e`): se desplegaba el HEAD
# viejo y el log decia «listo en <sha nuevo>». Del 29 al 30/10 TEST quedo asi en 9f642eb.
# Este clon no es lugar de trabajo; lo que pisa `-f` se regenera en esta misma corrida.
if ! git checkout -q -f "$REMOTO" || [ "$(git rev-parse HEAD)" != "$REMOTO" ]; then
  marca "FALLA el checkout de ${REMOTO:0:7}; el arbol sigue en $(git rev-parse --short HEAD)"
  exit 1
fi
# L6 (2026-12-12): registro del despliegue y del respaldo en auditoria (/plataforma). Registrar es evidencia, no un
# paso del despliegue: registrar-operacion.sh nunca falla, y sin configurar no envia nada (despliegue/host/README.md).
INICIO=$(date -u +%FT%TZ)
REGISTRAR=/opt/aportaya/bin/registrar-operacion.sh
[ -x "$REGISTRAR" ] || REGISTRAR=/opt/aportaya/repo/despliegue/host/registrar-operacion.sh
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
  mkdir -p /opt/aportaya/respaldos
  archivo="/opt/aportaya/respaldos/aportaya-${REMOTO:0:7}-$(date -u +%Y%m%dT%H%M%SZ).dump"
  job=$(docker ps -a --format '{{.Names}}' | grep '^esquema-' | head -n1)
  env=$(mktemp); chmod 600 "$env"
  if [ -n "$job" ]; then
    docker inspect "$job" --format '{{range .Config.Env}}{{println .}}{{end}}' \
      | grep -E '^(PGHOST|PGUSER|PGPASSWORD|PGDATABASE|PGPORT)=' > "$env"
    docker run --rm --network aportaya-interna --env-file "$env" -v /opt/aportaya/respaldos:/respaldos \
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

# Una falla de construccion NO puede pasar inadvertida: antes se marcaba y el script
# seguia igual hasta `desplegando`, asi que el log decia «listo en <sha>» mientras
# Coolify levantaba las imagenes viejas. El 2026-09-21 los tres fronts fallaron y las
# cuatro superficies contestaron 200 con codigo de dias atras.
FALLAS=0
FALLIDAS=""
construir() {
  local que="$1"
  marca "construyendo $que"
  "$@" >> "$REG" 2>&1 || {
    marca "FALLA construyendo $que"
    FALLAS=$((FALLAS + 1))
    FALLIDAS="$FALLIDAS $que"
    return 1
  }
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
# El respaldo va antes de cualquier cambio de esquema (regla 97.3.6).
respaldar
if TODO_O '^(sql/|despliegue/aplicar-esquema.sh|despliegue/Dockerfile.esquema)' \
   || ! docker image inspect aportaya/esquema:test >/dev/null 2>&1; then
  construir docker build -f despliegue/Dockerfile.esquema -t aportaya/esquema:test . \
    && TODO_O '^(sql/|despliegue/aplicar-esquema.sh)' && construir aplicar_esquema
fi

# Lo troncal (plataforma, esquema, gradle) obliga a rehacer los quince servicios.
TRONCAL='^(plataforma/(comun-|$)|buildSrc/|gradle|settings.gradle|build.gradle|despliegue/Dockerfile$)'
if [ "$CAMBIOS" = "TODO" ] || grep -qE "$TRONCAL" <<< "$CAMBIOS"; then
  SERVICIOS=$(ls -d servicios/*/ | xargs -n1 basename)
else
  SERVICIOS=$(echo "$CAMBIOS" | grep -oE '^servicios/[^/]+' | cut -d/ -f2 | sort -u)
fi
# El gateway es Kong (ADR-060), sin modulo Gradle: su imagen es la config GENERADA de despliegue/kong/
# sobre kong:3.9.1. Se rehace cuando cambia esa carpeta o cuando falta en el host.
if TODO_O '^despliegue/kong/' || falta aportaya/kong:test; then
  construir docker build -f despliegue/kong/Dockerfile --build-arg CONFIG=kong.test.yml \
    -t aportaya/kong:test despliegue/kong
fi
for s in $(ls -d servicios/*/ | xargs -n1 basename); do
  falta "aportaya/$s:test" && SERVICIOS="${SERVICIOS:-} $s"
done
SERVICIOS=$(echo ${SERVICIOS:-} | tr ' ' '\n' | sort -u)
for s in ${SERVICIOS:-}; do construir /opt/aportaya/bin/construir.sh "$s" servicios; done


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
  construir /opt/aportaya/bin/generar-clientes.sh
fi
{ TODO_O "^apps/backoffice/|$FRONT_ANGULAR|$CONTRATO" || [ $FALTA_BACKOFFICE = 1 ]; } && \
  construir docker build -f apps/backoffice/docker/Dockerfile.backoffice --build-arg CONF_NGINX=apps/backoffice/docker/nginx.desplegado.conf --label "aportaya.commit=$REMOTO" -t aportaya/backoffice:test .
{ TODO_O "^apps/web/|$FRONT_ANGULAR|$CONTRATO" || [ $FALTA_WEB = 1 ]; } && \
  construir docker build -f apps/web/docker/Dockerfile.web --label "aportaya.commit=$REMOTO" -t aportaya/web:test .
{ TODO_O "$PORTAL" || [ $FALTA_PORTAL = 1 ]; } && \
  construir docker build -f apps/portal-socios/docker/Dockerfile.portal-socios --build-arg CONF_NGINX=apps/portal-socios/docker/nginx.desplegado.conf --label "aportaya.commit=$REMOTO" -t aportaya/portal-socios:test .

# El movil va por su guion, NO por `docker build` pelado: el Dockerfile trae los clientes
# con `COPY clientes/dart clientes/dart` desde el clon, y esa carpeta no esta versionada
# —la genera Gradle sin cache, que es lo que hace construir-movil-web.sh antes de
# construir—. Con el docker build pelado el temporizador metia siempre los clientes de la
# ultima corrida a mano: del 17 al 21 de septiembre la app movil fallaba con
# `Type 'ContratoVigente' not found` y se desplegaba la imagen vieja sin avisar.
# Tambien lo dispara un cambio de contrato, que es lo que deja viejo al cliente generado.
{ TODO_O '^(apps/movil/|packages/diseno_flutter/|packages/tokens/|servicios/[^/]+/src/main/resources/openapi/)' \
    || falta aportaya/movil-web:test; } && \
  construir /opt/aportaya/bin/construir-movil-web.sh

# No se despliega un sha cuyas imagenes no construyeron todas: desplegar igual es lo que
# hacia que el log dijera «listo» sobre imagenes viejas. Se marca el sha como visto para
# no reconstruirlo cada dos minutos para siempre; el arreglo va en un commit nuevo.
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
              aportaya/movil-web:test $(ls -d servicios/*/ | xargs -n1 basename | sed 's|.*|aportaya/&:test|'); do
  if falta "$imagen"; then
    marca "FALLA $imagen no esta en el host"
    FALLAS=$((FALLAS + 1))
    FALLIDAS="$FALLIDAS $imagen"
  fi
done

if [ "$FALLAS" -gt 0 ]; then
  echo "${REMOTO:0:7}:$FALLIDAS" > /opt/aportaya/ultimo-fallido
  marca "SIN DESPLEGAR — $FALLAS construccion(es) fallaron:$FALLIDAS"
  marca "el sha ${REMOTO:0:7} queda marcado; corregir y empujar un commit nuevo"
  registrar_despliegues FALLIDO "${SERVICIOS:-}"
  actualizar_guion
  exit 1
fi

marca "desplegando"
/opt/aportaya/bin/disparar-despliegue.sh >> "$REG" 2>&1
RC_DESPLIEGUE=$?
echo "$REMOTO" > /opt/aportaya/ultimo-construido
rm -f /opt/aportaya/ultimo-fallido
marca "listo en ${REMOTO:0:7}"
# El resultado es el de disparar-despliegue.sh: hasta hoy se ignoraba; ahora queda registrado.
if [ "$RC_DESPLIEGUE" = 0 ]; then registrar_despliegues EXITOSO "${SERVICIOS:-}"; else registrar_despliegues FALLIDO "${SERVICIOS:-}"; fi

# Si la copia del host quedo distinta de la versionada, el log lo dice (el 2026-10-27
# corria otra version y nadie lo sabia).
actualizar_guion
