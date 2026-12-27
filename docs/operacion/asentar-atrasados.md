# Runbook — Asentar hechos viejos que Kafka ya no guarda

> Código: `plataforma/comun-mensajeria/.../ReenvioDeAtrasados.java` y `ReenvioPorArranque.java`.

## Cuándo se usa

El asiento de una entrega, una cobertura o una comisión lo escribe `nucleo-financiero` cuando recibe el aviso del servicio dueño. Si
`CONSUMO_DE_ASIENTOS_HABILITADO` estuvo apagado **más tiempo del que Kafka guarda los mensajes**, al encenderlo esos avisos ya no
están y nadie los asienta. Siguen en la bandeja de salida (`evento_dominio`) de `aportes`, `entregas`, `garantia` y `tarifas`.

- Si estuvo apagado menos tiempo, no hace falta nada: al encenderlo lee lo pendiente.
- Si el aviso está en la cola muerta, va por [reproceso-cola-muerta](reproceso-cola-muerta.md).

## Qué hace

Vuelve a mandar esos avisos, con el mismo identificador, a un tema aparte: `aportaya.<tipo>.atrasados`. Solo lo leen los oyentes de
asientos de `nucleo-financiero`; a las personas no les llega ningún aviso viejo. No cambia nada en la bandeja.

**No solo asienta: cuatro tipos también mueven saldos.** Reenviarlos es mover plata, no solo ordenar la contabilidad:

| Tipo | Qué saldo mueve |
|---|---|
| `entregas.desembolso_acreditado` | Sale de la billetera del grupo |
| `entregas.entrega_reversada` | Deshace lo que movió la entrega |
| `garantia.cobertura_aplicada` | Sale de la billetera del fondo y entra en la del grupo |
| `garantia.fondo_devuelto` | **Acredita a personas** su parte del fondo |

Los demás tipos de la lista del paso 1 dejan solo el asiento.

**Repetir el reenvío no asienta dos veces, si el asiento lo hizo el sistema.** Un asiento cargado a mano no lleva la marca del aviso ni
su origen: el sistema no lo reconoce, y el reenvío lo **duplica en el mayor**. Por eso el paso 2 empieza buscándolos.

## 1. Ver si hace falta (solo lectura)

Desde la conexión de administración de la base. Cuenta los avisos con asiento que ningún oyente marcó como atendidos:

```sql
WITH hechos AS (
  SELECT id, tipo, ocurrido_en, payload FROM aportes.evento_dominio WHERE estado = 'PUBLICADO'
  UNION ALL SELECT id, tipo, ocurrido_en, payload FROM entregas.evento_dominio WHERE estado = 'PUBLICADO'
  UNION ALL SELECT id, tipo, ocurrido_en, payload FROM garantia.evento_dominio WHERE estado = 'PUBLICADO'
  UNION ALL SELECT id, tipo, ocurrido_en, payload FROM tarifas.evento_dominio WHERE estado = 'PUBLICADO'),
oyente (tipo, consumidor) AS (VALUES
  ('entregas.desembolso_acreditado', 'nucleo-financiero.asientos-de-eventos'),
  ('entregas.entrega_reversada', 'nucleo-financiero.asientos-de-eventos'),
  ('aportes.pago_por_aplicar_registrado', 'nucleo-financiero.asientos-de-eventos'),
  ('aportes.pago_por_aplicar_reversada', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.cobertura_aplicada', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.deuda_abonada', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.recargo_aplicado', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.recargo_anulado', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.fondo_cerrado', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.fondo_devuelto', 'nucleo-financiero.asientos-de-eventos'),
  ('garantia.fondo_devuelto', 'nucleo-financiero.fondo-devuelto-billeteras'),
  ('tarifas.comision_devengada', 'nucleo-financiero.asientos-de-eventos'),
  ('tarifas.comision_devuelta', 'nucleo-financiero.comision-devuelta'))
SELECT o.tipo, o.consumidor, count(*) AS sin_atender, min(h.ocurrido_en) AS desde, max(h.ocurrido_en) AS hasta
  FROM oyente o JOIN hechos h USING (tipo)
 WHERE NOT EXISTS (SELECT 1 FROM nucleo_financiero.evento_consumido c WHERE c.id_evento = h.id AND c.consumidor = o.consumidor)
   AND (o.consumidor <> 'nucleo-financiero.asientos-de-eventos'
        OR (jsonb_typeof(h.payload -> 'asiento' -> 'partidas') = 'array'
            AND jsonb_array_length(h.payload -> 'asiento' -> 'partidas') > 0))
 GROUP BY o.tipo, o.consumidor ORDER BY o.tipo;
```

