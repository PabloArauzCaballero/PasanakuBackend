---
tags:
  - arquitectura
  - adr
  - mensajeria
  - kafka
titulo: "ADR-061 — Debezium (CDC) descartado: el outbox con relevo ya cubre la publicación de eventos"
estado: aceptada
fecha: 2026-12-03
---

# ADR-061 — Debezium (CDC) descartado

> No se agrega Debezium ni ningún otro captador de cambios (CDC) entre PostgreSQL y Kafka. La publicación de
> eventos ya es atómica con el hecho por el **outbox transaccional** y la entrega es *at-least-once* por el
> **relevo** de `plataforma/comun-mensajeria`, con prueba punta a punta contra Kafka real en verde.
> Se revisa solo si aparece uno de los disparadores de la sección final.

> **Constancia (veraz).** Redactado por el ejecutor del lote D (H5.S3.M1 del trabajo
> [`2026-12-02-kong-capturas-microservicios`](../trabajo/2026-12-02-kong-capturas-microservicios/PLAN.md)), a partir
> de la tabla «Decisiones técnicas tomadas» de ese plan. **Pendiente de la confirmación de Pablo** en el PR del lote D (#572); hasta entonces rige como la decisión tomada en el plan.
> Número elegido 061 para no chocar con ADR-059 (existe en otra rama) ni con el ADR de Kong que agrega el lote B.

## Contexto

La regla 98.3.3 exige que guardar el hecho y publicar su evento sean **una sola unidad atómica**. Hay dos formas
conocidas de lograrlo: un outbox escrito en la misma transacción y releído por la aplicación, o leer el WAL de
PostgreSQL con un conector CDC (Debezium) y volcarlo a Kafka.

Lo que ya existe en el repositorio (verificado el 2026-12-03 en la rama del lote D):

| Pieza | Dónde | Qué garantiza |
|---|---|---|
| `Outbox.emitir` | `plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/Outbox.java` | El evento se inserta en `<esquema>.evento_dominio` en la **misma transacción** del hecho (`estado = PENDIENTE`); si la transacción revierte, el evento no existió. Lleva `correlation_id` y el `trace_id` (trazaId) en los metadatos |
| `Relevo` | `plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/Relevo.java` | Toma con `FOR UPDATE SKIP LOCKED` (varias réplicas sin pisarse), publica **después** del commit, marca el resultado en otra transacción corta. Con Kafka caído los eventos se acumulan en `PENDIENTE` y la métrica `aportaya.outbox.edad_mas_viejo_segundos` lo muestra |
| Consumidores idempotentes | `Consumidos.java` (deduplicación por id de mensaje) | La entrega *at-least-once* no duplica efectos (98.3.4) |
| Prueba punta a punta | `plataforma/comun-mensajeria/src/test/java/bo/aportaya/plataforma/mensajeria/OutboxE2ETest.java` | «fila PENDIENTE → Kafka real → consumidor recibe las 8 cabeceras → PUBLICADO». Corrida el 2026-12-03: `tests="1" failures="0" errors="0"` (evidencia `H5.S3.M1.txt`) |
| Decisión previa | [ADR-018 Outbox transaccional y mensajería](./ADR-018%20Outbox%20transaccional%20y%20mensajer%C3%ADa.md) (supera a ADR-003) | Mecánica de trabajos, outbox y relevo |

## Decisión

**No se adopta Debezium.** El outbox con relevo es el único camino para publicar eventos de dominio.

## Motivo

1. **El problema ya está resuelto y probado.** La atomicidad hecho + evento y la entrega al menos una vez existen y
   tienen una prueba contra Kafka real en verde. Debezium resolvería el mismo problema por otra vía.
2. **Agrega una pieza con estado que nadie opera hoy.** Kafka Connect + Debezium es un clúster más (o un proceso más
   en el único VPS), con *offsets*, *slots* de replicación lógica y su propio monitoreo. Un *slot* de replicación
   abandonado retiene WAL en PostgreSQL hasta llenar el disco: es un modo de fallo nuevo sobre la base del dinero.
3. **Rompe el contrato de evento.** Debezium publica el **cambio de fila** (la forma de la tabla); la regla 98.1.5
   prohíbe publicar la entidad como evento. Habría que agregar transformaciones (SMT / *outbox event router*) para
   volver a un payload propio, que es lo que `EventoDominio` ya hace en código y con tests.
4. **Exige `wal_level=logical` y privilegios de replicación** en la base, que hoy no se conceden a ningún rol de la
   aplicación (`grep -rn "wal_level\|REPLICATION" sql/` no devuelve nada) (regla 91.2.5: permisos mínimos).
5. **Trazabilidad.** El outbox guarda `correlation_id` y `trace_id` en los metadatos, viajan en las cabeceras del
   mensaje y `InterceptorDeTrazaKafka` los vuelve a poner en el MDC del consumidor; con CDC esa información solo existe
   si se escribe en la fila, es decir, si igual hay outbox.

## Consecuencias

- Positivas: una pieza menos que operar, respaldar y auditar; el contrato de eventos sigue en código versionado.
- Negativas: el relevo hace *polling* sobre `evento_dominio` (latencia de publicación del orden del intervalo del
  relevo, y carga de consulta proporcional). Hoy es aceptable: no hay requisito de latencia sub-segundo para eventos.
- El registro de esquemas (H5.S1, lote G) se integra en el relevo/serializador, no en un conector.

## Disparadores de revisión

Se reabre este ADR si ocurre **cualquiera** de estos, medido y no supuesto:

1. La métrica `aportaya.outbox.edad_mas_viejo_segundos` supera de forma sostenida el objetivo de frescura que se fije
   para eventos (hoy no hay uno declarado: si se declara y no se cumple con relevo, se reevalúa).
2. La carga del *polling* del relevo aparece entre las consultas más costosas de PostgreSQL en producción.
3. Se necesita publicar cambios de tablas que **no** pasan por un caso de uso propio (por ejemplo, integración con un
   sistema heredado que escribe directo en la base).

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Debezium + *outbox event router* | Mismo resultado que hoy con una pieza con estado más y permisos de replicación (arriba) |
| Publicar a Kafka dentro de la transacción | Prohibido por 98.3.3: anuncia hechos que pueden revertirse |
| Publicar después del commit sin outbox | Pierde el evento si el proceso muere entre el commit y el envío |

## Cómo se verifica

- `./gradlew :plataforma:comun-mensajeria:e2eTest --tests 'bo.aportaya.plataforma.mensajeria.OutboxE2ETest'` en verde
  (salida en `docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H5.S3.M1.txt`).
- `grep -rn "wal_level\|REPLICATION" sql/` vacío: ningún rol tiene privilegio de replicación.
- La métrica `aportaya.outbox.edad_mas_viejo_segundos` en Prometheus alimenta el disparador 1.
