BEGIN;
INSERT INTO tarifas.catalogo_hecho_generador (codigo,descripcion,entidad_evento,campo_monto_base,unidad_conteo,modulo_origen,activo)
SELECT 'COMPRA_A_ALIADO','SINTETICO T2', entidad_evento, campo_monto_base, unidad_conteo, modulo_origen, true FROM tarifas.catalogo_hecho_generador WHERE codigo='RETIRO_EJECUTADO' ON CONFLICT DO NOTHING;
CREATE TEMP TABLE t AS SELECT c.* FROM tarifas.concepto_tarifa c WHERE codigo='COM_RETIRO' LIMIT 1;
CREATE TEMP TABLE e AS SELECT base_calculo, politica_redondeo_id, cuenta_ingreso_id FROM tarifas.concepto_tarifa WHERE codigo='COM_ENTREGA' LIMIT 1;
UPDATE t SET metodo_calculo='PORCENTUAL', valor_porcentual=0.02, base_calculo=(SELECT base_calculo FROM e), politica_redondeo_id=(SELECT politica_redondeo_id FROM e), cuenta_ingreso_id=(SELECT cuenta_ingreso_id FROM e), id=gen_random_uuid(), codigo='COM_T2_C', hecho_generador_id=(SELECT id FROM tarifas.catalogo_hecho_generador WHERE codigo='COMPRA_A_ALIADO');
INSERT INTO tarifas.concepto_tarifa SELECT * FROM t;
UPDATE t SET id=gen_random_uuid(), codigo='COM_T2_R', hecho_generador_id=(SELECT id FROM tarifas.catalogo_hecho_generador WHERE codigo='RETIRO_EJECUTADO'), orden_aplicacion=0;
INSERT INTO tarifas.concepto_tarifa SELECT * FROM t;
COMMIT;
