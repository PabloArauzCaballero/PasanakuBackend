-- Solo lectura. Ordenes de inversion abiertas cuya plata apartada ya volvio al saldo por vencimiento (antes de R-BIL-54).
-- Tiene que dar 0 antes de desplegar la condicion 150. Si no da 0, cada una se mira aparte: no hay nada que cobrar y
-- hay que preguntarle al aliado si la tomo. No muestra importes ni personas.
SELECT o.id AS orden_id, o.estado AS estado_orden, r.id AS retencion_id, r.estado AS estado_retencion, o.creada_en
  FROM inversiones.orden_inversion o
  JOIN nucleo_financiero.retencion_saldo r
    ON r.referencia_tipo = 'ORDEN_INVERSION' AND r.referencia_id = o.id
 WHERE o.estado IN ('RETENIDA', 'ENVIADA', 'INCIERTA')
   AND r.estado <> 'VIGENTE'
 ORDER BY o.creada_en, o.id;
