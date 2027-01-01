# Plan — Sexta tanda hacia dev

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-27-tanda-cinco`
- Resultado observable: `dev` tiene, en una sola unión, lo terminado de contabilidad, roles, tableros y links.
- Kill-test: `git merge-base --is-ancestor <punta aprobada> dev` da distinto de 0 para una rama que el reporte dice adentro.

## Alcance
- IN: `claude/f1-cierre-contabilidad`, `-roles`, `-tableros` y `-links` (todas `-20261227`), con su punta de las 19:00 de Bolivia del 2026-12-27.
- OUT: lo que no llegue a esa hora, con su lista; #1139; `test` y `main`; encender interruptores.
- Base: la quinta tanda, `d2060b89a`.

## H1 — La unión
**CA:** Dada la quinta tanda, cuando se suma cada rama, entonces está su trabajo y lo de las otras sigue igual.
**DoD:** pruebas de los módulos tocados, `verificar_*.py` y CI completa en verde. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Sumar de a una
**CA:** cada rama está adentro, o afuera con su motivo. **DoD:** los comandos de abajo. **Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ensayo con lo que haya subido | Los choques están resueltos y compila | `./gradlew testClasses`, `yarn turbo run typecheck` → 0 | HECHO (con las puntas f50a901690, a27ae66ba5, b94998bc5a y ffe3086b45; typecheck sin Flutter) |
| H1.S1.M2 | Contabilidad `8c149e3ae1` | Adentro | `git merge-base --is-ancestor` → 0 | HECHO |
| H1.S1.M3 | Roles `00103946d1` | Adentro | el mismo → 0 | HECHO |
| H1.S1.M4 | Tableros `7b3fad8565` | Adentro | el mismo → 0 | HECHO |
| H1.S1.M5 | Links `a4d047e7a1` | Adentro | el mismo → 0 | HECHO |
| H1.S1.M6 | Dinero `33525f779c` (sumado después) | Adentro | el mismo → 0 | HECHO |
| H1.S1.M7 | ERP `70cf7ca9e9` (sumado después) | Adentro | el mismo → 0 | HECHO |

### H1.S2 — Comprobar y entregar
**CA:** la unión la revisa otra persona y la CI da verde. **DoD:** los comandos de abajo. **Estado:** HECHO (2027-01-01): M1–M3 hechas y M4 descartada por el dueño; el visto previo que pide el CA no quedó anotado

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Generados y controles | Sin divergencia | `regenerar.sh`, `verificar_*.py` → 0 | HECHO |
| H1.S2.M2 | Pruebas de los módulos tocados | Sin fallas ni salteadas | Gradle y yarn → verde | HECHO (2026-12-30, plata-hecha): backend entero (14773; la única falla de la corrida, `RetiroDeConfirmarReclamoTest` (caía en el corredor sin contenedor), ya está corregida en `dev` `c1e707b194` como `RetiroDeConfirmarReclamoRepositorioTest`, corrida hoy: 1/1), `yarn lint`, `typecheck`, `test:front` 17/17, `test:a11y` 17/17 y `build` 9/9. 4 pruebas de la app salteadas por necesitar un servidor real. `build.gradle.kts:41`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S2.M3 | CI completa | Todo en verde | `workflow_dispatch` de `ci.yml` | HECHO (2026-12-30, plata-hecha): PR #1213 fusionado, `cbc1d724d4` en `dev` (ancestro de `origin/dev`, comprobado con git). CI completa del PR: 27 en verde y 2 salteados. |
| H1.S2.M4 | PR a `dev` y fusión | Con visto sobre el SHA y CI en verde | REST con `sha` exacto | DESCARTADO (2027-01-01): lo decidió el dueño («Descartarla y dejar la nota»). Por qué: la unión se fusionó el 29/12 sin quedar anotado el visto previo que pide el CA, y ya no se puede cumplir. No figura como hecha. Queda la revisión posterior de `ed537ea0e5` (solo lectura, una muestra por riesgo: la aprobaría en lo leído): [evidencia](../2027-01-01-tareas-sueltas/evidencia/revision-pr1213.txt). Esa revisión NO leyó backoffice, app ni web; casi nada de notificaciones, cumplimiento, kyc, auditoría y transparencia; la mayor parte de publicidad; ni OpenAPI, la mayoría de consumidores Kafka y de pruebas, semillas JSON e infraestructura; no corrió nada. |

**Texto anterior de H1.S2.M4 (30/12 y 01/01), se conserva:** A MEDIAS (2026-12-30): anda: PR #1213 fusionado en `dev` (`cbc1d724d4`) con la CI en verde. Falta: el visto de revisión sobre el SHA que pide el CA; no quedó registrado y esta unión no puede darlo · **2027-01-01:** revisión POSTERIOR de `ed537ea0e5`, solo lectura: la aprobaría en lo leído, con un hallazgo bajo en D-1 (`../2027-01-01-tareas-sueltas/evidencia/revision-pr1213.txt`). No reemplaza el visto previo que pide el CA: sigue A MEDIAS.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Dos ramas usan el mismo número de caso de uso o de error | El contrato queda ambiguo | Buscarlo en el ensayo y avisar a la coordinadora antes del corte |
| Los generados chocan entre todas | Una versión vieja queda guardada | Se regeneran sobre la unión, no se eligen a mano |
