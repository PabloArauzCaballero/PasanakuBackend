# ALR-84 · Correcciones de publicidad sin confirmar

Regla: `despliegue/alertas/reglas.yml` (`ALR-84`, severidad NORMAL). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `ADMIN_PLATAFORMA`. Las 24 horas son **provisorias**.

## Síntomas

- `aportaya_publicidad_correcciones_sin_confirmar` es mayor que cero.

## Diagnóstico

1. Backoffice → Sistemas → Mensajes sin procesar: buscar la corrección en la cola de facturas de publicidad.
2. El log de `publicidad` (control de liquidaciones) da los identificadores. Ver [[facturacion-de-publicidad]] §1.1 y §1.2.

## Acciones seguras

- Corregir la causa en `erp` y reprocesar ([[reproceso-cola-muerta]]). No tocar las tablas a mano.

## Recuperación

- Al reprocesar, `erp` confirma y `publicidad` libera el consumo para la siguiente factura.

## Validación

- La métrica vuelve a cero en la medición siguiente (5 minutos).

## Escalamiento

- Si la nota dejaría un saldo a favor, decide Contabilidad.
