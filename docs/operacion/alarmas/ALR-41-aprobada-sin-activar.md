# ALR-41 · Identidad aprobada y cuenta sin activar

Regla: `despliegue/alertas/reglas.yml` (`ALR-41`, severidad ALTA). Responsable: rol `ADMIN_PLATAFORMA`.
Escala a: `RESPONSABLE_SEGURIDAD`. Evento de aviso: `OPERACION_COLA_DETENIDA`.

A la persona le aprobaron la identidad y su cuenta sigue en revisión: no puede operar y la app no le dice por qué. `kyc` ya
decidió; el aviso no se aplicó en `identidad`.

## Síntomas

- Una verificación `APROBADA` hace más de `activacion_minutos` y la cuenta en `INCOMPLETO_KYC` o `PENDIENTE_VERIFICACION`.
- Puede subir `aportaya_kafka_cola_muerta_total{topico="aportaya.kyc.verificacion_resuelta"}`.

## Diagnóstico

La evidencia trae el principio del identificador de cada verificación, nunca datos de la persona.

- **La cuenta está `INCOMPLETO_KYC`:** falta aplicar `kyc.verificacion_iniciada`. La aprobada se rechazó a propósito y espera en la
  cola de fallos.
- **La cuenta está `PENDIENTE_VERIFICACION`:** o la aprobada está en la cola de fallos, o es de antes del 2026-12-25, cuando se daba
  por atendida sin activar la cuenta. En ese caso no hay mensaje que reprocesar.
- **Son muchas a la vez:** mirar primero si Kafka o `identidad` estuvieron caídos ([[ALR-03-cola-detenida]]).

## Contarlas (solo lectura)

Desde la conexión de administración de la base, con el mismo criterio que la alarma:

```sql
SELECT u.estado, count(*) AS personas, min(v.resuelta_en) AS desde
  FROM identidad.usuario u
  JOIN LATERAL (SELECT max(k.resuelta_en) AS resuelta_en FROM kyc.verificacion_kyc k
                 WHERE k.usuario_id = u.id AND k.estado = 'APROBADA') v ON v.resuelta_en IS NOT NULL
 WHERE u.estado IN ('INCOMPLETO_KYC', 'PENDIENTE_VERIFICACION')
   AND v.resuelta_en < now() - interval '15 minutes'
 GROUP BY u.estado;
```

Cero filas: no hay nadie trabado.

## Acciones seguras

1. Reprocesar primero `aportaya.kyc.verificacion_iniciada` y después `aportaya.kyc.verificacion_resuelta`, con
   [reproceso-cola-muerta](../reproceso-cola-muerta.md). Repetir un mensaje no activa dos veces.
2. **No** cambiar el estado de la cuenta a mano en la base: queda sin rol, sin nivel y sin rastro de quién la aprobó.
3. Si no hay mensaje que reprocesar (las de antes del 2026-12-25), correr la **puesta al día**, abajo.

## Puesta al día (cuando no hay mensaje)

Le pregunta a `kyc` quién está aprobado y vigente **hoy** y activa solo a esas personas, con nivel, rol y registro en la
bitácora. No toca cuentas suspendidas, bloqueadas, de baja o con una medida en curso, ni a quien fue rechazado o venció
después. Se puede repetir: la segunda vez no encuentra a quién activar. Necesita las dos versiones nuevas, `kyc` primero.

1. **Solo contar** (no escribe nada):
   ```bash
   docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml run --rm --no-deps \
     -e APORTAYA_IDENTIDAD_PUESTAALDIA_MODO=CONTAR \
     -e SPRING_KAFKA_LISTENER_AUTO_STARTUP=false \
     -e APORTAYA_OUTBOX_HABILITADO=false \
     identidad
   ```
   El log dice `puesta al dia de aprobadas (CONTAR): N cuenta(s) en revision, M confirmada(s) por kyc, 0 activada(s)`.
2. Comparar `M` con la consulta de arriba. Puede ser menor: a esa persona se le venció el documento o la aprobación, y no se
   activa. Tiene que volver a verificarse.
3. Con el visto bueno de quien corresponda, repetir con `APORTAYA_IDENTIDAD_PUESTAALDIA_MODO=APLICAR`.
4. Volver a contar: `M` tiene que dar 0.

Si `kyc` no responde, el proceso termina con error: lo activado hasta ahí queda y se puede volver a correr.

## Recuperación

La cuenta pasa a `ACTIVO` con su nivel y su rol apenas se aplica la aprobada.

## Validación

```bash
python despliegue/alertas/evaluar_alarmas.py --psql "<comando psql>" --registro alarmas.jsonl
# ALR-41 RESUELTA cuando no queda ninguna
```

## Escalamiento

- Hay personas trabadas hace más de un día, o no hay mensaje que reprocesar: avisar a `RESPONSABLE_SEGURIDAD`.

## Ver también

[[ALR-03-cola-detenida]]
