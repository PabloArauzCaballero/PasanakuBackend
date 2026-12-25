# Plan — Interruptor de reemplazo y disolución, apagado por defecto (condición 185)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: rama de E7 (`3b5790b75`), de donde se toman el nombre de la variable y los códigos AP-CU66-09 y AP-CU67-07
- Resultado observable: en TEST, quien administra un grupo recibe «Todavía no está disponible» al pedir, votar o ejecutar una disolución o un reemplazo por mora, y nada cambia; lo que ya estaba iniciado se lee y se cancela.
- Kill-test: sin la variable, `POST /garantia/grupos/{id}/disolucion` escribe una fila.

## Alcance
- IN: `garantia` (proponer, aprobar y ejecutar reemplazo; iniciar y cerrar disolución; acuerdo que llega por Kafka; leer y cancelar lo iniciado), `grupos` (proponer y votar un acuerdo de disolución; cancelar la votación abierta), variable en los dos compose.
- OUT: que el reemplazo cambie al titular y que la disolución pague (64-B) · salida antes de empezar y cancelación de un grupo sin arrancar · las pantallas de E7.
- Ambigüedades registradas: «Traspasar mi cupo» (CU-64) comparte la votación con el reemplazo. Supuesto: queda encendido, porque la 64-A habla de CU-66 y CU-67. A confirmar con la orquestadora (preguntado 2026-12-25).

## H1 — Nadie dispara una disolución ni un reemplazo que todavía no hacen lo que dicen
**CA:** Dado el interruptor apagado, cuando alguien o un proceso pide, vota o ejecuta, entonces recibe un rechazo claro y ninguna fila ni evento cambia.
**DoD:** suites de `garantia` y `grupos`, barrido y controles en 0.
**Estado:** TODO

### H1.S1 — garantia
**CA:** las cinco operaciones y el acuerdo por Kafka se rechazan sin leer ni escribir. **DoD:** `:servicios:garantia:test integrationTest`. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Interruptor, apagado si falta, está vacío o mal escrito | Solo `true` enciende | `InterruptorDeReemplazoYDisolucionTest` → verde | TODO |
| H1.S1.M2 | Rechazo en las cinco operaciones | 422 y cero filas y eventos | `CU66Y67ApagadosTest` → verde | TODO |
| H1.S1.M3 | El acuerdo aprobado que llega por Kafka no se pierde ni dispara | Error, sin pedir cifras, sin filas | misma prueba → verde | TODO |
| H1.S1.M4 | Leer lo iniciado y cancelarlo, también apagado | Reemplazo queda FALLIDO y disolución CANCELADA; el segundo intento no emite otra vez | `CU66Y67ApagadosTest` y `LoIniciadoWebTest` → verde | TODO |

### H1.S2 — grupos
**CA:** disolución no se propone ni se vota; la votación abierta se cancela; el traspaso sigue igual. **DoD:** `:servicios:grupos:test integrationTest`. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Rechazo al proponer y votar una disolución | 422 AP-CU63-07 y cero filas | `CU63DisolucionApagadaTest` → verde | TODO |
| H1.S2.M2 | Cancelar la votación abierta | CANCELADO, un solo evento, solo quien la propuso o administra | misma prueba y la web → verde | TODO |

### H1.S3 — Lo demás
**CA:** la variable llega a los servicios, el esquema acepta los estados nuevos y nada lo ofrece. **DoD:** abajo. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Variable en los dos compose | `false` por defecto | `python3 scripts/generar_compose.py` sin diferencia | TODO |
| H1.S3.M2 | Estados `CANCELADA` y `CANCELADO` en el modelo | Se aplica dos veces sobre base nueva y con datos | `scripts/ci/esquema_sobre_base_existente.sh` → 0 | TODO |
| H1.S3.M3 | App y backoffice no lo ofrecen | Ninguna pantalla llama a esas operaciones | búsqueda pegada en evidencia | TODO |
| H1.S3.M4 | Controles y barrido | Todos en 0 | salida pegada | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E7 ya tiene la misma clase | Conflicto al unir | Mismo nombre, variable y códigos; se le avisa |
| Un acuerdo aprobado antes queda en la cola muerta | Una alarma | Es lo buscado: descartarlo perdería lo votado |
