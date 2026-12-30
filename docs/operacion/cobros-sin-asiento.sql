-- Solo lectura: cuotas cobradas por un canal que todavia NO tiene asiento en el libro (transferencia, tarjeta, compensacion
-- interna y fondo de garantia; hoy solo el saldo y el QR se anotan). Es la lista para Contabilidad: que asiento lleva cada
-- canal y que se hace con lo ya cobrado. No propone asiento ni escribe nada. Sin datos personales.
SELECT p.canal, p.estado, p.moneda, date_trunc('month', p.fecha_hora_pago) AS mes,
       count(*) AS cobros, sum(p.monto) AS total, sum(p.monto_comision_proveedor) AS comision_del_proveedor
  FROM aportes.pago p
 WHERE p.canal IN ('TRANSFERENCIA_BANCARIA', 'TARJETA', 'COMPENSACION_INTERNA', 'FONDO_GARANTIA')
   AND p.estado IN ('ACREDITADO', 'EN_DISPUTA', 'REVERSADO')
 GROUP BY 1, 2, 3, 4
 ORDER BY 4, 1, 2, 3;
