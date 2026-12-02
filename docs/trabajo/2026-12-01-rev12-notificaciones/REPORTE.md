# Reporte — REV-12 · revisión ultra estricta de EJEC-12

> **AVANCE: 11 / 11 — 100,0 %.** 2.ª pasada sobre `f5a42e159`: **FAIL por un rojo en la regresión** (R12-17, TEST_BUG); los 13 hallazgos de la 1.ª pasada, cerrados y reproducidos; nuevos 0 Bloqueante · 0 Alta · 3 Media · 1 Baja. Ver [INFORME.md](./INFORME.md) §11.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-rev12-notificaciones` (solo `docs/`)
- Rama revisada: `claude/mvp-ejec12-notificaciones` @ `250eada37`, ampliada a `6b9ab449b` (INFORME §10)
- Peldaño de evidencia de esta revisión: cada veredicto lleva su comando y salida literal en `evidencia/`; R12-04 es
  por código (declarado en «No cubierto»).

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Ítem 1 (`%maskPii`) reproducido con datos sintéticos en los dos patrones reales | `./gradlew :plataforma:comun-web:test --tests "*Rev12MaskPiiTest*" --tests "*PatronDeLogTest*" -i` | FAIL parcial del producto → `evidencia/r1-maskpii.txt` |
| H1.S1.M2 | Ítem 2 (DLT) reproducido con broker real `auto.create=false` | `./gradlew :plataforma:comun-mensajeria:test --tests "*Rev12ColaMuertaSinAutoCreateTest*" -i` | partición trabada → `evidencia/r2-dlt-sin-autocreate.txt` |
| H1.S1.M3 | Ítems 3/5: aislamiento por canal y «cero preparados», Postgres real + rol `svc_notificaciones` | `./gradlew :servicios:notificaciones:integrationTest --tests "*CU80Rev12ReproTest*" -i` | 2 defectos → `evidencia/r3-cu80-aislamiento-y-sin-aviso.txt` |
| H1.S1.M4 | Ítem 7 (traza inválida) reproducido | `./gradlew :plataforma:comun-mensajeria:test --tests "*Rev12TrazaInvalidaTest*" -i` | MDC y outbox con el valor crudo → `evidencia/r7-traza-invalida.txt` |
| H1.S1.M5 | Ítem 8: regresión `--rerun-tasks` (3 módulos + 7 servicios con consumidores) y `ci_pasos.sh` | ver `evidencia/r8-regresion.txt`, `evidencia/r8-ci-pasos.txt` | 2249 pruebas, 0 fallos; `FALLOS: ninguno` |
| H1.S1.M6 | Ítem 9: palabras del REPORTE vs evidencia | INFORME §9 | 4 sobre-afirmaciones |
| H1.S2.M1 | INFORME, PLAN y REPORTE escritos | `ls docs/trabajo/2026-12-01-rev12-notificaciones` | presentes |
| H1.S1.M7 | Ampliación a `6b9ab449b`: reproceso, métrica, WARN | `./gradlew :plataforma:comun-mensajeria:test --tests "*Rev12ReprocesoTest*" -i` (worktree) | R12-12/R12-13 → `evidencia/r9-reproceso-6b9ab449b.txt` |
| H1.S1.M8 | 2.ª pasada sobre `f5a42e159`: cierres con broker sin auto-create, encendido del consumidor, verificador, regresión de plataforma + 15 servicios y `ci_pasos.sh` | ver `evidencia/s2…s6-*-f5a42e159.txt` | 11 cierres PASS; R12-14…R12-17; regresión 3777 pruebas, 1 rojo (TEST_BUG); `FALLOS: ninguno` |
| H1.S2.M2 | Push solo `docs/` | `git push -u origin claude/mvp-rev12-notificaciones` | ver salida del push |
| H1.S2.M3 | Aviso ≤ 15 líneas a la orquestadora | `send_message` | ver resultado |

## A medias

Ninguna.

## Pendiente

Ninguna de esta revisión. Las correcciones de R12-01…R12-13 son del dueño de EJEC-12 (esta sesión no toca código de producto).

## Evidencia

- `evidencia/r1-maskpii.txt` — dos patrones reales de logback con datos sintéticos, con y sin excepción, y traza hostil.
- `evidencia/r2-dlt-sin-autocreate.txt` — manejador B-13 contra broker con `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`.
- `evidencia/r3-cu80-aislamiento-y-sin-aviso.txt` — CU-80 con un canal sin plantilla y con cero avisos preparados.
- `evidencia/r7-traza-invalida.txt` — `trace_id` inválido en la cabecera Kafka hasta el outbox.
- `evidencia/r9-reproceso-6b9ab449b.txt` — reproceso con la causa sin corregir; traba con la métrica nueva.
- `evidencia/s2-plataforma-f5a42e159.txt`, `s3-logs-…`, `s4-notificaciones-…`, `s6-regresion-…`, `s6-ci-pasos-…` — 2.ª pasada.
- `evidencia/r8-regresion.txt`, `evidencia/r8-ci-pasos.txt` — regresión y réplica de la CI.

## No cubierto

- R12-04 (recargo de mora avisado como aporte) se juzgó por código, no se ejercitó de punta a punta.
- No se levantó el stack de 15 servicios; R12-01 se reprodujo con el manejador real y un broker real con la misma
  bandera que TEST, no en el host de TEST.
- Concurrencia de dos réplicas confirmando el mismo pago: no probada.
- Cambios heredados del merge de EJEC-9: fuera del encargo.

## Desvíos del plan

- El daemon de Docker no estaba corriendo y Docker Hub respondió 429: se arrancó `dockerd` y se usó
  `mirror.gcr.io/library/postgres:16` re-etiquetado como `postgres:16` (misma imagen que pide `BaseDePrueba`).
- Para compilar (jOOQ introspecciona) se levantó una Postgres efímera en `127.0.0.1:5433` con `sql/aplicar.sql`, como
  hace la CI con la suya; se bajó al terminar.
- Las pruebas de reproducción se escribieron en los árboles de prueba de los módulos (no hay otro modo de correrlas
  con Gradle) y se **borraron** antes de la regresión y del commit.

## Riesgos residuales

- Si la rama EJEC-12 llega a TEST sin R12-01, el primer evento envenenado detiene ese tópico para su consumidor.

## Decisiones y ambigüedades

| # | Decisión | Confirmar con |
|---|---|---|
| D-1 | R12-01 como **Bloqueante** y no Alta: con la configuración versionada del despliegue, B-13 empeora la entrega (antes se perdía un evento; ahora se detienen todos los siguientes) | orquestadora / Pablo |
| D-2 | R12-04 como **Alta** aunque se juzgó por código: el campo falta en el tipo (`AvisosDelCiclo.AporteCobrado`), no hay ruta que lo lea | dueño de CU-80 |
