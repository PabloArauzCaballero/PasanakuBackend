#!/usr/bin/env bash
# Ensayo del PASE COMPLETO con los 17 servicios, Kong, PgBouncer, Kafka, Redis y MinIO, en Docker descartable.
#   D3_DIR=<carpeta fuera del repo> bash stack.sh <arbol-viejo> <arbol-nuevo> <carpeta-de-salida> <paso...>
# Pasos: infra viejo pase vuelta bajar. Necesita las imagenes :viejo y :nuevo (imagenes.sh). Secretos sinteticos en $D3_DIR.
set -uo pipefail
VIEJO=$1; NUEVO=$2; SAL=$3; shift 3; mkdir -p "$SAL" "$D3_DIR"; ENVF=$D3_DIR/entorno.env
AQUI=$(cd "$(dirname "$0")" && pwd); PY=${D1_PYTHON:-python3}
export D3_PUERTO_PG=5444 D3_PUERTO_PGBOUNCER=6444 D3_PUERTO_GATEWAY=18080 D3_XMX=${D3_XMX:-256m} D3_MEM=${D3_MEM:-512m}
# quay.io no esta permitido desde aca: MinIO de Bitnami, con root para poder crear /data (solo del ensayo).
export D3_IMAGEN_MINIO=${D3_IMAGEN_MINIO:-d1-minio:local}
SERVICIOS=$(cd "$NUEVO" && ls servicios)
marca() { echo "[$(date -u +%T)] $*" | tee -a "$SAL/tiempos.txt"; }
entorno() {
  [ -f "$ENVF" ] && return; umask 077; h() { openssl rand -hex 32; }
  cat > "$ENVF" <<V
PERFIL_SPRING=local
BD_USUARIO_ADMIN=pasanaku
BD_CLAVE_ADMIN=$(h)
BD_CLAVE=$(h)
ARCHIVOS_USUARIO=aportaya
ARCHIVOS_CLAVE=$(h)
SEGURIDAD_PIMIENTA=$(h)
WEBHOOK_SECRETO=$(h)
APORTES_WEBHOOK_SECRETO=$(h)
CERTIFICADOS_CLAVE_FIRMA=$(h)
CUENTA_PUENTE_CUSTODIA=00000000-0000-0000-0000-0000000000c0
BASE_URL_PUBLICA=http://localhost
SIN_NIT_EMISOR=1234567890
NOTIFICATION_EMAIL_PROVIDER=local
GMAIL_CLIENT_ID=
GMAIL_CLIENT_SECRET=
GMAIL_REFRESH_TOKEN=
GMAIL_FROM_EMAIL=
JWT_CLAVE_FIRMA='$("$PY" "$AQUI/clave_jwt.py")'
INVITACIONES_CLAVE=$(h)
QR_INTERNO_CLAVE=$(h)
WEB_HOSTS_PERMITIDOS=localhost
URL_APP=http://localhost
URL_BACKOFFICE=https://backoffice.ensayo.invalid
APORTAYA_CORS_ORIGENES=http://localhost
MFA_LLAVES=1:$(h)
MFA_LLAVE_VIGENTE=1
IDENTIDAD_STEP_UP_V1_HASTA=2027-12-31T00:00:00Z
ENTREGAS_STEP_UP_EXIGIDO_DESDE=2026-01-01T00:00:00Z
ENTREGAS_LLAVE_CIFRADO_CUENTAS=$(h)
SALDO_MAXIMO_BILLETERA_BOB=50000.00
SALDO_MAXIMO_BILLETERA_USD=0.01
V
}
infra() { docker compose -p aportaya-d3-infra --env-file "$ENVF" -f "$NUEVO/despliegue/ensayos/arranque/infra.yml" "$@"; }
app() { local a=$1; shift; (cd "$a" && docker compose -p aportaya-d3 --env-file "$ENVF" -f docker-compose.coolify.yml -f despliegue/ensayos/arranque/servicios.override.yml $(grep -q IDENTIDAD_INGRESOS_A_LA_VEZ docker-compose.coolify.yml && echo "-f $AQUI/identidad.override.yml") "$@"); }
clave() { grep "^$1=" "$ENVF" | cut -d= -f2-; }
pg() { docker exec -i -e PGUSER=pasanaku -e PGPASSWORD="$(clave BD_CLAVE_ADMIN)" aportaya-d3-infra-postgres-1 "$@"; }
usar() { local s; for s in esquema kong $SERVICIOS; do docker tag "aportaya/$s:$1" "aportaya/$s:test"; done; }
sanos() { docker ps --filter label=com.docker.compose.project=aportaya-d3 --filter health=healthy --format '{{.Label "com.docker.compose.service"}}' | grep -v prometheus | sort; }
arrancar() { # arbol: levanta en las olas del compose y mide hasta tener los 17 y el gateway sanos
  local t0 t; t0=$(date +%s)
  app "$1" up -d --remove-orphans > "$SAL/up-$(basename "$1").log" 2>&1 || { marca "compose up devolvio error: $(tail -1 "$SAL/up-$(basename "$1").log")"; return 1; }
  while [ "$(sanos | wc -l)" -lt 18 ]; do t=$(( $(date +%s) - t0 )); [ $t -gt 540 ] && { marca "NO llegaron a sanos en ${t}s"; break; }; sleep 3; done
  marca "   sanos: $(sanos | wc -l) de 18 en $(( $(date +%s) - t0 ))s"
  local v=''; for _ in $(seq 60); do v=$(gateway_ve "$(docker ps --filter label=com.docker.compose.project=aportaya-d3 --filter label=com.docker.compose.service=gateway --format '{{.Names}}' | head -1)"); [ "$(tail -1 <<<"$v")" = SEGUIR ] && break; sleep 5; done
  marca "   el gateway ve a todos: $(tail -1 <<<"$v") a los $(( $(date +%s) - t0 ))s"
}
# La misma comprobacion de la guia: sanos no alcanza, el gateway tarda en encontrar a uno recreado (lo vio T1).
source <(sed -n '/^gateway_ve() {/,/^}/p' "$AQUI/../GUIA-DEL-PASE.md")
# Las cuentas de servicio que exige el compose del arbol que se levanta.
cuentas() { grep -q "^CON_CUENTA_DE_SERVICIO=" "$1/despliegue/ensayos/arranque/lib.sh" || return 0; source <(sed -n '/^CON_CUENTA_DE_SERVICIO=/,/^}/p' "$1/despliegue/ensayos/arranque/lib.sh"); completar_entorno "$ENVF"; }
ejercitar() { D3_DIR=$D3_DIR "$PY" "$AQUI/ejercicio.py" "$1" "$2" 2>&1 | tee "$SAL/ejercicio-$2.txt"; }
estado() { app "$1" ps -a --format '{{.Service}} {{.Image}} {{.Status}}' | sort > "$SAL/estado-$2.txt"; docker ps -aq --filter label=com.docker.compose.project=aportaya-d3 | xargs -r docker inspect -f '{{.Name}} reinicios={{.RestartCount}} oom={{.State.OOMKilled}}' | grep -vE 'reinicios=0 oom=false' | tee "$SAL/reinicios-$2.txt"; }

