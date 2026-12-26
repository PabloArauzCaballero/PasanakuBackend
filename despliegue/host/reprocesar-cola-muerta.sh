#!/usr/bin/env bash
# Reprocesa la cola muerta de un topico: vuelve a publicar sus mensajes para que se consuman de nuevo. Se corre en el host.
#
#   bash despliegue/host/reprocesar-cola-muerta.sh <servicio> <topico>
#   bash despliegue/host/reprocesar-cola-muerta.sh transparencia aportaya.aportes.periodo_recaudado
#
# <servicio> es uno que CONSUME ese topico y esta corriendo: de su contenedor salen la imagen, la configuracion y la red, asi
# que sirve igual en TEST (Coolify) y en local.
# Las claves no se escriben en ningun archivo ni en la pantalla. Para elegir el contenedor: CONTENEDOR=<nombre> bash ...
#
# Salida: 0 todo republicado (aunque sean cero) · 3 quedaron mensajes estacionados por el tope · otro: no se reproceso.
# Antes, corregir la causa. Ver docs/operacion/reproceso-cola-muerta.md.
set -uo pipefail
[ $# = 2 ] || { sed -n '2,11p' "$0" | sed 's/^# \{0,1\}//'; exit 2; }
SERVICIO="$1"; TOPICO="${2%.DLT}"

[[ "$TOPICO" =~ ^aportaya\.[a-z_]+\.[a-z_]+$ ]] || { echo "reprocesar: '$TOPICO' no es un topico de la casa (aportaya.<esquema>.<hecho>)"; exit 2; }

if [ -z "${CONTENEDOR:-}" ]; then
  # Por la etiqueta de compose, como vigia.sh: el nombre cambia en cada despliegue de Coolify.
  HALLADOS="$(docker ps --filter "label=com.docker.compose.service=$SERVICIO" --filter label=com.docker.compose.oneoff=False --format '{{.Names}}')"
  [ -n "$HALLADOS" ] || { echo "reprocesar: no hay ningun contenedor de '$SERVICIO' corriendo"; exit 2; }
  CONTENEDOR="$(head -n1 <<<"$HALLADOS")"   # con varias copias alcanza una: tienen la misma configuracion
fi
IMAGEN="$(docker inspect -f '{{.Image}}' "$CONTENEDOR" 2>/dev/null)" || { echo "reprocesar: no existe el contenedor '$CONTENEDOR'"; exit 2; }
entorno() { docker inspect -f '{{range .Config.Env}}{{println .}}{{end}}' "$CONTENEDOR" | grep -E '^[A-Za-z_][A-Za-z0-9_]*='; }

echo "reprocesar: $TOPICO.DLT con la imagen y la configuracion de $CONTENEDOR"
# Va SERVER_PORT=-1 y no «sin web»: el control de permisos necesita las rutas y sin ellas el servicio no arranca.
SALIDA="$(docker run --rm --network "container:$CONTENEDOR" --memory 512m --read-only --tmpfs /tmp \
  --env-file <(entorno) \
  -e APORTAYA_KAFKA_REPROCESO_TOPICO="$TOPICO" \
  -e SERVER_PORT=-1 \
  -e SPRING_KAFKA_LISTENER_AUTO_STARTUP=false \
  -e APORTAYA_OUTBOX_HABILITADO=false \
  "$IMAGEN" 2>&1)"
RC=$?
if grep -aq 'reproceso de cola muerta terminado' <<<"$SALIDA"; then
  grep -aoE 'reproceso de cola muerta terminado.*' <<<"$SALIDA" | tail -1
  grep -aoE 'reproceso: .* queda ESTACIONADO' <<<"$SALIDA"
else
  [ "$RC" = 0 ] && RC=1
  echo "reprocesar: NO se reproceso (salida $RC). Lo ultimo que dijo:"
  grep -aE 'ERROR|Caused by|APPLICATION FAILED' <<<"$SALIDA" | grep -v otel-collector | tail -6 | cut -c1-300
fi
exit "$RC"
