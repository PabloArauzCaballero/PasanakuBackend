#!/usr/bin/env bash
# Vigia de AportaYa en el host de TEST (N2, 2026-12-24). Lo corre aportaya-vigia.timer cada minuto.
#
# Docker no reinicia un contenedor `unhealthy`, solo uno que muere, y con `restart=no` ni eso. El vigia:
#   · arranca lo apagado, en orden infraestructura -> identidad -> resto -> gateway;
#   · reinicia, de a UNO, lo que lleva unhealthy mas de VIGIA_UNHEALTHY_SEG (antes, volcado de hilos si es JVM);
#   · repone `restart=unless-stopped` si alguien lo cambio;
#   · mira lo que la salud no ve: grupos de Kafka, outbox, despliegue fallido y esquema adelantado.
#
# FRENOS: tope de reinicios por hora y servicio, espera creciente, nada durante un despliegue ni con la
# carga alta. Mantenimiento: `touch $VIGIA_DIR/mantenimiento` (todo) o `.../mantenimiento.d/<nombre>`.
#
# SOLO toca contenedores de AportaYa (lista blanca): los cinco de infraestructura por nombre exacto Y
# carpeta del compose, y los servicios del proyecto de Coolify cuyo gateway usa la imagen aportaya/kong.
# En la maquina hay otros proyectos.
#
#   vigia.sh                una pasada
#   vigia.sh --inventario   muestra que vigilaria, sin tocar nada
set -uo pipefail

ENV_VIGIA=${VIGIA_ENV:-/opt/aportaya/vigia.env}
# shellcheck disable=SC1090
[ -r "$ENV_VIGIA" ] && . "$ENV_VIGIA"

RAIZ_HOST=${APORTAYA_RAIZ:-/opt/aportaya}
DIR=${VIGIA_DIR:-$RAIZ_HOST/vigia}
REG=${VIGIA_LOG:-$RAIZ_HOST/logs/vigia.log}
INFRA_DIR=${VIGIA_INFRA_DIR:-$RAIZ_HOST/infra}
read -r -a INFRA <<<"${VIGIA_INFRA:-aportaya-postgres aportaya-pgbouncer aportaya-minio aportaya-redis aportaya-kafka}"
SERVICIOS=${VIGIA_SERVICIOS:-identidad aportes auditoria conversaciones cumplimiento entregas erp garantia grupos inversiones kyc notificaciones nucleo-financiero organizador publicidad tarifas transparencia otel-collector prometheus alarmas grafana gateway}
PROYECTO=${VIGIA_PROYECTO:-}
# Los fronts son aplicaciones de Coolify aparte: `servicio:imagen`, y solo vale si las dos coinciden.
FRONTS=${VIGIA_FRONTS:-backoffice:aportaya/backoffice web:aportaya/web movil:aportaya/movil-web}
MAX_HORA=${VIGIA_MAX_POR_HORA:-3}
ESPERA_BASE=${VIGIA_ESPERA_BASE:-60}
ESPERA_TOPE=${VIGIA_ESPERA_TOPE:-1800}
UNHEALTHY_SEG=${VIGIA_UNHEALTHY_SEG:-180}
CARGA_MAX=${VIGIA_CARGA_MAX:-18}
LOADAVG=${VIGIA_LOADAVG:-/proc/loadavg}
ESPERA_FASE=${VIGIA_ESPERA_FASE:-90}
CADA_PROFUNDO=${VIGIA_CADA_PROFUNDO:-300}
OUTBOX_MIN=${VIGIA_OUTBOX_MINUTOS:-10}
ATRASO_UMBRAL=${VIGIA_ATRASO_UMBRAL:-100}
ATRASO_CORRIDAS=${VIGIA_ATRASO_CORRIDAS:-3}
AVISAR_REGISTRO=${VIGIA_AVISAR_REGISTRO:-1}
REGISTRAR=${VIGIA_REGISTRAR:-$RAIZ_HOST/bin/registrar-operacion.sh}
COOLIFY=${VIGIA_COOLIFY:-coolify}
COOLIFY_APP=${VIGIA_COOLIFY_APP:-13}
LOCK_DESPLIEGUE=${VIGIA_LOCK_DESPLIEGUE:-$RAIZ_HOST/reconstruir.lock}
AQUI=$(dirname "$(readlink -f "$0")")

