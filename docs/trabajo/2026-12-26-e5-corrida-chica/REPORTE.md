# Reporte — Corrida chica para TEST, paso 1

> **AVANCE: 9 / 11 — 81,8 %.** Falta el E2E completo del backoffice; una microtarea se descartó.

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h32`, sobre `61372503e`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Piezas unidas: 285 `453031e1c`, 296 `0b393c73a`, 262 `9ac9f3ba0`, 300 `c3f3ca864`, 299 `c5b65fb87`, 281 `2a329924c`, guion del operador `7d475afbf`, guía `83e57687c` y `b1ebbb58d`, AP-CU11-25 `b575dc935`, contrato «3» `6381968a3`, 303 `c1d62f3a0`, tablas con otra letra `7b8463974` | `git merge` por pieza | un choque, solo de documentos |
| H1.S1.M2 | Ningún generado desfasado | `scripts/regenerar.sh` | PASS |
| H1.S1.M3 | Controles de scripts | verificadores de `scripts/` | PASS |
| H1.S1.M4 | `chat-socios` | `yarn typecheck`, `lint`, `ng test` | PASS, 107 |
| H1.S1.M5 | Servidor: `check` de los 17 servicios; integración de `conversaciones`, `notificaciones`, `publicidad` y `tarifas` | `./gradlew …` | PASS en pruebas; ver «No cubierto» por la cobertura |
| H1.S1.M6 | Portal 180, backoffice 2509, `ui` 284; tipos, lint y build | `ng test`, `ng build` | PASS |
| H1.S1.M7 | App | `flutter analyze`, `flutter test` | PASS, 3060 |
| H1.S1.M8 | Los dos cambios de E4, con sus vistos | ídem | PASS |
| H1.S1.M10 | El ticket vencido avisa a quien lo tiene. El que nadie tomó no avisa y se ve vencido en la bandeja | `RutasPorRolContratoTest`, `CU161PlazosTest` | PASS |

**Resuelto a mano:** el PLAN y el REPORTE de `2026-12-25-e5-adjuntos-del-chat`. En código no hubo choques.

**Corregido sobre la unión:**
- Un hilo virtual en la comprobación de la operación adjunta (ADR-076): ahora es un hilo común.
- El aviso de ticket vencido nombraba dos roles (ADR-095): sale el aviso por rol.
- El doble del portal contestaba la ruta vieja del adjunto: la prueba ahora exige ver la foto. Con el doble viejo falla.
- La prueba de accesibilidad del tablero medía a veces antes de que la pantalla tuviera sus atributos: falló 3 de 10 corridas; con la espera, 25 de 25.

## A medias
### H1.S1.M11 — E2E completo del backoffice
- Qué anda: en DejaVu Sans, la parte 1 (6 pruebas) antes de sumar las tablas de E14; después de sumarlas, 52 visuales de altas, gasto y cobro, ERP, estados y guía.
- Qué no anda: nada en rojo conocido.
- Qué falta exactamente: las tres partes enteras sobre la unión final. Las corre E14.
- Dónde quedó: todo subido.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M9 | DESCARTADO | Pasa al paso 2 por decisión de F1 |

La 302 entra solo con el visto de R5. La 306 (avisar al equipo por el permiso `TICKET_ATENDER`) es del paso 2.

**Cómo sumar el extracto:** `89e12bcba` ya estuvo unido y se sacó con un revert. Hay que revertir primero ese revert y después unir la versión corregida.

## Evidencia
```text
flutter test: +3060 ~2: All tests passed!
backoffice: Tests 2509 passed · ui: 284 passed · portal: 180 passed · chat-socios: 107 passed
E2E portal: portal 9 passed · accesibilidad 9 passed
E2E backoffice: parte 1, 6 passed · visuales, 52 passed · axe del tablero ×25, 25 passed
testBarrido y contractTest de comun-pruebas, spotlessCheck: BUILD SUCCESSFUL
tarifas, conversaciones y notificaciones, integración: BUILD SUCCESSFUL in 5m 59s
TurnosDeCalculoTest solo, tres veces: 1,88 s · 1,62 s · 1,90 s, de un límite de 5 s
```
- Artifact de capturas: ninguno propio; las visuales las adjunta la CI.

## No cubierto
- La integración de los servicios que la unión no toca. La semilla y el SQL sí cambiaron: lo confirma la CI.
- Los pisos de cobertura: el `check` local da rojo en varios módulos porque corre sin las pruebas de integración, que la CI sí suma. No se midieron con todas juntas.
- El recorrido con los servicios juntos: lo hace el equipo de TEST.

## Desvíos del plan
- La rama se llama `-h32`: el permiso de esta sesión es para ramas con su prefijo.
- Los dos cambios de E4 se unieron antes de sus vistos; los vistos llegaron después, sin pedidos.
- El extracto se unió y se sacó, porque su revisión pidió un arreglo.

## Riesgos residuales
- `TurnosDeCalculoTest` falló una vez con la máquina cargada; sola pasa con margen.
- Hasta la 306, un ticket vencido que nadie tomó no avisa a nadie: hay que mirar la bandeja.

## Decisiones y ambigüedades
- Sacar el aviso por rol en vez de agrandar la lista de excepciones: decidido por la orquestadora.
