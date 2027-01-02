-- Datos SINTETICOS para la base desechable de Actions. Tres personas con una cuota que vence hoy (La Paz) y una cuarta
-- que se agrega despues. La escalera es sintetica: los dias reales son una decision de negocio sin tomar.
\set ON_ERROR_STOP 1
CREATE OR REPLACE FUNCTION pg_temp.persona(n int) RETURNS uuid LANGUAGE sql AS
$$ SELECT ('d1600000-0000-4000-8000-00000000000' || n)::uuid $$;

INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento, estado, nivel_kyc,
                               idioma, zona_horaria, fecha_registro)
SELECT pg_temp.persona(n), 'REC-D16-' || n, 'Persona', 'Sintetica', '+5910000971' || n, DATE '1990-01-01', 'ACTIVO',
       'BASICO', 'es', 'America/La_Paz', now()
  FROM generate_series(1, 4) n;

INSERT INTO grupos.grupo (id, codigo_publico, nombre, monto_aporte, moneda, periodicidad, dia_cobro, num_periodos,
    cupos_totales, cupos_ocupados, fecha_inicio, fecha_fin_estimada, estado, tipo_conformacion, modalidad_turnos,
    visibilidad, es_autogestionado, requiere_kyc_minimo, reputacion_minima, dias_gracia, aplica_recargo_mora,
    usa_fondo_garantia, porcentaje_fondo_garantia, quorum_decisiones)
VALUES ('d1600000-0000-4000-8000-0000000000aa', 'REC-D16', 'Pasanaku sintetico', 500.00, 'BOB', 'MENSUAL', 5, 3, 3, 3,
        CURRENT_DATE - 20, CURRENT_DATE + 180, 'EN_CURSO', 'MANUAL_POR_INVITACION', 'SORTEO_ALEATORIO', 'PRIVADO', true,
        'BASICO', 0, 3, false, false, 0.00, 0.600);

INSERT INTO grupos.participante (id, grupo_id, usuario_id, estado, es_organizador, fecha_ingreso, reputacion_al_ingresar,
                                 aportes_realizados, aportes_en_mora)
SELECT ('d1600000-0000-4000-8000-00000000001' || n)::uuid, 'd1600000-0000-4000-8000-0000000000aa', pg_temp.persona(n),
       'ACTIVO', false, now(), 0, 0, 0
  FROM generate_series(1, 3) n;

INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion, asignado_en)
SELECT ('d1600000-0000-4000-8000-00000000002' || n)::uuid, 'd1600000-0000-4000-8000-0000000000aa', n,
       ('d1600000-0000-4000-8000-00000000001' || n)::uuid, 'OCUPADO', 1.00, now()
  FROM generate_series(1, 3) n;

INSERT INTO grupos.periodo (id, grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia,
    fecha_entrega_prevista, estado, monto_objetivo, cupos_morosos)
SELECT 'd1600000-0000-4000-8000-0000000000bb', 'd1600000-0000-4000-8000-0000000000aa', 1, hoy - 20, hoy, hoy + 3,
       hoy + 5, 'ABIERTO', 2000.00, 0
  FROM (SELECT (now() AT TIME ZONE 'America/La_Paz')::date AS hoy) d;

-- Segundo grupo, todavia sin periodo: ahi aparece la cuota de la cuarta persona en el paso 3. Va aparte porque grupos
-- completa solo las cuotas que le falten a un periodo abierto.
INSERT INTO grupos.grupo (id, codigo_publico, nombre, monto_aporte, moneda, periodicidad, dia_cobro, num_periodos,
    cupos_totales, cupos_ocupados, fecha_inicio, fecha_fin_estimada, estado, tipo_conformacion, modalidad_turnos,
    visibilidad, es_autogestionado, requiere_kyc_minimo, reputacion_minima, dias_gracia, aplica_recargo_mora,
    usa_fondo_garantia, porcentaje_fondo_garantia, quorum_decisiones)
