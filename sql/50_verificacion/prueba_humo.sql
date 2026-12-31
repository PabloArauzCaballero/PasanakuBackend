-- =====================================================================
--  Prueba de humo de las restricciones críticas
--    psql -d pasanaku -f sql/50_verificacion/prueba_humo.sql
--
--  Cada línea debe empezar con OK. Una línea FALLA significa que una regla
--  que debería ser imposible de violar no está protegiendo nada.
--
--  Funciona igual con la base recién creada o ya sembrada: usa códigos y
--  monedas propios que no colisionan con los catálogos de infra/seeders/.
--
--  Este archivo está escrito a mano (el resto de sql/ es generado).
-- =====================================================================

-- El search_path va ACA y no se hereda: este archivo corre en su propia sesion de
-- psql y nombra las tablas sin su esquema. Sin esta linea, en una base que no lo
-- traiga puesto por ALTER DATABASE —el CI— todo sale FALLA por «relation does not exist».
SET search_path TO aportes, auditoria, cumplimiento, entregas, erp, garantia, grupos,
    identidad, notificaciones, nucleo_financiero, organizador, publicidad, tarifas,
    transparencia, catalogo, comun, public;
\set QUIET on
\set ON_ERROR_STOP off
\pset tuples_only on
\pset format unaligned

CREATE OR REPLACE FUNCTION pg_temp.debe_fallar(p_caso TEXT, p_sql TEXT)
RETURNS TEXT AS $$
BEGIN
  BEGIN
    EXECUTE p_sql;
  EXCEPTION WHEN others THEN
    -- Rechazado por una REGLA: CHECK, UNIQUE, EXCLUDE, trigger, columna generada o permiso. Cualquier otro motivo (una
    -- columna que no existe, un dato obligatorio que falta) es el caso mal escrito, y la regla quedó sin probar.
    IF SQLSTATE IN ('23514','23505','23P01','P0001','428C9','42501') THEN
      RETURN 'OK    · ' || p_caso || ' → rechazado';
    END IF;
    RETURN 'FALLA · ' || p_caso || ' → rechazado por otro motivo: ' || left(SQLERRM, 90);
  END;
  RETURN 'FALLA · ' || p_caso || ' → la base lo permitió';
END $$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION pg_temp.debe_pasar(p_caso TEXT, p_sql TEXT)
RETURNS TEXT AS $$
BEGIN
  EXECUTE p_sql;
  RETURN 'OK    · ' || p_caso;
EXCEPTION WHEN others THEN
  RETURN 'FALLA · ' || p_caso || ' → ' || left(SQLERRM, 90);
END $$ LANGUAGE plpgsql;

-- --- preparación ------------------------------------------------------
SELECT pg_temp.debe_pasar('alta de cuenta de plataforma', $q$
  INSERT INTO cuenta_billetera (id, numero_cuenta, tipo, moneda, estado,
      nivel_debida_diligencia, fecha_apertura)
  VALUES ('11111111-1111-1111-1111-111111111111', 'PLT-0001',
          'PLATAFORMA_INGRESOS', 'BOB', 'ACTIVA', 'ESTANDAR', now())
$q$);

-- La cuenta puente es contrapartida del sistema: por diseño opera en negativo
SELECT pg_temp.debe_pasar('alta de cuenta técnica de custodia', $q$
  INSERT INTO cuenta_billetera (id, numero_cuenta, tipo, moneda, estado,
      nivel_debida_diligencia, fecha_apertura, permite_saldo_negativo)
  VALUES ('22222222-2222-2222-2222-222222222222', 'PUE-0001',
          'PUENTE_CUSTODIA', 'BOB', 'ACTIVA', 'ESTANDAR', now(), TRUE)
$q$);

-- --- R-BIL-05 · titularidad coherente con el tipo ---------------------
SELECT pg_temp.debe_fallar('R-BIL-05 cuenta USUARIO sin titular', $q$
  INSERT INTO cuenta_billetera (numero_cuenta, tipo, moneda, estado,
      nivel_debida_diligencia, fecha_apertura)
  VALUES ('USR-0001', 'USUARIO', 'BOB', 'ACTIVA', 'SIMPLIFICADA', now())
$q$);

-- --- R-BIL-02 · el saldo disponible no puede ser negativo -------------
SELECT pg_temp.debe_fallar('R-BIL-02 saldo negativo', $q$
  UPDATE cuenta_billetera SET saldo_disponible = -1
   WHERE numero_cuenta = 'PLT-0001'
$q$);

-- --- enumerado cerrado ------------------------------------------------
SELECT pg_temp.debe_fallar('CHECK de enumerado en estado', $q$
  UPDATE cuenta_billetera SET estado = 'INVENTADO'
   WHERE numero_cuenta = 'PLT-0001'
$q$);

-- --- R-BIL-03 · saldo_total es derivado, no se escribe ----------------
SELECT pg_temp.debe_fallar('R-BIL-03 escribir el saldo total', $q$
  UPDATE cuenta_billetera SET saldo_total = 999
   WHERE numero_cuenta = 'PLT-0001'
$q$);

-- --- R-BIL-01 · transacción sin contrapartida: se rechaza al COMMIT ---
BEGIN;
INSERT INTO transaccion_billetera (id, tipo, estado, moneda, monto_total,
    origen_tipo, origen_id, canal, clave_idempotencia, hash_registro,
    ocurrida_en, registrada_en)
VALUES ('33333333-3333-3333-3333-333333333333', 'RECARGA', 'APLICADA', 'BOB',
        100, 'ORDEN_RECARGA', gen_random_uuid(), 'APP', 'idem-descuadre',
        '', now(), now());
INSERT INTO movimiento_billetera (transaccion_id, cuenta_billetera_id, orden,
    sentido, monto, saldo_disponible_posterior, saldo_retenido_posterior, glosa)
VALUES ('33333333-3333-3333-3333-333333333333',
        '11111111-1111-1111-1111-111111111111', 1, 'CREDITO', 100, 100, 0,
        'solo el credito, sin debito');
COMMIT;
SELECT CASE WHEN count(*) = 0
            THEN 'OK    · R-BIL-01 transacción descuadrada → rechazada al COMMIT'
            ELSE 'FALLA · R-BIL-01 transacción descuadrada → quedó registrada' END
  FROM transaccion_billetera WHERE clave_idempotencia = 'idem-descuadre';

-- --- transacción cuadrada: debe pasar ---------------------------------
BEGIN;
INSERT INTO transaccion_billetera (id, tipo, estado, moneda, monto_total,
    origen_tipo, origen_id, canal, clave_idempotencia, hash_registro,
    ocurrida_en, registrada_en)
VALUES ('44444444-4444-4444-4444-444444444444', 'RECARGA', 'APLICADA', 'BOB',
        100, 'ORDEN_RECARGA', gen_random_uuid(), 'APP', 'idem-ok', '',
        now(), now());
INSERT INTO movimiento_billetera (transaccion_id, cuenta_billetera_id, orden,
    sentido, monto, saldo_disponible_posterior, saldo_retenido_posterior, glosa)
VALUES ('44444444-4444-4444-4444-444444444444',
        '11111111-1111-1111-1111-111111111111', 1, 'CREDITO', 100, 100, 0, 'credito'),
       ('44444444-4444-4444-4444-444444444444',
        '22222222-2222-2222-2222-222222222222', 2, 'DEBITO', 100, 0, 0, 'debito');
COMMIT;
SELECT CASE WHEN count(*) = 1
            THEN 'OK    · R-BIL-01 transacción cuadrada aceptada'
            ELSE 'FALLA · R-BIL-01 transacción cuadrada rechazada' END
  FROM transaccion_billetera WHERE clave_idempotencia = 'idem-ok';

-- --- R-AUD-03 · la cadena de hash la calcula la base ------------------
SELECT CASE WHEN length(hash_registro) = 64
            THEN 'OK    · R-AUD-03 hash encadenado calculado por la base'
            ELSE 'FALLA · R-AUD-03 hash no calculado' END
  FROM transaccion_billetera WHERE clave_idempotencia = 'idem-ok';

-- --- R-BIL-06 · idempotencia ------------------------------------------
SELECT pg_temp.debe_fallar('R-BIL-06 clave de idempotencia repetida', $q$
  INSERT INTO transaccion_billetera (tipo, estado, moneda, monto_total,
      origen_tipo, origen_id, canal, clave_idempotencia, hash_registro,
      ocurrida_en, registrada_en)
  VALUES ('RECARGA', 'INICIADA', 'BOB', 50, 'ORDEN_RECARGA', gen_random_uuid(),
          'APP', 'idem-ok', '', now(), now())
$q$);

-- --- R-AUD-01 · append-only -------------------------------------------
SELECT pg_temp.debe_fallar('R-AUD-01 UPDATE sobre movimiento_billetera', $q$
  UPDATE movimiento_billetera SET monto = 1
   WHERE transaccion_id = '44444444-4444-4444-4444-444444444444'
$q$);

SELECT pg_temp.debe_fallar('R-AUD-01 DELETE sobre transaccion_billetera', $q$
  DELETE FROM transaccion_billetera WHERE clave_idempotencia = 'idem-ok'
$q$);