# el compose de infra le pone nombre fijo a Kafka desde que se comparte con TEST; antes se llamaba como el proyecto
kafka() { docker ps --format '{{.Names}}' | grep -E '^(aportaya-kafka|aportaya-d3-infra-kafka-1)$' | head -1; }

entorno
for paso in "$@"; do case $paso in
infra) marca "infraestructura"; infra up -d 2>&1 | tail -1; infra up -d --wait postgres pgbouncer redis kafka 2>&1 | tail -1
  bash "$NUEVO/despliegue/host/crear-topicos.sh" "$(kafka)" 2>&1 | tail -2 ;;
viejo) marca "A. codigo y esquema viejos, con datos"; usar viejo; cuentas "$VIEJO"; app "$VIEJO" up --no-deps esquema 2>&1 | tail -2
  docker exec aportaya-d3-infra-postgres-1 rm -rf /sql-viejo; docker cp "$VIEJO/sql" aportaya-d3-infra-postgres-1:/sql-viejo >/dev/null
  pg psql -qd pasanaku -c "ALTER DATABASE pasanaku SET app.entorno='dev'"
  pg sh -c 'cd /sql-viejo && psql -v ON_ERROR_STOP=1 -qd pasanaku -f 61_dev/sembrar_dev.sql' > "$SAL/semillas.log" 2>&1 || marca "semillas de desarrollo: error"
  pg psql -qd pasanaku -c "ALTER DATABASE pasanaku RESET app.entorno"
  arrancar "$VIEJO"; estado "$VIEJO" viejo; ejercitar "$VIEJO" viejo ;;
