#!/usr/bin/env bash
# Pruebas del vigia contra Docker REAL. La infraestructura es despliegue/host/infra-compose.yml tal cual
# (postgres, pgbouncer, redis y kafka reales). Dobles declarados: MinIO (quay.io no es accesible aqui),
# los servicios de Coolify (alpine; `identidad` es una JVM real), la cola de Coolify (un `php` falso) y el
# receptor de auditoria (un servidor HTTP que guarda lo que llega).
#
#   despliegue/host/pruebas/probar_vigia.sh <directorio-de-trabajo-nuevo>
#
# Exige las imagenes postgres:16, edoburu/pgbouncer:latest, redis:7.4.2-alpine, confluentinc/cp-kafka:7.7.1
# y alpine:3.20 ya descargadas, y que no existan contenedores aportaya-*. Al terminar DETIENE lo que
# levanto; no borra nada. NUNCA correr en un host con AportaYa de verdad.
set -euo pipefail
RAIZ=$(cd "$(dirname "$0")/../../.." && pwd)
HOSTD=$RAIZ/despliegue/host
T=$(readlink -m "${1:?falta el directorio de trabajo}")
[ ! -e "$T/host" ] || { echo "$T/host ya existe: usar un directorio nuevo"; exit 2; }
mkdir -p "$T/host/infra" "$T/host/logs" "$T/minio" "$T/coolify" "$T/receptor"

fin() {
  [ -z "${RECEPTOR:-}" ] || kill "$RECEPTOR" 2>/dev/null || true
  docker compose -f "$T/app.yml" stop -t 1 >/dev/null 2>&1 || true
  docker compose -f "$T/ajeno.yml" stop -t 1 >/dev/null 2>&1 || true
  (cd "$T/host/infra" && docker compose stop -t 5 >/dev/null 2>&1) || true
  docker stop -t 1 coolify >/dev/null 2>&1 || true
  docker compose -f "$T/web.yml" stop -t 1 >/dev/null 2>&1 || true
}
trap fin EXIT

# ------------------------------------------------------------------ montaje --
printf '#!/bin/sh\nexec sleep 1000000\n' >"$T/minio/minio"
printf '#!/bin/sh\nexit 0\n' >"$T/minio/mc"
printf 'FROM alpine:3.20\nCOPY --chmod=755 minio mc /usr/bin/\nENTRYPOINT ["/usr/bin/minio"]\n' >"$T/minio/Dockerfile"
docker build -q -t prueba/minio-doble "$T/minio" >/dev/null
# shellcheck disable=SC2016  # el $(...) lo expande el contenedor
printf '#!/bin/sh\n[ -f /tmp/rota ] && exit 1\necho "COLA=$(cat /tmp/cola 2>/dev/null || echo 0)"\n' >"$T/coolify/php"
printf 'FROM alpine:3.20\nCOPY --chmod=755 php /usr/bin/php\nCMD ["sleep","1000000"]\n' >"$T/coolify/Dockerfile"
docker build -q -t prueba/coolify-doble "$T/coolify" >/dev/null
docker tag alpine:3.20 aportaya/kong:test
docker tag alpine:3.20 aportaya/web:test
docker tag confluentinc/cp-kafka:7.7.1 aportaya/identidad:test
docker network inspect aportaya-interna >/dev/null 2>&1 || docker network create aportaya-interna >/dev/null

cp "$HOSTD/infra-compose.yml" "$T/host/infra/docker-compose.yml"
SUFIJO=$(date +%s)  # volumenes nuevos en cada corrida: la prueba cuenta filas
cat >"$T/host/infra/.env" <<EOF
INFRA_PROYECTO=pruebainfra
VOLUMEN_PG=prueba_n2_pg_$SUFIJO
VOLUMEN_MINIO=prueba_n2_minio_$SUFIJO
VOLUMEN_KAFKA=prueba_n2_kafka_$SUFIJO
KAFKA_CLUSTER_ID=aportaya-local-cluster
BD_USUARIO_ADMIN=pasanaku
BD_CLAVE_ADMIN=clave-sintetica-de-prueba
ARCHIVOS_USUARIO=sintetico
ARCHIVOS_CLAVE=clave-sintetica-archivos
IMAGEN_MINIO=prueba/minio-doble
EOF
(cd "$T/host/infra" && docker compose up -d --wait --force-recreate >/dev/null 2>&1)