INVENTARIO=0
[ "${1:-}" = "--inventario" ] && INVENTARIO=1

umask 077
mkdir -p "$DIR/unhealthy" "$DIR/intentos" "$DIR/avisos" "$DIR/volcados" "$DIR/mantenimiento.d" "$(dirname "$REG")"

ahora() { date +%s; }
# Bitacora: nombres, estados y motivos. Nunca variables de entorno, payloads ni salidas de aplicacion.
marca() {
  echo "[$(date +%FT%T%z)] $*" >>"$REG"
  echo "$*"
}

# Avisa una vez por hora y motivo: bitacora + journal, y si esta configurado, registrar-operacion.sh
# (queda en el historial de despliegues del backoffice como FALLIDO, con desplegadoPor «vigia: …»).
avisar() {
  local tipo=$1 objeto=$2 detalle=$3 clave archivo anterior=0 ts
  detalle=$(printf '%s' "$detalle" | tr -cd '[:alnum:] ._:,()/=*+-' | cut -c1-90)
  objeto=$(printf '%s' "$objeto" | tr -cd '[:alnum:]._*-' | cut -c1-50)
  clave=$(printf '%s-%s' "$tipo" "$objeto" | tr -c '[:alnum:]._-' _)
  archivo=$DIR/avisos/$clave
  [ -r "$archivo" ] && anterior=$(cat "$archivo")
  [ $(($(ahora) - ${anterior:-0})) -ge 3600 ] || return 0
  ahora >"$archivo"
  marca "ALERTA $tipo $objeto: $detalle"
  if [ "$AVISAR_REGISTRO" = 1 ] && [ -x "$REGISTRAR" ]; then
    ts=$(date -u +%FT%TZ)
    "$REGISTRAR" despliegues "$(printf '{"claveEvento":"vigia:%s:%s","emitidoEn":"%s","servicio":"%s","entorno":"test","terminadoEn":"%s","resultado":"FALLIDO","desplegadoPor":"vigia: %s %s","origen":"AUTODESPLIEGUE"}' \
      "$(printf '%s' "$clave" | cut -c1-90)" "$(date -u +%Y%m%dT%H)" "$ts" "$objeto" "$ts" "$tipo" "$detalle")" 2>>"$REG"
  fi
}

# ---------------------------------------------------------------- inventario --
ins() { docker inspect -f "$1" "$2" 2>/dev/null; }

proyecto_coolify() {
  local id
  [ -n "$PROYECTO" ] && { echo "$PROYECTO"; return; }
  # `.Config.Image` y no `docker ps`: cuando :test se reconstruye, ps muestra el id y no el nombre.
  for id in $(docker ps -aq --filter label=com.docker.compose.service=gateway); do
    case "$(ins '{{.Config.Image}}' "$id")" in
      aportaya/kong:*)
        ins '{{index .Config.Labels "com.docker.compose.project"}}' "$id"
        return
        ;;
    esac
  done
}

fronts() {
  local par s imagen id
  for par in $FRONTS; do
    s=${par%%:*} imagen=${par#*:}
    for id in $(docker ps -aq --filter "label=com.docker.compose.service=$s" --filter label=com.docker.compose.oneoff=False); do
      case "$(ins '{{.Config.Image}}' "$id")" in
        "$imagen":*)
          echo "3 $s $id"
          break
          ;;
      esac
    done
  done
}