pase) cuentas "$NUEVO"
  # Una cuenta del almacen por servicio, con el guion real contra el MinIO del ensayo. Se hace antes del corte, como en el pase.
  if [ -f "$NUEVO/despliegue/host/cuentas-del-almacen.sh" ]; then
    docker update --memory 2g --memory-swap 2g aportaya-d3-infra-minio-1 > /dev/null; docker start aportaya-d3-infra-minio-1 > /dev/null; sleep 5 # con 256 MB del ensayo, el guion lo deja sin memoria
    for o in crear comprobar; do ALMACEN_CONTENEDOR=aportaya-d3-infra-minio-1 bash "$NUEVO/despliegue/host/cuentas-del-almacen.sh" $o "$D3_DIR/almacen.env" > "$SAL/almacen-$o.log" 2>&1; marca "almacen, $o: $(tail -1 "$SAL/almacen-$o.log")"; done
    sed -i '/_ARCHIVOS_/d' "$ENVF"; cat "$D3_DIR/almacen.env" >> "$ENVF" # lib.sh las completa con la cuenta principal: valen las propias
  fi
  INI=$(date +%s); marca "B. PASE. Se cierra la entrada (gateway abajo): empieza el corte"
  docker stop aportaya-d3-gateway-1 >/dev/null
  t=$(date +%s%N); pg pg_dump -Fc -d pasanaku -f /tmp/pase.dump; marca "   respaldo: $(( ($(date +%s%N)-t)/1000000 )) ms, $(pg stat -c %s /tmp/pase.dump) bytes"
  usar nuevo; t=$(date +%s); app "$NUEVO" up --no-deps esquema > "$SAL/esquema-pase.log" 2>&1; marca "   trabajo de esquema: $(( $(date +%s)-t ))s; $(grep -c 'esquema: listo' "$SAL/esquema-pase.log") listo"
  t=$(date +%s); app "$VIEJO" stop -t 30 $SERVICIOS >/dev/null 2>&1; marca "   servicios viejos detenidos: $(( $(date +%s)-t ))s"
  # Con notificaciones detenido, una sola vez: los pedidos viejos de revision de cuentas no se avisan (guia, paso 5-C).
  docker exec -e KAFKA_HEAP_OPTS=-Xmx64m "$(kafka)" kafka-consumer-groups --bootstrap-server kafka:9092 --group notificaciones-avisos-de-movimientos --topic aportaya.entregas.cuenta_destino_revision_pedida --reset-offsets --to-latest --execute > "$SAL/salto-avisos.log" 2>&1; marca "   aviso de cuentas salteado: $(grep -c cuenta_destino_revision_pedida "$SAL/salto-avisos.log") particion(es)"
  arrancar "$NUEVO"; marca "   CORTE TOTAL sin contar construccion de imagenes: $(( $(date +%s)-INI ))s"
  estado "$NUEVO" nuevo; ejercitar "$NUEVO" nuevo ;;
vuelta) INI=$(date +%s); marca "C. VUELTA ATRAS: respaldo restaurado y codigo viejo"
  app "$NUEVO" stop -t 30 gateway $SERVICIOS >/dev/null 2>&1; marca "   todo detenido"
  t=$(date +%s); docker stop aportaya-d3-infra-pgbouncer-1 >/dev/null; pg dropdb --if-exists vuelta
  { pg createdb -T template0 vuelta && pg pg_restore -d vuelta --exit-on-error /tmp/pase.dump; } || { marca "   FALLA la restauracion: no se sigue"; exit 1; }
  marca "   respaldo restaurado: $(( $(date +%s)-t ))s"
  pg psql -v ON_ERROR_STOP=1 -qd postgres -c "ALTER DATABASE pasanaku RENAME TO pasanaku_pase_$(date +%H%M%S)" -c 'ALTER DATABASE vuelta RENAME TO pasanaku' || { marca "   FALLA el cambio de nombre: no se sigue"; exit 1; }
  docker start aportaya-d3-infra-pgbouncer-1 >/dev/null; infra up -d --wait pgbouncer >/dev/null 2>&1; marca "   nombres cambiados y PgBouncer arriba"
  usar viejo; arrancar "$VIEJO"; marca "   CORTE TOTAL de la vuelta atras: $(( $(date +%s)-INI ))s"
  estado "$VIEJO" vuelta; ejercitar "$VIEJO" vuelta ;;
bajar) app "$NUEVO" down -v --remove-orphans 2>&1 | tail -1; infra down -v 2>&1 | tail -1 ;;
esac; done
