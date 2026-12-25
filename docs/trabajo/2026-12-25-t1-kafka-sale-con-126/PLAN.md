# Plan — El Kafka de las pruebas sale con código 126 (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: rojo de #1007 · Rama: `claude/t1-permisos-reales-20261225`
- Resultado observable: el broker de las pruebas arranca siempre; un CI no queda rojo por el instante en que se copió un guion.
- Kill-test: arrancarlo mirando el guion sin pausa. Si sale con 126, el defecto sigue vivo.

## Alcance
- IN: `plataforma/comun-pruebas` (`KafkaDePrueba`, `BaseDePrueba`) y la única prueba que arma su propio broker.
- OUT: cambiar la versión de Testcontainers o de Kafka, subir tiempos, reintentar.
- Ambigüedades registradas: ninguna de negocio.

## H1 — El broker no arranca a medias
**CA:** Dado un contenedor que mira en cualquier instante, cuando se copia el guion, entonces nunca lo ejecuta sin terminar.
**DoD:** reproducción en rojo antes y en verde después, y suites con broker en verde. **Estado:** HECHO

### H1.S1 — Causa y corrección
**CA:** la causa explica los cinco rojos. **DoD:** evidencia pegada. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir el 126 con su salida | Mismo código y mensaje del contenedor | arranques repetidos con la biblioteca → `Text file busy` | HECHO |
| H1.S1.M2 | Esperar una marca que se copia después del guion | Mismo ensayo sin fallos | el mismo ensayo con `KafkaDePrueba` → 0 fallos | HECHO |
| H1.S1.M3 | No heredar un broker que no arrancó | Un arranque fallido no queda guardado | `ArranqueDelBrokerTest` y suites con broker → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Que la biblioteca cambie el nombre del guion | El broker no arranca | Falla siempre y a la primera, no de a ratos |
