# ALR-23 · El proveedor de pagos informó algo que no coincide

Regla: `despliegue/alertas/reglas.yml` (`ALR-23`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `SYSTEMS_ADMIN`. Los dos reciben el aviso en la campana del backoffice.

## Síntomas

- Una carga o un retiro no se completó. **No se movió dinero** por esa respuesta. El registro del incidente es la orden.

## Diagnóstico

1. En Operación › Recargas, la ficha de la orden muestra la discrepancia. Desde la base, sin importes:

```sql
SELECT referencia_tipo, tipo, detectada_en FROM nucleo_financiero.discrepancia_proveedor
 WHERE referencia_id = '<registro>' ORDER BY detectada_en;
```

2. `FIRMA_INVALIDA`: la respuesta puede no ser del proveedor, o cambió la clave. `MONTO_DISTINTO` y `REFERENCIA_DISTINTA`: comparar con su extracto. `ESTADO_CONTRADICTORIO`: avisó un final después de otro.

## Acciones seguras

- Confirmar con el proveedor por el canal de siempre, nunca por un dato que vino en la respuesta.
- **No** acreditar ni pagar a mano.

## Recuperación

En Sistemas › Incidentes se avanza de a una etapa: mitigado, post mortem (con la causa) y resuelto. La alarma calla cuando no queda ninguno sin resolver.

## Validación

- La orden está en un estado final y coincide con el extracto del proveedor.

## Escalamiento

- Varias firmas inválidas en poco tiempo: a Sistemas y a Seguridad.
