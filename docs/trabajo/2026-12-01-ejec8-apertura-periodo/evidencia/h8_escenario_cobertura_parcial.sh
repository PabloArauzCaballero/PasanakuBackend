#!/usr/bin/env bash
# EJEC8 H8 · R8-20 / R8-21 sobre el stack real del ensayo (despues del recorrido). Solo ids y conteos.
#  R8-20: el periodo 3 abre y su aviso genera las 3 cuotas; ANTES de que la reconciliacion lo vea se borra una (inyeccion de
#         falla en la base DESCARTABLE del ensayo: equivale a un aviso que llego con menos cupos que los ocupados). La
#         reconciliacion de grupos tiene que ver 2 de 3, re-avisar, y aportes generar SOLO la que falta.
#  R8-21: despues queda confirmado (cuotas_confirmadas = 3) y las vueltas siguientes no vuelven a preguntar por el.
set -u
q() { docker exec aportaya-postgres psql -U pasanaku -d pasanaku -tAc "$1"; }
log() { echo "[$(date -u +%H:%M:%S)] $*"; }
esperar() { local cond="$1" tope="$2"; for _ in $(seq 1 "$tope"); do [ "$(q "$cond")" = t ] && return 0; sleep 2; done; return 1; }
vueltas() { docker logs aportaya-grupos 2>&1 | grep -c "reconciliacion de cuotas OK"; }
TIPO=grupos.periodo_abierto
G=$(q "select g.id from grupos.grupo g join grupos.periodo p on p.grupo_id=g.id and p.numero=3 and p.estado='PROGRAMADO'
       where g.nombre like 'Ciclo central%' order by g.fecha_inicio desc limit 1")
P3=$(q "select id from grupos.periodo where grupo_id='$G' and numero=3")
cuotas() { q "select count(*) from aportes.obligacion_aporte where periodo_id='$P3' and estado<>'ANULADO'"; }
log "grupo $G · periodo 3 $P3 · cuotas antes: $(cuotas) · cupos ocupados: $(q "select count(*) from grupos.cupo where grupo_id='$G' and estado='OCUPADO' and participante_id is not null")"
log "1. doble del reloj: el calendario entero se corre para que el periodo 3 empiece hoy (America/La_Paz)"
q "UPDATE grupos.periodo p SET fecha_inicio=p.fecha_inicio-d.dias, fecha_limite_pago=p.fecha_limite_pago-d.dias,
     fecha_fin_gracia=p.fecha_fin_gracia-d.dias, fecha_entrega_prevista=p.fecha_entrega_prevista-d.dias
   FROM (SELECT fecha_inicio-(now() AT TIME ZONE 'America/La_Paz')::date AS dias FROM grupos.periodo WHERE id='$P3') d
   WHERE p.grupo_id='$G'" >/dev/null
esperar "select estado='ABIERTO' from grupos.periodo where id='$P3'" 60 && log "   periodo 3 ABIERTO por el trabajo de grupos"
esperar "select count(*)=3 from aportes.obligacion_aporte where periodo_id='$P3'" 60 && log "   el aviso genero $(cuotas) cuotas"
log "2. INYECCION DE FALLA: se borra una cuota antes de que la reconciliacion mire (margen del ensayo: 1 minuto)"
q "DELETE FROM aportes.obligacion_aporte WHERE id = (SELECT id FROM aportes.obligacion_aporte WHERE periodo_id='$P3' ORDER BY cupo_id LIMIT 1)" >/dev/null
log "   cuotas: $(cuotas) de 3 · marca de confirmado: '$(q "select cuotas_confirmadas from grupos.periodo where id='$P3'")'"
log "3. se espera a la reconciliacion (segundo 45 de cada minuto)"
esperar "select count(*)=3 from aportes.obligacion_aporte where periodo_id='$P3'" 150 && log "   cuotas del periodo 3: $(cuotas)"
docker logs aportaya-grupos 2>&1 | tr '%' '\n' | grep -E "R8-20 · periodo $P3" | cut -c1-240 | tail -2
log "4. confirmado: se espera la marca"
esperar "select cuotas_confirmadas=3 from grupos.periodo where id='$P3'" 150 && log "   cuotas_confirmadas=$(q "select cuotas_confirmadas from grupos.periodo where id='$P3'") en $(q "select cuotas_confirmadas_en is not null from grupos.periodo where id='$P3'")"
log "5. dos vueltas mas: ninguna consulta a aportes (todo confirmado)"
m0=$(vueltas); for _ in $(seq 1 75); do [ "$(vueltas)" -ge $((m0 + 2)) ] && break; sleep 2; done
docker logs aportaya-grupos 2>&1 | tr '%' '\n' | grep -E "reconciliacion de cuotas (OK|en ERROR|CORTADA)" | sed -E 's/^n//' | cut -c1-260 | tail -4
log "RESULTADO periodo 3: cuotas=$(cuotas) cupos_distintos=$(q "select count(distinct cupo_id) from aportes.obligacion_aporte where periodo_id='$P3'") generaciones=$(q "select count(*) from aportes.evento_dominio where agregado_id='$P3' and tipo='aportes.obligaciones_generadas'") avisos_periodo_abierto=$(q "select count(*) from grupos.evento_dominio where agregado_id='$P3' and tipo='$TIPO'") confirmadas=$(q "select cuotas_confirmadas from grupos.periodo where id='$P3'")"
log "periodos ABIERTO sin confirmar en todo grupos: $(q "select count(*) from grupos.periodo where estado='ABIERTO' and cuotas_confirmadas is null")"
