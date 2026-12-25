#!/usr/bin/env bash
# Con el broker nuevo y los 17 servicios: vuelve a publicar TODOS los eventos ya emitidos (base descartable) y mira que lleguen.
# Los lectores ya los conocen: ademas demuestra que un mensaje repetido no mueve plata dos veces.
set -uo pipefail
K=aportaya-d3-infra-kafka-1; P=aportaya-d3-infra-postgres-1
q() { docker exec -i $P psql -U pasanaku -d pasanaku -X -tA -v ON_ERROR_STOP=1; }
E=$(echo "select table_schema from information_schema.tables where table_name='evento_dominio' order by 1" | q)
estados() { for e in $E; do echo "select '$e', estado, count(*) from $e.evento_dominio group by 2;"; done | q; }
msj() { docker exec -e KAFKA_HEAP_OPTS=-Xmx128m $K kafka-get-offsets --bootstrap-server kafka:9092 2>/dev/null | awk -F: '{if ($1 ~ /DLT$/) d+=$3; else n+=$3} END {print n+0, d+0}'; }
mayor() { echo "select (select count(*) from nucleo_financiero.asiento_contable), (select count(*) from nucleo_financiero.movimiento_contable), (select coalesce(sum(debe),0)-coalesce(sum(haber),0) from nucleo_financiero.movimiento_contable), (select count(*) from nucleo_financiero.movimiento_billetera), (select coalesce(sum(saldo_disponible),0) from nucleo_financiero.cuenta_billetera)" | q; }
echo "broker: $(docker inspect -f '{{.Config.Image}}' $K)"
A=$(msj); MA=$(mayor); echo "antes: mensajes y colas de error: $A; asientos|movimientos|debe-haber|movs. billetera|saldo: $MA"
N=$(for e in $E; do echo "with x as (update $e.evento_dominio set estado='PENDIENTE', publicado_en=null, intentos=0, tomado_en=null, tomado_por=null, proximo_intento_en=null where estado='PUBLICADO' returning 1) select '$e', count(*) from x;"; done | q)
echo "$N" | grep -v '|0$'; T=$(echo "$N" | awk -F'|' '{s+=$2} END {print s+0}'); echo "eventos a republicar: $T"
for i in $(seq 30); do sleep 2; R=$(estados | awk -F'|' '$2!="PUBLICADO" {s+=$3} END {print s+0}'); [ "$R" = 0 ] && break; done; echo "sin publicar al cabo de $((i*2))s: $R"; sleep 8
D=$(msj); MD=$(mayor); echo "despues: mensajes y colas de error: $D; mayor y billetera: $MD"
docker exec -e KAFKA_HEAP_OPTS=-Xmx128m $K kafka-consumer-groups --bootstrap-server kafka:9092 --describe --all-groups --offsets 2>/dev/null | awk '$6 ~ /^[0-9]+$/ {n++; l+=$6} END {print "particiones leidas:",n,"; atraso:",l}'
[ "$MA" = "$MD" ] && echo "mayor y billetera: IGUAL" || echo "mayor y billetera: CAMBIO"
[ $(( ${D% *} - ${A% *} )) -ge "$T" ] && [ "${A#* }" = "${D#* }" ] && [ "$R" = 0 ] && echo PASS || { echo FALLA; estados | grep -v PUBLICADO; exit 1; }
