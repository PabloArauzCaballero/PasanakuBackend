# Reporte — Corrida chica para TEST, paso 1

> **AVANCE: 4 / 9 — 44,4 %.** Hay un control en rojo ya corregido en el código y **sin volver a correr**.

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h32`, sobre `61372503e`
- Peldaño de evidencia alcanzado: `WRITTEN` para la punta entera; `TESTED` solo en `chat-socios`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Ocho piezas unidas: 285 `453031e1c`, 296 `0b393c73a`, 262 `9ac9f3ba0`, 300 `c3f3ca864`, 299 `c5b65fb87`, 281 `2a329924c`, guion del operador `7d475afbf`, guía que no se baja `83e57687c` | `git merge` por pieza | un choque, solo de documentos |
| H1.S1.M2 | Ningún generado quedó desfasado | `scripts/regenerar.sh`, dos veces | PASS |
| H1.S1.M3 | Controles de scripts, antes de sacar el extracto y del cambio del hilo | 18 verificadores y los generadores | PASS |
| H1.S1.M4 | `chat-socios`: tipos, lint y pruebas | `yarn typecheck`, `lint`, `ng test` | PASS, 107 |

**Resuelto a mano:** el PLAN y el REPORTE de `2026-12-25-e5-adjuntos-del-chat`: quedan los textos de H3 y de H4. En código no hubo choques.

## A medias
### H1.S1.M5 — Java
- Qué anda: compila lo recorrido; las clases de jOOQ se generaron contra una base nueva, que se aplicó sin errores.
- Qué no anda: `SinHilosVirtualesBarridoTest` dio rojo por un hilo virtual de `OperacionesDeLaPersonaPorHttp` (262, parte 2). Se cambió por un hilo común; falta repetir la prueba.
- También fallan los pisos de cobertura de `comun-datos` (0,07 de 0,38) y `comun-pruebas` (0,61 de 0,64). La CI los mide con los cinco corredores juntos y acá corrió solo una parte; esa explicación no está comprobada. Ninguno de los dos módulos cambió en esta unión.
- Qué falta exactamente: `./gradlew :plataforma:comun-pruebas:testBarrido :servicios:conversaciones:check`, terminar `check` en los 17 servicios y la integración de `conversaciones`, `notificaciones` y `publicidad`.
- Dónde quedó: todo subido; el cambio del hilo está sin compilar.
### H1.S1.M6 — Portal y backoffice
- Qué anda: tipos, lint y build del portal.
- Qué no anda: nada en rojo conocido.
- Qué falta exactamente: pruebas del portal; tipos, lint, build y pruebas del backoffice. `tareas-por-rol` ya fallaba en la base anterior.
- Dónde quedó: subido.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M7 | TODO | Generar los tokens de Dart (`yarn workspace @aportaya/tokens build`) y copiar o enlazar lo que pide `aportaya_diseno`; `flutter analyze` sin eso no dice nada útil |
| H1.S1.M8 | TODO | E4 pasa el texto de AP-CU11-25 y la versión de contrato «3», app y Kong juntas |
| H1.S1.M9 | TODO | E4 corrige el extracto y R2 da el visto |

La 302 (E12) entra solo si llega con vistos.

**Cómo sumar el extracto:** `89e12bcba` ya estuvo unido y se sacó con un revert. Hay que revertir primero ese revert y después unir la versión corregida; si no, git omite la parte ya unida.

## Evidencia
```text
chat-socios typecheck 0 · lint 0 · build 0 · test 0 — Tests 107 passed (107)
portal-socios typecheck 0 · lint 0 · build 0
regenerar.sh: exit 0 y el mismo árbol las dos veces
aplicar.sql sobre base nueva: aplicar=0
SinHilosVirtualesBarridoTest: 11 tests completed, 1 failed (antes del arreglo)
```
- Artifact de capturas: ninguno: la unión no suma pantallas propias.

## No cubierto
- El recorrido con los servicios juntos: lo hace el equipo de TEST.
- Los E2E del backoffice y del portal.

## Desvíos del plan
- La rama se llama `-h32` y no `claude/e5-corrida-chica-20261226`: el permiso de esta sesión es para ramas con su prefijo.
- El extracto se unió y se sacó, porque su revisión pidió un arreglo.

## Riesgos residuales
- Hasta completar H1.S1.M5 a M7, la punta no está lista para la CI.

## Decisiones y ambigüedades
ninguna
