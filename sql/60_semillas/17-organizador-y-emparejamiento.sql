-- Cómo se arman los grupos nuevos y qué hace sola la plataforma. Dos catálogos que deciden efectos, y por eso son dato configurable y no constantes en el código. (H5.S1.M3, D25: el catálogo `requisito_habilitacion` salió con la habilitación del organizador profesional.)
-- GENERADO desde infra/seeders/minimos/17-organizador-y-emparejamiento.json — no editar a mano.

-- Los cuatro pesos suman 1,000. Es la única fila vigente: cambiar el criterio es insertar otra con `vigente_desde` posterior, no editar esta.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM criterio_emparejamiento) THEN
  INSERT INTO criterio_emparejamiento (peso_reputacion, peso_monto, peso_historial_comun, peso_geografia, reputacion_minima, max_morosos_por_grupo, vigente_desde) VALUES
    (0.4, 0.25, 0.2, 0.15, 600.0, 1, '2026-01-01T00:00:00-04:00');
  END IF;
END $$;

-- Lo que corre solo: generar cobros, recordar y aplicar la mora que el reglamento ya pactó. Lo que mueve plata hacia afuera o castiga a alguien queda propuesto y espera a una persona.
INSERT INTO regla_automatizacion (codigo, descripcion, disparador, expresion_disparo, condicion, accion, requiere_confirmacion_humana, prioridad, activa) VALUES
  ('GENERAR_COBROS_DEL_PERIODO', 'Al abrir el período, emitir la obligación de aporte de cada participante activo', 'EVENTO', 'periodo.abierto', 'grupo.estado = ''ACTIVO'' AND periodo.estado = ''ABIERTO''', 'GENERAR_COBROS', FALSE, 10, TRUE),
  ('RECORDATORIO_T_MENOS_3', 'Recordar el aporte tres días antes del vencimiento', 'CRON', '0 13 * * *', 'obligacion.estado = ''PENDIENTE'' AND obligacion.fecha_vencimiento = (now() AT TIME ZONE ''America/La_Paz'')::date + 3', 'ENVIAR_RECORDATORIO', FALSE, 30, TRUE),
  ('RECORDATORIO_T_MENOS_1', 'Recordar el aporte el día antes del vencimiento', 'CRON', '0 13 * * *', 'obligacion.estado = ''PENDIENTE'' AND obligacion.fecha_vencimiento = (now() AT TIME ZONE ''America/La_Paz'')::date + 1', 'ENVIAR_RECORDATORIO', FALSE, 31, TRUE),
  ('RECORDATORIO_VENCIDO_D1', 'Avisar el día después del vencimiento, con el monto exacto y el recargo', 'CRON', '0 14 * * *', 'obligacion.estado = ''VENCIDA'' AND obligacion.dias_mora = 1', 'ENVIAR_RECORDATORIO', FALSE, 32, TRUE),
  ('APLICAR_MORA_DIARIA', 'Aplicar el recargo por mora que el reglamento del grupo ya pactó', 'CRON', '0 2 * * *', 'obligacion.estado = ''VENCIDA'' AND obligacion.dias_mora > politica_mora.dias_gracia', 'APLICAR_MORA', FALSE, 20, TRUE),
  ('LIQUIDAR_PERIODO_CERRADO', 'Liquidar el período: totalizar lo recaudado, la mora y las coberturas', 'EVENTO', 'periodo.cerrado', 'periodo.estado = ''CERRADO''', 'LIQUIDAR_PERIODO', FALSE, 15, TRUE),
  ('PROPONER_ENTREGA_DE_TURNO', 'Con el período liquidado y las validaciones previas en verde, dejar la entrega lista para autorizar', 'EVENTO', 'periodo.liquidado', 'validaciones_previas.todas_ok AND entrega.estado = ''PENDIENTE''', 'EJECUTAR_ENTREGA', TRUE, 5, TRUE),
  ('ESCALAR_COBRANZA_D15', 'A los 15 días de mora, pasar la gestión a la etapa siguiente con gestor humano', 'CRON', '0 8 * * 1-5', 'obligacion.dias_mora >= 15 AND gestion_cobranza.etapa = ''TEMPRANA''', 'ESCALAR_COBRANZA', TRUE, 40, TRUE)
ON CONFLICT (codigo) DO NOTHING;
