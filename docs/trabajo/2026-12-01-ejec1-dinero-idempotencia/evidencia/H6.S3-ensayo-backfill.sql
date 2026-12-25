-- H6.S3 · REV1-R2-03 · ensayo del plan expandir -> migrar -> contraer sobre una base sembrada con dev y migrada a la rama.
\set VERBOSITY terse
-- 0) Estado: filas viejas sin clave y CHECK NOT VALID.
SELECT conname, convalidated FROM pg_constraint WHERE conname IN ('ck_movimiento_fondo_clave','ck_deduccion_entrega_clave') ORDER BY 1;
-- 1) Contraer sin migrar: falla (lo que vio la revisora).
ALTER TABLE entregas.deduccion_entrega VALIDATE CONSTRAINT ck_deduccion_entrega_clave;
-- 2) Migrar donde la tabla NO es append-only: clave estable derivada del id, sin tocar importes.
BEGIN;
UPDATE entregas.deduccion_entrega SET clave_idempotencia = 'legado|' || id WHERE clave_idempotencia IS NULL;
ALTER TABLE entregas.deduccion_entrega VALIDATE CONSTRAINT ck_deduccion_entrega_clave;
SELECT conname, convalidated FROM pg_constraint WHERE conname = 'ck_deduccion_entrega_clave';
COMMIT;
-- 3) Migrar donde la tabla ES append-only: la base lo impide (R-AUD-01, regla 91.1.3). Contraer aca exige decision.
BEGIN;
UPDATE garantia.movimiento_fondo SET clave_idempotencia = 'legado|' || id WHERE clave_idempotencia IS NULL;
ROLLBACK;