# VIGIA_INFRA_DIR admite varias carpetas separadas por espacio (en TEST la base y Redis viven en otras).
carpeta_propia() {
  local d
  [ -n "$1" ] || return 1
  for d in $INFRA_DIR; do [ "$1" = "$d" ] && return 0; done
  return 1
}

# Lineas `fase nombre contenedor`. Fases: 1 infraestructura, 2 identidad, 3 resto, 4 gateway.
inventario() {
  local n s id proyecto fase
  for n in "${INFRA[@]}"; do
    id=$(ins '{{.Id}}' "$n")
    if [ -z "$id" ]; then
      echo "0 $n -"
    elif ! carpeta_propia "$(ins '{{index .Config.Labels "com.docker.compose.project.working_dir"}}' "$id")"; then
      echo "9 $n -"
    else
      echo "1 $n $id"
    fi
  done
  fronts
  proyecto=$(proyecto_coolify)
  [ -n "$proyecto" ] || { echo "0 proyecto-coolify -"; return; }
  for s in $SERVICIOS; do
    id=$(docker ps -aq --filter "label=com.docker.compose.project=$proyecto" \
      --filter "label=com.docker.compose.service=$s" --filter label=com.docker.compose.oneoff=False | head -n1)
    case $s in identidad) fase=2 ;; gateway) fase=4 ;; *) fase=3 ;; esac
    if [ -n "$id" ]; then echo "$fase $s $id"; else echo "0 $s -"; fi
  done
}

estado_de() { ins '{{.State.Status}}' "$1"; }
salud_de() { ins '{{if .State.Health}}{{.State.Health.Status}}{{else}}ninguna{{end}}' "$1"; }

# -------------------------------------------------------------------- frenos --
# Devuelve 0 si se puede volver a tocar este servicio. Tope por hora y espera creciente.
puede_tocar() {
  local nombre=$1 archivo=$DIR/intentos/$1 t n=0 ultimo=0 espera corte
  corte=$(($(ahora) - 3600))
  if [ -r "$archivo" ]; then
    while read -r t; do
      [ "${t:-0}" -gt "$corte" ] && { n=$((n + 1)); ultimo=$t; }
    done <"$archivo"
  fi
  [ "$n" -eq 0 ] && return 0
  if [ "$n" -ge "$MAX_HORA" ]; then
    avisar tope "$nombre" "$n reinicios en la ultima hora; no se toca mas, mirar a mano"
    return 1
  fi
  espera=$((ESPERA_BASE << (n - 1)))
  [ "$espera" -gt "$ESPERA_TOPE" ] && espera=$ESPERA_TOPE
  [ $(($(ahora) - ultimo)) -ge "$espera" ]
}
anotar_intento() {
  local archivo=$DIR/intentos/$1 corte previos=""
  corte=$(($(ahora) - 3600))
  [ -r "$archivo" ] && previos=$(awk -v c="$corte" '$1 > c' "$archivo")
  { [ -z "$previos" ] || echo "$previos"; ahora; } >"$archivo"
}

carga_alta() {
  local carga
  carga=$(cut -d' ' -f1 "$LOADAVG")
  awk -v c="$carga" -v m="$CARGA_MAX" 'BEGIN { exit !(c > m) }'
}

# 0 = no hay despliegue · 1 = hay uno · 2 = no se pudo saber.
# Toma el lock del autodespliegue (fd 8) y lo CONSERVA mientras se actua, para que no empiece uno a mitad.
despliegue_en_curso() {
  local salida
  exec 8>>"$LOCK_DESPLIEGUE" || return 2
  flock -n 8 || return 1
  salida=$(timeout 30 docker exec "$COOLIFY" php artisan tinker --execute="echo 'COLA='.\\App\\Models\\ApplicationDeploymentQueue::whereIn('application_id',\\App\\Models\\Application::where('name','like','aportaya%')->pluck('id')->push($COOLIFY_APP)->map(fn(\$i)=>(string)\$i))->whereIn('status',['in_progress','queued'])->where('updated_at','>',now()->subHours(2))->count();" 2>/dev/null)
  case "$salida" in
    *COLA=0*) return 0 ;;
    *COLA=[1-9]*) return 1 ;;
    *) return 2 ;;
  esac
}

