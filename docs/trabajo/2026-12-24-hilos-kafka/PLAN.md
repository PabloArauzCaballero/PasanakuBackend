# Plan — Hilos de los consumidores de Kafka y arranque sin Kafka (N1)

- Fecha: 2026-12-24 · Repos afectados: PasanakuBackend · Rama: `claude/n1-hilos-kafka-20261224` (base `origin/dev` a1839f59)
- Predecesor: ADR-015; mediciones en TEST del 2026-12-24 (encargo).
- Resultado observable: un servicio con oyentes de Kafka sigue respondiendo HTTP y salud con un solo procesador, y arranca y atiende aunque Kafka no exista; al volver el broker consume y vacía el outbox.
- Kill-test: JVM con `jdk.virtualThreadScheduler.parallelism=1`, oyentes contra Kafka real y GET HTTP que expira.

## Alcance
- IN: `plataforma/`, `servicios/*/src/main/resources/application*.yml`, sus pruebas, `scripts/nuevo_servicio.py`, ADR nuevo.
- OUT: `despliegue/`, `docker-compose.coolify.yml`, Java de `servicios/*/src/main`, `buildSrc` y lockfiles (PR #974), despliegues y servidores.
- Ambigüedades: «qué dice readiness sin Kafka» la delega el encargo: se decide en H2.S3 y queda en el ADR.

## H1 — El consumo de Kafka no puede dejar sin turno al resto
**CA:** Dado un proceso con un solo portador de hilos virtuales, cuando hay varios oyentes conectados, entonces HTTP y salud responden.
**DoD:** prueba roja antes y verde después, con salidas en `evidencia/`.
**Estado:** HECHO

### H1.S1 — Reproducir y arreglar
**CA:** la prueba discrimina. **DoD:** `./gradlew :plataforma:comun-mensajeria:integrationTest`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba del cuelgue | falla sin arreglo | `--tests '*ArranqueHilos*'` rojo, `evidencia/antes-final.txt` | HECHO |
| H1.S1.M2 | Ejecutores de plataforma para Kafka, tareas programadas y verificador en comun-mensajeria | la prueba pasa | mismo comando verde | HECHO |
| H1.S1.M3 | Decidir HTTP con evidencia y ajustar los yml y `nuevo_servicio.py` | 0 yml con hilos virtuales activos (si así se decide) | `grep` + salida del experimento | HECHO |
| H1.S1.M4 | Control de regresión (barrido) | falla si se revierte | `testBarrido` rojo al revertir y verde | HECHO |

## H2 — Arranque y corte sin Kafka
**CA:** Dado `kafka` sin resolver, cuando arranca el servicio, entonces atiende HTTP y deja eventos en PENDIENTE; cuando el broker vuelve, consume y publica sin reiniciar, sin pérdida ni duplicado.
**DoD:** prueba de integración verde con salida.
**Estado:** HECHO

### H2.S1 — Conexión diferida · H2.S2 — Relevo · H2.S3 — Salud
**CA:** los de H2. **DoD:** `integrationTest` de comun-mensajeria. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Prueba de arranque sin broker | falla sin arreglo | salida en `evidencia/` | HECHO |
| H2.S1.M2 | Conector de oyentes con espera y tope, sin inundar el log | arranca y luego consume | prueba verde | HECHO |
| H2.S2.M1 | Relevo no gasta intentos sin broker ni deja filas TOMADO | filas PENDIENTE, intentos 0 | prueba verde | HECHO |
| H2.S3.M1 | Readiness no depende de Kafka; métrica de disponibilidad | readiness UP sin broker | aserción en la prueba | HECHO |

## H3 — Verificación y entrega
**CA:** gates verdes y PR contra dev. **DoD:** salidas pegadas. **Estado:** HECHO

### H3.S1 — Medir y entregar
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Memoria en 512 MB / 0,5 CPU, notificaciones, antes y después | cifras de ambos | `docker stats` en `evidencia/` | HECHO |
| H3.S1.M2 | ADR que enmienda ADR-015 | archivo existe y enlazado | `ls` + diff | HECHO |
| H3.S1.M3 | testBarrido, verificar_criterios, pruebas de módulos tocados | exit 0 | salidas | HECHO |
| H3.S1.M4 | REPORTE.md y PR | PR abierto | enlace | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El cuelgue no se reproduce en esta JVM | arreglo sin prueba | ajustar número de oyentes/carga; si no, declararlo |
| #974 sube Tomcat en `buildSrc` y lockfiles | choque | no tocar esos archivos |
| Más hilos de plataforma suben memoria | acercarse a 512 MB | medir y acotar pools |
