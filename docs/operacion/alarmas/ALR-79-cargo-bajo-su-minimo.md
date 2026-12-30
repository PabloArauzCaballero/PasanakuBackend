# ALR-79 · Un cargo quedó bajo su mínimo

Regla: `despliegue/alertas/reglas.yml` (`ALR-79`, severidad ALTA). Responsable: rol `RESPONSABLE_SEGURIDAD`.
Escala a: `ADMIN_PLATAFORMA`. Cuenta cargos; no dice de quién se trata.

## Síntomas

La siembra avisa «D-1 sigue aplicada y algún cargo quedó bajo su mínimo», o llega la alarma.

## Diagnóstico

```sql
SELECT cuantos, desde FROM aportes.fn_ops_cargos_bajo_minimo();
```

Mínimos: dos personas activas en Seguridad (`RESPONSABLE_SEGURIDAD`), dos que den accesos (`SUPER_ADMIN`,
`ADMIN_PLATAFORMA` o `INTERNAL_IDENTITY_ADMIN`) y una en Tesorería (`TESORERIA`).

## Acciones seguras

- Dar el cargo a otra persona desde «Usuarios internos»: pide la aprobación de una segunda persona.
- **No** devolver las tareas a los administradores ni borrar la fila de `identidad.decision_de_acceso`.

## Recuperación

Con las personas nombradas, la cuenta vuelve a cero.

## Validación

La consulta de diagnóstico devuelve cero y la alarma se da por resuelta.

## Escalamiento

Si no queda nadie que pueda nombrar o aprobar: `docs/operacion/emergencia-de-accesos.md`.
