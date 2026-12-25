# ALR-05 · Control de operaciones incompleto

Regla: `despliegue/alertas/reglas.yml` (`ALR-05`, severidad CRITICA). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `ADMIN_PLATAFORMA`. Evento de aviso: `OPERACION_CONTROL_INCOMPLETO`.

**Reserva.** El aviso dice cuántas, nunca de quién ni cuáles. No se copia a un chat, un ticket ni un correo, y no se
habla del tema con la persona.

## Síntomas

- La evidencia trae un conteo, `sin_evaluar`: operaciones que se completaron y que el control de cumplimiento todavía no
  pudo evaluar. A la persona no le falta nada: su operación está hecha.

## Diagnóstico

- El motivo está en la bitácora (`entidad = 'operacion_sin_evaluar'`): un código de PostgreSQL, sin datos de nadie.
- La causa más común es que falta la cotización de la moneda (`catalogo.tipo_cambio`).

## Acciones seguras

- Cargar la cotización que falta por el camino habitual, con su fuente. Prohibido inventar un valor.
- Volver a evaluar: `SELECT aportes.fn_uif_reevaluar_pendientes();`. Devuelve cuántas resolvió. Repetirlo no duplica nada.
- **Nunca** borrar ni editar la constancia, ni escribir un registro a mano.

## Recuperación

- Cada operación resuelta suma su segunda constancia y sale del conteo. La que vuelve a fallar sigue pendiente.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-05 RESUELTA: el conteo en cero
```

## Escalamiento

- Sin cotización al final del día: Tesorería. Cualquier otro código: el equipo de desarrollo, con el código y el conteo.
- Si sigue abierta cerca de la fecha de remisión, la Oficialía de Cumplimiento avisa a la dirección.

## Ver también

[[ALR-03-cola-detenida]] · [[postgres-down]]
