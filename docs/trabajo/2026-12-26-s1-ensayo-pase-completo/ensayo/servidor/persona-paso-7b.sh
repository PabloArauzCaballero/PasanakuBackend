#!/usr/bin/env bash
# SIMULA el paso 7-B (en el backoffice, una persona propone ENFRIAMIENTO_DE_CUENTA_DESTINO=1 y otra lo aprueba). Dato sintetico.
AQUI=$(cd "$(dirname "$0")" && pwd); . "$AQUI/comun.sh"
q "with u as (select distinct u.id from identidad.usuario u join identidad.usuario_interno i on i.usuario_id=u.id order by 1 limit 2)
insert into tarifas.version_parametro(parametro_id,valor,vigente_desde,procedencia_fuente,procedencia_referencia,procedencia_fecha,propuesto_por,propuesto_en,aprobado_por,aprobado_en,estado,clave_idempotencia)
select p.id,1,now(),'ensayo sintetico','paso 7-B simulado',current_date,(select min(id::text)::uuid from u),now(),(select max(id::text)::uuid from u),now(),'APROBADA',gen_random_uuid() from tarifas.parametro_financiero p where p.codigo='ENFRIAMIENTO_DE_CUENTA_DESTINO'"