SELECT 'd1600000-0000-4000-8000-0000000000ac', 'REC-D16-B', 'Segundo pasanaku sintetico', monto_aporte, moneda,
    periodicidad, dia_cobro, num_periodos, cupos_totales, 1, fecha_inicio, fecha_fin_estimada, estado, tipo_conformacion,
    modalidad_turnos, visibilidad, es_autogestionado, requiere_kyc_minimo, reputacion_minima, dias_gracia,
    aplica_recargo_mora, usa_fondo_garantia, porcentaje_fondo_garantia, quorum_decisiones
  FROM grupos.grupo WHERE id = 'd1600000-0000-4000-8000-0000000000aa';
INSERT INTO grupos.participante (id, grupo_id, usuario_id, estado, es_organizador, fecha_ingreso, reputacion_al_ingresar,
                                 aportes_realizados, aportes_en_mora)
VALUES ('d1600000-0000-4000-8000-000000000014', 'd1600000-0000-4000-8000-0000000000ac', pg_temp.persona(4), 'ACTIVO',
        false, now(), 0, 0, 0);
INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion, asignado_en)
VALUES ('d1600000-0000-4000-8000-000000000024', 'd1600000-0000-4000-8000-0000000000ac', 1,
        'd1600000-0000-4000-8000-000000000014', 'OCUPADO', 1.00, now());

-- Personas 1 a 3 deben.
INSERT INTO aportes.obligacion_aporte (id, grupo_id, periodo_id, cupo_id, participante_id, tipo, monto_esperado, moneda,
    monto_pagado, monto_recargo, monto_condonado, monto_cubierto_garantia, estado, fecha_vencimiento, fecha_fin_gracia,
    dias_mora, version)
SELECT ('d1600000-0000-4000-8000-00000000003' || n)::uuid, 'd1600000-0000-4000-8000-0000000000aa',
       'd1600000-0000-4000-8000-0000000000bb', ('d1600000-0000-4000-8000-00000000002' || n)::uuid,
       ('d1600000-0000-4000-8000-00000000001' || n)::uuid, 'APORTE_PERIODICO', 500.00, 'BOB', 0, 0, 0, 0, 'PENDIENTE',
       hoy, hoy + 3, 0, 0
  FROM generate_series(1, 3) n, (SELECT (now() AT TIME ZONE 'America/La_Paz')::date AS hoy) d;

-- Persona 1: con aviso al telefono. Persona 2: pidio no recibir cobranza. Persona 3: solo la app. Persona 4: como la 1.
INSERT INTO notificaciones.canal_vinculado (id, usuario_id, tipo, identificador, verificado, verificado_en,
                                            rebotes_consecutivos, estado)
SELECT gen_random_uuid(), pg_temp.persona(n), 'PUSH', 'token-sintetico-e2e-' || n, true, now(), 0, 'ACTIVO'
  FROM unnest(ARRAY[1, 2, 4]) n;
INSERT INTO notificaciones.lista_supresion (id, identificador, canal, motivo, categoria, activa, agregado_en, permanente)
VALUES (gen_random_uuid(), 'token-sintetico-e2e-2', 'PUSH', 'SOLICITUD_LEGAL', 'COBRANZA', true, now(), false);
INSERT INTO notificaciones.proveedor_mensajeria (id, codigo, nombre, canales_soportados, url_base,
    referencia_credenciales, costo_por_mensaje, limite_mensajes_por_segundo, prioridad, activo, salud_porcentaje)
VALUES (gen_random_uuid(), 'REC_PUSH', 'REC_PUSH', 'PUSH', 'https://proveedor.invalid', 'secreto/ref', 0, 10, 1, true, 100);

INSERT INTO notificaciones.programacion_recordatorio (id, grupo_id, evento_id, desfase_dias, hora_envio,
    max_repeticiones, condicion, activa)
SELECT gen_random_uuid(), NULL, id, 0, TIME '09:00', 1, 'SIEMPRE', true
  FROM notificaciones.evento_notificable WHERE tipo = 'APORTE_POR_VENCER';
