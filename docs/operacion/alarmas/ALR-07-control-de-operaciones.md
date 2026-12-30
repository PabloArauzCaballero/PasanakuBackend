# ALR-07 · Control de operaciones incompleto

Regla: `despliegue/alertas/reglas.yml` (`ALR-07`, severidad CRITICA). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `COMPLIANCE_MANAGER` (es reservada: no sale de Cumplimiento). Evento de aviso: `OPERACION_CONTROL_INCOMPLETO`.

**Reserva.** El aviso dice cuántas y por qué motivo, nunca de quién ni cuáles. El detalle se mira en cumplimiento, con su
permiso. No se copia a un chat, un ticket ni un correo, y no se habla del tema con la persona.

## Síntomas

La evidencia trae la fecha desde la que rigen los umbrales (`umbrales_desde`) y estos conteos:

| Motivo | Qué significa |
|---|---|
| `sin_registro` | Una operación medida debía dejar registro (CU-41 o CU-42) y no lo tiene |
| `sin_medir` | Una operación sigue pendiente: falta la cotización de esa moneda o no regía ningún umbral ese día. La evidencia incluye las que solo esperan una cotización reciente: esas no hacen sonar esta alarma sino [[ALR-85-falta-cotizacion]] |
| `sin_recibir` | Una operación confirmada en el libro no llegó a cumplimiento |
| `anteriores_informativo` | Sin medir y anteriores a esa fecha. Es un dato: no hace sonar la alarma |

La operación de la persona ya se completó en los tres casos: esto no frena ni deshace dinero.

## Diagnóstico

- `sin_recibir`: mirar primero [[ALR-03-cola-detenida]] y [[kafka-down]]. Después, si `cumplimiento` está arriba y si
  llega a `nucleo-financiero`: la puesta al día corre cada pocos minutos y avisa en su bitácora cuando el libro no responde.
- `sin_medir`: revisar si hay cotización cargada hasta esa fecha (`catalogo.tipo_cambio`) y si el catálogo tiene un umbral
  vigente ese día (`catalogo.umbral_reporte_uif`).
- **La puesta al día estuvo parada más de 30 días:** volver a medir solo mira las cotizaciones cargadas en los últimos 30. Una
  corrección más vieja que esa parada no se vuelve a medir sola: avisar a quien mantiene `cumplimiento` antes de dar el mes por cerrado.
- `sin_registro`: es un defecto del motor. El control mide aparte, sin usar su código.

## Acciones seguras

- Reiniciar `cumplimiento`. Repetir una operación no duplica nada: hay una sola fila por operación y un solo registro
  por operación y umbral.
- Cargar la cotización que falta por el camino habitual, con su fuente. Prohibido inventar un valor o copiar el de otro día.
- **Nunca** escribir a mano una fila evaluada ni un registro. (El ensayo de alarmas lo hace solo para simular al oyente
  que vuelve, sobre una base desechable.)

## Recuperación

- `sin_recibir` y `sin_medir` se resuelven solos en la corrida siguiente de la puesta al día.
- `sin_registro`: avisar al equipo de desarrollo con el conteo y la fecha, sin datos de personas. Mientras se corrige, la
  Oficialía de Cumplimiento decide si completa el formulario por su cuenta, por el plazo de remisión.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-07 RESUELTA: sin_registro, sin_medir y sin_recibir en cero
```

## Escalamiento

- `sin_medir` sin cotización disponible al final del día: Tesorería, que es quien la carga.
- Cualquier conteo que siga abierto cerca de la fecha de remisión: la Oficialía de Cumplimiento avisa a la dirección.
- Los plazos de esta regla son sintéticos (`apto_produccion: false`): los fija Cumplimiento antes de producción.

## Ver también

[[ALR-03-cola-detenida]] · [[kafka-down]] · [[postgres-down]]
