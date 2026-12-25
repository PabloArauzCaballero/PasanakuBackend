# ALR-19 · Un requerimiento de autoridad está por vencer

Regla: `despliegue/alertas/reglas.yml` (`ALR-19`, severidad CRITICA). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `COMPLIANCE_MANAGER`. Evento de aviso: `OPERACION_REQUERIMIENTO_POR_VENCER`.

## Síntomas

- Un `requerimiento_autoridad` sin responder vence en menos de `requerimiento_horas` horas (valor sintético, ver `reglas.yml`) o ya venció.
- La evidencia dice qué falta: preparar la respuesta o aprobarla. No muestra a la persona alcanzada.

## Diagnóstico

1. Abrir *Cumplimiento › UIF › Requerimientos* y ver el plazo y el estado del oficio.
2. **«Falta preparar»:** nadie armó la respuesta. Ver si el alcance estaba claro o se pidió una aclaración.
3. **«Falta aprobar»:** está lista y espera a una persona distinta de quien la preparó.

## Acciones seguras

- Preparar la respuesta, o avisar a otra persona con permiso para que la revise y la apruebe.
- Si solo hay una persona disponible, pedir que se habilite a otra. **No se saltea la segunda firma:** la base la exige.
- Gestionar una prórroga con la autoridad, por escrito, antes de que venza.

## Recuperación

- La alarma se resuelve sola cuando la respuesta se aprueba o el oficio se archiva.
- Si venció, se responde igual: queda un `hallazgo_auditoria` abierto por la demora.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-19 RESUELTA
```

## Escalamiento

- Si faltan menos de 24 horas y falta una firma: `COMPLIANCE_MANAGER`.
- Con cuántas horas avisar es **decisión de cumplimiento**: hoy es sintética.

## Ver también

[[CU-45 Atender un requerimiento de autoridad]]
