# ALR-20 · Un requerimiento de autoridad está por vencer

Regla: `despliegue/alertas/reglas.yml` (`ALR-20`, severidad CRITICA). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `COMPLIANCE_MANAGER`. Evento de aviso: `OPERACION_REQUERIMIENTO_POR_VENCER`.

## Síntomas

- Un `requerimiento_autoridad` sin responder vence en menos de `requerimiento_horas` horas (valor sintético, ver `reglas.yml`) o ya venció.
- La evidencia cuenta cuántos esperan que se prepare la respuesta y cuántos que se apruebe. No muestra ningún oficio: el contenido es reservado.

## Diagnóstico

1. Abrir *Cumplimiento › UIF › Requerimientos* y ver el plazo y el estado del oficio.
2. **«Falta preparar»:** nadie armó la respuesta. Ver si el alcance estaba claro o se pidió una aclaración.
3. **«Falta aprobar»:** está lista y espera a una persona distinta de quien la preparó.

## Acciones seguras

- Preparar la respuesta, o avisar a otra persona con permiso para que la revise y la apruebe.
- Si solo hay una persona disponible, pedir que se habilite a otra. **No se saltea la segunda firma:** la base la exige.
- Gestionar una prórroga con la autoridad, por escrito, antes de que venza. El sistema todavía no la registra: la alarma sigue con el plazo original.

## Recuperación

- La alarma se resuelve sola cuando la respuesta se aprueba. Un oficio sin responder no se puede archivar ni se le puede correr el plazo.
- Si venció, se responde igual: queda un `hallazgo_auditoria` abierto por la demora.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-20 RESUELTA
```

## Escalamiento

- Si faltan menos de 24 horas y falta una firma: `COMPLIANCE_MANAGER`.
- Con cuántas horas avisar es **decisión de cumplimiento**: hoy es sintética.

## Ver también

[[CU-45 Atender un requerimiento de autoridad]]
