# ALR-64 · Plazos de Cumplimiento vencidos

Regla: `despliegue/alertas/reglas.yml` (`ALR-64`, severidad CRITICA). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `COMPLIANCE_MANAGER`. Evento de aviso: `OPERACION_PLAZOS_VENCIDOS`.

## Síntomas

- Venció una revisión de conocimiento, un reclamo, un reporte regulatorio, una prueba de continuidad, o el tiempo para que alguien tome una
  alerta. La evidencia cuenta cuántos hay de cada tipo. No dice de quién son.

## Diagnóstico

1. Abrir *Cumplimiento › Plazos*: lo más vencido está primero.
2. **Muchas alertas sin analista a la vez:** ver si hay alguien asignado para tomarlas, no solo si están vencidas.
3. **Un reporte:** ver si se envió y no quedó registrado antes de volver a enviarlo.

## Acciones seguras

- Atenderlo igual: un reclamo o un reporte fuera de plazo se responde. Dejar escrito por qué se pasó.
- El sistema solo avisa. **No** limita la cuenta de nadie ni abre expedientes por un plazo vencido: eso lo decide una persona.

## Recuperación

- Se resuelve sola cuando no queda ninguno vencido.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-64 RESUELTA
```

## Escalamiento

- Un reporte regulatorio vencido, o cualquier plazo con más de un día: `COMPLIANCE_MANAGER`.
- Cuánto puede esperar una alerta es **decisión de Cumplimiento** (`CUMPLIMIENTO_HORAS_PARA_TOMAR_UNA_ALERTA`). Sin ese número la pantalla
  dice «plazo sin definir», esta alarma no las cuenta, y en producción el servicio no arranca.

## Ver también

[[ALR-63-plazos-por-vencer]] · [[CU-44 De alerta de monitoreo a reporte de operación sospechosa]]
