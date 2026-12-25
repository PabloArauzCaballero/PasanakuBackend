#!/usr/bin/env bash
# Reembolso apartado: nucleo-financiero viejo sobre el esquema nuevo, y reproceso con el nuevo. Funciones del ensayo; base ctareemb y Kafka del banco.
P=aportaya-d3; B=ctareemb; K=$P-infra-kafka-1; T=aportaya.aportes.reembolso_ejecutado
q(){ docker exec -i $B psql -U pasanaku -d pasanaku -X -qtA "$@" </dev/null; }
u(){ python3 -c 'import uuid;print(uuid.uuid4())'; }
pub(){ printf 'event_id:%s,correlation_id:%s,type:%s,occurred_at:2026-12-25T16:00:00Z\t%s\t%s\n' $1 $(u) $2 $3 "$4" | docker exec -i $K kafka-console-producer --bootstrap-server kafka:9092 --topic aportaya.$2 --property parse.headers=true --property parse.key=true 2>&1 | grep -v -E '^>|WARN'; }
tam(){ docker exec $K kafka-get-offsets --bootstrap-server kafka:9092 --topic $1 2>/dev/null | awk -F: '{s+=$3}END{print s+0}'; }
U=c9be10f5-2100-4b5e-9de3-c6f58dc68369; CU=fa31a6d3-2a8b-4a2c-9054-84dad012edb0; G=5326c86f-8848-4b79-86f2-c9ea1221b005; CG=9202ec31-0a83-4e39-9bb3-087eb610d147
foto(){ echo "   persona $(q -c "select saldo_disponible from nucleo_financiero.cuenta_billetera where id='$CU'") · grupo $(q -c "select saldo_disponible from nucleo_financiero.cuenta_billetera where id='$CG'") · pagos del reembolso $(q -c "select count(*) from nucleo_financiero.transaccion_billetera where tipo='DEVOLUCION' and origen_id='$RE'") · asientos sin cuadrar $(q -c "select count(*) from (select asiento_id from nucleo_financiero.movimiento_contable group by 1 having sum(debe)<>sum(haber)) x") · en la cola de error $(( $(tam $T.DLT) - D0 ))"; }
