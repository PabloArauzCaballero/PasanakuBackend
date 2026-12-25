-- Fondos de garantia que conservan un recargo por mora que nucleo-financiero ya devolvio (R-GAR-19).
-- Paso: el reverso llegaba ANTES que el recargo, garantia lo descartaba y despues sumaba el recargo.
--
-- SOLO LECTURA. La corre operaciones a mano con un rol que lea los dos esquemas (ningun servicio lo tiene ni lo debe
-- tener). No corrige nada: si aparece una fila, se corrige con un ajuste aprobado por una persona, nunca con UPDATE.
-- Uso:  psql -X -v ON_ERROR_STOP=1 -f fondos_con_recargo_ya_devuelto.sql
-- Cero filas = ningun fondo afectado. Un reverso ejecutado hace instantes puede aparecer mientras su evento esta en
-- camino: repetir a los minutos antes de actuar. Solo identificadores e importes; ningun dato de personas.
BEGIN TRANSACTION READ ONLY;
-- Con un rol al que RLS le esconda filas, falla en vez de responder un cero falso.
SET LOCAL row_security = off;

SELECT m.fondo_id,
       f.moneda,
       m.referencia_id          AS transaccion_original_id,
       r.transaccion_reverso_id AS transaccion_reverso_id,
       m.monto                  AS importe_de_mas,
       f.saldo_disponible       AS saldo_actual,
       m.fecha                  AS recargo_anotado_en,
       r.ejecutada_en           AS devuelto_en
  FROM garantia.movimiento_fondo m
  JOIN garantia.fondo_garantia f ON f.id = m.fondo_id
  JOIN nucleo_financiero.reverso_transaccion r
    ON r.transaccion_original_id = m.referencia_id
   AND r.estado = 'EJECUTADO'
 WHERE m.tipo = 'RECARGO_MORA'
   AND m.referencia_tipo = 'TRANSACCION_BILLETERA'
   AND NOT EXISTS (SELECT 1
                     FROM garantia.movimiento_fondo a
                    WHERE a.fondo_id = m.fondo_id
                      AND a.tipo = 'AJUSTE_CONTABLE'
                      AND a.referencia_tipo = 'REVERSO_TRANSACCION'
                      AND a.referencia_id = r.transaccion_reverso_id)
 ORDER BY m.fecha, m.id;

ROLLBACK;
