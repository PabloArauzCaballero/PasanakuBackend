# ALR-85 · Falta la cotización

Regla: `despliegue/alertas/reglas.yml` (`ALR-85`, severidad ALTA). Responsable: rol `OFICIAL_CUMPLIMIENTO`. Escala a:
`COMPLIANCE_MANAGER` (reservada: no sale de Cumplimiento). Evento de aviso: `OPERACION_COTIZACION_FALTANTE`.

## Síntomas

Hay operaciones ya completadas que no se pudieron medir porque no hay cotización para su día. Un día hábil se mide con la de
ese día; en fin de semana o feriado, con la última publicada. La evidencia trae cuántas y el día más viejo, sin personas.

## Diagnóstico

- Ver en cumplimiento qué días esperan y revisar si hay cotización cargada (`catalogo.tipo_cambio`).
- Si las pendientes son de un fin de semana o feriado, la que falta es la del último día hábil anterior. Se puede cargar
  aunque ya sea vieja, mientras esas operaciones esperen.
- Si es un feriado que no está en `catalogo.dia_no_habil`, se agrega al calendario por su camino habitual.

## Acciones seguras

- Avisar a Tesorería, que carga la cotización del Banco Central entre dos personas, con su fuente.
- Prohibido inventar un valor o copiar el de otro día, y escribir a mano una fila evaluada.

## Recuperación

Las operaciones se miden solas en la corrida siguiente de la puesta al día.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-85 RESUELTA: ninguna operación reciente espera cotización
```

## Escalamiento

- Sin cotización disponible al final del día: Tesorería, y si sigue, `COMPLIANCE_MANAGER`.
- Si el día de la operación queda más atrás que `uif_sin_cotizacion_dias`, la cuenta ALR-07 (crítica). Ese plazo y la regla
  de fines de semana y feriados son provisorios: los confirma Cumplimiento antes de usar plata real.

## Ver también

[[ALR-07-control-de-operaciones]]
