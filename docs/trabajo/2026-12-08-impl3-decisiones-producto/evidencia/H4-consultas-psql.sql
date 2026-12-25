-- D14 · las consultas de TipoDeCambioRepositorio y TarifarioRepositorio.monedaBase contra PostgreSQL 16 local.
-- Cotizaciones SINTETICAS (2.000000 / 3.000000), NO son valores del BCB. Todo termina en ROLLBACK.
BEGIN;
INSERT INTO catalogo.tipo_cambio (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en) VALUES
 (gen_random_uuid(), 'USD', 'BOB', '2031-01-01', 2.000000, 'BCB', now()),
 (gen_random_uuid(), 'USD', 'BOB', '2031-01-05', 3.000000, 'BCB', now()),
 (gen_random_uuid(), 'USD', 'BOB', '2031-01-06', 9.000000, 'MANUAL', now());
\echo '--- ultima de la fuente BCB con fecha <= 2031-01-05 (espera 3.000000 · 2031-01-05)'
SELECT tipo_cambio, fecha, fuente FROM catalogo.tipo_cambio
 WHERE moneda_origen='USD' AND moneda_destino='BOB' AND fuente='BCB' AND fecha <= DATE '2031-01-05' ORDER BY fecha DESC LIMIT 1;
\echo '--- con hasta=2031-01-04 (espera 2.000000 · 2031-01-01)'
SELECT tipo_cambio, fecha, fuente FROM catalogo.tipo_cambio
 WHERE moneda_origen='USD' AND moneda_destino='BOB' AND fuente='BCB' AND fecha <= DATE '2031-01-04' ORDER BY fecha DESC LIMIT 1;
\echo '--- la MANUAL de 2031-01-06 no entra aunque sea mas nueva; antes de la primera no hay nada (espera 0 filas)'
SELECT count(*) AS filas FROM catalogo.tipo_cambio
 WHERE moneda_origen='USD' AND moneda_destino='BOB' AND fuente='BCB' AND fecha <= DATE '2030-12-31';
\echo '--- monedaBase de los tarifarios cargados'
SELECT codigo, moneda_base FROM catalogo.tarifario ORDER BY codigo LIMIT 5;
ROLLBACK;
