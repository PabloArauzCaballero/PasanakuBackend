# Plan — La bitácora dice qué regla de la base rechazó una escritura

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-t1-entradas-invalidas` (#1193)
- Resultado observable: quien mira la bitácora ve el código de la regla y desde dónde se escribió. Nunca ve valores de la fila.
- Kill-test: `RechazoDeDisparadorWebTest` en rojo.

## Alcance
- IN: el registro del rechazo de un disparador; el rol con que entra a la base la prueba que recorre los contratos.
- OUT: la respuesta al cliente, que no cambia, y las reglas de la base.

## H1 — El rechazo se puede diagnosticar
**CA:** Dada una escritura que un disparador rechaza, cuando queda en la bitácora, entonces dice la regla y no el texto.
**DoD:** los comandos de la tabla. **Estado:** HECHO

### H1.S1 — Plataforma
**CA:** lo de la tabla. **DoD:** lo de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Anotar la regla y desde dónde; como error las que cuidan el libro | nivel y código correctos, sin el texto | `gradlew :plataforma:comun-web:webTest --tests '*RechazoDeDisparador*'` → verde | HECHO |
| H1.S1.M2 | El recorrido entra con el rol del servicio | el usuario empieza con `svc_` | `gradlew integrationTest --tests '*ArranqueYRecorrido*'` por servicio → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Que el código de la regla arrastre un dato | dato personal en la bitácora | patrón fijo al principio del texto; prueba con un correo sintético |
