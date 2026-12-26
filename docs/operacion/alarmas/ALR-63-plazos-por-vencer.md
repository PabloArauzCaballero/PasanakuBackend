# ALR-63 · Plazos de Cumplimiento por vencer

Regla: `despliegue/alertas/reglas.yml` (`ALR-63`, severidad ALTA). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `COMPLIANCE_MANAGER`. Evento de aviso: `OPERACION_PLAZOS_POR_VENCER`.

## Síntomas

- Una revisión de conocimiento, un reclamo, un reporte regulatorio o una prueba de continuidad vence pronto y sigue sin hacerse.
- La evidencia cuenta cuántos hay de cada tipo. No dice de quién son. Los oficios de autoridad van aparte, por [[ALR-20-requerimiento-por-vencer]].

## Diagnóstico

1. Abrir *Cumplimiento › Plazos*. Están por fecha, con el enlace a donde se atiende cada uno.
2. Si es un **reporte**, ver si falta generarlo, aprobarlo o enviarlo. Uno que nadie generó también aparece.

## Acciones seguras

- Atenderlo donde corresponde, o repartirlo entre quienes pueden hacerlo.
- **No** correr la fecha para apagar la alarma. Un reclamo solo se prorroga avisando a la persona, y al organismo si pasa de diez días.

## Recuperación

- Se resuelve sola cuando no queda ninguno por vencer. Si uno vence, pasa a [[ALR-64-plazos-vencidos]].

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-63 RESUELTA
```

## Escalamiento

- Si vence al día siguiente y nadie lo tomó: `COMPLIANCE_MANAGER`.
- Con cuántos días avisar cada uno es **decisión de Cumplimiento**: hoy son provisorios (`cumplimiento.plazos.dias-de-aviso`).

## Ver también

[[CU-06 Revisión periódica de conocimiento del cliente]] · [[CU-52 Atender un reclamo en plazo]]
