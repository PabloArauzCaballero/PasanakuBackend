-- Datos sinteticos para probar consultas/salidas-de-grupo-iniciadas.sql en una base descartable. Nunca en un servidor.
set session_replication_role=replica;
create temp table c as select gen_random_uuid() id, n from generate_series(1,4) n;
insert into garantia.disolucion_anticipada(grupo_id,causal,motivo,estado,iniciada_en) select gen_random_uuid(),'CAUSA_GRAVE','sint',e,now() from unnest(array['INICIADA','CALCULADA','CERRADA']) e;
insert into garantia.reemplazo_participante(grupo_id,cupo_id,participante_saliente_id,deuda_asumida_por_entrante,deuda_retenida_por_saliente,estado,fecha) select gen_random_uuid(),gen_random_uuid(),gen_random_uuid(),0,0,e,now() from unnest(array['BUSCANDO','EJECUTADO','FALLIDO']) e;
insert into grupos.acuerdo(grupo_id,tipo,descripcion,propuesto_por,quorum_requerido,votos_a_favor,votos_en_contra,abstenciones,estado,cierra_en) select gen_random_uuid(),t,'sint',gen_random_uuid(),0.5,0,0,0,e,now() from (values ('DISOLUCION_ANTICIPADA','ABIERTO'),('ADMISION_REEMPLAZO','APROBADO'),('ADMISION_REEMPLAZO','RECHAZADO')) v(t,e);
-- cupo 1: turno por cobrar · 2: cobrado · 3: anulado · 4: traspaso revertido, con turno por cobrar
insert into grupos.traspaso_cupo(cupo_id,participante_origen_id,participante_destino_id,motivo,deuda_transferida,moneda,fecha,revertido_en) select id,gen_random_uuid(),gen_random_uuid(),'VENTA',0,'BOB',now(),case when n=4 then now() end from c;
insert into grupos.turno(grupo_id,periodo_id,cupo_id,orden_asignado,estado,criterio_asignacion,moneda) select gen_random_uuid(),gen_random_uuid(),id,n,(array['PROGRAMADO','COBRADO','ANULADO','PROGRAMADO'])[n],'SINTETICO','BOB' from c;
-- dos votaciones de disolucion aprobadas: una con su disolucion ya cerrada, la otra sin nada todavia; y una de traspaso abierta
insert into grupos.acuerdo(grupo_id,tipo,descripcion,propuesto_por,quorum_requerido,votos_a_favor,votos_en_contra,abstenciones,estado,cierra_en) select g,'DISOLUCION_ANTICIPADA','sint',gen_random_uuid(),0.5,0,0,0,'APROBADO',now() from (select grupo_id g from garantia.disolucion_anticipada where estado='CERRADA' union all select gen_random_uuid()) x;
insert into grupos.acuerdo(grupo_id,tipo,descripcion,propuesto_por,quorum_requerido,votos_a_favor,votos_en_contra,abstenciones,estado,cierra_en) values (gen_random_uuid(),'ADMISION_REEMPLAZO','sint',gen_random_uuid(),0.5,0,0,0,'ABIERTO',now());
