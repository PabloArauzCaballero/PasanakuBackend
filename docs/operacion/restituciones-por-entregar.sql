-- CU-245 · solo lectura: cobros autorizados que todavia no llegaron a quien los esperaba (los que el trabajo no puede
-- entregar: sin destinatario o con la billetera inactiva). Sin datos personales.
SELECT a.id AS acto, a.reverso_transaccion_id AS reverso, a.tipo, a.monto, a.moneda, a.solicitado_en
  FROM nucleo_financiero.acto_de_restitucion a
 WHERE a.tipo IN ('RECUPERADA', 'PAGO') AND a.estado = 'AUTORIZADO'
   AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.acto_de_restitucion x
                    WHERE x.corrige_id = a.id AND x.estado = 'AUTORIZADO')
   AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                    WHERE t.origen_tipo = 'AJUSTE' AND t.clave_idempotencia = 'restitucion-entrega:' || a.id)
 ORDER BY a.solicitado_en, a.id;
