#!/usr/bin/env bash
# EJEC8 H6 · reproduce el escenario R8-13 de REV-8 sobre el stack real del ensayo y muestra la reconciliacion.
# Requiere el stack de despliegue/ensayos/ciclo_central_stack.sh (cron de apertura y de reconciliacion cada minuto) y un
# recorrido ya corrido (un grupo "Ciclo central" con el periodo 3 PROGRAMADO). Solo ids y conteos: sin datos de personas.
set -u
q() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc "$1"; }
log() { echo "[$(date -u +%H:%M:%S)] $*"; }
esperar() { local cond="$1" tope="$2"; for _ in $(seq 1 "$tope"); do [ "$(q "$cond")" = t ] && return 0; sleep 2; done; return 1; }
G=$(q "select g.id from grupos.grupo g join grupos.periodo p on p.grupo_id=g.id and p.numero=3 and p.estado='PROGRAMADO'
       where g.nombre like 'Ciclo central%' order by g.fecha_inicio desc limit 1")
P3=$(q "select id from grupos.periodo where grupo_id='$G' and numero=3")
log "grupo $G · periodo 3 $P3 · cuotas antes: $(q "select count(*) from aportes.obligacion_aporte where periodo_id='$P3'")"
log "1. se quita a svc_aportes el INSERT sobre aportes.evento_consumido (como REV-8)"
q "REVOKE INSERT ON aportes.evento_consumido FROM svc_aportes" >/dev/null
log "2. doble del reloj: el calendario entero se corre para que el periodo 3 empiece hoy (America/La_Paz)"
q "UPDATE grupos.periodo p SET fecha_inicio=p.fecha_inicio-d.dias, fecha_limite_pago=p.fecha_limite_pago-d.dias,
     fecha_fin_gracia=p.fecha_fin_gracia-d.dias, fecha_entrega_prevista=p.fecha_entrega_prevista-d.dias
   FROM (SELECT fecha_inicio-(now() AT TIME ZONE 'America/La_Paz')::date AS dias FROM grupos.periodo WHERE id='$P3') d
   WHERE p.grupo_id='$G'" >/dev/null
esperar "select estado='ABIERTO' from grupos.periodo where id='$P3'" 60 && log "   periodo 3 ABIERTO por el trabajo de grupos"
log "   evento: $(q "select estado from grupos.evento_dominio where agregado_id='$P3' and tipo='grupos.periodo_abierto'")"
log "3. se espera a que el manejador de errores de la plataforma agote el backoff del listener"
for _ in $(seq 1 60); do docker logs aportaya-aportes 2>&1 | grep -q "exhausted for aportaya.grupos.periodo_abierto" && break; sleep 2; done
docker logs aportaya-aportes 2>&1 | tr '%' '\n' | grep -o "[0-9:. -]*\[[^]]*\] ERROR o.s.k.listener.DefaultErrorHandler.\{0,60\}exhausted for aportaya.grupos.periodo_abierto[^ ]*" | tail -1
log "   lag del listener: $(docker exec aportaya-kafka kafka-consumer-groups --bootstrap-server kafka:9092 --describe --group aportes-periodo-abierto 2>/dev/null | awk '/periodo_abierto/{print "offset="$4" fin="$5" lag="$6}')"
log "   cuotas del periodo 3 con el permiso quitado: $(q "select count(*) from aportes.obligacion_aporte where periodo_id='$P3'")"
log "4. se restaura el permiso"
q "GRANT INSERT ON aportes.evento_consumido TO svc_aportes" >/dev/null
log "   cuotas del periodo 3 al restaurar: $(q "select count(*) from aportes.obligacion_aporte where periodo_id='$P3'") (el listener ya no lo va a reintentar)"
log "5. se espera a la reconciliacion de periodos abiertos (cron del ensayo: segundo 30 de cada minuto)"
esperar "select count(*)>=3 from aportes.obligacion_aporte where periodo_id='$P3'" 75 && log "   cuotas del periodo 3: $(q "select count(*) from aportes.obligacion_aporte where periodo_id='$P3'")"
docker logs aportaya-aportes 2>&1 | tr '%' '\n' | grep -o "R8-13 · periodo $P3 recuperado.*" | tail -1
log "6. se espera una vuelta mas: no tiene que crear nada"
n0=$(docker logs aportaya-aportes 2>&1 | tr '%' '\n' | grep -c "reconciliacion de periodos abiertos OK")
for _ in $(seq 1 45); do [ "$(docker logs aportaya-aportes 2>&1 | tr '%' '\n' | grep -c 'reconciliacion de periodos abiertos OK')" -gt "$n0" ] && break; sleep 2; done
docker logs aportaya-aportes 2>&1 | tr '%' '\n' | grep -o "[0-9:. -]*\[[^]]*\] INFO.\{0,60\}reconciliacion de periodos abiertos OK.*" | tail -2
log "RESULTADO periodo 3: cuotas=$(q "select count(*) from aportes.obligacion_aporte where periodo_id='$P3'") cupos_distintos=$(q "select count(distinct cupo_id) from aportes.obligacion_aporte where periodo_id='$P3'") generaciones=$(q "select count(*) from aportes.evento_dominio where agregado_id='$P3' and tipo='aportes.obligaciones_generadas'") marca=$(q "select count(*) from aportes.evento_consumido where consumidor='aportes.periodo-abierto' and id_evento=(select id from grupos.evento_dominio where agregado_id='$P3' and tipo='grupos.periodo_abierto')")"