# ------------------------------------------------------------------ acciones --
arrancar() {
  local nombre=$1 id=$2 estado=$3
  puede_tocar "$nombre" || return 0
  anotar_intento "$nombre"
  marca "arrancando $nombre (estaba $estado)"
  if [ "$estado" = paused ]; then
    timeout 60 docker unpause "$id" >/dev/null || avisar arranque "$nombre" "no se pudo quitar la pausa"
  else
    timeout 120 docker start "$id" >/dev/null || avisar arranque "$nombre" "docker start fallo"
  fi
  avisar apagado "$nombre" "estaba $estado; se arranco"
}

# Volcado de hilos ANTES de reiniciar, solo si el proceso es una JVM: a PostgreSQL y a NGINX, SIGQUIT
# los APAGA. Se guarda solo el bloque del volcado (pilas de ejecucion), no el resto del log.
volcar_hilos() {
  local nombre=$1 id=$2 pid destino desde
  pid=$(ins '{{.State.Pid}}' "$id")
  [ "$(cat "/proc/$pid/comm" 2>/dev/null)" = java ] || return 0
  destino=$DIR/volcados/$nombre-$(date -u +%Y%m%dT%H%M%SZ).txt
  desde=$(date -u +%Y-%m-%dT%H:%M:%SZ)
  docker kill --signal=QUIT "$id" >/dev/null 2>&1 || return 0
  sleep 3
  docker logs --since "$desde" "$id" 2>&1 | awk '/^Full thread dump/ { v = 1 } v' >"$destino"
  if [ -s "$destino" ]; then
    marca "volcado de hilos de $nombre en $destino"
  else
    marca "$nombre no contesto el volcado de hilos (proceso colgado)"
  fi
}

reiniciar() {
  local nombre=$1 id=$2
  puede_tocar "$nombre" || return 1
  anotar_intento "$nombre"
  volcar_hilos "$nombre" "$id"
  marca "reiniciando $nombre (unhealthy sostenido)"
  timeout 180 docker restart -t 30 "$id" >/dev/null || avisar arranque "$nombre" "docker restart fallo"
  echo 0 >"$DIR/unhealthy/$nombre"
  echo "$id" >"$DIR/ultimo-reinicio"
  avisar unhealthy "$nombre" "unhealthy mas de ${UNHEALTHY_SEG}s; se reinicio"
}

esperar_fase() {
  local limite=$(($(ahora) + ESPERA_FASE)) id pendientes
  while :; do
    pendientes=0
    for id in "$@"; do
      { [ "$(estado_de "$id")" = running ] && [ "$(salud_de "$id")" != starting ]; } || pendientes=1
    done
    [ "$pendientes" = 0 ] && return 0
    [ "$(ahora)" -lt "$limite" ] || return 1
    sleep 3
  done
}

# ------------------------------------------------- lo que la salud no ve -------
revisar_kafka() {
  local ip salida tipo grupo detalle
  [ "$(estado_de aportaya-kafka)" = running ] || return 0
  ip=$(ins '{{range .NetworkSettings.Networks}}{{println .IPAddress}}{{end}}' aportaya-kafka | head -n1)
  if ! salida=$(timeout 60 python3 "$AQUI/kafka_estado.py" --broker "$ip:9092" --estado "$DIR/kafka-grupos.json" \
    --umbral "$ATRASO_UMBRAL" --corridas "$ATRASO_CORRIDAS" --familia conversaciones-tiempo-real- 2>&1); then
    avisar kafka aportaya-kafka "no se pudieron revisar los grupos"
    return 0
  fi
  while IFS=$'\t' read -r _ tipo grupo detalle; do
    [ -n "$tipo" ] && avisar "$tipo" "$grupo" "$detalle"
  done <<<"$salida"
}

