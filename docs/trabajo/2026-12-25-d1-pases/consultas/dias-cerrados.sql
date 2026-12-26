-- Condicion 238 · dias ya cerrados y saldos diarios guardados. SOLO LECTURA. Cantidades: de la semilla de demostracion, y de una persona.
-- De la semilla: el cierre que firma USR000008 con sus importes fijos (sql/61_dev/10), y los saldos con su huella fija (sql/61_dev/11).
-- `de_persona` tiene que dar 0. Si el rol no ve todas las filas, da error.
SET row_security = off;
WITH c AS (
  SELECT u.codigo_publico = 'USR000008' AND x.total_recaudado = 2500 AND x.total_conciliado = 2500 AND x.cantidad_pagos = 5 AS semilla
    FROM nucleo_financiero.cierre_diario x LEFT JOIN identidad.usuario u ON u.id = x.cerrado_por
), s AS (
  SELECT y.hash_registro = encode(sha256(convert_to('saldo-diario-' || b.numero_cuenta, 'UTF8')), 'hex') AS semilla
    FROM nucleo_financiero.saldo_diario_billetera y JOIN nucleo_financiero.cuenta_billetera b ON b.id = y.cuenta_billetera_id
), t AS (SELECT * FROM c UNION ALL SELECT * FROM s)
SELECT count(*) FILTER (WHERE semilla IS TRUE) AS de_semilla, count(*) FILTER (WHERE semilla IS NOT TRUE) AS de_persona FROM t;
