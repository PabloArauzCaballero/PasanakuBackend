-- Condicion 38 · cuantos reversos ejecutados hay de cuotas que entraron por QR. SOLO LECTURA, una cantidad, sin personas ni importes.
-- Se compara antes y despues del pase: tiene que dar lo mismo. Uso: la funcion `sql` de la guia, con -X y el administrador de la base.
BEGIN TRANSACTION READ ONLY;
SET LOCAL row_security = off;
SELECT count(DISTINCT t.id) AS reversos_de_cuota_por_qr
  FROM nucleo_financiero.reverso_transaccion x
  JOIN nucleo_financiero.transaccion_billetera t ON t.id = x.transaccion_original_id AND t.origen_tipo = 'OBLIGACION_APORTE'
  JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id = t.id AND m.sentido = 'DEBITO'
  JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
 WHERE x.estado = 'EJECUTADO' AND c.usuario_id IS NULL AND c.grupo_id IS NULL AND c.socio_comercial_id IS NULL;
ROLLBACK;
