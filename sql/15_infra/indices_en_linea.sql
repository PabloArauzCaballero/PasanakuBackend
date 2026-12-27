-- Indices que se crean SIN bloquear las escrituras, sobre una base que ya tiene datos.
-- Generado por scripts/generar_ddl.py — no editar a mano.
-- Va fuera de cualquier transaccion (psql sin -1): CREATE INDEX CONCURRENTLY no la admite.
-- Un intento cortado deja el indice invalido, que ocupa el nombre y no sirve: se borra y se rehace.
\set ON_ERROR_STOP on

SELECT 'DROP INDEX CONCURRENTLY aportes.ix_aportes_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('aportes.ix_aportes_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_aportes_evtdom_agregado ON aportes.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('aportes.evento_dominio') IS NOT NULL AND to_regclass('aportes.ix_aportes_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY auditoria.ix_auditoria_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('auditoria.ix_auditoria_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_auditoria_evtdom_agregado ON auditoria.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('auditoria.evento_dominio') IS NOT NULL AND to_regclass('auditoria.ix_auditoria_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY conversaciones.ix_conversaciones_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('conversaciones.ix_conversaciones_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_conversaciones_evtdom_agregado ON conversaciones.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('conversaciones.evento_dominio') IS NOT NULL AND to_regclass('conversaciones.ix_conversaciones_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY cumplimiento.ix_cumplimiento_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('cumplimiento.ix_cumplimiento_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_cumplimiento_evtdom_agregado ON cumplimiento.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('cumplimiento.evento_dominio') IS NOT NULL AND to_regclass('cumplimiento.ix_cumplimiento_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY entregas.ix_entregas_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('entregas.ix_entregas_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_entregas_evtdom_agregado ON entregas.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('entregas.evento_dominio') IS NOT NULL AND to_regclass('entregas.ix_entregas_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY erp.ix_erp_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('erp.ix_erp_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_erp_evtdom_agregado ON erp.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('erp.evento_dominio') IS NOT NULL AND to_regclass('erp.ix_erp_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY garantia.ix_garantia_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('garantia.ix_garantia_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_garantia_evtdom_agregado ON garantia.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('garantia.evento_dominio') IS NOT NULL AND to_regclass('garantia.ix_garantia_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY grupos.ix_grupos_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('grupos.ix_grupos_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_grupos_evtdom_agregado ON grupos.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('grupos.evento_dominio') IS NOT NULL AND to_regclass('grupos.ix_grupos_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY identidad.ix_identidad_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('identidad.ix_identidad_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_identidad_evtdom_agregado ON identidad.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('identidad.evento_dominio') IS NOT NULL AND to_regclass('identidad.ix_identidad_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY inversiones.ix_inversiones_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('inversiones.ix_inversiones_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_inversiones_evtdom_agregado ON inversiones.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('inversiones.evento_dominio') IS NOT NULL AND to_regclass('inversiones.ix_inversiones_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY kyc.ix_kyc_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('kyc.ix_kyc_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_kyc_evtdom_agregado ON kyc.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('kyc.evento_dominio') IS NOT NULL AND to_regclass('kyc.ix_kyc_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY notificaciones.ix_notificaciones_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('notificaciones.ix_notificaciones_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_notificaciones_evtdom_agregado ON notificaciones.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('notificaciones.evento_dominio') IS NOT NULL AND to_regclass('notificaciones.ix_notificaciones_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY nucleo_financiero.ix_nucleo_financiero_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('nucleo_financiero.ix_nucleo_financiero_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_nucleo_financiero_evtdom_agregado ON nucleo_financiero.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('nucleo_financiero.evento_dominio') IS NOT NULL AND to_regclass('nucleo_financiero.ix_nucleo_financiero_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY organizador.ix_organizador_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('organizador.ix_organizador_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_organizador_evtdom_agregado ON organizador.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('organizador.evento_dominio') IS NOT NULL AND to_regclass('organizador.ix_organizador_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY publicidad.ix_publicidad_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('publicidad.ix_publicidad_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_publicidad_evtdom_agregado ON publicidad.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('publicidad.evento_dominio') IS NOT NULL AND to_regclass('publicidad.ix_publicidad_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY tarifas.ix_tarifas_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('tarifas.ix_tarifas_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_tarifas_evtdom_agregado ON tarifas.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('tarifas.evento_dominio') IS NOT NULL AND to_regclass('tarifas.ix_tarifas_evtdom_agregado') IS NULL \gexec

SELECT 'DROP INDEX CONCURRENTLY transparencia.ix_transparencia_evtdom_agregado' FROM pg_index
 WHERE indexrelid = to_regclass('transparencia.ix_transparencia_evtdom_agregado') AND NOT indisvalid \gexec
SELECT $crear$CREATE INDEX CONCURRENTLY IF NOT EXISTS ix_transparencia_evtdom_agregado ON transparencia.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')$crear$
 WHERE to_regclass('transparencia.evento_dominio') IS NOT NULL AND to_regclass('transparencia.ix_transparencia_evtdom_agregado') IS NULL \gexec