# Solo lectura; devuelve conteos y edades, nunca payloads. Las credenciales salen del propio contenedor.
revisar_outbox() {
  local salida esquema n minutos
  [ "$(estado_de aportaya-postgres)" = running ] || return 0
  # shellcheck disable=SC2016
  if ! salida=$(timeout 60 docker exec -i -e MINUTOS="$OUTBOX_MIN" aportaya-postgres sh -c \
    'psql -X -q -tA -F"|" -v ON_ERROR_STOP=1 -v min="$MINUTOS" -U "$POSTGRES_USER" -d "${POSTGRES_DB:-pasanaku}"' <<'SQL' 2>/dev/null
SET default_transaction_read_only = on;
SET statement_timeout = '20s';
SELECT string_agg(format(
  'SELECT %L, count(*), floor(extract(epoch FROM now() - min(ocurrido_en)) / 60) FROM %I.evento_dominio '
  'WHERE estado = ''FALLIDO'' OR (estado IN (''PENDIENTE'', ''TOMADO'') AND ocurrido_en < now() - make_interval(mins => %s)) '
  'HAVING count(*) > 0', table_schema, table_schema, :'min'::int), ' UNION ALL ')
FROM information_schema.tables WHERE table_name = 'evento_dominio' AND table_type = 'BASE TABLE'
\gexec
SQL
  ); then
    avisar outbox aportaya-postgres "no se pudo consultar el outbox"
    return 0
  fi
  while IFS='|' read -r esquema n minutos; do
    [ -n "$n" ] && avisar outbox "$esquema" "$n eventos sin publicar o fallidos; el mas viejo ${minutos} min"
  done <<<"$salida"
}

revisar_despliegue() {
  local fallido marca_esquema=$RAIZ_HOST/esquema-adelantado desde sha
  fallido=$(cat "$RAIZ_HOST/ultimo-fallido" 2>/dev/null)
  [ -n "$fallido" ] && avisar despliegue "${fallido%%:*}" "despliegue fallido sin resolver"
  if [ -s "$marca_esquema" ]; then
    read -r sha desde <"$marca_esquema"
    [ "$sha" != ok ] && [ $(($(ahora) - ${desde:-0})) -ge 1800 ] &&
      avisar esquema "$sha" "esquema nuevo con codigo viejo desde hace mas de 30 min"
  fi
}

# ------------------------------------------------------------------- pasada --
if [ "$INVENTARIO" = 1 ]; then
  while read -r fase nombre id; do
    case $fase in
      0) echo "falta     $nombre" ;;
      9) echo "IGNORADO  $nombre (existe, pero su compose no esta en $INFRA_DIR)" ;;
      *) echo "fase $fase    $nombre  $(estado_de "$id")/$(salud_de "$id")  restart=$(ins '{{.HostConfig.RestartPolicy.Name}}' "$id")" ;;
    esac
  done < <(inventario)
  exit 0
fi

exec 7>>"$DIR/vigia.lock"
flock -n 7 || exit 0
[ "$(stat -c %s "$REG" 2>/dev/null || echo 0)" -lt 5242880 ] || mv -f "$REG" "$REG.1"

if [ -e "$DIR/mantenimiento" ]; then
  [ -e "$DIR/en-mantenimiento" ] || marca "mantenimiento: no se toca nada hasta quitar $DIR/mantenimiento"
  ahora >"$DIR/en-mantenimiento"
  avisar mantenimiento vigia "interruptor de mantenimiento activo"
  exit 0
fi