Cero filas: no hay nada que hacer. Puede contar de más dos cosas: un hecho que el sistema asentó antes de que existiera la marca,
que no se duplica, y uno que alguien asentó **a mano**, que sí se duplica (paso 2).

## 2. Antes de reenviar

1. **Contabilidad busca asientos manuales de ese rango**, antes de cualquier `PUBLICAR`: los que alguien cargó por esos mismos
   hechos mientras el consumo estaba apagado. Si hay alguno, no se reenvía: primero Contabilidad decide si lo reversa con su
   contra-asiento o si ese hecho queda como está.
2. **Contabilidad da el visto bueno por escrito**, con los tipos, el rango y la cantidad. Si hay alguno de los cuatro tipos que mueven
   saldos, también Tesorería. El asiento queda con la fecha del día en que se asienta, no con la del hecho.
3. `CONSUMO_DE_ASIENTOS_HABILITADO=true` y `nucleo-financiero` sano, con las cuentas confirmadas. Si no, los avisos esperan en
   el tema nuevo y ahí también vencen.
4. Los temas existen: `bash despliegue/host/crear-topicos.sh aportaya-kafka` (se puede repetir).

## 3. Contar y reenviar

Un servicio por vez. Primero los hechos y después sus reversas (`garantia.recargo_anulado`,
`tarifas.comision_devuelta`, `entregas.entrega_reversada`, `aportes.pago_por_aplicar_reversada`): una reversa
que llega antes que su hecho se rechaza y, si se agotan los reintentos, queda en su cola muerta.

```bash
docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml run --rm --no-deps \
  -e APORTAYA_OUTBOX_ATRASADOS_ACCION=CONTAR \
  -e APORTAYA_OUTBOX_ATRASADOS_TIPOS=tarifas.comision_devengada \
  -e APORTAYA_OUTBOX_ATRASADOS_DESDE=2026-12-01T00:00:00-04:00 \
  -e APORTAYA_OUTBOX_ATRASADOS_HASTA=2026-12-10T00:00:00-04:00 \
  -e SPRING_KAFKA_LISTENER_AUTO_STARTUP=false \
  -e APORTAYA_OUTBOX_HABILITADO=false \
  tarifas
```

`CONTAR` no escribe ni manda nada. `HASTA` no se incluye y no puede ser futuro. Cuenta **todos** los avisos de ese rango, también los
ya asentados: por eso puede dar más que la consulta del paso 1.

Para mandarlos, el mismo comando con `ACCION=PUBLICAR` y tres datos más:

```bash
  -e APORTAYA_OUTBOX_ATRASADOS_CANTIDAD=<el total que mostró CONTAR> \
  -e APORTAYA_OUTBOX_ATRASADOS_PERSONA=<usuario de quien lo corre> \
  -e APORTAYA_OUTBOX_ATRASADOS_MOTIVO="<por qué; aprobó <cargo> el <fecha y hora>>" \
```

El motivo dice **quién aprobó, por su cargo, y cuándo**: por ejemplo, `Consumo apagado del 1 al 10; aprobó Contabilidad el 2026-12-28
10:30`. Sin nombres, documentos ni otros datos de personas: queda guardado para siempre.

Si el número ya no coincide, no manda ninguno. Código de salida `0`: terminó. `3`: no se podía o se cortó, y el log dice cuál.

**Si se cortó:** repetir exactamente lo mismo. Sigue desde donde quedó; no empieza de nuevo ni saltea el que falló.

## 4. Verificar

1. Repetir la consulta del paso 1: esos tipos no tienen que aparecer.
2. `aportaya_kafka_cola_muerta_total{topico=~"aportaya.*.atrasados"}` no subió. Si subió, corregir la causa y reprocesar
   `aportaya.<tipo>.atrasados` con [reproceso-cola-muerta](reproceso-cola-muerta.md).
3. Quién lo corrió, por qué y hasta dónde llegó: `SELECT * FROM <servicio>.corrida_de_atrasados ORDER BY iniciada_en;`

## Qué NO hacer

- No cambiar `evento_dominio` a mano para que salgan de nuevo: van al tema común y `notificaciones` avisa a la gente cosas viejas.
- No correr dos a la vez con el mismo rango: no duplica asientos, pero pierde el orden.
