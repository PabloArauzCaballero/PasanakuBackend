# ALR-42 · Control de personas apagado

Regla: `despliegue/alertas/reglas.yml` (`ALR-42`, severidad CRITICA). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `COMPLIANCE_MANAGER` (es reservada: no sale de Cumplimiento). Evento de aviso: `OPERACION_CONTROL_APAGADO`.

## Síntomas

`cumplimiento` arrancó en un ambiente productivo con `CRIBADO_PERSONAS_HABILITADO` apagado. El resto del servicio anda.

## Diagnóstico

Mirar esa variable en el servicio `cumplimiento` y la bitácora del arranque.

## Acciones seguras

- Encenderla y reiniciar `cumplimiento`. Si falta la fuente de listas, `identidad`, `kyc` o su clave `DOCUMENTO_HUELLA_CLAVE`, el servicio no arranca y dice cuál.
- Al encenderla no se frena a nadie que ya operaba: primero solo cuenta, y Cumplimiento decide entre dos personas.
- **Nunca** cambiar la fila a mano.

## Recuperación

Se resuelve sola cuando el servicio arranca encendido. Hasta entonces no corresponde operar con dinero real.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-42 RESUELTA: control encendido
```

## Escalamiento

Si falta alguna fuente, a quien la provee; la Oficialía de Cumplimiento avisa a la dirección.

## Ver también

[[ALR-08-recorrido-a-medias]]
