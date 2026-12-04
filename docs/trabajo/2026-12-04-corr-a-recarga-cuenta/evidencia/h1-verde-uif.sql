-- H1.S2.M3 · VERDE de la reproduccion (h1-repro-uif.sql): el mismo guion, sin el tipo de cambio de dev,
-- pero con la semilla SINTETICA de TEST (seeders/dev/20, la que aplica despliegue/ensayos/tipo_cambio_test.sh).
-- Se espera COMMIT: la acreditacion de billetera de una persona ya se puede expresar en dolares.
\set ON_ERROR_STOP on
SET search_path TO aportes, auditoria, cumplimiento, entregas, erp, garantia, grupos, identidad, inversiones, notificaciones, nucleo_financiero, organizador, publicidad, tarifas, transparencia, catalogo, comun, public;
SELECT count(*) AS filas_tipo_cambio_antes FROM catalogo.tipo_cambio;
BEGIN;
\ir ../../../../sql/61_dev/01-entorno-tecnico.sql
-- Lo que TEST no tiene: ningun tipo de cambio BOB -> USD de dev.
DELETE FROM catalogo.tipo_cambio;
-- La correccion: la unica fila sintetica de TEST.
\ir ../../../../sql/61_dev/20-tipo-cambio-test.sql
SELECT count(*) AS filas_tipo_cambio_con_la_semilla FROM catalogo.tipo_cambio;
\ir ../../../../sql/61_dev/02-usuarios-y-billeteras.sql
\ir ../../../../sql/61_dev/03-grupo-demo.sql
\ir ../../../../sql/61_dev/04-fondo-y-cuenta-del-grupo.sql
\ir ../../../../sql/61_dev/05-personal-interno-y-gobierno.sql
\ir ../../../../sql/61_dev/06-instrumentos-y-recargas.sql
SELECT count(*) AS movimientos_de_billetera_en_la_transaccion FROM movimiento_billetera;
COMMIT;
SELECT count(*) AS operaciones_relevantes_uif_registradas FROM registro_operacion_relevante;
