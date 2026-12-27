# Plan — Límites de las invitaciones por número (307) y esquemas de eventos (#1147)

- Fecha: 2026-12-26 · Repos afectados: pasanakubackend (grupos, app móvil, guiones, contratos) · Predecesor: `2026-12-26-e12ze-invitar-por-numero` y `2026-12-25-t1-esquemas-de-eventos`
- Resultado observable: cada invitación por número cuenta para el tope de quien invita, contesta lo mismo para cualquier número, y la app explica el tope sin borrar lo escrito. La CI exige que cada esquema de evento diga lo que se publica.
- Kill-test: invitar a un número que ya integra el grupo y a uno que no, y comparar las dos respuestas; `python3 scripts/registrar_esquemas.py extraer --verificar`.

## Lo que ya existe y se reusa
| Tope | Valor | Dónde |
|---|---|---|
| Invitaciones por persona en 24 horas | 20 | `politica_token.max_emisiones_por_dia` de `INVITACION_GRUPO`; lo cuenta `EmitirTokenDeInvitacion` en la base, con bloqueo por persona |
| Consultas de supresión por persona y minuto | 30 | `aportaya.supresion.consultas-por-minuto`, notificaciones |
| Una invitación viva por número y grupo | 1 | índice `uq_invitacion_activa` |

No hace falta un valor nuevo.

## Alcance
- IN: el orden y la respuesta de `invitarAlGrupo`; el texto y la salida de la app ante `AP-CU69-08`; CU-69 y el contrato; traer lo propio de #1147 (`d520cff08`) y que el control entienda los avisos posteriores.
- OUT: cambiar el valor del tope; el esquema de la base; la supresión que decide Cumplimiento (310); el tope por destinatario de los envíos (`R-NOT-02`), que es de notificaciones; validar eventos al publicar.
- Ambigüedades registradas: un número que pidió no recibir mensajes ahora también recibe enlace, que comparte quien invita, y AportaYa no le manda nada (supuesto; confirman F1 y Cumplimiento con la 310). A quien administra ya no se le dice «esa persona ya está en el grupo» (supuesto; confirma F1).

## H1 — Invitar por número tiene límite y no cuenta nada de la otra persona
**CA:** Dada una persona que administra un grupo, cuando invita a cualquier número, entonces cuenta para su tope y la respuesta es la misma.
**DoD:** suites de grupos y pruebas dirigidas de identidad y de la app en verde, y rojas sin el cambio.
**Estado:** HECHO

### H1.S1 — Servidor
**CA:** ningún número queda fuera del tope ni recibe otra respuesta.
**DoD:** `./gradlew :servicios:grupos:build :servicios:grupos:integrationTest`
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Todo número pasa por la emisión con tope y recibe enlace | suprimido, integrante y desconocido dan el mismo cuerpo | `./gradlew :servicios:grupos:test --tests '*Invitaciones*'` → verde | HECHO |
| H1.S1.M2 | La invitación a un número suprimido existe y no pide envío | invitación en la base, sin evento de envío | `./gradlew :servicios:grupos:integrationTest --tests '*CU69*'` → verde | HECHO |
| H1.S1.M3 | El tope aguanta pedidos a la vez | con N+k pedidos simultáneos se emiten N | `./gradlew :servicios:identidad:integrationTest --tests '*CU69EmisionYAuditoriaTest'` → verde | HECHO |

### H1.S2 — App
**CA:** Dado el tope alcanzado, cuando la persona invita, entonces lee qué pasó y qué hacer, y su formulario sigue igual.
**DoD:** pruebas de la app y prueba visual.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `AP-CU69-08` explica el límite, ofrece el enlace del grupo y no «Volver a intentar» | número y nombre siguen escritos | `flutter test test/pasanaku` → verde | HECHO |
| H1.S2.M2 | Se ve bien en teléfono chico, normal y tableta, claro y oscuro | capturas miradas | `yarn workspace @aportaya/movil test:capturas` | HECHO |

## H2 — Los esquemas de eventos dicen lo que se publica (#1147)
**CA:** Dado un evento, cuando el código cambia lo que publica, entonces la CI da rojo hasta que el esquema lo diga.
**DoD:** `extraer --verificar` con 0 con deriva y las fallas puestas a propósito, vistas.
**Estado:** HECHO

### H2.S1 — Sobre la base actual
**CA:** ningún evento que se emite pierde su esquema y el control no se afloja.
**DoD:** los comandos de la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Traer `d520cff08` y resolver los choques | solo lo propio de #1147 | `git diff --stat` revisado | HECHO |
| H2.S1.M2 | El control entiende los avisos posteriores | 0 esquemas perdidos y 0 con deriva | `python3 scripts/registrar_esquemas.py extraer --verificar` | HECHO |
| H2.S1.M3 | Sigue viendo las fallas | cada falla puesta da rojo | `python3 scripts/test_controles_en_rojo.py esquemas` | HECHO |

## H3 — Entrega
**CA:** Dada la rama, cuando la revisa otra persona, entonces encuentra generados, guardias y reporte al día.
**DoD:** los comandos de la tabla.
**Estado:** HECHO

### H3.S1 — Guardias
**CA:** ninguna guardia en rojo.
**DoD:** los comandos de la tabla.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Generados y guardias al día | sin diferencias | `scripts/regenerar.sh`, `verificar_boveda.py`, `verificar_criterios.py`, `verificar_frontend.py movil` | HECHO |
| H3.S1.M2 | Formato y barrido | sin fallas | `./gradlew spotlessCheck testBarrido` | HECHO |

## H4 — Lo que pidió la revisión
**CA:** Dado lo aprobado en `2f253b56c`, cuando se suman los tres pedidos de la revisión, entonces cada uno tiene su prueba y va en un commit aparte.
**DoD:** suites de grupos, pruebas del control y guardias en verde.
**Estado:** HECHO

### H4.S1 — Pedidos de la revisión
**CA:** quien ya integra el grupo lo lee siempre; el control dice lo que no confirma.
**DoD:** las pruebas de abajo, que fallan sin el cambio.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Quien ya integra el grupo lee `AP-CU69-03` con el grupo lleno o con admisión humana, sin gastar el enlace | sí / no | `:servicios:grupos:integrationTest --tests '*CU69YaIntegra*'` y `webTest` → verde | HECHO |
| H4.S1.M2 | Un tipo que el código deja de decir es falla, con tope que solo baja | sí / no | `test_controles_en_rojo.py esquemas` → 0 sin ver | HECHO |
| H4.S1.M3 | Los esquemas a mano sin comparar están listados y el ADR lo dice | sí / no | `registrar_esquemas.py extraer --verificar` → 6 (tope 6) | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La app publicada no cambia su texto hasta actualizarse | muestra el texto viejo del límite | el código `AP-CU69-08` no cambia: sigue siendo correcto |
| Otra rama cambia un evento | rojo al unir | `regenerar.sh` lo pone al día y el mensaje dice cuál |
