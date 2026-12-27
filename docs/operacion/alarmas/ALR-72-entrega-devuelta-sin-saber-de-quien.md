# ALR-72 · El banco devolvió un pago y no se sabe de quién es

Regla: `despliegue/alertas/reglas.yml` (`ALR-72`, severidad ALTA). Responsable: rol `TESORERIA`.
Escala a: `ADMIN_PLATAFORMA`. Cuenta grupos y desde cuándo; no dice cuáles ni de quién.

## Síntomas

- Un grupo no termina, o terminó y sus integrantes no reciben lo que falta repartir.
- En Repartos → Grupos por revisar puede decir «El banco devolvió una entrega: hay que pagarla de nuevo o confirmar de quién es».
- Al pedir ese pago de nuevo, `entregas` lo rechaza con `AP-CU28-26`.

Pasa con retiros de antes de que se guardara si la persona ya había cobrado al irse. La plata no se pierde: está apartada en la billetera
del grupo.

## Diagnóstico

Cuántos y desde cuándo:

```sql
SELECT cuantos, desde FROM aportes.fn_ops_devueltas_sin_saber_de_quien();
```

Cuáles, con acceso de solo lectura a la base. Trae identificadores: no se pegan en chats ni en tickets.

```sql
SELECT t.grupo_id, t.id AS turno, t.entrega_id, s.id AS solicitud, s.participante_id, s.posicion,
       s.solicitado_en, t.confirmado_en AS entregado, t.devuelto_en,
       (SELECT c.consumido_en FROM grupos.evento_consumido c
         WHERE c.id_evento = s.participante_id AND c.consumidor = 'grupos.turno-entregado.cobro') AS anotado
  FROM grupos.solicitud_retiro s JOIN grupos.turno t ON t.cobrado_por = s.participante_id
 WHERE s.ya_habia_cobrado IS NULL AND t.estado <> 'COBRADO' AND t.devuelto_en IS NOT NULL
   AND NOT EXISTS (SELECT 1 FROM grupos.solicitud_retiro o WHERE o.participante_id = t.cobrado_por AND o.ya_habia_cobrado)
   AND NOT EXISTS (SELECT 1 FROM grupos.cupo c JOIN grupos.participante p ON p.id = c.participante_id
                    WHERE c.id = t.cupo_id AND p.estado IN ('ACEPTADO_PENDIENTE_FIRMA', 'ACTIVO', 'EN_MORA', 'SUSPENDIDO'))
 ORDER BY t.devuelto_en;
```

Son los mismos turnos que cuenta la alarma. No salen los que ya tienen otro dueño del cupo: esos se pagan a esa persona y no hay nada que
aclarar. La alarma cuenta grupos y esta lista turnos: un grupo puede tener más de uno.

La pregunta es una sola: **¿el libro muestra una entrega a esa persona, de ese grupo, anterior a `solicitado_en`?** `entregado` y `anotado`
no alcanzan: están ahí porque no coinciden o falta uno. Todo lo que se le entregó en ese grupo, lo más viejo primero:

```sql
SELECT b.origen_id AS entrega, b.secuencia, b.ocurrida_en, b.estado
  FROM nucleo_financiero.transaccion_billetera b
 WHERE b.tipo = 'ENTREGA_DE_FONDO' AND b.origen_tipo = 'ENTREGA_FONDO'
   AND b.origen_id IN (SELECT t.entrega_id FROM grupos.turno t WHERE t.cobrado_por = :'participante_id')
 ORDER BY b.ocurrida_en;
```

- El primero es **anterior** a `solicitado_en`: ya había cobrado. El turno sigue siendo suyo.
- Es **posterior**: no había cobrado. Recupera lo que aportó, no la bolsa.
- **No hay ninguno**: falta su asiento. No se decide con esto: escalar.

## Acciones seguras

Dos personas de Tesorería lo miran por separado. Si coinciden, Sistemas lo escribe, con las dos constancias en el registro del incidente. La
condición del final evita pisar una respuesta que ya esté:

```sql
UPDATE grupos.solicitud_retiro SET ya_habia_cobrado = :respuesta WHERE id = :'solicitud' AND ya_habia_cobrado IS NULL;
```

Tiene que decir `UPDATE 1`.

- **No** pagar por otro lado ni cambiar el estado del turno: el pago o el reparto salen solos con esa respuesta.
- **No** contestar por la posición (`NEUTRA`, `DEUDORA`): se puede quedar en cero sin haber cobrado.
- **No** poner la misma respuesta a todos: es una por persona.

## Recuperación

- **Ya había cobrado**: volver a pedir el pago de esa entrega. Al asentarse, el grupo sigue.
- **No había cobrado**: nada más. En la vuelta siguiente (cada 10 minutos) `grupos` avisa que esa entrega no se hace y su plata entra al
  reparto. Repetir ese aviso no mueve plata.

## Validación

- «Cuáles» ya no trae ese turno. La primera consulta cuenta grupos: baja en uno solo si ese grupo no tiene otro turno sin aclarar. La alarma se da por resuelta al llegar a cero.
- El grupo deja de estar en Repartos → Grupos por revisar, o figura solo con plata sin dueño.

## Escalamiento

- Si las dos personas no coinciden, falta el asiento o pasó un día: `ADMIN_PLATAFORMA`.