CAIDOS=() ENFERMOS=() EN_REINICIO=0
ULTIMO=$(cat "$DIR/ultimo-reinicio" 2>/dev/null)
while read -r fase nombre id; do
  [ -e "$DIR/mantenimiento.d/$nombre" ] && continue
  case $fase in
    0) avisar falta "$nombre" "no existe el contenedor; hay que desplegarlo"; continue ;;
    9) avisar ajeno "$nombre" "hay un contenedor con ese nombre fuera del compose esperado"; continue ;;
  esac
  politica=$(ins '{{.HostConfig.RestartPolicy.Name}}' "$id")
  if [ "$politica" != unless-stopped ]; then
    docker update --restart=unless-stopped "$id" >/dev/null &&
      avisar politica "$nombre" "restart=$politica cambiado a mano; repuesto unless-stopped"
  fi
  estado=$(estado_de "$id") salud=$(salud_de "$id")
  case $estado in
    exited | created | dead | paused) CAIDOS+=("$fase $nombre $id $estado") ;;
    restarting) avisar bucle "$nombre" "Docker lo esta reiniciando en bucle" ;;
    running)
      if [ "$salud" = unhealthy ]; then
        desde=$(cat "$DIR/unhealthy/$nombre" 2>/dev/null)
        if [ "${desde:-0}" = 0 ]; then
          ahora >"$DIR/unhealthy/$nombre"
          desde=$(ahora)
        fi
        [ $(($(ahora) - desde)) -ge "$UNHEALTHY_SEG" ] && ENFERMOS+=("$fase $nombre $id")
      else
        echo 0 >"$DIR/unhealthy/$nombre"
      fi
      ;;
  esac
  # El ultimo que se reinicio todavia no contesta: no se reinicia otro (de a UNO).
  [ "$id" = "$ULTIMO" ] && [ "$salud" = starting ] && EN_REINICIO=1
done < <(inventario)

if [ ${#CAIDOS[@]} -gt 0 ] || [ ${#ENFERMOS[@]} -gt 0 ]; then
  if carga_alta; then
    avisar carga vigia "carga $(cut -d' ' -f1 "$LOADAVG") sobre $CARGA_MAX; no se actua"
  else
    despliegue_en_curso
    D=$?
    if [ "$D" = 1 ]; then
      marca "hay un despliegue en curso: no se actua sobre ${#CAIDOS[@]} apagado(s) ni ${#ENFERMOS[@]} enfermo(s)"
    else
      # Sin poder leer la cola de Coolify no se tocan sus servicios; la infraestructura si (no la despliega).
      [ "$D" = 2 ] && avisar coolify vigia "no se pudo leer la cola de despliegues; solo se actua sobre infraestructura"
      for f in 1 2 3 4; do
        [ "$D" = 2 ] && [ "$f" != 1 ] && break
        TOCADOS=()
        for linea in "${CAIDOS[@]+"${CAIDOS[@]}"}"; do
          read -r fase nombre id estado <<<"$linea"
          [ "$fase" = "$f" ] || continue
          arrancar "$nombre" "$id" "$estado"
          TOCADOS+=("$id")
        done
        [ ${#TOCADOS[@]} -gt 0 ] && { esperar_fase "${TOCADOS[@]}" || marca "la fase $f no llego a estar sana a tiempo; sigo"; }
      done
      if [ "$EN_REINICIO" = 0 ]; then
        for linea in "${ENFERMOS[@]+"${ENFERMOS[@]}"}"; do
          read -r fase nombre id <<<"$linea"
          [ "$D" = 2 ] && [ "$fase" != 1 ] && continue
          reiniciar "$nombre" "$id" && break
        done
      fi
    fi
  fi
  flock -u 8 2>/dev/null
fi

PROFUNDO=$(cat "$DIR/ultimo-profundo" 2>/dev/null)
if [ $(($(ahora) - ${PROFUNDO:-0})) -ge "$CADA_PROFUNDO" ]; then
  ahora >"$DIR/ultimo-profundo"
  revisar_kafka
  revisar_outbox
  revisar_despliegue
fi
exit 0
