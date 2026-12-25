#!/usr/bin/env bash
# EJEC8 H7 · R8-18 sobre el stack real del ensayo: el aviso de apertura se pierde (listener sin permiso) Y se borra del broker
# (kafka-delete-records), y la reconciliacion de grupos contra la API de aportes lo cierra. Solo ids y conteos.
set -u
q() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc "$1"; }
log() { echo "[$(date -u +%H:%M:%S)] $*"; }
esperar() { local cond="$1" tope="$2"; for _ in $(seq 1 "$tope"); do [ "$(q "$cond")" = t ] && return 0; sleep 2; done; return 1; }
T=aportaya.grupos.periodo_abierto
TIPO=grupos.periodo_abierto
G=$(q "select g.id from grupos.grupo g join grupos.periodo p on p.grupo_id=g.id and p.numero=3 and p.estado='PROGRAMADO'
       where g.nombre like 'Ciclo central%' order by g.fecha_inicio desc limit 1")
P3=$(q "select id from grupos.periodo where grupo_id='$G' and numero=3")
cuotas() { q "select count(*) from aportes.obligacion_aporte where periodo_id='$P3'"; }
log "grupo $G · periodo 3 $P3 · cuotas antes: $(cuotas)"
log "1. se quita a svc_aportes el INSERT sobre aportes.evento_consumido (el listener va a fallar)"
q "REVOKE INSERT ON aportes.evento_consumido FROM svc_aportes" >/dev/null
log "2. doble del reloj: el calendario entero se corre para que el periodo 3 empiece hoy (America/La_Paz)"
q "UPDATE grupos.periodo p SET fecha_inicio=p.fecha_inicio-d.dias, fecha_limite_pago=p.fecha_limite_pago-d.dias,
     fecha_fin_gracia=p.fecha_fin_gracia-d.dias, fecha_entrega_prevista=p.fecha_entrega_prevista-d.dias
   FROM (SELECT fecha_inicio-(now() AT TIME ZONE 'America/La_Paz')::date AS dias FROM grupos.periodo WHERE id='$P3') d
   WHERE p.grupo_id='$G'" >/dev/null
esperar "select estado='ABIERTO' from grupos.periodo where id='$P3'" 60 && log "   periodo 3 ABIERTO por el trabajo de grupos; aviso $(q "select estado from grupos.evento_dominio where agregado_id='$P3' and tipo='$TIPO'")"
n0=$(docker logs aportaya-aportes 2>&1 | grep -c "exhausted for $T")
for _ in $(seq 1 40); do [ "$(docker logs aportaya-aportes 2>&1 | grep -c "exhausted for $T")" -gt "$n0" ] && break; sleep 2; done
log "3. el listener agoto el backoff: $(docker logs aportaya-aportes 2>&1 | tr '%' '\n' | grep -o "attempts=4} exhausted for $T[^ ]*" | tail -1)"
log "   cuotas del periodo 3: $(cuotas)"
log "4. se BORRA el aviso del broker (kafka-delete-records hasta el final de cada particion)"
FIN=$(docker exec aportaya-kafka kafka-get-offsets --bootstrap-server kafka:9092 --topic $T --time -1 2>/dev/null)
python3 - "$FIN" > /tmp/borrar.json <<'PY'
import json,sys
parts=[l.split(":") for l in sys.argv[1].split() if l.count(":")==2]
print(json.dumps({"version":1,"partitions":[{"topic":p[0],"partition":int(p[1]),"offset":int(p[2])} for p in parts]}))
PY
docker cp /tmp/borrar.json aportaya-kafka:/tmp/borrar.json >/dev/null
docker exec aportaya-kafka kafka-delete-records --bootstrap-server kafka:9092 --offset-json-file /tmp/borrar.json 2>&1 | grep -iv "^$" | tail -2
log "   avisos que el broker todavia entrega desde el principio: $(docker exec aportaya-kafka kafka-console-consumer --bootstrap-server kafka:9092 --topic $T --from-beginning --timeout-ms 5000 2>/dev/null | grep -c periodoId)"
log "   inicio y fin del topico: $(docker exec aportaya-kafka kafka-get-offsets --bootstrap-server kafka:9092 --topic $T --time -2 2>/dev/null | tr '\n' ' ') / $(echo $FIN | tr '\n' ' ')"
log "5. se restaura el permiso; cuotas: $(q "GRANT INSERT ON aportes.evento_consumido TO svc_aportes" >/dev/null; cuotas) (nadie va a reintentar y el aviso ya no existe en el broker)"
log "6. se espera a la reconciliacion de cuotas de grupos (segundo 45 de cada minuto en el ensayo; margen 1 minuto)"
esperar "select count(*)>=3 from aportes.obligacion_aporte where periodo_id='$P3'" 120 && log "   cuotas del periodo 3: $(cuotas)"
docker logs aportaya-grupos 2>&1 | tr '%' '\n' | grep -E "R8-18 · (periodo $P3|reconciliacion de cuotas)" | sed -E 's/^n//' | cut -c1-260 | tail -3
log "7. una vuelta mas no tiene que re-avisar nada"
m0=$(docker logs aportaya-grupos 2>&1 | grep -c "reconciliacion de cuotas OK")
for _ in $(seq 1 45); do [ "$(docker logs aportaya-grupos 2>&1 | grep -c 'reconciliacion de cuotas OK')" -gt "$m0" ] && break; sleep 2; done
docker logs aportaya-grupos 2>&1 | tr '%' '\n' | grep "reconciliacion de cuotas OK" | sed -E 's/^n//' | cut -c1-260 | tail -1
log "RESULTADO periodo 3: cuotas=$(cuotas) cupos_distintos=$(q "select count(distinct cupo_id) from aportes.obligacion_aporte where periodo_id='$P3'") generaciones=$(q "select count(*) from aportes.evento_dominio where agregado_id='$P3' and tipo='aportes.obligaciones_generadas'") avisos_periodo_abierto=$(q "select count(*) from grupos.evento_dominio where agregado_id='$P3' and tipo='$TIPO'")"
