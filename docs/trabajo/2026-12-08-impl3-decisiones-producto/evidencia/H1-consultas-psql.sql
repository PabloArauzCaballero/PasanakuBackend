-- D10 · las dos consultas del repositorio, ejecutadas contra PostgreSQL 16 local con el esquema de sql/aplicar.sql
-- y la semilla 16 (modelo v1). Datos SINTETICOS; todo en una transaccion que termina en ROLLBACK.
BEGIN;
SET LOCAL session_replication_role = replica;  -- sin FK entre servicios: solo para sembrar la prueba
\echo '--- etapas del modelo v1'
SELECT codigo, orden, desde, hasta FROM transparencia.etapa ORDER BY orden;
CREATE TEMP TABLE m AS SELECT id FROM transparencia.modelo_scoring WHERE version='v1';
-- cinco personas sinteticas: 420 (RECUPERACION), 550 (frontera), 550, 1000 (tope de la ultima), y una sin puntaje
INSERT INTO transparencia.puntaje_reputacion
 (id, usuario_id, modelo_id, puntaje, nivel_confianza, indice_puntualidad, tasa_incumplimiento, monto_total_aportado,
  grupos_completados, grupos_abandonados, incumplimientos_abiertos, antiguedad_meses, eventos_considerados,
  modelo_version, vigente_desde, calculado_en, proximo_recalculo_en)
SELECT gen_random_uuid(), gen_random_uuid(), (SELECT id FROM m), v, 'BASICO', 90, 0, 1, 1, 0, 0, 6, 10, 'v1', now(), now(), now()+interval '30 days'
FROM (VALUES (420.00),(550.00),(550.00),(1000.00)) t(v);
SET CONSTRAINTS ALL DEFERRED;
\echo '--- distribucion por etapa (la consulta de EtapaRepositorio.personasPorEtapa)'
SELECT a.codigo, a.nombre, a.orden, count(p.id) AS personas
  FROM transparencia.etapa a
  LEFT JOIN transparencia.puntaje_reputacion p
    ON p.modelo_id = a.modelo_id AND p.vigente_hasta IS NULL AND p.puntaje >= a.desde
   AND (p.puntaje < a.hasta
        OR (a.orden = (SELECT max(u.orden) FROM transparencia.etapa u WHERE u.modelo_id = a.modelo_id) AND p.puntaje <= a.hasta))
 WHERE a.modelo_id = (SELECT id FROM m)
 GROUP BY a.codigo, a.nombre, a.orden ORDER BY a.orden;
\echo '--- resumen de cierre de un grupo sintetico (ResumenDeGrupoRepositorio)'
CREATE TEMP TABLE g AS SELECT gen_random_uuid() AS id;
INSERT INTO transparencia.evento_reputacion (usuario_id, grupo_id, tipo, referencia_tipo, referencia_origen_id, impacto, factor_afectado, descripcion, modelo_version, es_reversible, ocurrido_en)
SELECT u, (SELECT id FROM g), t, 'GRUPO', gen_random_uuid(), i, 'PUNTUALIDAD_DE_APORTE', 'sintetico', 'v1', false, now()
FROM (VALUES ('00000000-0000-0000-0000-00000000000a'::uuid,'APORTE_PUNTUAL',5.00),
             ('00000000-0000-0000-0000-00000000000a','APORTE_PUNTUAL',5.00),
             ('00000000-0000-0000-0000-00000000000b','APORTE_CON_RETRASO_LEVE',-3.00),
             ('00000000-0000-0000-0000-00000000000b','KYC_COMPLETADO',0.00)) x(u,t,i);
INSERT INTO transparencia.evento_reputacion (usuario_id, grupo_id, tipo, referencia_tipo, referencia_origen_id, impacto, factor_afectado, descripcion, modelo_version, es_reversible, ocurrido_en)
VALUES (gen_random_uuid(), gen_random_uuid(), 'EXPULSION', 'GRUPO', gen_random_uuid(), -50, 'PUNTUALIDAD_DE_APORTE', 'otro grupo', 'v1', false, now());
SELECT count(*) AS hechos, count(*) FILTER (WHERE impacto > 0) AS suman, count(*) FILTER (WHERE impacto < 0) AS restan,
       count(DISTINCT usuario_id) AS personas
  FROM transparencia.evento_reputacion WHERE grupo_id = (SELECT id FROM g);
SELECT tipo, count(*) AS cantidad FROM transparencia.evento_reputacion WHERE grupo_id = (SELECT id FROM g)
 GROUP BY tipo ORDER BY count(*) DESC, tipo ASC;
\echo '--- grupo sin hechos'
SELECT count(*) AS hechos FROM transparencia.evento_reputacion WHERE grupo_id = gen_random_uuid();
ROLLBACK;
