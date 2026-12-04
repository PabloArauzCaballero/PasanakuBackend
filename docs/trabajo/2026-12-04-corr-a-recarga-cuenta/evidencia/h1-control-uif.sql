-- H1.S1.M3 · CONTROL de la reproduccion de la causa raiz contra PostgreSQL 16 REAL (base desechable, no TEST).
-- La base se armo como TEST (despliegue/TEST.md §La base): sql/aplicar.sql + sql/60_semillas/sembrar.sql,
-- sin semillas de dev. Este guion corre en una COPIA de esa base y usa los datos sinteticos del repo:
--   1. cuentas tecnicas de seeders/dev/01 SIN su tipo de cambio (lo que TEST no tiene);
--   2. usuarios y billeteras sinteticos de seeders/dev/02;
--   3. la recarga acreditada sintetica de seeders/dev/06, que inserta movimiento_billetera como lo hace
--      la acreditacion de CU-10.
-- Se espera que el COMMIT falle con R-UIF-04 (el disparador diferido tg_movimiento_umbrales_uif).
\set ON_ERROR_STOP on
SET search_path TO aportes, auditoria, cumplimiento, entregas, erp, garantia, grupos, identidad, inversiones, notificaciones, nucleo_financiero, organizador, publicidad, tarifas, transparencia, catalogo, comun, public;
SELECT count(*) AS filas_tipo_cambio_antes FROM catalogo.tipo_cambio;
BEGIN;
\ir ../../../../sql/61_dev/01-entorno-tecnico.sql
-- Lo que TEST no tiene: ningun tipo de cambio BOB -> USD.
-- CONTROL: el tipo de cambio sintetico de dev se deja
\ir ../../../../sql/61_dev/02-usuarios-y-billeteras.sql
\ir ../../../../sql/61_dev/03-grupo-demo.sql
\ir ../../../../sql/61_dev/04-fondo-y-cuenta-del-grupo.sql
\ir ../../../../sql/61_dev/05-personal-interno-y-gobierno.sql
\ir ../../../../sql/61_dev/06-instrumentos-y-recargas.sql
SELECT count(*) AS movimientos_de_billetera_en_la_transaccion FROM movimiento_billetera;
COMMIT;
