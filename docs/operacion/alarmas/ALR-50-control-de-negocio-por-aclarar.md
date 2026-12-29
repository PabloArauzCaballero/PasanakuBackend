# ALR-50 · Negocio frenado que hay que aclarar

Regla: `despliegue/alertas/reglas.yml` (`ALR-50`, severidad CRITICA). Responsable: rol `OFICIAL_CUMPLIMIENTO`.
Escala a: `COMPLIANCE_MANAGER` (jefatura de cumplimiento). Evento de aviso: `OPERACION_NEGOCIO_POR_ACLARAR`.

El aviso no dice qué negocio es ni por qué: solo cuántos hay.

**Apagada** en `reglas.yml` hasta que el proceso de alarmas sepa avisar fuera de Cumplimiento sin decir de qué tipo es. Mientras tanto,
Cumplimiento ve estos casos en su pantalla de coincidencias.

## Síntomas

- En Cumplimiento → «Coincidencias de negocios» hay una fila «Por aclarar: negocio frenado».
- Ese negocio no cobra ni retira. Su plata sigue intacta.

## Diagnóstico

1. Cumplimiento confirmó un control que `publicidad` no tiene guardado (R-PUB-35).
2. En los registros de `publicidad` hay un error con el identificador del control. El mismo aviso queda en la cola de fallos.
3. Buscar ese control en Cumplimiento: ahí se ve a quién corresponde.

## Acciones seguras

- Dejarlo frenado mientras se aclara.
- Si el control existe y el alta no llegó a guardarlo, reprocesar el aviso: `docs/operacion/reproceso-cola-muerta.md`.
- **Nunca** cambiar la fila a mano ni avisarle el motivo al negocio.

## Recuperación

- Si aparece el control y un resultado pedido después de la confirmación es negativo, se libera solo.
- Si aparece confirmado, la alarma se apaga y el negocio sigue frenado por ese control.
- Si no aparece, lo libera desde la pantalla, con motivo, una persona de Cumplimiento distinta de quien confirmó.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-50 RESUELTA: ninguno por aclarar
```

## Escalamiento

- A la jefatura de cumplimiento. Si nadie la atiende, a `ADMIN_PLATAFORMA` solo se le dice que hay una alarma de Cumplimiento sin
  atender: ni cuántos casos ni de qué tipo.
- Si el control no aparece en Cumplimiento o si se repite, a Sistemas, con el identificador del control y nada más.

## Ver también

[[ALR-03-cola-detenida]] · [[reproceso-cola-muerta]]
