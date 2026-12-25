# ALR-31 · Documentos de la empresa sin asiento

Regla: `despliegue/alertas/reglas.yml` (`ALR-31`, severidad ALTA). Responsable: rol `CONTABILIDAD`.
Escala a: `TESORERIA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

## Síntomas

- El control diario encontró facturas, pagos, cobros o anulaciones de la empresa que no están en el libro contable.

## Diagnóstico

En Grafana, `aportaya_erp_libro_control_total` por `hallazgo` y `hecho`:

1. `sin_asiento`: el libro recibió el aviso y no lo asentó. Lo más común es que falte definir una cuenta contable. **Mientras no se defina la cuenta del banco de la empresa, va a aparecer todos los días por pagos y cobros.**
2. `sin_informar` o `no_informado`: el aviso no salió. El control del día siguiente lo intenta de nuevo.
3. `revertido_en_libro`: alguien revirtió a mano el asiento de un documento que en el ERP sigue vigente. Hay que anular el documento o volver a asentarlo.

## Acciones seguras

- Definir la cuenta que falta y reprocesar los avisos rechazados (`reproceso-cola-muerta.md`).
- **No** escribir el asiento a mano si el aviso sigue pendiente: quedaría dos veces.

## Recuperación

- El control siguiente vuelve a mandar lo que falta.

## Validación

- La corrida siguiente, a las 04:40 de La Paz, no suma casos nuevos.

## Escalamiento

- A las 24 horas, a `TESORERIA`. Si se está por cerrar el mes, enseguida.
