# ALR-22 · Un extracto o la liquidación del mes no cuadran

Regla: `despliegue/alertas/reglas.yml` (`ALR-22`, severidad CRITICA). Responsable: rol `TESORERIA`.
Escala a: `SYSTEMS_ADMIN`. Los dos reciben el aviso en la campana del backoffice.

## Síntomas

- La persona no puede descargar su extracto, o Contabilidad no puede cerrar el mes.
- Hay un incidente con el registro afectado: la cuenta de billetera, o el período de la liquidación.

## Diagnóstico

Extracto (`nucleo_financiero.extracto_descuadrado`): el registro es la cuenta. Ver si el saldo guardado coincide con sus movimientos:

```sql
SELECT c.saldo_disponible + c.saldo_retenido = coalesce(sum(CASE m.sentido WHEN 'CREDITO' THEN m.monto ELSE -m.monto END), 0) AS cuadra
  FROM nucleo_financiero.cuenta_billetera c LEFT JOIN nucleo_financiero.movimiento_billetera m ON m.cuenta_billetera_id = c.id
 WHERE c.id = '<registro>' GROUP BY c.id;
```

Liquidación (`tarifas.liquidacion_descuadrada`): el período y la moneda están en el evento.

```sql
SELECT payload->>'periodo' AS periodo, payload->>'moneda' AS moneda FROM tarifas.evento_dominio
 WHERE tipo = 'tarifas.liquidacion_descuadrada' AND agregado_id = '<registro>' ORDER BY ocurrido_en DESC LIMIT 1;
```

Causas a mirar primero: una comisión cobrada que núcleo todavía no asentó (ALR-11) y un asiento manual en la cuenta de ingresos.

## Acciones seguras

- Esperar a que se vacíe la cola si ALR-11 también suena, y volver a intentar.
- **No** corregir el saldo ni el libro con un `UPDATE`: se corrige con un contra-asiento.
- **No** pegar importes ni nombres en el incidente.

## Recuperación

En Sistemas › Incidentes se avanza de a una etapa: mitigado, post mortem (con la causa) y resuelto. La alarma calla cuando no queda ninguno sin resolver.

## Validación

- El extracto se descarga, o el mes cierra.

## Escalamiento

- A Sistemas si el saldo guardado no coincide con sus movimientos: es un defecto, no un error de carga.