SANO='healthcheck: {test: ["CMD-SHELL","test ! -f /tmp/enfermo"], interval: 2s, retries: 1, start_period: 1s}'
cat >"$T/app.yml" <<EOF
name: cooluuid123
networks: {interna: {external: true, name: aportaya-interna}}
services:
  identidad:
    image: aportaya/identidad:test
    restart: unless-stopped
    networks: [interna]
    entrypoint: ["kafka-console-consumer", "--bootstrap-server", "kafka:9092", "--topic", "prueba.n2", "--group", "identidad-prueba"]
    $SANO
  aportes: {image: alpine:3.20, restart: unless-stopped, init: true, command: [sleep, "1000000"], $SANO}
  gateway: {image: aportaya/kong:test, restart: unless-stopped, init: true, command: [sleep, "1000000"], $SANO}
EOF
cat >"$T/ajeno.yml" <<EOF
name: otroproyecto
services:
  gateway: {image: alpine:3.20, restart: "no", init: true, command: [sleep, "1000000"], $SANO}
  aportes: {image: alpine:3.20, restart: "no", init: true, command: [sleep, "1000000"], $SANO}
  kafka: {image: alpine:3.20, restart: "no", init: true, command: [sleep, "1000000"], $SANO}
  web: {image: alpine:3.20, restart: "no", init: true, command: [sleep, "1000000"]}
EOF
cat >"$T/web.yml" <<EOF
name: frontuuid456
services:
  web: {image: aportaya/web:test, restart: unless-stopped, init: true, command: [sleep, "1000000"]}
EOF
docker exec aportaya-kafka kafka-topics --bootstrap-server kafka:9092 --create --if-not-exists --topic prueba.n2 >/dev/null
docker compose -f "$T/app.yml" up -d --wait --force-recreate >/dev/null 2>&1
docker compose -f "$T/ajeno.yml" up -d --wait --force-recreate >/dev/null 2>&1
docker compose -f "$T/web.yml" up -d --force-recreate >/dev/null 2>&1
AJENO_APORTES=$(docker compose -f "$T/ajeno.yml" ps -q aportes)
AJENO_GW=$(docker compose -f "$T/ajeno.yml" ps -q gateway)
AJENO_KAFKA=$(docker compose -f "$T/ajeno.yml" ps -q kafka)
AJENO_WEB=$(docker compose -f "$T/ajeno.yml" ps -q web)
docker stop -t 1 "$AJENO_WEB" >/dev/null
docker stop -t 1 "$AJENO_APORTES" >/dev/null           # apagado: no se debe arrancar
docker exec "$AJENO_GW" touch /tmp/enfermo             # unhealthy: no se debe reiniciar
if docker inspect coolify >/dev/null 2>&1; then docker start coolify >/dev/null; else docker run -d --name coolify prueba/coolify-doble >/dev/null; fi
# El contenedor puede venir de otra prueba (probar_reconstruir.sh le deja su propio php): se instala el de esta.
chmod +x "$T/coolify/php"
docker cp "$T/coolify/php" coolify:/usr/bin/php
docker exec coolify sh -c 'echo 0 >/tmp/cola'
ANTES_AJENOS=$(docker inspect -f '{{.Name}} {{.State.Status}} {{.State.StartedAt}} {{.HostConfig.RestartPolicy.Name}}' "$AJENO_APORTES" "$AJENO_GW" "$AJENO_KAFKA" "$AJENO_WEB")

id_de() { case $1 in aportaya-*) echo "$1" ;; *) docker compose -f "$T/app.yml" ps -aq "$1" ;; esac; }
ins() { docker inspect -f "$1" "$(id_de "$2")"; }
estado() { ins '{{.State.Status}}' "$1"; }
salud() { ins '{{.State.Health.Status}}' "$1"; }
inicio() { ins '{{.State.StartedAt}}' "$1"; }
esperar() { # servicio salud [segundos]
  local limite=$(($(date +%s) + ${3:-180}))
  until [ "$(salud "$1")" = "$2" ]; do
    [ "$(date +%s)" -lt "$limite" ] || { echo "FAIL $1 no llego a $2"; exit 1; }
    sleep 2
  done
}