-- todas las tablas append-only del modelo tienen que estar selladas
-- El total es fijo a propósito: si baja, se perdió un sello; si sube sin que
-- alguien actualice esta cifra, se agregó una tabla append-only sin repasar la
-- prueba. Sube con APPEND_ONLY en scripts/modelo.py (19 → 30 al incorporar los
-- módulos 13 y 14; 30 → 29 al bajar el outbox a infraestructura por esquema con
-- UPDATE de estado, ADR-027: evento_dominio ya no está sellado; 29 → 30 al sellar
-- indicador_kpi, que pasó a append-only para que un indicador recalculado no pise
-- la serie anterior; 30 → 31 al sellar evidencia_mfa_consumida para impedir
-- que un jti de step-up ya consumido se vuelva reutilizable; 31 → 47 al sellar los
-- libros de dinero, inversión, publicidad y cumplimiento que se sumaron a APPEND_ONLY:
-- las 47 coinciden una a una con scripts/modelo.py, no falta ningún sello; 47 → 51
-- al sellar pago, reembolso y sus dos historiales de estado, R-BIL-30, F1.L1.M08;
-- 51 → 52 al sellar parametro_congelado_grupo, la copia de los parámetros
-- financieros de cada grupo, R-TAR-17, F3.S8.M2a; 52 → 53 al sellar
-- evidencia_step_up_consumida, el jti del step-up de gobierno de accesos, GU-11;
-- 55 → 57 al sellar transparencia.componente_score, R9-08 (9a9075748), y
-- transparencia.snapshot_reputacion, R9-04 (7d240746e): la historia del puntaje
-- y la foto que respalda un certificado no se reescriben);
-- 57 → 59 al sellar historial_estado_entrega y evidencia_step_up_entrega, EJEC10 B-12/B-20;
-- 59 → 60 al sellar pedido_refondeo, la clave de idempotencia del refondeo, EJEC10 R10-05;
-- 60 → 61 al sellar verificacion_cuenta_destino, la decision del operador sobre una cuenta destino, EJEC10 P-25
-- (EJEC10 H19, R10-41: nice-mayer corrigio a 57 sin las cuatro de entregas; unidas, 61);
-- 61 → 62 al sellar calificacion_turno, la foto de la calificación que fija el orden de cobro al
-- iniciar el grupo, R-GRP-21, ADR-059 (EJEC10 integración 25: nice-mayer 58 + las cuatro de entregas);
-- 62 → 63 al sellar conversaciones.evento_conversacion, el feed que se reanuda tras un corte, R-CHT-03, ADR-071
-- (MKT Ola 3). Con kyc (#596) no cambia: su módulo 16 no trae tablas append-only.
-- 63 → 61 al retirar movimiento_reserva y recuperacion_respaldo con el respaldo empresarial, H2.S1.M3 (F2.M3);
-- 61 → 63 al sellar webhook_pasarela e historial_estado_webhook, R-BIL-36 (F1.L1.M08, parte webhook).
-- 63 → 64 al sellar transparencia.logro_de_grupo, el logro «Grupo perfecto» una vez por ciclo, H3.S7.M3.
-- 64 → 63 al retirar organizador.decision_habilitacion (D25, H5.S1.M3: CONTRAER_H5S1M3).
-- 63 → 66 al sellar aceptacion_contrato, intento_validacion_token y envio_regulatorio (F1.L4.M24, R-AUD-16).
-- 66 → 67 al sellar kyc.foto_expediente (F1.L4.M20).
-- 67 → 69 al sellar auditoria.despliegue_registrado y auditoria.respaldo_registrado (L6, 2026-12-12).
-- 69 → 70 al sellar garantia.reverso_sin_recargo (R-GAR-19, 2026-12-25).
-- 70 → 71 al sellar garantia.constancia_aviso_expediente (R-GAR-21, 2026-12-25).
-- 71 → 72 al sellar garantia.acceso_de_persona (R-GAR-22, 2026-12-25).
-- 72 → 73 al sellar publicidad.actuacion_expediente_kyb (E7, 2026-12-25).
-- 73 → 74 al sellar nucleo_financiero.devolucion_de_movimiento (R-BIL-51, 2026-12-25).
-- 74 → 75 al sellar publicidad.linea_factura_publicidad (CU-114, 2026-12-25).
-- 75 → 76 al sellar notificaciones.politica_marketing (ADR-086, 2026-12-25).
-- 77 → 83 al sellar erp.enlace_asiento_documento, erp.aprobacion_factura_proveedor, erp.reconfirmacion_de_autor,
-- erp.anulacion_de_documento, erp.resolucion_de_anulacion y erp.ejecucion_presupuestaria (ADR-096, 2026-12-25).
-- 83 → 84 al sellar nucleo_financiero.hecho_contable_recibido (R-CTB-23, 2026-12-25).
-- 84 → 90 al sellar notificaciones.evidencia_step_up_mensajeria, garantia.devolucion_sin_saldo (R-GAR-20),
-- nucleo_financiero.control_saldo_contable (R-CTB-22) y mensaje_ticket, nota_ticket y evento_ticket de conversaciones
-- (ADR-075) (2026-12-25).
-- 90 → 91 al sellar auditoria.indicador_publicado (ADR-098): lo publicado a las áreas no cambia.
-- 91 → 92 al sellar aportes.corrida_pago_automatico (ALR-62, 2026-12-27).
-- 92 → 93 al sellar publicidad.historial_enlace (CU-185, 2026-12-27).
-- 93 → 95 al sellar conversaciones.encuesta_ticket (R-TKT-06) y conversaciones.version_respuesta_guardada (2026-12-27).
-- 95 → 99 al unir la sexta tanda: control_contable, resultado_control_contable y paso_caso_contable (R-CTB-25 y 26) y
-- auditoria.aviso_emitido (ADR-098).
-- 99 → 108 al unir ERP (101 por si solo) con enlaces, contabilidad y tableros: el total se conto en la base unida.
-- 108 → 109 al sellar grupos.freno_acuerdo (R-GRP-25).
-- 109 → 111 al unir ramas: nucleo_financiero.clave_cerrada (R-BIL-60) y aportes.clave_de_pago_cerrada (R-BIL-61).
-- 111 → 113 al unir tableros: garantia.propuesta_de_anulacion y garantia.decision_de_anulacion (CU-25).
-- 113 → 116: cumplimiento.registro_en_reporte (R-UIF-24), la medida corregida y el formulario medido de nuevo (R-UIF-23).
-- 116 → 117 al unir la octava tanda: identidad.hecho_del_aviso_de_medida (aviso de una medida sobre la cuenta).
-- 117 → 118 al sellar aportes.acceso_para_recargo (R-GRP-26).
-- 118 → 124 al sellar las seis tablas de la empresa en erp: extracto y sus líneas, rendición, gastos y resolución, y
-- contrato con proveedor (R-CTB-62 a 64, 2026-12-30).
-- 124 → 126 al sellar identidad.revision_de_acceso (E13, lo revisado no se reescribe) y
-- publicidad.declaracion_sin_vinculo (condición 190), 2026-12-30.
-- 126 → 127 al sellar garantia.paso_de_partida (R-GAR-34, 2026-12-30).
SELECT CASE WHEN count(*) = 127
            THEN 'OK    · R-AUD-01 las 127 tablas append-only están selladas'
            ELSE 'FALLA · R-AUD-01 ' || count(*) || ' de 127 tablas selladas' END
  FROM pg_trigger tg
  JOIN pg_class c ON c.oid = tg.tgrelid
 WHERE NOT tg.tgisinternal AND tg.tgname LIKE '%append\_only'
   -- Las particiones heredan el trigger de su tabla padre: contarlas infla el
   -- total (bitacora_evento tiene 75 particiones) y haría fallar la prueba sin
   -- que falte ningún sello. Se cuentan solo las tablas raíz.
   AND NOT c.relispartition;

-- --- R-BIL-08 · toda retención expira salvo orden de autoridad --------
SELECT pg_temp.debe_fallar('R-BIL-08 retención sin vencimiento', $q$
  INSERT INTO retencion_saldo (cuenta_billetera_id, motivo, monto, estado, creada_en)
  VALUES ('11111111-1111-1111-1111-111111111111', 'APORTE_PROGRAMADO', 10,
          'VIGENTE', now())
$q$);

SELECT pg_temp.debe_pasar('R-BIL-08 retención de autoridad sin vencimiento', $q$
  INSERT INTO retencion_saldo (cuenta_billetera_id, motivo, monto, estado, creada_en)
  VALUES ('11111111-1111-1111-1111-111111111111', 'ORDEN_AUTORIDAD', 10,
          'VIGENTE', now())
$q$);

-- --- R-BIL-07 y R-BIL-16 · los saldos se derivan del libro ------------
SELECT CASE WHEN saldo_retenido = 10 AND saldo_disponible = 90 AND saldo_total = 100
            THEN 'OK    · R-BIL-07/16 saldos derivados por trigger (100 = 90 + 10)'
            ELSE 'FALLA · R-BIL-07/16 disponible=' || saldo_disponible
                 || ' retenido=' || saldo_retenido || ' total=' || saldo_total END
  FROM cuenta_billetera WHERE numero_cuenta = 'PLT-0001';

SELECT CASE WHEN saldo_disponible = -100
            THEN 'OK    · R-BIL-16 la cuenta puente refleja el débito del libro'
            ELSE 'FALLA · R-BIL-16 cuenta puente con saldo ' || saldo_disponible END
  FROM cuenta_billetera WHERE numero_cuenta = 'PUE-0001';

SELECT CASE WHEN count(*) = 0
            THEN 'OK    · R-BIL-16 ninguna caché de saldo difiere del libro'
            ELSE 'FALLA · R-BIL-16 ' || count(*) || ' cuenta(s) con saldo divergente' END
  FROM (SELECT c.id FROM cuenta_billetera c
          LEFT JOIN movimiento_billetera m ON m.cuenta_billetera_id = c.id
         GROUP BY c.id, c.saldo_disponible, c.saldo_retenido
        HAVING c.saldo_disponible + c.saldo_retenido
             <> COALESCE(SUM(CASE WHEN m.sentido='CREDITO' THEN m.monto
                                  ELSE -m.monto END), 0)) x;

-- --- R-UIF-01 · umbrales como dato, con cita normativa y sin solape ---
-- Se usa PCC-01 + ELECTRONICA: combinación que los seeders no ocupan, para
-- que la prueba corra igual sobre una base ya sembrada.
SELECT pg_temp.debe_fallar('R-UIF-01 umbral sin cita normativa', $q$
  INSERT INTO umbral_reporte_uif (formulario, inciso, concepto_operacion,
      es_acumulado, umbral_usd, ventana_dias_calendario,
      exige_declaracion_origen_destino, reinicia_tras_superar, base_normativa,
      vigente_desde, activo)
  VALUES ('PCC-01', 'z', 'ELECTRONICA', TRUE, 1000, 3, TRUE, TRUE, '   ',
          current_date, TRUE)
$q$);

SELECT pg_temp.debe_pasar('R-UIF-01 umbral con cita normativa', $q$
  INSERT INTO umbral_reporte_uif (formulario, inciso, concepto_operacion,
      es_acumulado, umbral_usd, ventana_dias_calendario,
      exige_declaracion_origen_destino, reinicia_tras_superar, base_normativa,
      vigente_desde, activo)
  VALUES ('PCC-01', 'z', 'ELECTRONICA', TRUE, 1000, 3, TRUE, TRUE,
          'Prueba de humo — inciso ficticio', current_date, TRUE)
$q$);

SELECT pg_temp.debe_fallar('R-UIF-01 vigencias solapadas del mismo umbral', $q$
  INSERT INTO umbral_reporte_uif (formulario, inciso, concepto_operacion,
      es_acumulado, umbral_usd, ventana_dias_calendario,
      exige_declaracion_origen_destino, reinicia_tras_superar, base_normativa,
      vigente_desde, activo)
  VALUES ('PCC-01', 'z', 'ELECTRONICA', TRUE, 500, 3, TRUE, TRUE,
          'duplicado que se solapa', current_date, TRUE)
$q$);

SELECT pg_temp.debe_fallar('R-UIF-01 umbral acumulado sin ventana', $q$
  INSERT INTO umbral_reporte_uif (formulario, inciso, concepto_operacion,
      es_acumulado, umbral_usd, ventana_dias_calendario,
      exige_declaracion_origen_destino, reinicia_tras_superar, base_normativa,
      vigente_desde, activo)
  VALUES ('ROG-03', 'z', 'ACTIVO_VIRTUAL', TRUE, 1000, NULL, FALSE,
          TRUE, 'Prueba de humo — acumulado sin ventana', current_date, TRUE)
$q$);

-- --- R-UIF-22 · una medicion en bolivianos dice que cotizacion uso ----
SELECT pg_temp.debe_fallar('R-UIF-22 medición en bolivianos sin su cotización', $q$
  INSERT INTO operacion_evaluada_uif (transaccion_id, secuencia, usuario_id, tipo_transaccion, concepto_operacion, monto,
      moneda, tipo_cambio_aplicado, monto_equivalente_usd, fecha_operacion, ocurrida_en, estado, evaluada_en, registrada_en)
  VALUES (gen_random_uuid(), 1, gen_random_uuid(), 'RECARGA', 'CARGA_BILLETERA', 696, 'BOB', 6.96, 100, current_date, now(),
      'EVALUADA', now(), now())
$q$);

SELECT pg_temp.debe_pasar('R-UIF-22 medición en bolivianos con su cotización', $q$
  INSERT INTO operacion_evaluada_uif (transaccion_id, secuencia, usuario_id, tipo_transaccion, concepto_operacion, monto,
      moneda, tipo_cambio_aplicado, cotizacion_id, cotizacion_fecha, cotizacion_fuente, monto_equivalente_usd, fecha_operacion,
      ocurrida_en, estado, evaluada_en, registrada_en)
  VALUES (gen_random_uuid(), 1, gen_random_uuid(), 'RECARGA', 'CARGA_BILLETERA', 696, 'BOB', 6.96, gen_random_uuid(), current_date, 'MANUAL', 100,
      current_date, now(), 'EVALUADA', now(), now());
$q$);

-- --- R-UIF-23 · la medida corregida se guarda una vez, contra otra cotizacion, y no se edita ----
SELECT pg_temp.debe_fallar('R-UIF-23 corregir con la misma cotización', $q$
  INSERT INTO medicion_corregida_uif (transaccion_id, cotizacion_anterior_id, usuario_id, cambio_anterior, usd_anterior,
      medida_anterior_en, cotizacion_nueva_id, cambio_nuevo, usd_nuevo, corregida_en)
  SELECT gen_random_uuid(), x.id, gen_random_uuid(), 0.7, 1000, now(), x.id, 7, 100, now() FROM (SELECT gen_random_uuid() AS id) x
$q$);

-- --- R-UIF-06 · el reporte en cero tiene que ser coherente ------------
SELECT pg_temp.debe_fallar('R-UIF-06 reporte en cero con registros', $q$
  INSERT INTO catalogo_reporte_regulatorio (id, codigo, organismo, nombre,
      periodicidad, formato, plazo_dias, base_normativa, obligatorio, activo)
  VALUES ('55555555-5555-5555-5555-555555555555', 'PCC-01', 'UIF',
          'Formularios PCC-01 del mes', 'MENSUAL', 'CSV', 15,
          'Instructivo EIF art. 52', TRUE, TRUE);
  INSERT INTO reporte_regulatorio (catalogo_reporte_id, periodo, fecha_corte,
      estado, cantidad_registros, reporte_en_cero, monto_total, fecha_limite)
  VALUES ('55555555-5555-5555-5555-555555555555', '2026-07', current_date,
          'GENERADO', 12, TRUE, 0, current_date)
$q$);

-- --- R-UIF-07 · una alerta no se cierra sin conclusión ----------------
SELECT pg_temp.debe_fallar('R-UIF-07 alerta descartada sin conclusión', $q$
  INSERT INTO alerta_monitoreo_lft (regla_monitoreo_id, usuario_id,
      monto_involucrado, detalle, severidad, estado, detectada_en)
  VALUES (gen_random_uuid(), gen_random_uuid(), 0, '{}'::jsonb, 'ALTA', 'DESCARTADA', now())
$q$);

-- --- R-LIM-01 · denegar por omisión y respeto del techo ---------------
SELECT pg_temp.debe_fallar('R-LIM-01 concepto sin límite configurado', $q$
  SELECT fn_lim_evaluar('11111111-1111-1111-1111-111111111111',
                        'CONCEPTO_SIN_LIMITE', 100)
$q$);

-- Con los catálogos sembrados, el techo tiene que hacerse cumplir; sin ellos,
-- la misma llamada se rechaza por omisión. Las dos respuestas son correctas.
SELECT CASE WHEN EXISTS (SELECT 1 FROM limite_operativo_billetera
                          WHERE concepto = 'RETIRO' AND activo)
            THEN pg_temp.debe_fallar('R-LIM-01 retiro que supera el techo del nivel', $q$
                   SELECT fn_lim_evaluar('11111111-1111-1111-1111-111111111111',
                                         'RETIRO', 9999999)
                 $q$)
            ELSE 'OK    · R-LIM-01 sin catálogo de límites: se deniega por omisión'
       END;

-- --- R-LIC-01 · servicio no autorizado --------------------------------
SELECT CASE WHEN fn_lic_servicio_habilitado('BILLETERA') = FALSE
            THEN 'OK    · R-LIC-01 sin licencia cargada, el servicio no se habilita'
            ELSE 'FALLA · R-LIC-01 habilitó un servicio sin licencia' END;

-- =====================================================================
--  M13 · Contabilidad financiera y ERP (R-CTB)
-- =====================================================================

-- Actores propios de la prueba: los seeders mínimos no siembran usuarios, y
-- una prueba que dependa de que exista alguno se vuelve vacía sin avisar
-- (INSERT ... SELECT de cero filas no falla). Tres usuarios distintos hacen
-- falta para probar la segregación de funciones de R-CTB-05 y R-CTB-15.
SELECT pg_temp.debe_pasar('alta de usuarios de prueba', $q$
  INSERT INTO usuario (id, codigo_publico, nombres, apellidos, telefono_e164,
      fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
  VALUES ('cc000000-0000-0000-0000-00000000000a', 'ZZAPROB01', 'Aprobadora',
          'Prueba', '+59170000001', '1990-01-01', 'ACTIVO', 'COMPLETO',
          'es', 'America/La_Paz', now()),
         ('cc000000-0000-0000-0000-00000000000b', 'ZZPAGAD01', 'Pagador',
          'Prueba', '+59170000002', '1990-01-01', 'ACTIVO', 'COMPLETO',
          'es', 'America/La_Paz', now()),
         ('cc000000-0000-0000-0000-00000000000c', 'ZZCARGA01', 'Cargadora',
          'Prueba', '+59170000003', '1990-01-01', 'ACTIVO', 'COMPLETO',
          'es', 'America/La_Paz', now())
$q$);

-- La categoría necesita cuentas contables reales. Se crean acá y no se toman
-- del plan sembrado: aplicar.sql no carga seeders, así que depender de ellos
-- volvería la prueba vacía (INSERT ... SELECT de cero filas no falla) y
-- R-CTB-07 pasaría por violación de FK en vez de por el CHECK que se prueba.
SELECT pg_temp.debe_pasar('alta de cuenta contable de movimiento', $q$
  INSERT INTO cuenta_contable (id, codigo, nombre, tipo, naturaleza,
      nivel, es_cuenta_de_movimiento, saldo)
  VALUES ('cc000000-0000-0000-0000-00000000000d', 'ZZ-MOV', 'Movimiento prueba',
          'ACTIVO', 'DEUDORA', 2, TRUE, 0)
$q$);

SELECT pg_temp.debe_pasar('alta de categoría de activo fijo de prueba', $q$
  INSERT INTO categoria_activo_fijo (id, codigo, nombre, vida_util_meses,
      metodo_depreciacion, cuenta_activo_id, cuenta_depreciacion_id,
      cuenta_gasto_depreciacion_id)
  VALUES ('cc000000-0000-0000-0000-00000000000c', 'ZZ-CAT', 'Categoria prueba',
          12, 'LINEA_RECTA', 'cc000000-0000-0000-0000-00000000000d',
          'cc000000-0000-0000-0000-00000000000d',
          'cc000000-0000-0000-0000-00000000000d')
$q$);

-- Datos propios: ejercicio de un año que ningún seeder usa, y dos cuentas
-- contables con códigos fuera del plan sembrado.
SELECT pg_temp.debe_pasar('alta de ejercicio fiscal de prueba', $q$
  INSERT INTO ejercicio_fiscal (id, anio, fecha_inicio, fecha_fin, estado)
  VALUES ('aa000000-0000-0000-0000-000000000001', 2999,
          '2999-01-01', '2999-12-31', 'ABIERTO')
$q$);

SELECT pg_temp.debe_pasar('alta de período contable abierto', $q$
  INSERT INTO periodo_contable (id, ejercicio_fiscal_id, mes,
      fecha_inicio, fecha_fin, estado)
  VALUES ('aa000000-0000-0000-0000-000000000010',
          'aa000000-0000-0000-0000-000000000001', 1,
          '2999-01-01', '2999-01-31', 'ABIERTO')
$q$);

SELECT pg_temp.debe_pasar('alta de período contable cerrado', $q$
  INSERT INTO periodo_contable (id, ejercicio_fiscal_id, mes,
      fecha_inicio, fecha_fin, estado)
  VALUES ('aa000000-0000-0000-0000-000000000011',
          'aa000000-0000-0000-0000-000000000001', 2,
          '2999-02-01', '2999-02-28', 'CERRADO')
$q$);

-- R-CTB-01 · un solo período por ejercicio y mes
SELECT pg_temp.debe_fallar('R-CTB-01 período repetido en el mismo mes', $q$
  INSERT INTO periodo_contable (ejercicio_fiscal_id, mes,
      fecha_inicio, fecha_fin, estado)
  VALUES ('aa000000-0000-0000-0000-000000000001', 1,
          '2999-01-01', '2999-01-31', 'ABIERTO')
$q$);

-- R-CTB-01 · nada se asienta en un período cerrado
SELECT pg_temp.debe_fallar('R-CTB-01 asiento contra período cerrado', $q$
  INSERT INTO asiento_contable (fecha, glosa, origen_tipo, origen_id,
      periodo_contable_id, estado)
  VALUES (now(), 'asiento en periodo cerrado', 'AJUSTE', gen_random_uuid(),
          'aa000000-0000-0000-0000-000000000011', 'BORRADOR')
$q$);

SELECT pg_temp.debe_pasar('R-CTB-01 asiento contra período abierto aceptado', $q$
  INSERT INTO asiento_contable (id, fecha, glosa, origen_tipo, origen_id,
      periodo_contable_id, estado)
  VALUES ('aa000000-0000-0000-0000-000000000020', now(), 'asiento valido',
          'AJUSTE', gen_random_uuid(),
          'aa000000-0000-0000-0000-000000000010', 'BORRADOR')
$q$);

-- R-CTB-01 · el asiento sin período recibe el de su fecha; con ese cerrado, el siguiente abierto
SELECT pg_temp.debe_pasar('R-CTB-01 asiento sin período recibe el que le toca', $q$
  INSERT INTO periodo_contable (id, ejercicio_fiscal_id, mes, fecha_inicio, fecha_fin, estado)
  VALUES ('aa000000-0000-0000-0000-000000000012',
          'aa000000-0000-0000-0000-000000000001', 3, '2999-03-01', '2999-03-31', 'ABIERTO');
  INSERT INTO asiento_contable (id, fecha, glosa, origen_tipo, origen_id, estado) VALUES
    ('aa000000-0000-0000-0000-000000000021', '2999-01-31 23:59:59-04', 'ultimo segundo de enero', 'AJUSTE',
     gen_random_uuid(), 'BORRADOR'),
    ('aa000000-0000-0000-0000-000000000022', '2999-02-10 12:00:00-04', 'febrero ya cerro', 'AJUSTE',
     gen_random_uuid(), 'BORRADOR');
  DO $d$ BEGIN
    IF (SELECT array_agg(right(periodo_contable_id::text, 2) ORDER BY id) FROM asiento_contable
         WHERE id IN ('aa000000-0000-0000-0000-000000000021', 'aa000000-0000-0000-0000-000000000022'))
       IS DISTINCT FROM ARRAY['10', '12'] THEN
      RAISE EXCEPTION 'el período asignado no es el esperado';
    END IF;
  END $d$
$q$);
-- R-CTB-17 · un período cerrado no cambia más, y ninguno se cierra sin pasar por EN_CIERRE
SELECT pg_temp.debe_fallar('R-CTB-17 reabrir un período cerrado', $q$
  UPDATE periodo_contable SET estado = 'ABIERTO' WHERE estado = 'CERRADO' $q$);
SELECT pg_temp.debe_fallar('R-CTB-17 cerrar un período sin pasar por EN_CIERRE', $q$
  UPDATE periodo_contable SET estado = 'CERRADO' WHERE estado = 'ABIERTO' $q$);

-- R-CTB-23 · un hecho del ERP entra una vez y completo
SELECT pg_temp.debe_pasar('R-CTB-23 un hecho completo', $q$
  INSERT INTO hecho_contable_recibido (hecho, origen_tipo, origen_id, fecha, moneda, conceptos, evento_id, correlacion_id)
  VALUES ('FACTURA_APROBADA', 'FACTURA_PROVEEDOR', 'aa000000-0000-0000-0000-0000000000f1', '2999-01-05', 'BOB',
          '{"TOTAL":"1.00"}', gen_random_uuid(), gen_random_uuid()) $q$);
SELECT pg_temp.debe_fallar('R-CTB-23 el mismo documento otra vez', $q$
  INSERT INTO hecho_contable_recibido (hecho, origen_tipo, origen_id, fecha, moneda, conceptos, evento_id, correlacion_id)
  VALUES ('FACTURA_APROBADA', 'FACTURA_PROVEEDOR', 'aa000000-0000-0000-0000-0000000000f1', '2999-01-05', 'BOB',
          '{"TOTAL":"2.00"}', gen_random_uuid(), gen_random_uuid()) $q$);
SELECT pg_temp.debe_fallar('R-CTB-23 un hecho sin su total', $q$
  INSERT INTO hecho_contable_recibido (hecho, origen_tipo, origen_id, fecha, moneda, conceptos, evento_id, correlacion_id)
  VALUES ('FACTURA_APROBADA', 'FACTURA_PROVEEDOR', 'aa000000-0000-0000-0000-0000000000f2', '2999-01-05', 'BOB',
          '{}', gen_random_uuid(), gen_random_uuid()) $q$);

-- R-CTB-02 · una cuenta sumarizadora no recibe movimientos
SELECT pg_temp.debe_pasar('alta de cuenta contable sumarizadora', $q$
  INSERT INTO cuenta_contable (id, codigo, nombre, tipo, naturaleza,
      nivel, es_cuenta_de_movimiento, saldo)
  VALUES ('aa000000-0000-0000-0000-000000000030', 'ZZ-SUM', 'Sumarizadora prueba',
          'ACTIVO', 'DEUDORA', 1, FALSE, 0)
$q$);

SELECT pg_temp.debe_fallar('R-CTB-02 movimiento sobre cuenta sumarizadora', $q$
  INSERT INTO movimiento_contable (asiento_id, cuenta_id, debe, haber, descripcion)
  VALUES ('aa000000-0000-0000-0000-000000000020',
          'aa000000-0000-0000-0000-000000000030', 100, 0, 'no deberia entrar')
$q$);

SELECT pg_temp.debe_pasar('R-CTB-02 movimiento sobre cuenta de movimiento aceptado', $q$
  INSERT INTO movimiento_contable (asiento_id, cuenta_id, debe, haber, descripcion)
  VALUES ('aa000000-0000-0000-0000-000000000020',
          'cc000000-0000-0000-0000-00000000000d', 100, 0, 'movimiento valido')
$q$);

-- R-CTB-22 · el saldo avanza con el movimiento, nadie más lo escribe y una diferencia frena el cierre
SELECT CASE WHEN (SELECT saldo FROM cuenta_contable WHERE id = 'cc000000-0000-0000-0000-00000000000d') = 100
             AND NOT EXISTS (SELECT 1 FROM fn_ctb_saldos_distintos())
            THEN 'OK    · R-CTB-22 el movimiento sumó lo suyo y todo saldo es el del mayor'
            ELSE 'FALLA · R-CTB-22 hay un saldo distinto del mayor' END;
SELECT CASE WHEN has_column_privilege('svc_nucleo_financiero', 'nucleo_financiero.cuenta_contable', 'nombre', 'UPDATE')
             AND NOT has_column_privilege('svc_nucleo_financiero', 'nucleo_financiero.cuenta_contable', 'saldo', 'UPDATE')
             AND NOT has_column_privilege('svc_nucleo_financiero', 'nucleo_financiero.cuenta_contable', 'saldo', 'INSERT')
             AND NOT has_function_privilege('svc_nucleo_financiero', 'aportes.fn_ctb_recalcular_saldo(uuid)', 'EXECUTE')
             AND has_function_privilege('svc_nucleo_financiero', 'aportes.fn_ctb_saldos_distintos()', 'EXECUTE')
             AND NOT has_function_privilege('svc_publicidad', 'aportes.fn_ctb_saldos_distintos()', 'EXECUTE')
            THEN 'OK    · R-CTB-22 el servicio no puede escribir el saldo contable'
            ELSE 'FALLA · R-CTB-22 el servicio puede escribir el saldo contable' END;
SELECT pg_temp.debe_pasar('R-CTB-22 con una diferencia no se cierra el mes', $q$
  DO $d$
  DECLARE v_error TEXT := '';
  BEGIN
    BEGIN
      UPDATE cuenta_contable SET saldo = saldo + 1 WHERE id = 'cc000000-0000-0000-0000-00000000000d';
      UPDATE periodo_contable SET estado = 'EN_CIERRE', cierre_en_curso = gen_random_uuid()
       WHERE id = 'aa000000-0000-0000-0000-000000000010';
      UPDATE periodo_contable SET estado = 'CERRADO', cierre_en_curso = NULL
       WHERE id = 'aa000000-0000-0000-0000-000000000010';
    EXCEPTION WHEN OTHERS THEN v_error := SQLERRM;
    END;
    IF v_error NOT LIKE 'R-CTB-22:%' THEN
      RAISE EXCEPTION 'no lo frenó R-CTB-22 sino: %', v_error;
    END IF;
  END $d$
$q$);

-- R-CTB-02 · una cuenta no es su propio padre
SELECT pg_temp.debe_fallar('R-CTB-02 cuenta contable padre de sí misma', $q$
  UPDATE cuenta_contable
     SET cuenta_padre_id = 'aa000000-0000-0000-0000-000000000030'
   WHERE id = 'aa000000-0000-0000-0000-000000000030'
$q$);

-- R-CTB-04 · el saldo pagado nunca supera el monto de la factura
SELECT pg_temp.debe_pasar('alta de tercero comercial de prueba', $q$
  INSERT INTO tercero_comercial (id, tipo, razon_social, numero_documento,
      estado, creado_en)
  VALUES ('aa000000-0000-0000-0000-000000000040', 'PROVEEDOR',
          'Proveedor de prueba', 'ZZ-999999', 'ACTIVO', now())
$q$);

SELECT pg_temp.debe_fallar('R-CTB-04 factura con pagado mayor al monto', $q$
  INSERT INTO factura_proveedor (tercero_comercial_id, numero_factura,
      fecha_emision, fecha_vencimiento, monto, moneda, monto_pagado, estado,
      registrada_por)
  VALUES ('aa000000-0000-0000-0000-000000000040', 'F-ZZ-1',
          '2999-01-05', '2999-02-05', 100, 'BOB', 500, 'REGISTRADA',
          'cc000000-0000-0000-0000-00000000000a')
$q$);

SELECT pg_temp.debe_fallar('R-CTB-04 factura que vence antes de emitirse', $q$
  INSERT INTO factura_proveedor (tercero_comercial_id, numero_factura,
      fecha_emision, fecha_vencimiento, monto, moneda, monto_pagado, estado,
      registrada_por)
  VALUES ('aa000000-0000-0000-0000-000000000040', 'F-ZZ-2',
          '2999-03-05', '2999-01-05', 100, 'BOB', 0, 'REGISTRADA',
          'cc000000-0000-0000-0000-00000000000a')
$q$);

-- R-CTB-05 · quien aprueba la factura no autoriza su pago
SELECT pg_temp.debe_pasar('alta de factura de prueba', $q$
  INSERT INTO factura_proveedor (id, tercero_comercial_id, numero_factura,
      fecha_emision, fecha_vencimiento, monto, moneda, monto_pagado,
      estado, registrada_por)
  VALUES ('aa000000-0000-0000-0000-000000000050',
          'aa000000-0000-0000-0000-000000000040', 'F-ZZ-3',
          '2999-01-05', '2999-02-05', 100, 'BOB', 0, 'REGISTRADA',
          'cc000000-0000-0000-0000-00000000000c')
$q$);

SELECT pg_temp.debe_fallar('R-CTB-15 quien carga la factura la aprueba', $q$
  INSERT INTO aprobacion_factura_proveedor (factura_proveedor_id, aprobada_por, aprobada_en)
  VALUES ('aa000000-0000-0000-0000-000000000050', 'cc000000-0000-0000-0000-00000000000c', now())
$q$);

-- El proveedor de prueba nació sin autor, como los de antes: primero alguien responde por él.
SELECT pg_temp.debe_fallar('R-CTB-15 aprobar sin saber quién dio de alta al proveedor', $q$
  INSERT INTO aprobacion_factura_proveedor (factura_proveedor_id, aprobada_por, aprobada_en)
  VALUES ('aa000000-0000-0000-0000-000000000050', 'cc000000-0000-0000-0000-00000000000a', now())
$q$);
SELECT pg_temp.debe_pasar('R-CTB-15 una persona reconfirma al proveedor', $q$
  INSERT INTO reconfirmacion_de_autor (documento_tipo, documento_id, reconfirmada_por, reconfirmada_en, motivo)
  VALUES ('PROVEEDOR', 'aa000000-0000-0000-0000-000000000040', 'cc000000-0000-0000-0000-00000000000c', now(), 'Prueba')
$q$);
SELECT pg_temp.debe_fallar('R-CTB-15 reconfirmar dos veces', $q$
  INSERT INTO reconfirmacion_de_autor (documento_tipo, documento_id, reconfirmada_por, reconfirmada_en, motivo)
  VALUES ('PROVEEDOR', 'aa000000-0000-0000-0000-000000000040', 'cc000000-0000-0000-0000-00000000000b', now(), 'Prueba')
$q$);

SELECT pg_temp.debe_pasar('R-CTB-15 otra persona la aprueba', $q$
  INSERT INTO aprobacion_factura_proveedor (factura_proveedor_id, aprobada_por, aprobada_en)
  VALUES ('aa000000-0000-0000-0000-000000000050', 'cc000000-0000-0000-0000-00000000000a', now())
$q$);

SELECT pg_temp.debe_fallar('R-CTB-05 el aprobador autoriza su propio pago', $q$
  INSERT INTO pago_a_proveedor (factura_proveedor_id, monto, moneda,
      fecha_pago, forma_pago, autorizado_por, numero_comprobante)
  VALUES ('aa000000-0000-0000-0000-000000000050', 50, 'BOB', now(),
          'TRANSFERENCIA', 'cc000000-0000-0000-0000-00000000000a', 'ZZ-1')
$q$);

SELECT pg_temp.debe_pasar('R-CTB-05 un pagador distinto sí puede pagar', $q$
  INSERT INTO pago_a_proveedor (factura_proveedor_id, monto, moneda,
      fecha_pago, forma_pago, autorizado_por, numero_comprobante)
  VALUES ('aa000000-0000-0000-0000-000000000050', 50, 'BOB', now(),
          'TRANSFERENCIA', 'cc000000-0000-0000-0000-00000000000b', 'ZZ-1')
$q$);

SELECT pg_temp.debe_fallar('R-CTB-16 el mismo comprobante escrito distinto', $q$
  INSERT INTO pago_a_proveedor (factura_proveedor_id, monto, moneda,
      fecha_pago, forma_pago, autorizado_por, numero_comprobante)
  VALUES ('aa000000-0000-0000-0000-000000000050', 10, 'BOB', now(),
          'TRANSFERENCIA', 'cc000000-0000-0000-0000-00000000000b', ' zz1')
$q$);

SELECT pg_temp.debe_fallar('R-CTB-04 pagar un centavo más que el saldo', $q$
  INSERT INTO pago_a_proveedor (factura_proveedor_id, monto, moneda,
      fecha_pago, forma_pago, autorizado_por, numero_comprobante)
  SELECT f.id, f.monto - erp.fn_ctb_saldado('FACTURA', f.id) + 0.01, 'BOB', now(),
         'TRANSFERENCIA', 'cc000000-0000-0000-0000-00000000000b', 'ZZ-2'
    FROM factura_proveedor f WHERE f.id = 'aa000000-0000-0000-0000-000000000050'
$q$);

-- R-CTB-06 · no se cobra más de lo que se debe
SELECT pg_temp.debe_fallar('R-CTB-06 cuenta por cobrar sobrecobrada', $q$
  INSERT INTO cuenta_por_cobrar (origen_tipo, origen_id, monto, moneda,
      monto_cobrado, fecha_vencimiento, estado, abierta_por)
  VALUES ('OTRO', gen_random_uuid(), 100, 'BOB', 500, '2999-03-01', 'PENDIENTE', gen_random_uuid())
$q$);

-- R-CTB-52 · una cuenta por cobrar dice quién la abrió
SELECT pg_temp.debe_fallar('R-CTB-52 cuenta por cobrar sin autor', $q$
  INSERT INTO cuenta_por_cobrar (origen_tipo, origen_id, monto, moneda,
      monto_cobrado, fecha_vencimiento, estado)
  VALUES ('OTRO', gen_random_uuid(), 100, 'BOB', 0, '2999-03-01', 'PENDIENTE')
$q$);

-- R-CTB-07 · una depreciación por activo y período
SELECT pg_temp.debe_fallar('R-CTB-07 activo con residual mayor al costo', $q$
  INSERT INTO activo_fijo (categoria_activo_fijo_id, codigo_inventario,
      descripcion, fecha_adquisicion, costo_adquisicion, moneda,
      valor_residual, depreciacion_acumulada, estado)
  VALUES ('cc000000-0000-0000-0000-00000000000c', 'INV-ZZ-1',
          'activo de prueba', '2999-01-10', 100, 'BOB', 500, 0, 'ACTIVO')
$q$);

-- R-CTB-08 · el cierre guarda un cuadre que cuadra
SELECT pg_temp.debe_fallar('R-CTB-08 cierre de período descuadrado', $q$
  INSERT INTO cierre_periodo_contable (periodo_contable_id, cerrado_en,
      cerrado_por, total_debe, total_haber)
  VALUES ('aa000000-0000-0000-0000-000000000010', now(),
          'cc000000-0000-0000-0000-00000000000a', 100, 50)
$q$);

-- =====================================================================
--  M14 · Publicidad y campañas (R-PUB)
-- =====================================================================

-- R-NOT-10 · el descanso y el tope de los avisos comerciales se cambian entre dos personas
SELECT pg_temp.debe_pasar('alta de la primera política de avisos comerciales', $q$
  INSERT INTO politica_marketing (descanso_desde, descanso_hasta, maximo_envios, ventana_dias, provisoria, vigente_desde)
  -- Misma fecha que la semilla 36: esta fila queda, y con otra fecha R-NOT-10 rechazaría sembrar después.
  SELECT '20:00', '09:00', 2, 7, FALSE, '2026-12-25T00:00:00-04:00'
   WHERE NOT EXISTS (SELECT 1 FROM politica_marketing)  -- con la semilla puesta ya hay una, y otra se rechaza
$q$);

SELECT pg_temp.debe_fallar('R-NOT-10 política de avisos sin una propuesta aprobada', $q$
  INSERT INTO politica_marketing (descanso_desde, descanso_hasta, maximo_envios, ventana_dias, provisoria, vigente_desde)
  VALUES ('12:00', '12:01', 30, 1, FALSE, now())
$q$);

-- R-PUB-01 · un anunciante es organizador o socio comercial, nunca ninguno
SELECT pg_temp.debe_fallar('R-PUB-01 anunciante sin ninguna referencia', $q$
  INSERT INTO anunciante (tipo, razon_social_facturacion, estado, creado_en)
  VALUES ('SOCIO_COMERCIAL', 'Sin referencia', 'ACTIVO', now())
$q$);

SELECT pg_temp.debe_pasar('alta de socio comercial de prueba', $q$
  INSERT INTO socio_comercial (id, razon_social, numero_documento,
      email_contacto, estado, creado_en)
  VALUES ('bb000000-0000-0000-0000-000000000001', 'Socio de prueba',
          'ZZ-888888', 'socio@prueba.test', 'ACTIVO', now())
$q$);

SELECT pg_temp.debe_fallar('R-PUB-01 anunciante tipo ORGANIZADOR con socio comercial', $q$
  INSERT INTO anunciante (tipo, socio_comercial_id,
      razon_social_facturacion, estado, creado_en)
  VALUES ('ORGANIZADOR', 'bb000000-0000-0000-0000-000000000001',
          'Tipo cruzado', 'ACTIVO', now())
$q$);

SELECT pg_temp.debe_pasar('R-PUB-01 anunciante socio comercial bien formado', $q$
  INSERT INTO anunciante (id, tipo, socio_comercial_id,
      razon_social_facturacion, estado, creado_en)
  VALUES ('bb000000-0000-0000-0000-000000000010', 'SOCIO_COMERCIAL',
          'bb000000-0000-0000-0000-000000000001', 'Socio de prueba',
          'ACTIVO', now())
$q$);

-- R-PUB-02 · una cuenta publicitaria por anunciante
SELECT pg_temp.debe_pasar('alta de cuenta publicitaria', $q$
  INSERT INTO cuenta_publicitaria (id, anunciante_id, limite_gasto_mensual,
      moneda, saldo_consumido_mes, estado, creada_en)
  VALUES ('bb000000-0000-0000-0000-000000000020',
          'bb000000-0000-0000-0000-000000000010', 1000, 'BOB', 0, 'ACTIVA', now())
$q$);

SELECT pg_temp.debe_fallar('R-PUB-02 segunda cuenta publicitaria del mismo anunciante', $q$
  INSERT INTO cuenta_publicitaria (anunciante_id, limite_gasto_mensual,
      moneda, saldo_consumido_mes, estado, creada_en)
  VALUES ('bb000000-0000-0000-0000-000000000010', 500, 'BOB', 0, 'ACTIVA', now())
$q$);

SELECT pg_temp.debe_fallar('R-PUB-02 consumo por encima del límite mensual', $q$
  UPDATE cuenta_publicitaria SET saldo_consumido_mes = 5000
   WHERE id = 'bb000000-0000-0000-0000-000000000020'
$q$);

-- R-PUB-03 · el consumo de una campaña no supera su presupuesto
SELECT pg_temp.debe_fallar('R-PUB-03 campaña con consumo sobre el presupuesto', $q$
  INSERT INTO campana_publicitaria (cuenta_publicitaria_id, nombre, objetivo,
      presupuesto_total, presupuesto_consumido, moneda, fecha_inicio, estado)
  VALUES ('bb000000-0000-0000-0000-000000000020', 'Campana mala', 'TRAFICO',
          100, 500, 'BOB', now(), 'BORRADOR')
$q$);

SELECT pg_temp.debe_fallar('R-PUB-03 campaña ACTIVA sin aprobador', $q$
  INSERT INTO campana_publicitaria (cuenta_publicitaria_id, nombre, objetivo,
      presupuesto_total, presupuesto_consumido, moneda, fecha_inicio, estado)
  VALUES ('bb000000-0000-0000-0000-000000000020', 'Campana sin aprobar',
          'TRAFICO', 100, 0, 'BOB', now(), 'ACTIVA')
$q$);

-- R-PUB-43 · quien crea una campaña no la aprueba
SELECT pg_temp.debe_fallar('R-PUB-43 campaña aprobada por quien la creó', $q$
  INSERT INTO campana_publicitaria (cuenta_publicitaria_id, nombre, objetivo,
      presupuesto_total, presupuesto_consumido, moneda, fecha_inicio, estado, creada_por, aprobada_por)
  VALUES ('bb000000-0000-0000-0000-000000000020', 'Campana autoaprobada',
          'TRAFICO', 100, 0, 'BOB', now(), 'ACTIVA',
          'cc000000-0000-0000-0000-00000000000a', 'cc000000-0000-0000-0000-00000000000a')
$q$);

SELECT pg_temp.debe_fallar('R-PUB-43 campaña sin autor registrado que entra en entrega', $q$
  INSERT INTO campana_publicitaria (id, cuenta_publicitaria_id, nombre, objetivo,
      presupuesto_total, presupuesto_consumido, moneda, fecha_inicio, estado)
  VALUES ('bb000000-0000-0000-0000-000000000043', 'bb000000-0000-0000-0000-000000000020', 'Campana de antes',
          'TRAFICO', 100, 0, 'BOB', now(), 'EN_REVISION');
  UPDATE campana_publicitaria SET estado = 'ACTIVA', aprobada_por = 'cc000000-0000-0000-0000-00000000000a'
   WHERE id = 'bb000000-0000-0000-0000-000000000043'
$q$);

-- R-PUB-04 · ninguna pieza sin moderar llega a entregarse
SELECT pg_temp.debe_pasar('alta de pieza creativa pendiente', $q$
  INSERT INTO pieza_creativa (id, anunciante_id, titulo, url_recurso,
      tipo_recurso, estado_moderacion, creada_en)
  VALUES ('bb000000-0000-0000-0000-000000000030',
          'bb000000-0000-0000-0000-000000000010', 'Pieza pendiente',
          'https://ejemplo.test/a.png', 'IMAGEN', 'PENDIENTE', now())
$q$);

SELECT pg_temp.debe_pasar('alta de campaña y conjunto para la prueba', $q$
  INSERT INTO campana_publicitaria (id, cuenta_publicitaria_id, nombre,
      objetivo, presupuesto_total, presupuesto_consumido, moneda,
      fecha_inicio, estado)
  VALUES ('bb000000-0000-0000-0000-000000000040',
          'bb000000-0000-0000-0000-000000000020', 'Campana prueba', 'TRAFICO',
          1000, 0, 'BOB', now(), 'BORRADOR');
  INSERT INTO segmento_audiencia (id, nombre, criterios, reutilizable,
      creado_por, creado_en)
  VALUES ('bb000000-0000-0000-0000-000000000050', 'Segmento prueba',
          '{}'::jsonb, TRUE, 'cc000000-0000-0000-0000-00000000000a', now());
  INSERT INTO espacio_publicitario (id, codigo, nombre, tipo,
      capacidad_maxima_simultanea, activo)
  VALUES ('bb000000-0000-0000-0000-000000000060', 'ZZ-ESP', 'Espacio prueba',
          'BANNER_INICIO', 1, TRUE);
  INSERT INTO conjunto_anuncios (id, campana_publicitaria_id,
      segmento_audiencia_id, espacio_publicitario_id, nombre,
      presupuesto_diario, moneda, puja_maxima, modelo_puja, estado)
  VALUES ('bb000000-0000-0000-0000-000000000070',
          'bb000000-0000-0000-0000-000000000040',
          'bb000000-0000-0000-0000-000000000050',
          'bb000000-0000-0000-0000-000000000060', 'Conjunto prueba',
          100, 'BOB', 5, 'CPM', 'ACTIVO')
$q$);

SELECT pg_temp.debe_fallar('R-PUB-04 anuncio con pieza sin aprobar', $q$
  INSERT INTO anuncio (conjunto_anuncios_id, pieza_creativa_id, estado)
  VALUES ('bb000000-0000-0000-0000-000000000070',
          'bb000000-0000-0000-0000-000000000030', 'PROGRAMADO')
$q$);

-- R-PUB-05 · un rechazo sin motivo no es un rechazo
SELECT pg_temp.debe_fallar('R-PUB-05 revisión que rechaza sin motivo', $q$
  INSERT INTO revision_creativa (pieza_creativa_id, revisada_por, decision,
      revisada_en)
  VALUES ('bb000000-0000-0000-0000-000000000030',
          'cc000000-0000-0000-0000-00000000000a', 'RECHAZADA', now())
$q$);

-- R-PUB-40 · las líneas de una factura suman su total (control diferido: se adelanta para verlo acá)
SELECT pg_temp.debe_fallar('R-PUB-40 factura de publicidad sin líneas que la expliquen', $q$
  INSERT INTO factura_publicidad (cuenta_publicitaria_id, periodo,
      monto_total, moneda, estado, generada_en)
  VALUES ('bb000000-0000-0000-0000-000000000020', '2019-02', 100, 'BOB',
          'GENERADA', now());
  SET CONSTRAINTS tg_factura_publicidad_cuadra IMMEDIATE
$q$);

-- R-PUB-50 · solo un mes terminado, según el reloj de la base
SELECT pg_temp.debe_fallar('R-PUB-50 factura de publicidad del mes en curso', $q$
  INSERT INTO factura_publicidad (cuenta_publicitaria_id, periodo,
      monto_total, moneda, estado, generada_en)
  VALUES ('bb000000-0000-0000-0000-000000000020', to_char(now() AT TIME ZONE 'America/La_Paz', 'YYYY-MM'), 100, 'BOB',
          'GENERADA', now())
$q$);

-- R-PUB-06 · un período de facturación por cuenta publicitaria
SELECT pg_temp.debe_pasar('alta de factura de publicidad', $q$
  INSERT INTO factura_publicidad (id, cuenta_publicitaria_id, periodo,
      monto_total, moneda, estado, generada_en)
  VALUES ('bb000000-0000-0000-0000-000000000080',
          'bb000000-0000-0000-0000-000000000020', '2019-01', 100, 'BOB',
          'GENERADA', now());
  INSERT INTO linea_factura_publicidad (factura_publicidad_id, campana_publicitaria_id, consumo, monto, moneda)
  VALUES ('bb000000-0000-0000-0000-000000000080', 'bb000000-0000-0000-0000-000000000040', 100, 100, 'BOB')
$q$);

-- R-PUB-51 · una línea no cobra un mes posterior al de su factura
SELECT pg_temp.debe_fallar('R-PUB-51 línea de un mes posterior al de su factura', $q$
  INSERT INTO linea_factura_publicidad (factura_publicidad_id, campana_publicitaria_id, periodo_consumo, consumo, monto, moneda)
  VALUES ('bb000000-0000-0000-0000-000000000080', 'bb000000-0000-0000-0000-000000000040', '2019-02', 1, 0, 'BOB')
$q$);

-- R-PUB-52 y R-CTB-30 · una factura de publicidad, una cuenta por cobrar, y por lo mismo
SELECT pg_temp.debe_fallar('R-PUB-52 cuenta por cobrar por otro importe que la factura', $q$
  INSERT INTO cuenta_por_cobrar (origen_tipo, origen_id, monto, moneda,
      monto_cobrado, fecha_vencimiento, estado, abierta_por)
  VALUES ('FACTURA_PUBLICIDAD', 'bb000000-0000-0000-0000-000000000080', 99, 'BOB', 0, '2999-03-01', 'PENDIENTE',
          gen_random_uuid())
$q$);

SELECT pg_temp.debe_pasar('alta de la cuenta por cobrar de una factura de publicidad', $q$
  INSERT INTO cuenta_por_cobrar (origen_tipo, origen_id, monto, moneda,
      monto_cobrado, fecha_vencimiento, estado, abierta_por)
  VALUES ('FACTURA_PUBLICIDAD', 'bb000000-0000-0000-0000-000000000080', 100, 'BOB', 0, '2999-03-01', 'PENDIENTE',
          gen_random_uuid())
$q$);

SELECT pg_temp.debe_fallar('R-CTB-30 segunda cuenta por cobrar de la misma factura', $q$
  INSERT INTO cuenta_por_cobrar (origen_tipo, origen_id, monto, moneda,
      monto_cobrado, fecha_vencimiento, estado, abierta_por)
  VALUES ('FACTURA_PUBLICIDAD', 'bb000000-0000-0000-0000-000000000080', 100, 'BOB', 0, '2999-03-01', 'PENDIENTE',
          gen_random_uuid())
$q$);

SELECT pg_temp.debe_fallar('R-PUB-06 segunda factura del mismo período', $q$
  INSERT INTO factura_publicidad (cuenta_publicitaria_id, periodo,
      monto_total, moneda, estado, generada_en)
  VALUES ('bb000000-0000-0000-0000-000000000020', '2019-01', 200, 'BOB',
          'GENERADA', now())
$q$);

-- R-PUB-42 · un comprobante que no se puede comparar no respalda una factura
SELECT pg_temp.debe_fallar('R-PUB-42 factura de publicidad con un comprobante que no corresponde', $q$
  INSERT INTO factura_publicidad (cuenta_publicitaria_id, periodo,
      monto_total, moneda, factura_electronica_id, estado, generada_en)
  VALUES ('bb000000-0000-0000-0000-000000000020', '2019-03', 100, 'BOB',
          gen_random_uuid(), 'FACTURADA', now())
$q$);

-- =====================================================================
--  M1 · Acceso administrativo (R-SEG-10/11/12) — ADR-038
--
--  Se prueba el comportamiento, no la presencia: que un operador sin segundo
--  factor NO abra sesión, que su factor no pueda ser un mensaje, y que
--  cambiar su credencial no deje nada vivo detrás. Los actores son propios
--  de la prueba: depender de los seeders la volvería vacía sin avisar.
-- =====================================================================

SELECT pg_temp.debe_pasar('alta de actores de acceso administrativo', $q$
  INSERT INTO usuario (id, codigo_publico, nombres, apellidos, telefono_e164,
      fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
  VALUES ('cc000000-0000-0000-0000-0000000000f1', 'ZZOPERA01', 'Operadora',
          'Prueba', '+59170000011', '1990-01-01', 'ACTIVO', 'COMPLETO',
          'es', 'America/La_Paz', now()),
         ('cc000000-0000-0000-0000-0000000000f2', 'ZZPARTI01', 'Participante',
          'Prueba', '+59170000012', '1990-01-01', 'ACTIVO', 'COMPLETO',
          'es', 'America/La_Paz', now());
  INSERT INTO rol (id, codigo, nombre, ambito, es_sistema)
  VALUES ('cc000000-0000-0000-0000-0000000000f3', 'ZZ_OPERATIVO',
          'Rol operativo de prueba', 'GLOBAL', FALSE);
  INSERT INTO asignacion_rol (usuario_id, rol_id, ambito, ambito_id,
      otorgada_por, otorgada_en)
  VALUES ('cc000000-0000-0000-0000-0000000000f1',
          'cc000000-0000-0000-0000-0000000000f3', 'GLOBAL', NULL,
          'cc000000-0000-0000-0000-00000000000a', now());
  INSERT INTO dispositivo (id, usuario_id, huella, plataforma, modelo,
      version_app, es_confiable, autorizado_en, ultimo_uso_en)
  VALUES ('cc000000-0000-0000-0000-0000000000f4',
          'cc000000-0000-0000-0000-0000000000f1', 'ZZ-HUELLA-OPERADORA',
          'WEB', 'Escritorio', '1.0', TRUE, now(), now());
  INSERT INTO credencial_acceso (id, usuario_id, hash_contrasena, algoritmo,
      parametros_kdf, requiere_cambio, cambiada_en)
  VALUES ('cc000000-0000-0000-0000-0000000000f5',
          'cc000000-0000-0000-0000-0000000000f1', 'hash-viejo', 'ARGON2ID',
          '{}'::jsonb, FALSE, now())
$q$);

-- R-SEG-10 · sin TOTP confirmado no hay sesión de operador
SELECT pg_temp.debe_fallar('R-SEG-10 sesión de operador sin segundo factor', $q$
  INSERT INTO sesion (usuario_id, dispositivo_id, iniciada_en,
      ultima_actividad_en, expira_en, ip_origen)
  VALUES ('cc000000-0000-0000-0000-0000000000f1',
          'cc000000-0000-0000-0000-0000000000f4', now(), now(),
          now() + interval '1 hour', '190.129.0.99')
$q$);

-- R-SEG-10 · el segundo factor de un operador no puede ser un mensaje
SELECT pg_temp.debe_fallar('R-SEG-10 factor SMS para un operador', $q$
  INSERT INTO factor_mfa (usuario_id, tipo, secreto_cifrado, version_llave,
      activo, es_principal, confirmado_en)
  VALUES ('cc000000-0000-0000-0000-0000000000f1', 'SMS', 'x', 1, TRUE, TRUE, now())
$q$);

-- ... y para un participante el mismo factor sigue valiendo
SELECT pg_temp.debe_pasar('R-SEG-10 factor SMS para un participante', $q$
  INSERT INTO factor_mfa (usuario_id, tipo, secreto_cifrado, version_llave,
      activo, es_principal, confirmado_en)
  VALUES ('cc000000-0000-0000-0000-0000000000f2', 'SMS', 'x', 1, TRUE, TRUE, now())
$q$);

SELECT pg_temp.debe_pasar('alta del TOTP de la operadora', $q$
  INSERT INTO factor_mfa (usuario_id, tipo, secreto_cifrado, version_llave,
      activo, es_principal, confirmado_en)
  VALUES ('cc000000-0000-0000-0000-0000000000f1', 'TOTP', 'x', 1, TRUE, TRUE, now())
$q$);

SELECT pg_temp.debe_pasar('R-SEG-10 con TOTP confirmado la sesión abre', $q$
  INSERT INTO sesion (id, usuario_id, dispositivo_id, iniciada_en,
      ultima_actividad_en, expira_en, ip_origen)
  VALUES ('cc000000-0000-0000-0000-0000000000f6',
          'cc000000-0000-0000-0000-0000000000f1',
          'cc000000-0000-0000-0000-0000000000f4', now(), now(),
          now() + interval '1 hour', '190.129.0.99')
$q$);

-- R-SEG-11 · cambiar la credencial del operador no deja nada vivo detrás
SELECT pg_temp.debe_pasar('R-SEG-11 cambio de credencial de la operadora', $q$
  UPDATE credencial_acceso SET hash_contrasena = 'hash-nuevo', cambiada_en = now()
   WHERE id = 'cc000000-0000-0000-0000-0000000000f5'
$q$);

SELECT CASE WHEN NOT EXISTS (
         SELECT 1 FROM sesion
          WHERE usuario_id = 'cc000000-0000-0000-0000-0000000000f1'
            AND revocada_en IS NULL)
       THEN 'OK    · R-SEG-11 ninguna sesión del operador quedó viva'
       ELSE 'FALLA · R-SEG-11 quedó una sesión viva tras cambiar la credencial' END;

SELECT CASE WHEN NOT EXISTS (
         SELECT 1 FROM dispositivo
          WHERE usuario_id = 'cc000000-0000-0000-0000-0000000000f1'
            AND es_confiable)
       THEN 'OK    · R-SEG-11 ningún dispositivo del operador quedó confiable'
       ELSE 'FALLA · R-SEG-11 quedó un dispositivo confiable' END;

-- R-SEG-12 · lo irreversible se confirma con el segundo factor
SELECT pg_temp.debe_fallar('R-SEG-12 permiso APROBAR sin segundo factor', $q$
  INSERT INTO permiso (codigo, descripcion, recurso, accion, requiere_mfa, nivel_riesgo)
  VALUES ('ZZ_APROBAR_SIN_MFA', 'prueba', 'zz', 'APROBAR', FALSE, 'ALTO')
$q$);

SELECT pg_temp.debe_pasar('R-SEG-12 el mismo permiso con segundo factor entra', $q$
  INSERT INTO permiso (codigo, descripcion, recurso, accion, requiere_mfa, nivel_riesgo)
  VALUES ('ZZ_APROBAR_CON_MFA', 'prueba', 'zz', 'APROBAR', TRUE, 'ALTO')
$q$);

-- --- restricciones que exigen datos de varios módulos: se verifica que
--     existan y estén activas, sin simular el flujo completo ----------
WITH esperadas(codigo, objeto) AS (VALUES
      ('R-CON-01 ck_reclamo_plazo',              'ck_reclamo_plazo'),
      ('R-CON-02 ck_reclamo_prorroga',           'ck_reclamo_prorroga'),
      ('R-CON-03 ck_reclamo_prorroga_extendida', 'ck_reclamo_prorroga_extendida'),
      ('R-CON-04 ck_reclamo_reparacion',         'ck_reclamo_reparacion'),
      ('R-CON-05 ck_reclamo_conservacion',       'ck_reclamo_conservacion'),
      ('R-GRP-01 uq_entrega_turno',              'uq_entrega_turno'),
      ('R-GRP-02 ck_entrega_neto',               'ck_entrega_neto'),
      ('R-GRP-02 ck_entrega_neto_no_negativo',   'ck_entrega_neto_no_negativo'),
      ('R-GRP-03 uq_obligacion_periodo_cupo',    'uq_obligacion_periodo_cupo'),
      ('R-GRP-04 tg_retiro_no_grupo',            'tg_retiro_no_grupo'),
      ('R-TAR-01 ex_tarifario_vigente',          'ex_tarifario_vigente'),
      ('R-TAR-04 uq_devengo_hecho',              'uq_devengo_hecho'),
      ('R-TAR-06 uq_cargo_deduccion',            'uq_cargo_deduccion'),
      ('R-TAR-08 tg_tarifario_preaviso',         'tg_tarifario_preaviso'),
      ('R-TAR-09 uq_factura_cuf',                'uq_factura_cuf'),
      ('R-TAR-10 tg_factura_inmutable',          'tg_factura_inmutable'),
      ('R-TAR-11 tg_devolucion_maxima',          'tg_devolucion_maxima'),
      ('R-TAR-13 ck_factura_offline_evento',     'ck_factura_offline_evento'),
      ('R-TAR-33 ck_pedido_anulacion_dos_personas', 'ck_pedido_anulacion_dos_personas'),
      ('R-TAR-33 uq_pedido_anulacion_vivo',      'uq_pedido_anulacion_vivo'),
      ('R-TAR-33 tg_pedido_anulacion_fijo',      'tg_pedido_anulacion_fijo'),
      ('R-UIF-10 tg_ddd_pep',                    'tg_ddd_pep'),
      ('R-UIF-11 ex_calificacion_vigente',       'ex_calificacion_vigente'),
      ('R-UIF-13 uq_operelev_tx_umbral',         'uq_operelev_tx_umbral'),
      ('R-SEG-01 ck_instrumento_sin_pan',        'ck_instrumento_sin_pan'),
      ('R-SEG-02 ck_acceso_justificacion',       'ck_acceso_justificacion'),
      ('R-SEG-04 ck_entrega_segregacion',        'ck_entrega_segregacion'),
      ('R-SEG-05 ck_incidente_plazo',            'ck_incidente_plazo'),
      ('R-SEG-06 tg_anonimizacion_retencion',    'tg_anonimizacion_retencion'),
      ('R-BIL-11 uq_conciliacion_cuenta_fecha',  'uq_conciliacion_cuenta_fecha'),
      ('R-BIL-12 tg_cierre_diario_valido',       'tg_cierre_diario_valido'),
      ('R-BIL-13 tg_cuenta_cierre_valido',       'tg_cuenta_cierre_valido'),
      ('R-BIL-14 uq_bloqueo_oficio',             'uq_bloqueo_oficio'),
      ('R-BIL-15 uq_reverso_original',           'uq_reverso_original'),
      ('R-LIM-02 uq_consumo_ventana',            'uq_consumo_ventana'),
      ('R-LIM-03 ex_limite_vigencia',            'ex_limite_vigencia'),
      ('R-RIS-01 ck_evento_categoria',           'ck_evento_categoria'),
      ('R-RIS-03 ck_plan_objetivos',             'ck_plan_objetivos'),
      ('R-LIC-02 ck_sandbox_limites',            'ck_sandbox_limites'),
      ('R-LIC-03 ck_politica_acta',              'ck_politica_acta'),
      ('R-AUD-05 tg_asiento_cuadrado',           'tg_asiento_cuadrado'),
      ('R-AUD-18 tg_bitacora_evento_reservada',  'tg_bitacora_evento_reservada'),
      ('R-AUD-07 uq_saldo_diario_cuenta_fecha',  'uq_saldo_diario_cuenta_fecha'),
      ('R-BIL-17 uq_cuenta_benef_hash',          'uq_cuenta_benef_hash'),
      ('R-BIL-17 uq_cuenta_benef_principal',     'uq_cuenta_benef_principal'),
      ('R-SEG-07 ck_asignacion_no_autoasignada', 'ck_asignacion_no_autoasignada'),
      ('R-SEG-08 uq_asignacion_vigente',         'uq_asignacion_vigente'),
      ('R-SEG-10 tg_sesion_operador_mfa',        'tg_sesion_operador_mfa'),
      ('R-SEG-10 tg_factor_operador_valido',     'tg_factor_operador_valido'),
      ('R-SEG-11 tg_credencial_operador_corta_sesiones', 'tg_credencial_operador_corta_sesiones'),
      ('R-SEG-12 ck_permiso_decision_exige_mfa', 'ck_permiso_decision_exige_mfa'),
      ('R-UIF-12 uq_oficial_titular_activo',     'uq_oficial_titular_activo'),
      ('R-LIC-04 ck_evaluacion_no_objecion',     'ck_evaluacion_no_objecion'),
      ('R-GRP-14 uq_solicitud_ingreso_pendiente','uq_solicitud_ingreso_pendiente'),
      ('R-GRP-15 uq_invitacion_token',           'uq_invitacion_token'),
      ('R-GRP-16 uq_dia_no_habil',               'uq_dia_no_habil'),
      ('R-GRP-26 uq_acceso_para_recargo_cambio', 'uq_acceso_para_recargo_cambio'),
      ('R-REP-05 uq_insignia_usuario',           'uq_insignia_usuario'),
      ('R-REP-06 uq_resena_autor_evaluado',      'uq_resena_autor_evaluado'),
      ('R-REP-06 tg_resena_convivencia',         'tg_resena_convivencia'),
      ('R-GAR-01 ck_incumplimiento_plazo_guardado','ck_incumplimiento_plazo_guardado'),
      ('R-GAR-02 tg_evidencia_inmutable',        'tg_evidencia_inmutable'),
      ('R-GAR-05 uq_restriccion_usuario_vigente','uq_restriccion_usuario_vigente'),
      ('R-GAR-06 ck_devolucion_cuadra',          'ck_devolucion_cuadra'),
      ('R-GAR-07 uq_alerta_temprana_abierta',    'uq_alerta_temprana_abierta'),
      ('R-GAR-21 tg_restriccion_exige_firmeza',  'tg_restriccion_exige_firmeza'),
      ('R-GAR-22 uq_acceso_de_persona_cambio',   'uq_acceso_de_persona_cambio'),
      ('R-GAR-30 uq_registro_incumplimiento_primero','uq_registro_incumplimiento_primero'),
      ('R-GAR-30 tg_registro_reemplaza_a_un_anulado','tg_registro_reemplaza_a_un_anulado'),
      ('R-GAR-31 uq_aviso_de_mora_obligacion',   'uq_aviso_de_mora_obligacion'),
      ('R-GAR-31 ck_aviso_de_mora_por_confirmar','ck_aviso_de_mora_por_confirmar'),
      ('R-DES-01 uq_orden_desembolso_clave',     'uq_orden_desembolso_clave'),
      ('R-DES-01 uq_orden_desembolso_viva_de_entrega','uq_orden_desembolso_viva_de_entrega'),
      ('R-DES-02 tg_orden_desembolso_cuenta_verificada','tg_orden_desembolso_cuenta_verificada'),
      ('R-ORG-04 uq_evaluacion_org_periodo',     'uq_evaluacion_org_periodo'),
      ('R-ORG-05 uq_apelacion_por_sancion',      'uq_apelacion_por_sancion'),
      ('R-ORG-05 tg_apelacion_org_resolutor',    'tg_apelacion_org_resolutor'),
      ('R-ORG-06 ck_regla_confirmacion_humana',  'ck_regla_confirmacion_humana'),
      ('R-ORG-07 uq_tarea_automatizada_clave',   'uq_tarea_automatizada_clave'),
      ('R-CTB-01 tg_asiento_periodo_abierto',    'tg_asiento_periodo_abierto'),
      ('R-CTB-02 tg_movimiento_cuenta_de_movimiento','tg_movimiento_cuenta_de_movimiento'),
      ('R-CTB-03 uq_presupuesto_centro_ejercicio','uq_presupuesto_centro_ejercicio'),
      ('R-CTB-04 uq_factura_proveedor_numero',   'uq_factura_proveedor_numero'),
      ('R-CTB-05 tg_pago_proveedor_segregacion', 'tg_pago_proveedor_segregacion'),
      ('R-CTB-06 ck_cxc_cobrado',                'ck_cxc_cobrado'),
      ('R-CTB-07 uq_depreciacion_activo_periodo','uq_depreciacion_activo_periodo'),
      ('R-CTB-08 uq_estado_financiero_periodo_tipo_situacion','uq_estado_financiero_periodo_tipo_situacion'),
      ('R-PUB-01 ck_anunciante_tipo_exclusivo',  'ck_anunciante_tipo_exclusivo'),
      ('R-PUB-02 uq_cuenta_publicitaria_anunciante','uq_cuenta_publicitaria_anunciante'),
      ('R-PUB-03 ck_campana_pub_consumo',        'ck_campana_pub_consumo'),
      ('R-PUB-43 ck_campana_pub_cuatro_ojos',    'ck_campana_pub_cuatro_ojos'),
      ('R-PUB-04 tg_anuncio_creativa_aprobada',  'tg_anuncio_creativa_aprobada'),
      ('R-PUB-05 tg_revision_creativa_moderador','tg_revision_creativa_moderador'),
      ('R-PUB-44 uq_clic_anuncio_vista_cobrada','uq_clic_anuncio_vista_cobrada'),
      ('R-PUB-06 uq_factura_publicidad_cuenta_periodo','uq_factura_publicidad_cuenta_periodo')
)
SELECT CASE WHEN EXISTS (SELECT 1 FROM pg_constraint WHERE conname = objeto)
              OR EXISTS (SELECT 1 FROM pg_class WHERE relname = objeto AND relkind = 'i')
              OR EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = objeto)
            THEN 'OK    · ' || codigo || ' presente'
            ELSE 'FALLA · ' || codigo || ' NO existe en la base' END
  FROM esperadas ORDER BY codigo;

-- ---------------------------------------------------------------------
-- R-SEG · Funciones con los privilegios del dueño, y roles de servicio
-- ---------------------------------------------------------------------
-- Se leen del catálogo y no de una lista: una función nueva entra sola en el control. También las que traen su propio orden
-- sin ser SECURITY DEFINER: una de aquellas las puede llamar.
WITH fijas AS (
  SELECT p.oid::regprocedure::text AS fn, (SELECT substr(c, 13) FROM unnest(p.proconfig) c WHERE c LIKE 'search_path=%') AS ruta
    FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
   WHERE (p.prosecdef OR EXISTS (SELECT 1 FROM unnest(p.proconfig) c WHERE c LIKE 'search_path=%')) AND n.nspname !~ '^pg_' AND n.nspname <> 'information_schema'
     AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.objid = p.oid AND d.deptype = 'e'))
SELECT CASE WHEN count(*) > 0 AND count(*) FILTER (WHERE ruta IS NULL OR ruta !~ '(^|, )pg_temp$') = 0
            THEN 'OK    · orden de búsqueda fijo y completo en todas las funciones que lo necesitan'
            ELSE 'FALLA · funciones sin el orden de búsqueda fijo y completo: '
                 || coalesce(string_agg(fn, ', ' ORDER BY fn) FILTER (WHERE ruta IS NULL OR ruta !~ '(^|, )pg_temp$'), 'no hay ninguna') END
  FROM fijas;
SELECT CASE WHEN count(*) > 0 AND count(*) FILTER (WHERE puede) = 0
            THEN 'OK    · ningún rol de servicio crea objetos en la base'
            ELSE 'FALLA · roles de servicio que crean objetos en la base: ' || coalesce(string_agg(rolname, ', ' ORDER BY rolname) FILTER (WHERE puede), 'no hay roles') END
  FROM (SELECT rolname, has_database_privilege(rolname, current_database(), 'TEMP') OR has_database_privilege(rolname, current_database(), 'CREATE')
               OR EXISTS (SELECT 1 FROM pg_namespace n WHERE n.nspname !~ '^pg_' AND n.nspname <> 'information_schema' AND has_schema_privilege(rolname, n.oid, 'CREATE')) AS puede
          FROM pg_roles WHERE rolname LIKE 'svc\_%') s;

\echo ''
\echo 'Prueba de humo terminada: toda línea debe empezar con OK.'
