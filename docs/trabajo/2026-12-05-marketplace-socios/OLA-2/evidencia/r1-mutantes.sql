-- Mutantes del veredicto R0 de #620 (anexo), copiados literal salvo u1/u2: los dos primeros usuarios
-- SINTETICOS de la semilla dev (igual que h2-invariantes.sql). MU8 se corrige a la columna real (`activo`).
\pset footer off
BEGIN;
CREATE TEMP TABLE r(caso text, resultado text);
CREATE TEMP TABLE ctx AS SELECT
  (SELECT id FROM identidad.usuario ORDER BY id LIMIT 1) AS u1,
  (SELECT id FROM identidad.usuario ORDER BY id OFFSET 1 LIMIT 1) AS u2,
  gen_random_uuid() s1, gen_random_uuid() s2, gen_random_uuid() s3, gen_random_uuid() s4;
CREATE OR REPLACE FUNCTION pg_temp.p(caso text, sql text) RETURNS void AS $$
BEGIN
  BEGIN EXECUTE sql; INSERT INTO r VALUES (caso,'SOBREVIVE (aplicó)');
  EXCEPTION WHEN OTHERS THEN INSERT INTO r VALUES (caso,'MUERE: '||left(SQLERRM,90)); END;
END $$ LANGUAGE plpgsql;
-- MU1: socio nace ACTIVO por INSERT y luego se le abre expediente BORRADOR
SELECT pg_temp.p('MU1 INSERT socio ACTIVO + expediente BORRADOR', format($q$
 INSERT INTO publicidad.socio_comercial (id, razon_social, numero_documento, email_contacto, estado) VALUES (%L,'Sint A SRL','SINT-A','a@ejemplo.invalid','ACTIVO');
 INSERT INTO publicidad.expediente_kyb_socio (socio_comercial_id, estado, abierto_por, clave_idempotencia, actualizado_en) VALUES (%L,'BORRADOR',%L,'mu1',now())$q$, s1, s1, u1)) FROM ctx;
-- MU2 (setup con cribado_id desde R1, H5): expediente APROBADO, socio ACTIVO; luego el expediente se reabre/rechaza
SELECT pg_temp.p('MU2 setup aprobado+activo', format($q$
 INSERT INTO publicidad.socio_comercial (id, razon_social, numero_documento, email_contacto, estado) VALUES (%L,'Sint B SRL','SINT-B','b@ejemplo.invalid','POSTULADO');
 INSERT INTO publicidad.expediente_kyb_socio (socio_comercial_id, estado, resultado_cribado, cribado_id, kyc_representante_aprobado, abierto_por, resuelto_por, resuelto_en, clave_idempotencia, actualizado_en) VALUES (%L,'APROBADO','SIN_COINCIDENCIA',gen_random_uuid(),true,%L,%L,now(),'mu2',now());
 UPDATE publicidad.socio_comercial SET estado='ACTIVO' WHERE id=%L$q$, s2, s2, u1, u2, s2)) FROM ctx;
SELECT pg_temp.p('MU2 expediente APROBADO -> RECHAZADO con socio ACTIVO', format($q$UPDATE publicidad.expediente_kyb_socio SET estado='RECHAZADO', motivo_decision='x' WHERE socio_comercial_id=%L$q$, s2)) FROM ctx;
-- MU3: aprobar con resultado_cribado SIN_COINCIDENCIA pero sin cribado_id
SELECT pg_temp.p('MU3 APROBADO sin cribado_id (resultado escrito a mano)', format($q$
 INSERT INTO publicidad.socio_comercial (id, razon_social, numero_documento, email_contacto, estado) VALUES (%L,'Sint C SRL','SINT-C','c@ejemplo.invalid','POSTULADO');
 INSERT INTO publicidad.expediente_kyb_socio (socio_comercial_id, estado, resultado_cribado, kyc_representante_aprobado, abierto_por, resuelto_por, resuelto_en, clave_idempotencia, actualizado_en) VALUES (%L,'APROBADO','SIN_COINCIDENCIA',true,%L,%L,now(),'mu3',now())$q$, s3, s3, u1, u2)) FROM ctx;
-- MU4: expediente nace APROBADO directo (sin pasar por EN_REVISION) - informativo
-- MU5: cribado CONFIRMADA (coincidencia real) -> UPDATE a DESCARTADA por otro (resolucion editable)
SELECT pg_temp.p('MU5 cribado CONFIRMADA reescrito a DESCARTADA', format($q$
 INSERT INTO cumplimiento.cribado_contraparte (id, tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas, solicitado_por, resuelto_por, resuelto_en, clave_idempotencia) VALUES (%L,'PERSONA_JURIDICA',%L,'CONFIRMADA',1,'LOCAL','publicidad',%L,now(),'mu5');
 UPDATE cumplimiento.cribado_contraparte SET resultado='DESCARTADA' WHERE id=%L$q$, s4, s1, u1, s4)) FROM ctx;
-- MU6: cribado SIN_COINCIDENCIA con coincidencias>0
SELECT pg_temp.p('MU6 SIN_COINCIDENCIA con 3 coincidencias', format($q$INSERT INTO cumplimiento.cribado_contraparte (tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas, solicitado_por, clave_idempotencia) VALUES ('PERSONA_JURIDICA',%L,'SIN_COINCIDENCIA',3,'LOCAL','publicidad','mu6')$q$, s1)) FROM ctx;
-- MU7: retencion_saldo con socio inexistente / socio en cuenta no SOCIO
-- MU8: termino_sentimiento con peso fuera de rango
SELECT pg_temp.p('MU8 termino_sentimiento peso 999', $q$INSERT INTO publicidad.termino_sentimiento (termino, polaridad, peso, activo) VALUES ('zzz','POSITIVA',999,true)$q$);
-- MU9: importacion CONFIRMADA -> DELETE por svc_publicidad
SELECT pg_temp.p('MU9 svc_publicidad DELETE expediente', $q$SET LOCAL ROLE svc_publicidad; DELETE FROM publicidad.expediente_kyb_socio; RESET ROLE$q$);
SELECT pg_temp.p('MU10 svc_nucleo UPDATE movimiento_billetera', $q$SET LOCAL ROLE svc_nucleo_financiero; UPDATE nucleo_financiero.movimiento_billetera SET monto=monto; RESET ROLE$q$);
SELECT pg_temp.p('MU11 svc_publicidad edita socio.numero_documento (NIT) en la base', $q$SET LOCAL ROLE svc_publicidad; UPDATE publicidad.socio_comercial SET numero_documento='OTRO' WHERE false; RESET ROLE$q$);
SELECT * FROM r;
ROLLBACK;
