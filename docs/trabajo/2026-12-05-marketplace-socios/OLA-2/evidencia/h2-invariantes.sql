\set ON_ERROR_STOP on
\pset footer off
-- MKT Ola 2 · invariantes nuevas en tres niveles (correcto, limite, invalido). Datos SINTETICOS
-- (socios y usuarios inventados para la prueba); todo dentro de una transaccion con ROLLBACK.
BEGIN;
CREATE TEMP TABLE r(caso text, nivel text, resultado text);
CREATE TEMP TABLE ctx AS SELECT
  (SELECT id FROM identidad.usuario ORDER BY id LIMIT 1) AS u1,
  (SELECT id FROM identidad.usuario ORDER BY id OFFSET 1 LIMIT 1) AS u2,
  gen_random_uuid() AS s1, gen_random_uuid() AS s2, gen_random_uuid() AS s3,
  gen_random_uuid() AS s4, gen_random_uuid() AS s5;
INSERT INTO publicidad.socio_comercial (id, razon_social, numero_documento, email_contacto, estado)
SELECT s1, 'Socio sintetico Uno SRL', 'SINT-0001', 'uno@ejemplo.invalid', 'POSTULADO' FROM ctx
UNION ALL SELECT s2, 'Socio sintetico Dos SRL', 'SINT-0002', 'dos@ejemplo.invalid', 'POSTULADO' FROM ctx
UNION ALL SELECT s3, 'Socio sintetico Tres SRL', 'SINT-0003', 'tres@ejemplo.invalid', 'POSTULADO' FROM ctx;

CREATE OR REPLACE FUNCTION pg_temp.probar(caso text, nivel text, sentencia text, espera text) RETURNS void AS $$
BEGIN
  BEGIN
    EXECUTE sentencia;
    INSERT INTO r VALUES (caso, nivel, CASE WHEN espera = 'ok' THEN 'PASS (aplicó)' ELSE 'FAIL: se esperaba rechazo ' || espera END);
  EXCEPTION WHEN OTHERS THEN
    INSERT INTO r VALUES (caso, nivel, CASE WHEN espera <> 'ok' AND SQLERRM LIKE '%' || espera || '%' THEN 'PASS rechazo: ' || left(SQLERRM, 80) ELSE 'FAIL: ' || left(SQLERRM, 90) END);
  END;
END $$ LANGUAGE plpgsql;

-- R-PUB-12 ---------------------------------------------------------------------------------
SELECT pg_temp.probar('R-PUB-12 expediente abierto (BORRADOR)', 'correcto', format($q$INSERT INTO publicidad.expediente_kyb_socio (socio_comercial_id, estado, abierto_por, clave_idempotencia, actualizado_en) VALUES (%L,'BORRADOR',%L,'kyb-1',now())$q$, s1, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 activar socio con expediente sin aprobar', 'inválido', format($q$UPDATE publicidad.socio_comercial SET estado='ACTIVO' WHERE id=%L$q$, s1), 'R-PUB-12') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 aprobar con cribado COINCIDENCIA_POTENCIAL', 'inválido', format($q$UPDATE publicidad.expediente_kyb_socio SET estado='APROBADO', cribado_id=gen_random_uuid(), resultado_cribado='COINCIDENCIA_POTENCIAL', kyc_representante_aprobado=true, resuelto_por=%L, resuelto_en=now() WHERE socio_comercial_id=%L$q$, u2, s1), 'ck_expediente_kyb_socio_aprobado') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 aprobar sin KYC del representante', 'inválido', format($q$UPDATE publicidad.expediente_kyb_socio SET estado='APROBADO', cribado_id=gen_random_uuid(), resultado_cribado='SIN_COINCIDENCIA', kyc_representante_aprobado=false, resuelto_por=%L, resuelto_en=now() WHERE socio_comercial_id=%L$q$, u2, s1), 'ck_expediente_kyb_socio_aprobado') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 aprueba quien lo abrió (cuatro ojos)', 'inválido', format($q$UPDATE publicidad.expediente_kyb_socio SET estado='APROBADO', cribado_id=gen_random_uuid(), resultado_cribado='SIN_COINCIDENCIA', kyc_representante_aprobado=true, resuelto_por=%L, resuelto_en=now() WHERE socio_comercial_id=%L$q$, u1, s1), 'ck_expediente_kyb_socio_cuatro_ojos') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 aprobar sin cribado_id (resultado escrito a mano, MU3)', 'inválido', format($q$UPDATE publicidad.expediente_kyb_socio SET estado='APROBADO', resultado_cribado='SIN_COINCIDENCIA', kyc_representante_aprobado=true, resuelto_por=%L, resuelto_en=now() WHERE socio_comercial_id=%L$q$, u2, s1), 'ck_expediente_kyb_socio_aprobado') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 aprobar con cribado DESCARTADA (límite) y otro operador', 'límite', format($q$UPDATE publicidad.expediente_kyb_socio SET estado='APROBADO', resultado_cribado='DESCARTADA', cribado_id=gen_random_uuid(), kyc_representante_aprobado=true, resuelto_por=%L, resuelto_en=now() WHERE socio_comercial_id=%L$q$, u2, s1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 activar socio con expediente APROBADO', 'correcto', format($q$UPDATE publicidad.socio_comercial SET estado='ACTIVO' WHERE id=%L$q$, s1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 socio SIN expediente sigue el camino viejo de CU-110 (expandir)', 'límite', format($q$UPDATE publicidad.socio_comercial SET estado='ACTIVO' WHERE id=%L$q$, s3), 'ok') FROM ctx;

