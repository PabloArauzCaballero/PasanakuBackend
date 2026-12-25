# ALR-40 · Registros fuera de reporte

Regla: `despliegue/alertas/reglas.yml` (`ALR-40`, severidad CRITICA). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `COMPLIANCE_MANAGER` (es reservada: no sale de Cumplimiento). Evento de aviso: `OPERACION_FUERA_DE_REPORTE`.

**Reserva.** El aviso dice cuántos y desde qué día; nunca de quién ni cuáles. El detalle se mira en cumplimiento,
con su permiso. No se copia a un chat, un ticket ni un correo, y no se habla del tema con la persona.

## Síntomas

Hay registros de un mes cuyo reporte ya se generó, y no están en ningún reporte. Suele pasar cuando una operación se confirma
tarde y le corresponde un mes anterior.

## Diagnóstico

En el backoffice, Cumplimiento → Operaciones UIF → Control: la lista muestra el formulario, el mes y desde cuándo está cada uno.

## Acciones seguras

- No hay nada que reiniciar: el servicio anda bien y el registro existe.
- **Nunca** borrar ni volver a generar un reporte, ni escribir a mano qué registros incluyó. (El ensayo de alarmas lo hace solo,
  sobre una base desechable.)

## Recuperación

La Oficialía de Cumplimiento decide cómo se informan: rectificar el reporte de ese mes o sumarlos al siguiente. La alarma se
resuelve cuando cada registro figura en algún reporte. **Hoy ninguna pantalla los suma a otro reporte**: ese camino se construye
cuando Cumplimiento defina la decisión, y hasta entonces la alarma sigue abierta.

El evaluador tiene que correr con el usuario administrador de la base, como dice su uso: con un rol de servicio no ve las filas y
daría cero.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-40 RESUELTA: ningún registro fuera de reporte
```

## Escalamiento

Si sigue abierta cerca de la fecha de remisión, la Oficialía de Cumplimiento avisa a la dirección.

## Ver también

[[ALR-07-control-de-operaciones]]
