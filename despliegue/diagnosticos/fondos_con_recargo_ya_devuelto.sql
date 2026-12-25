-- Fondos de garantia que conservan un recargo por mora que nucleo-financiero ya devolvio (R-GAR-19).
-- Paso por dos caminos: el reverso (CU-14) llegaba ANTES que el recargo y garantia lo descartaba; y el reembolso (CU-19)
-- salia de la billetera del fondo sin que garantia se enterara.
--
-- SOLO LECTURA. La corre operaciones a mano con un rol que lea los tres esquemas (ningun servicio lo tiene ni lo debe
-- tener). No corrige nada: si aparece una fila, se corrige con un ajuste aprobado por una persona, nunca con UPDATE.
-- Uso:  psql -X -v ON_ERROR_STOP=1 -f fondos_con_recargo_ya_devuelto.sql
-- Incluye lo que ya esta en garantia.devolucion_sin_saldo (R-GAR-20): esos fondos tambien cuentan plata que no tienen.
-- Cero filas = ningun fondo afectado. Una devolucion hecha hace instantes puede aparecer mientras su evento esta en
-- camino: repetir a los minutos antes de actuar. Solo identificadores e importes; ningun dato de personas.
BEGIN TRANSACTION READ ONLY;
-- Con un rol al que RLS le esconda filas, falla en vez de responder un cero falso.
SET LOCAL row_security = off;

-- El recargo de quien espero tambien es RECARGO_MORA en nucleo, pero fue a la billetera del grupo: garantia no lo anoto, y
-- por eso el cruce con movimiento_fondo lo deja afuera.
WITH devoluciones AS (
  SELECT r.transaccion_original_id AS original_id, r.transaccion_reverso_id AS salida_id,
         'REVERSO_TRANSACCION' AS camino, NULL::numeric AS importe, r.ejecutada_en AS devuelto_en
    FROM nucleo_financiero.reverso_transaccion r
   WHERE r.estado = 'EJECUTADO'
  UNION ALL
  SELECT cobro.id, d.id, 'REEMBOLSO', d.monto_total, d.ocurrida_en
    FROM aportes.reembolso b
    JOIN nucleo_financiero.transaccion_billetera d
      ON d.clave_idempotencia = 'reembolso-ejecutado:' || b.id AND d.tipo = 'DEVOLUCION'
    JOIN nucleo_financiero.transaccion_billetera cobro
      ON cobro.clave_idempotencia = 'aporte-cobrado:' || b.pago_id AND cobro.tipo = 'RECARGO_MORA'
)
SELECT m.fondo_id,
       f.moneda,
       v.camino,
       v.original_id            AS transaccion_original_id,
       v.salida_id              AS transaccion_que_devolvio,
       COALESCE(v.importe, m.monto) AS importe_de_mas,
       f.saldo_disponible       AS saldo_actual,
       m.fecha                  AS recargo_anotado_en,
       v.devuelto_en
  FROM devoluciones v
  JOIN garantia.movimiento_fondo m
    ON m.referencia_id = v.original_id AND m.tipo = 'RECARGO_MORA' AND m.referencia_tipo = 'TRANSACCION_BILLETERA'
  JOIN garantia.fondo_garantia f ON f.id = m.fondo_id
 WHERE NOT EXISTS (SELECT 1
                     FROM garantia.movimiento_fondo a
                    WHERE a.fondo_id = m.fondo_id
                      AND a.tipo = 'AJUSTE_CONTABLE'
                      AND a.referencia_tipo = v.camino
                      AND a.referencia_id = v.salida_id)
 ORDER BY m.fecha, m.id, v.salida_id;

ROLLBACK;