-- R-PUB-12 · R1 de #620 (H4): terminalidad y socio ACTIVO solo con expediente APROBADO -------------
SELECT pg_temp.probar('R-PUB-12 expediente APROBADO -> RECHAZADO con socio ACTIVO (MU2)', 'inválido', format($q$UPDATE publicidad.expediente_kyb_socio SET estado='RECHAZADO', motivo_decision='x' WHERE socio_comercial_id=%L$q$, s1), 'R-PUB-12') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 reescribir quién aprobó un expediente APROBADO', 'inválido', format($q$UPDATE publicidad.expediente_kyb_socio SET resuelto_por=%L WHERE socio_comercial_id=%L$q$, u1, s1), 'R-PUB-12') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 tocar solo actualizado_en de un APROBADO (límite)', 'límite', format($q$UPDATE publicidad.expediente_kyb_socio SET actualizado_en=now() WHERE socio_comercial_id=%L$q$, s1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 socio nace ACTIVO sin expediente (camino viejo, límite)', 'límite', format($q$INSERT INTO publicidad.socio_comercial (id, razon_social, numero_documento, email_contacto, estado) VALUES (%L,'Socio sintetico Cinco SRL','SINT-0005','cinco@ejemplo.invalid','ACTIVO')$q$, s5), 'ok') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 socio nace ACTIVO y se le abre expediente BORRADOR (MU1)', 'inválido', format($q$INSERT INTO publicidad.socio_comercial (id, razon_social, numero_documento, email_contacto, estado) VALUES (%L,'Socio sintetico Cuatro SRL','SINT-0004','cuatro@ejemplo.invalid','ACTIVO'); INSERT INTO publicidad.expediente_kyb_socio (socio_comercial_id, estado, abierto_por, clave_idempotencia, actualizado_en) VALUES (%L,'BORRADOR',%L,'kyb-mu1',now())$q$, s4, s4, u1), 'R-PUB-12') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 expediente BORRADOR para un socio ya ACTIVO (s3)', 'inválido', format($q$INSERT INTO publicidad.expediente_kyb_socio (socio_comercial_id, estado, abierto_por, clave_idempotencia, actualizado_en) VALUES (%L,'BORRADOR',%L,'kyb-s3',now())$q$, s3, u1), 'R-PUB-12') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 expediente BORRADOR para un socio POSTULADO (s2)', 'correcto', format($q$INSERT INTO publicidad.expediente_kyb_socio (socio_comercial_id, estado, abierto_por, clave_idempotencia, actualizado_en) VALUES (%L,'BORRADOR',%L,'kyb-s2',now())$q$, s2, u1), 'ok') FROM ctx;
-- (R1 #620: sobre s2, POSTULADO; sobre s1, ACTIVO, el trigger de coherencia lo corta antes del UNIQUE)
SELECT pg_temp.probar('R-PUB-12 segundo expediente del mismo socio', 'inválido', format($q$INSERT INTO publicidad.expediente_kyb_socio (socio_comercial_id, estado, abierto_por, clave_idempotencia, actualizado_en) VALUES (%L,'BORRADOR',%L,'kyb-2',now())$q$, s2, u1), 'duplicate key') FROM ctx;
SELECT pg_temp.probar('R-PUB-12 RECHAZADO es terminal (s2: RECHAZADO -> EN_REVISION)', 'inválido', format($q$UPDATE publicidad.expediente_kyb_socio SET estado='RECHAZADO', motivo_decision='sintetico', resuelto_por=%L, resuelto_en=now() WHERE socio_comercial_id=%L; UPDATE publicidad.expediente_kyb_socio SET estado='EN_REVISION' WHERE socio_comercial_id=%L$q$, u2, s2, s2), 'R-PUB-12') FROM ctx;

-- R-PUB-13 ---------------------------------------------------------------------------------
SELECT pg_temp.probar('R-PUB-13 primer NIT vigente', 'correcto', format($q$INSERT INTO publicidad.documento_socio_comercial (socio_comercial_id, tipo, clave_objeto, tipo_contenido, tamano_bytes, huella_sha256, estado, subido_por, clave_idempotencia) VALUES (%L,'NIT','socios/s1/nit-1.pdf','application/pdf',1,repeat('a',64),'VIGENTE',%L,'doc-1')$q$, s2, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-PUB-13 segundo NIT vigente', 'inválido', format($q$INSERT INTO publicidad.documento_socio_comercial (socio_comercial_id, tipo, clave_objeto, tipo_contenido, tamano_bytes, huella_sha256, estado, subido_por, clave_idempotencia) VALUES (%L,'NIT','socios/s1/nit-2.pdf','application/pdf',10,repeat('b',64),'VIGENTE',%L,'doc-2')$q$, s2, u1), 'uq_documento_socio_comercial_vigente') FROM ctx;
SELECT pg_temp.probar('R-PUB-13 dos OTRO vigentes (límite: OTRO admite varios)', 'límite', format($q$INSERT INTO publicidad.documento_socio_comercial (socio_comercial_id, tipo, clave_objeto, tipo_contenido, tamano_bytes, huella_sha256, estado, subido_por, clave_idempotencia) VALUES (%L,'OTRO','socios/s1/o-1.pdf','application/pdf',1,repeat('c',64),'VIGENTE',%L,'doc-3'),(%L,'OTRO','socios/s1/o-2.pdf','application/pdf',1,repeat('d',64),'VIGENTE',%L,'doc-4')$q$, s2, u1, s2, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-PUB-13 documento de 0 bytes', 'inválido', format($q$INSERT INTO publicidad.documento_socio_comercial (socio_comercial_id, tipo, clave_objeto, tipo_contenido, tamano_bytes, huella_sha256, estado, subido_por, clave_idempotencia) VALUES (%L,'PODER_REPRESENTANTE','socios/s1/p.pdf','application/pdf',0,repeat('e',64),'VIGENTE',%L,'doc-5')$q$, s2, u1), 'check constraint') FROM ctx;

-- R-PUB-14 ---------------------------------------------------------------------------------
CREATE TEMP TABLE imp AS SELECT gen_random_uuid() AS i1, gen_random_uuid() AS i2;
SELECT pg_temp.probar('R-PUB-14 importación LISTA que cuadra', 'correcto', format($q$INSERT INTO publicidad.importacion_catalogo (id, socio_comercial_id, formato, estado, clave_objeto_planilla, filas_total, filas_validas, filas_con_error, cargada_por, clave_idempotencia, actualizada_en) VALUES (%L,%L,'CSV','LISTA','imp/1.csv',3,3,0,%L,'imp-1',now())$q$, i1, s2, u1), 'ok') FROM ctx, imp;
SELECT pg_temp.probar('R-PUB-14 filas que no cuadran', 'inválido', format($q$INSERT INTO publicidad.importacion_catalogo (id, socio_comercial_id, formato, estado, clave_objeto_planilla, filas_total, filas_validas, filas_con_error, cargada_por, clave_idempotencia, actualizada_en) VALUES (%L,%L,'CSV','CON_ERRORES','imp/2.csv',3,1,1,%L,'imp-2',now())$q$, i2, s2, u1), 'ck_importacion_catalogo_filas') FROM ctx, imp;
SELECT pg_temp.probar('R-PUB-14 importación vacía (límite 0 filas)', 'límite', format($q$INSERT INTO publicidad.importacion_catalogo (id, socio_comercial_id, formato, estado, clave_objeto_planilla, filas_total, filas_validas, filas_con_error, cargada_por, clave_idempotencia, actualizada_en) VALUES (%L,%L,'XLSX','CON_ERRORES','imp/3.xlsx',0,0,0,%L,'imp-3',now())$q$, i2, s2, u1), 'ok') FROM ctx, imp;
SELECT pg_temp.probar('R-PUB-14 confirmar con errores', 'inválido', format($q$UPDATE publicidad.importacion_catalogo SET estado='CONFIRMADA', filas_validas=2, filas_con_error=1, confirmada_por=%L, confirmada_en=now() WHERE id=%L$q$, u1, i1), 'ck_importacion_catalogo_confirmada') FROM ctx, imp;
SELECT pg_temp.probar('R-PUB-14 confirmar sin errores', 'correcto', format($q$UPDATE publicidad.importacion_catalogo SET estado='CONFIRMADA', confirmada_por=%L, confirmada_en=now() WHERE id=%L$q$, u1, i1), 'ok') FROM ctx, imp;
SELECT pg_temp.probar('R-PUB-14 descartar una CONFIRMADA', 'inválido', format($q$UPDATE publicidad.importacion_catalogo SET estado='DESCARTADA' WHERE id=%L$q$, i1), 'R-PUB-14') FROM imp;
SELECT pg_temp.probar('R-PUB-14 fila repetida en la importación', 'inválido', format($q$INSERT INTO publicidad.fila_importacion_catalogo (importacion_catalogo_id, numero_fila, datos, estado) VALUES (%L,2,'{}','VALIDA'),(%L,2,'{}','VALIDA')$q$, i2, i2), 'duplicate key') FROM imp;

-- R-BIL-34 ---------------------------------------------------------------------------------
SELECT pg_temp.probar('R-BIL-34 cuenta SOCIO_COMERCIAL con su socio', 'correcto', format($q$INSERT INTO nucleo_financiero.cuenta_billetera (numero_cuenta, tipo, socio_comercial_id, moneda, estado, nivel_debida_diligencia, fecha_apertura) VALUES ('SOC-T-1','SOCIO_COMERCIAL',%L,'BOB','ACTIVA','ESTANDAR',now())$q$, s1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-BIL-34 segunda cuenta viva del mismo socio y moneda', 'inválido', format($q$INSERT INTO nucleo_financiero.cuenta_billetera (numero_cuenta, tipo, socio_comercial_id, moneda, estado, nivel_debida_diligencia, fecha_apertura) VALUES ('SOC-T-2','SOCIO_COMERCIAL',%L,'BOB','ACTIVA','ESTANDAR',now())$q$, s1), 'uq_cuenta_billetera_socio_moneda') FROM ctx;
SELECT pg_temp.probar('R-BIL-34 mismo socio en otra moneda (límite)', 'límite', format($q$INSERT INTO nucleo_financiero.cuenta_billetera (numero_cuenta, tipo, socio_comercial_id, moneda, estado, nivel_debida_diligencia, fecha_apertura) VALUES ('SOC-T-3','SOCIO_COMERCIAL',%L,'USD','ACTIVA','ESTANDAR',now())$q$, s1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-BIL-34 SOCIO_COMERCIAL sin socio', 'inválido', $q$INSERT INTO nucleo_financiero.cuenta_billetera (numero_cuenta, tipo, moneda, estado, nivel_debida_diligencia, fecha_apertura) VALUES ('SOC-T-4','SOCIO_COMERCIAL','BOB','ACTIVA','ESTANDAR',now())$q$, 'ck_cuenta_billetera_socio_coherente');
SELECT pg_temp.probar('R-BIL-34 cuenta USUARIO con socio', 'inválido', format($q$INSERT INTO nucleo_financiero.cuenta_billetera (numero_cuenta, tipo, usuario_id, socio_comercial_id, moneda, estado, nivel_debida_diligencia, fecha_apertura) VALUES ('SOC-T-5','USUARIO',%L,%L,'BOB','ACTIVA','ESTANDAR',now())$q$, u1, s2), 'ck_cuenta_billetera_socio_coherente') FROM ctx;

-- R-BIL-35 ---------------------------------------------------------------------------------
SELECT pg_temp.probar('R-BIL-35 cuenta del negocio de un socio', 'correcto', format($q$INSERT INTO nucleo_financiero.instrumento_fondeo (socio_comercial_id, tipo, entidad_financiera, hash_identificador, enmascarado, titular_nombre, titular_documento, moneda, estado_verificacion) VALUES (%L,'CUENTA_BANCARIA','Banco sintetico',repeat('1',64),'****1234','Socio sintetico Uno SRL','SINT-0001','BOB','PENDIENTE')$q$, s1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-BIL-35 misma cuenta (hash) dos veces para el socio', 'inválido', format($q$INSERT INTO nucleo_financiero.instrumento_fondeo (socio_comercial_id, tipo, entidad_financiera, hash_identificador, enmascarado, titular_nombre, titular_documento, moneda, estado_verificacion) VALUES (%L,'CUENTA_BANCARIA','Banco sintetico',repeat('1',64),'****1234','Socio sintetico Uno SRL','SINT-0001','BOB','PENDIENTE')$q$, s1), 'uq_instrumento_fondeo_usuario_id_hash') FROM ctx;
SELECT pg_temp.probar('R-BIL-35 misma cuenta para OTRO socio (límite: una cuenta, un negocio; A2-12)', 'límite', format($q$INSERT INTO nucleo_financiero.instrumento_fondeo (socio_comercial_id, tipo, entidad_financiera, hash_identificador, enmascarado, titular_nombre, titular_documento, moneda, estado_verificacion) VALUES (%L,'CUENTA_BANCARIA','Banco sintetico',repeat('1',64),'****1234','Socio sintetico Dos SRL','SINT-0002','BOB','PENDIENTE')$q$, s2), 'uq_instrumento_fondeo_usuario_id_hash') FROM ctx;
SELECT pg_temp.probar('R-BIL-35 instrumento de persona Y socio', 'inválido', format($q$INSERT INTO nucleo_financiero.instrumento_fondeo (usuario_id, socio_comercial_id, tipo, entidad_financiera, hash_identificador, enmascarado, titular_nombre, titular_documento, moneda, estado_verificacion) VALUES (%L,%L,'CUENTA_BANCARIA','Banco sintetico',repeat('2',64),'****9','x','x','BOB','PENDIENTE')$q$, u1, s3), 'ck_instrumento_fondeo_un_titular') FROM ctx;
SELECT pg_temp.probar('R-BIL-35 instrumento sin titular', 'inválido', $q$INSERT INTO nucleo_financiero.instrumento_fondeo (tipo, entidad_financiera, hash_identificador, enmascarado, titular_nombre, titular_documento, moneda, estado_verificacion) VALUES ('CUENTA_BANCARIA','Banco sintetico',repeat('3',64),'****9','x','x','BOB','PENDIENTE')$q$, 'ck_instrumento_fondeo_un_titular');

-- R-UIF-14 ---------------------------------------------------------------------------------
SELECT pg_temp.probar('R-UIF-14 cribado sin coincidencias', 'correcto', format($q$INSERT INTO cumplimiento.cribado_contraparte (tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas, solicitado_por, clave_idempotencia) VALUES ('PERSONA_JURIDICA',%L,'SIN_COINCIDENCIA',0,'LOCAL:doble-declarado','publicidad','crib-1')$q$, s1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-UIF-14 DESCARTADA sin quién la resolvió', 'inválido', format($q$INSERT INTO cumplimiento.cribado_contraparte (tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas, solicitado_por, clave_idempotencia) VALUES ('PERSONA_JURIDICA',%L,'DESCARTADA',1,'LOCAL:doble-declarado','publicidad','crib-2')$q$, s1), 'ck_cribado_contraparte_resuelto') FROM ctx;
SELECT pg_temp.probar('R-UIF-14 DESCARTADA con oficial y fecha (límite)', 'límite', format($q$INSERT INTO cumplimiento.cribado_contraparte (tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas, solicitado_por, resuelto_por, resuelto_en, clave_idempotencia) VALUES ('PERSONA_JURIDICA',%L,'DESCARTADA',1,'LOCAL:doble-declarado','publicidad',%L,now(),'crib-3')$q$, s1, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('R-UIF-14 persona natural sin usuario', 'inválido', format($q$INSERT INTO cumplimiento.cribado_contraparte (tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas, solicitado_por, clave_idempotencia) VALUES ('PERSONA_NATURAL',%L,'SIN_COINCIDENCIA',0,'LOCAL:doble-declarado','publicidad','crib-4')$q$, s1), 'ck_cribado_contraparte_persona') FROM ctx;
SELECT pg_temp.probar('R-UIF-14 misma clave dos veces', 'inválido', format($q$INSERT INTO cumplimiento.cribado_contraparte (tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas, solicitado_por, clave_idempotencia) VALUES ('PERSONA_JURIDICA',%L,'SIN_COINCIDENCIA',0,'LOCAL:doble-declarado','publicidad','crib-1')$q$, s2), 'duplicate key') FROM ctx;

-- rol del representante (CHECK del modelo)
SELECT pg_temp.probar('rol de portal fuera de la lista', 'inválido', format($q$INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por) VALUES (%L,%L,'ACTIVO','DUENO',%L)$q$, s1, u2, u1), 'ck_representante_socio_comercial_rol') FROM ctx;
SELECT pg_temp.probar('rol ADMIN', 'correcto', format($q$INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por) VALUES (%L,%L,'ACTIVO','ADMIN',%L)$q$, s1, u2, u1), 'ok') FROM ctx;

SELECT nivel, caso, resultado FROM r ORDER BY nivel, caso;
SELECT count(*) FILTER (WHERE resultado LIKE 'PASS%') AS pass, count(*) FILTER (WHERE resultado LIKE 'FAIL%') AS fail FROM r;
ROLLBACK;