# Receptor de auditoria de mentira: guarda cada cuerpo, una linea por aviso.
python3 -c '
import http.server, sys
class H(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        cuerpo = self.rfile.read(int(self.headers["Content-Length"]))
        open(sys.argv[1], "ab").write(self.path.encode() + b" " + cuerpo + b"\n")
        self.send_response(201); self.end_headers()
    def log_message(self, *a): pass
http.server.HTTPServer(("127.0.0.1", 18765), H).serve_forever()
' "$T/receptor/recibido.txt" &
RECEPTOR=$!

export APORTAYA_RAIZ=$T/host VIGIA_ENV=/dev/null VIGIA_SERVICIOS="identidad aportes gateway"
export VIGIA_REGISTRAR=$HOSTD/registrar-operacion.sh APORTAYA_REGISTRO_URL=http://127.0.0.1:18765
export APORTAYA_OPERACION_SECRETO_DE_REGISTRO=secreto-sintetico-de-prueba
export VIGIA_CADA_PROFUNDO=999999 VIGIA_UNHEALTHY_SEG=0 VIGIA_ESPERA_BASE=0 VIGIA_ESPERA_FASE=60 VIGIA_CARGA_MAX=1000
export no_proxy=127.0.0.1,localhost

N=0
nuevo_estado() { # cada caso arranca con los frenos en cero (directorio nuevo, no se borra nada)
  N=$((N + 1))
  export VIGIA_DIR=$T/host/vigia-$N VIGIA_LOG=$T/host/logs/vigia-$N.log
  mkdir -p "$VIGIA_DIR"
  date +%s >"$VIGIA_DIR/ultimo-profundo"
  echo; echo "=== $N. $1"
}
vigia() { "$HOSTD/vigia.sh" "$@" 2>&1 | sed 's/^/    | /'; }
FALLOS=0
exigir() { # descripcion comando...
  local d=$1; shift
  if "$@"; then echo "PASS $d"; else echo "FAIL $d"; FALLOS=$((FALLOS + 1)); fi
}
igual() { [ "$1" = "$2" ]; }
distinto() { [ "$1" != "$2" ]; }
en_log() { grep -qE "$1" "$VIGIA_LOG"; }
sin_log() { ! grep -qE "$1" "$VIGIA_LOG"; }

# -------------------------------------------------------------------- casos --
nuevo_estado "inventario en seco"
vigia --inventario
inv=$("$HOSTD/vigia.sh" --inventario)
exigir "ve los cinco de infraestructura, el front y los tres servicios" igual "$(grep -c '^fase' <<<"$inv")" 9
exigir "ningun contenedor de otro proyecto en el inventario" igual "$(docker compose -f "$T/ajeno.yml" ps -aq | while read -r i; do grep -c "$i" <<<"$inv" || true; done | paste -sd+ | bc)" 0

inv=$(VIGIA_INFRA_DIR="/otra-carpeta $T/host/infra" "$HOSTD/vigia.sh" --inventario)
exigir "acepta la infraestructura repartida en varias carpetas" igual "$(grep -c '^fase 1' <<<"$inv")" 5
inv=$(VIGIA_INFRA_DIR="/otra-carpeta" "$HOSTD/vigia.sh" --inventario)
exigir "ignora la infraestructura de una carpeta no declarada" igual "$(grep -c '^IGNORADO' <<<"$inv")" 5

nuevo_estado "todo sano: no toca nada"
a=$(inicio gateway)$(inicio aportaya-kafka)
vigia
exigir "nada se reinicio" igual "$(inicio gateway)$(inicio aportaya-kafka)" "$a"

nuevo_estado "apagados a mano (docker stop): arranca en orden"
for s in gateway aportes identidad; do docker stop -t 2 "$(id_de $s)" >/dev/null; done
docker stop -t 10 aportaya-kafka aportaya-redis >/dev/null
vigia
for s in aportaya-kafka aportaya-redis identidad aportes gateway; do exigir "$s volvio a correr" igual "$(estado $s)" running; done
orden=$(for s in aportaya-redis identidad aportes gateway; do echo "$(inicio $s) $s"; done | sort | awk '{print $2}' | paste -sd' ')
exigir "orden infraestructura -> identidad -> resto -> gateway ($orden)" igual "$orden" "aportaya-redis identidad aportes gateway"
exigir "aviso en bitacora" en_log "ALERTA apagado gateway"
docker compose -f "$T/web.yml" stop -t 1 >/dev/null 2>&1; vigia
exigir "el front (otra aplicacion de Coolify) tambien vuelve" igual "$(docker inspect -f '{{.State.Status}}' "$(docker compose -f "$T/web.yml" ps -aq web)")" running
esperar aportaya-kafka healthy; esperar identidad healthy

nuevo_estado "unhealthy de menos de VIGIA_UNHEALTHY_SEG: todavia no"
docker exec "$(id_de aportes)" touch /tmp/enfermo; esperar aportes unhealthy
a=$(inicio aportes)
VIGIA_UNHEALTHY_SEG=3600 vigia
exigir "no se reinicia antes de tiempo" igual "$(inicio aportes)" "$a"

nuevo_estado "dos enfermos: de a UNO, con volcado de hilos de la JVM"
docker exec "$(id_de identidad)" touch /tmp/enfermo; esperar identidad unhealthy
a=$(inicio aportes) b=$(inicio identidad)
vigia
exigir "identidad (fase 2) se reinicio primero" distinto "$(inicio identidad)" "$b"
exigir "aportes espera su turno" igual "$(inicio aportes)" "$a"
volcado=$(find "$VIGIA_DIR/volcados" -name 'identidad-*' | head -n1)
exigir "hay volcado de hilos" grep -q 'Full thread dump' "${volcado:-/dev/null}"
exigir "el volcado es solo de pilas (empieza en 'Full thread dump')" grep -q '^Full thread dump' <(head -n1 "${volcado:-/dev/null}")
# el reinicio conserva el sistema de archivos: la marca de enfermo se quita a mano
docker exec "$(id_de identidad)" sh -c 'mv /tmp/enfermo /tmp/curado' 2>/dev/null || true
esperar identidad healthy
vigia
exigir "en la pasada siguiente le toca a aportes" distinto "$(inicio aportes)" "$a"
exigir "a un proceso que no es JVM no se le manda SIGQUIT" sin_log "volcado de hilos de aportes"
docker exec "$(id_de aportes)" mv /tmp/enfermo /tmp/curado
esperar aportes healthy

nuevo_estado "servicio COLGADO (SIGSTOP al broker real)"
a=$(inicio aportaya-kafka)
kill -STOP "$(ins '{{.State.Pid}}' aportaya-kafka)"
t0=$(date +%s); esperar aportaya-kafka unhealthy 300
echo "    broker colgado marcado unhealthy a los $(($(date +%s) - t0)) s"
vigia
exigir "el broker colgado se reinicio" distinto "$(inicio aportaya-kafka)" "$a"
esperar aportaya-kafka healthy
exigir "y vuelve healthy" igual "$(salud aportaya-kafka)" healthy

nuevo_estado "politica de reinicio cambiada en caliente"
docker update --restart=no aportaya-kafka >/dev/null
vigia
exigir "repone unless-stopped" igual "$(ins '{{.HostConfig.RestartPolicy.Name}}' aportaya-kafka)" unless-stopped
exigir "y lo avisa" en_log "ALERTA politica aportaya-kafka: restart=no"

nuevo_estado "tope de reinicios por hora"
export VIGIA_MAX_POR_HORA=2
for i in 1 2 3; do docker stop -t 1 "$(id_de aportes)" >/dev/null; vigia; echo "    intento $i: $(estado aportes)"; done
exigir "el tercero ya no se arranca" igual "$(estado aportes)" exited
exigir "y avisa el tope" en_log "ALERTA tope aportes"
unset VIGIA_MAX_POR_HORA; docker start "$(id_de aportes)" >/dev/null

nuevo_estado "espera creciente"
export VIGIA_ESPERA_BASE=3600
docker stop -t 1 "$(id_de aportes)" >/dev/null; vigia; exigir "el primero es inmediato" igual "$(estado aportes)" running
docker stop -t 1 "$(id_de aportes)" >/dev/null; vigia; exigir "el segundo espera" igual "$(estado aportes)" exited
export VIGIA_ESPERA_BASE=0; docker start "$(id_de aportes)" >/dev/null

nuevo_estado "mantenimiento"
touch "$VIGIA_DIR/mantenimiento"
docker stop -t 1 "$(id_de gateway)" >/dev/null; vigia
exigir "con el interruptor global no arranca" igual "$(estado gateway)" exited
nuevo_estado "mantenimiento de un solo servicio"
mkdir -p "$VIGIA_DIR/mantenimiento.d"; touch "$VIGIA_DIR/mantenimiento.d/gateway"
docker stop -t 1 "$(id_de aportes)" >/dev/null; vigia
exigir "gateway sigue apagado a proposito" igual "$(estado gateway)" exited
exigir "los demas si se arrancan" igual "$(estado aportes)" running
docker start "$(id_de gateway)" >/dev/null

nuevo_estado "despliegue en curso segun la cola de Coolify"
docker exec coolify sh -c 'echo 1 >/tmp/cola'
docker stop -t 1 "$(id_de aportes)" >/dev/null; vigia
exigir "no actua" igual "$(estado aportes)" exited
exigir "lo dice" en_log "despliegue en curso"
docker exec coolify sh -c 'echo 0 >/tmp/cola'

nuevo_estado "lock del autodespliegue tomado"
flock "$APORTAYA_RAIZ/reconstruir.lock" sleep 20 &
L=$!; sleep 1; vigia
exigir "no actua mientras construye" igual "$(estado aportes)" exited
wait "$L"
vigia
exigir "y actua al liberarse" igual "$(estado aportes)" running

nuevo_estado "carga por encima del tope"
echo "50.00 40 30 1/1 1" >"$T/loadavg"
docker stop -t 1 "$(id_de aportes)" >/dev/null
VIGIA_LOADAVG=$T/loadavg VIGIA_CARGA_MAX=18 vigia
exigir "no actua" igual "$(estado aportes)" exited
exigir "lo avisa" en_log "ALERTA carga"

nuevo_estado "no se puede leer la cola de Coolify: solo infraestructura"
docker exec coolify touch /tmp/rota
docker stop -t 5 aportaya-redis >/dev/null; vigia
exigir "la infraestructura vuelve" igual "$(estado aportaya-redis)" running
exigir "los servicios de Coolify no se tocan" igual "$(estado aportes)" exited
docker exec coolify mv /tmp/rota /tmp/sana; docker start "$(id_de aportes)" >/dev/null

nuevo_estado "falta el contenedor de un servicio"
VIGIA_SERVICIOS="identidad aportes gateway tarifas" vigia
exigir "avisa que no existe" en_log "ALERTA falta tarifas"

nuevo_estado "outbox, grupos de Kafka y despliegue fallido"
esquemas=$(grep -oE 'CREATE TABLE IF NOT EXISTS [a-z_]+\.evento_dominio' "$RAIZ/sql/15_infra/mensajeria.sql" | awk '{print $NF}' | cut -d. -f1)
{ for e in $esquemas; do echo "CREATE SCHEMA IF NOT EXISTS $e;"; done; cat "$RAIZ/sql/15_infra/mensajeria.sql"
  cat <<'SQL'
INSERT INTO aportes.evento_dominio (tipo, agregado, agregado_id, payload, correlation_id, ocurrido_en, estado)
VALUES ('sintetico','x',gen_random_uuid(),'{"secreto":"NO-DEBE-SALIR"}',gen_random_uuid(), now() - interval '2 hours','PENDIENTE');
INSERT INTO grupos.evento_dominio (tipo, agregado, agregado_id, payload, correlation_id, estado)
VALUES ('sintetico','x',gen_random_uuid(),'{}',gen_random_uuid(),'FALLIDO');
INSERT INTO tarifas.evento_dominio (tipo, agregado, agregado_id, payload, correlation_id, estado)
VALUES ('sintetico','x',gen_random_uuid(),'{}',gen_random_uuid(),'PENDIENTE');
SQL
} | docker exec -i aportaya-postgres psql -q -v ON_ERROR_STOP=1 -U pasanaku -d pasanaku >/dev/null 2>&1
echo hola | docker exec -i aportaya-kafka kafka-console-producer --bootstrap-server kafka:9092 --topic prueba.n2
docker exec aportaya-kafka kafka-console-consumer --bootstrap-server kafka:9092 --topic prueba.n2 --group grupo-abandonado --from-beginning --max-messages 1 >/dev/null 2>&1
echo "abc1234: aportaya/web:test" >"$APORTAYA_RAIZ/ultimo-fallido"
echo "abc1234 $(($(date +%s) - 7200))" >"$APORTAYA_RAIZ/esquema-adelantado"
VIGIA_CADA_PROFUNDO=0 vigia
exigir "outbox PENDIENTE viejo" en_log "ALERTA outbox aportes: 1 eventos"
exigir "outbox FALLIDO" en_log "ALERTA outbox grupos: 1 eventos"
exigir "un PENDIENTE reciente no se avisa" sin_log "ALERTA outbox tarifas"
exigir "grupo sin consumidor" en_log "ALERTA sin_consumidor grupo-abandonado"
exigir "despliegue fallido" en_log "ALERTA despliegue abc1234"
exigir "esquema adelantado" en_log "ALERTA esquema abc1234"
exigir "el payload del outbox no sale en la bitacora" sin_log "NO-DEBE-SALIR"
n1=$(grep -c ALERTA "$VIGIA_LOG")
VIGIA_CADA_PROFUNDO=0 vigia
exigir "el mismo aviso no se repite en la hora" igual "$(grep -c ALERTA "$VIGIA_LOG")" "$n1"

nuevo_estado "el canal de aviso: registrar-operacion.sh real"
echo
contrato() {
python3 - "$T/receptor/recibido.txt" "$APORTAYA_OPERACION_SECRETO_DE_REGISTRO" <<'PY'
import hashlib, hmac, json, sys
lineas = [x for x in open(sys.argv[1], encoding="utf-8").read().splitlines() if x]  # curl manda un salto final
assert lineas, "no llego ningun aviso"
for linea in lineas:
    ruta, cuerpo = linea.split(" ", 1)
    assert ruta == "/api/v1/plataforma/despliegues/registros", ruta
    d = json.loads(cuerpo)
    assert d["firma"] == hmac.new(sys.argv[2].encode(), d["cargaUtil"].encode(), hashlib.sha256).hexdigest()
    c = json.loads(d["cargaUtil"])
    assert c["resultado"] == "FALLIDO" and c["origen"] == "AUTODESPLIEGUE" and c["desplegadoPor"].startswith("vigia: ")
    assert len(c["claveEvento"]) <= 120 and len(c["servicio"]) <= 60 and len(c["desplegadoPor"]) <= 120
    assert "NO-DEBE-SALIR" not in linea and "clave-sintetica" not in linea
print(f"    {len(lineas)} avisos recibidos; ejemplo: {json.loads(json.loads(lineas[0].split(' ', 1)[1])['cargaUtil'])['desplegadoPor']}")
PY
}
exigir "cada aviso es JSON valido, firmado y dentro del contrato" contrato

echo
echo "=== contenedores de OTRO proyecto, antes y despues"
DESPUES_AJENOS=$(docker inspect -f '{{.Name}} {{.State.Status}} {{.State.StartedAt}} {{.HostConfig.RestartPolicy.Name}}' "$AJENO_APORTES" "$AJENO_GW" "$AJENO_KAFKA" "$AJENO_WEB")
printf '    %s\n' "$DESPUES_AJENOS"
exigir "apagado, enfermo y sano ajenos: estado, arranque y politica intactos" igual "$DESPUES_AJENOS" "$ANTES_AJENOS"
echo
echo "fallos: $FALLOS"
[ "$FALLOS" = 0 ]
