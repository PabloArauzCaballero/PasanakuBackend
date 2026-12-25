# ALR-08 · Recorrido a medias

Regla: `despliegue/alertas/reglas.yml` (`ALR-08`, severidad CRITICA). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `COMPLIANCE_MANAGER` (es reservada: no sale de Cumplimiento). Evento de aviso: `OPERACION_RECORRIDO_INCOMPLETO`.

**Reserva.** El aviso dice cuántas, nunca quiénes. No se copia a un chat, un ticket ni un correo, y no se habla del tema con la
persona.

## Síntomas

| Motivo | Qué significa |
|---|---|
| `altas_en_espera` | Personas con la identidad aprobada que todavía no pasaron el control |
| `recorrido_sin_terminar` | Se empezó a revisar a todas con una versión de listas y no terminó |

Mientras tanto nadie se da por revisado.

## Diagnóstico

- Mirar la bitácora de `cumplimiento`: dice qué fuente no contesta (listas, `identidad` o `kyc`), sin datos de personas.
- Si ninguna falla y las esperas no bajan, puede ser una persona sin cuenta en `identidad`: `cumplimiento` la sigue esperando.
- Si las altas no llegan, mirar [[ALR-03-cola-detenida]] y [[kafka-down]].

## Acciones seguras

- Levantar la fuente que falta. El trabajo corre cada pocos minutos y retoma donde quedó.
- Reiniciar `cumplimiento`. Repetir no duplica nada.
- **Nunca** marcar a mano una espera como hecha ni un recorrido como terminado. (El ensayo de alarmas lo hace solo sobre una
  base desechable.)

## Recuperación

- Se resuelve sola en la corrida siguiente, cuando la fuente contesta.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-08 RESUELTA: altas_en_espera y recorrido_sin_terminar en cero
```

## Escalamiento

- Más de un día abierta: la Oficialía de Cumplimiento decide cómo seguir con las altas y avisa a la dirección.
- Los plazos de esta regla son sintéticos (`apto_produccion: false`): los fija Cumplimiento antes de producción.

## Ver también

[[ALR-07-control-de-operaciones]] · [[ALR-03-cola-detenida]] · [[kafka-down]]
