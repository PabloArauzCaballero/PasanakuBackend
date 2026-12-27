-- Control previo del libro (R-CTB-19) · movimientos de billetera sin su asiento contable. SOLO LECTURA.
--
-- Uso:    psql -X -v ON_ERROR_STOP=1 -f docs/operacion/control-previo-del-libro.sql
-- Rol:    el administrador de la base. Con un usuario al que la politica de fila le esconde billeteras corta con error; nunca
--         contesta 0 por no poder ver.
-- Salida: una linea por caso y cuantos hay. Sin importes, sin identificadores y sin datos de personas.
--
-- `por_agregar` es lo que completa `control-previo-del-libro-agregar.sql`: transferencias de antes de la regla, compras
-- a un aliado sin un negocio detras, y sus reversos. `inversiones_y_rescates` no se completa hasta que Contabilidad defina la
-- cuenta de la custodia de inversion: si no da 0, se avisa y se sigue. Las otras dos tienen que dar 0: si alguna no da 0, no se cierra ningun dia y se avisa a nucleo-financiero.
\pset pager off
BEGIN TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY;
SET LOCAL row_security = off;

WITH RECURSIVE pata AS (
  -- Obliga a mirar una tabla con politica de fila: si el usuario no ve todo, la consulta falla.
  SELECT count(*) AS n FROM nucleo_financiero.cuenta_billetera
), movimiento AS (
  SELECT t.id, t.tipo, t.origen_id, t.asiento_contable_id
    FROM nucleo_financiero.transaccion_billetera t, pata
   WHERE t.estado IN ('APLICADA', 'REVERSADA') AND pata.n >= 0
), raiz AS (
  SELECT m.id, CASE WHEN m.tipo = 'COMPRA_A_ALIADO' AND NOT EXISTS (
           SELECT 1 FROM nucleo_financiero.movimiento_billetera b JOIN nucleo_financiero.cuenta_billetera c ON c.id = b.cuenta_billetera_id
            WHERE b.transaccion_id = m.id AND c.tipo = 'SOCIO_COMERCIAL') THEN 'SE_AGREGA' WHEN m.tipo = 'TRANSFERENCIA_P2P' THEN 'SE_AGREGA' ELSE m.tipo END::text AS tipo_raiz, m.id AS raiz, 0 AS nivel FROM movimiento m WHERE m.tipo <> 'REVERSO'
  UNION ALL
  SELECT m.id, r.tipo_raiz, r.raiz, r.nivel + 1 FROM raiz r JOIN movimiento m ON m.origen_id = r.id AND m.tipo = 'REVERSO'
), con_asiento AS (
  SELECT m.id, r.tipo_raiz, r.nivel,
         m.asiento_contable_id IS NOT NULL
         -- El asiento que llego despues nombra a su movimiento (o, el de un reverso, reversa a otro asiento de ese movimiento).
         OR (SELECT count(*) FROM nucleo_financiero.asiento_contable a
              WHERE a.origen_tipo = 'BILLETERA' AND a.origen_id = r.raiz) > r.nivel
         OR (m.tipo = 'DEVOLUCION' AND EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable a
              WHERE a.origen_tipo = 'AJUSTE' AND a.origen_id = m.origen_id)) AS tiene
    FROM movimiento m JOIN raiz r ON r.id = m.id
)
SELECT 'por_agregar' AS caso, count(*) FILTER (WHERE NOT tiene AND tipo_raiz = 'SE_AGREGA') AS cuantos FROM con_asiento
UNION ALL
SELECT 'inversiones_y_rescates', count(*) FILTER (WHERE NOT tiene AND tipo_raiz IN ('INVERSION', 'RESCATE_INVERSION')) FROM con_asiento
UNION ALL
SELECT 'compras_a_negocios', count(*) FILTER (WHERE NOT tiene AND tipo_raiz = 'COMPRA_A_ALIADO') FROM con_asiento
UNION ALL
SELECT 'los_demas', count(*) FILTER (WHERE NOT tiene
         AND tipo_raiz NOT IN ('SE_AGREGA', 'INVERSION', 'RESCATE_INVERSION', 'COMPRA_A_ALIADO')) FROM con_asiento;

ROLLBACK;
