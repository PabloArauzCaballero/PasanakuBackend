#!/usr/bin/env bash
# Crea (si no existen) los topicos de Kafka que los servicios publican. Idempotente.
#
#   bash despliegue/host/crear-topicos.sh [contenedor-de-kafka]       # por omision: aportaya-kafka
#
# Por que hace falta (carril G, hallado levantando el stack real): el broker arranca con
# KAFKA_AUTO_CREATE_TOPICS_ENABLE=false (despliegue/compose/base.yml) y nadie creaba los topicos. El relevo del outbox
# publica en `aportaya.<esquema>.<hecho>`; publicar a un topico que no existe bloquea el envio hasta el timeout del
# productor y el evento termina FALLIDO, asi que NINGUN evento llegaba a ningun consumidor (garantia -> nucleo, organizador
# -> grupos). La lista sale del codigo (scripts/listar_topicos.py): un evento nuevo entra solo en la proxima corrida.
#
# R12-01 (REV-12): la lista incluye la cola muerta `<topico>.DLT` de cada topico que algun @KafkaListener consume. Sin
# ella, con auto.create=false, el primer mensaje que agota sus reintentos DETIENE la particion de ese consumidor
# (scripts/test_listar_topicos.py vigila que no falte ninguna).
#
# Ejecutarlo en el host de TEST despues de levantar Kafka y antes de desplegar (o despues de agregar un evento).
# Una variante equivalente es dejar KAFKA_AUTO_CREATE_TOPICS_ENABLE=true en el broker; es una decision de operacion.
set -uo pipefail
KAFKA="${1:-${KAFKA_CONTENEDOR:-aportaya-kafka}}"
BOOTSTRAP="${KAFKA_BOOTSTRAP:-kafka:9092}"
RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
PARALELO="${KAFKA_TOPICOS_PARALELO:-3}"

docker inspect "$KAFKA" >/dev/null 2>&1 || { echo "crear-topicos: no existe el contenedor '$KAFKA'"; exit 2; }
# En Git Bash de Windows el python nativo no entiende /c/...: se le pasa la ruta en formato mixto (C:/...).
RAIZ_PY="$(cygpath -m "$RAIZ" 2>/dev/null || printf '%s' "$RAIZ")"
LISTA="$(PYTHONUTF8=1 python3 "$RAIZ_PY/scripts/listar_topicos.py" 2>/dev/null || PYTHONUTF8=1 python "$RAIZ_PY/scripts/listar_topicos.py")"
LISTA="${LISTA//$'\r'/}"   # el python de Windows escribe CRLF
[ -n "$LISTA" ] || { echo "crear-topicos: lista vacia"; exit 3; }
TOTAL="$(printf '%s\n' "$LISTA" | wc -l | tr -d ' ')"
echo "crear-topicos: $TOTAL topicos en $KAFKA ($BOOTSTRAP), $PARALELO a la vez"

# Cada kafka-topics es una JVM: con el heap acotado, de a pocas, entran en el contenedor del ensayo (mem_limit 640m).
printf '%s\n' "$LISTA" | docker exec -i -e KAFKA_HEAP_OPTS="-Xmx64m -Xms32m" "$KAFKA" sh -c \
  "xargs -P $PARALELO -I{} kafka-topics --bootstrap-server $BOOTSTRAP --create --if-not-exists --topic {} --partitions 1 --replication-factor 1 >/dev/null 2>/tmp/topicos-err.txt"
RC=$?

# GU-15 (ADR-030 §1): la revocacion de sesiones es la unica publicacion que NO pasa por el outbox, y por eso no aparece en
# listar_topicos.py. Tema compactado (clave = sesion: la ultima palabra sobre cada una es la que queda) y ademas con
# retencion corta: una revocacion solo importa mientras pueda haber un token vivo de esa sesion (15 min). Cada servicio
# lo relee entero al arrancar, asi que tiene que quedar chico. `--alter` deja la configuracion aunque el tema ya existiera.
REVOCACION="aportaya.identidad.revocacion"
CONFIG_REVOCACION="cleanup.policy=[compact,delete],retention.ms=3600000,segment.ms=600000,min.compaction.lag.ms=0"
docker exec -e KAFKA_HEAP_OPTS="-Xmx64m -Xms32m" "$KAFKA" sh -c \
  "kafka-topics --bootstrap-server $BOOTSTRAP --create --if-not-exists --topic $REVOCACION --partitions 1 --replication-factor 1 >/dev/null \
   && kafka-configs --bootstrap-server $BOOTSTRAP --alter --entity-type topics --entity-name $REVOCACION --add-config '$CONFIG_REVOCACION' >/dev/null" \
  || { echo "crear-topicos: no se pudo crear o configurar $REVOCACION"; exit 5; }
TOTAL=$((TOTAL + 1))
CREADOS="$(docker exec -e KAFKA_HEAP_OPTS="-Xmx64m" "$KAFKA" kafka-topics --bootstrap-server "$BOOTSTRAP" --list 2>/dev/null | grep -c '^aportaya\.')"
echo "crear-topicos: rc=$RC, topicos aportaya.* existentes: $CREADOS de $TOTAL"
[ "$CREADOS" -ge "$TOTAL" ] || { docker exec "$KAFKA" sh -c 'tail -5 /tmp/topicos-err.txt' 2>/dev/null; exit 4; }
exit 0
