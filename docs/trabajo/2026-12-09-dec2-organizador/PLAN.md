# Plan — D25: retiro del organizador profesional

- Fecha: 2026-12-09 · Repos afectados: este (servicios/grupos, servicios/organizador, apps/backoffice, apps/movil, docs, sql) · Predecesor: `2026-11-21-plan-correcciones` fila H2.S1.M6
- Resultado observable: un participante con KYC aprobado crea un grupo y queda como su administrador sin custodia (regla 91.5); sin KYC el contrato rechaza con AP-CU20-05. Nadie necesita ser «organizador habilitado».
- Kill-test: `POST /grupos` de un usuario sin fila habilitada en `organizador` devuelve 4xx AP-CU20-02 (hoy) → debe crear el grupo.

## Alcance
- IN: `CU20CrearGrupo` y su mapeo web sin organizador habilitado; contrato OpenAPI de grupos (versión nueva); CU-20 en `docs/CasosDeUso`; retiro de pantallas de postulación/habilitación (backoffice) y habilitación básica (móvil); decisión sobre el servicio `organizador` (ADR).
- OUT: las demás filas del plan de correcciones (otra sesión); DROP de tablas sin backup restaurado (regla 97.3.6); renombrar la columna `participante.es_organizador` (significa «administrador del grupo»; renombrar es refactor no pedido).
- Ambigüedades registradas:
  1. Límite de grupos simultáneos del creador (AP-CU20-06) salía de la habilitación. Sin habilitación no hay fuente; no se inventa un límite (regla 97.5.4). Supuesto: AP-CU20-06 se retira en la versión nueva. Confirmar con Pablo si hay un tope por creador.
  2. CU-93 (sancionar al organizador) y CU-95/96 (automatización): D25 nombra postulación, habilitación, contrato, evaluación y CU-90. CU-93 queda hasta confirmar.

## H1 — CU-20 sin organizador habilitado
**CA:** Dado un participante con KYC BASICO o superior, cuando crea un grupo, entonces el grupo nace con él como administrador; sin KYC suficiente recibe AP-CU20-05 y no se crea nada.
**DoD:** tests de `servicios/grupos` en verde; prueba negativa sin KYC.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `MapeoDeAltaDeGrupo` y `CU20CrearGrupo` dejan de exigir organizador habilitado y límite | crear grupo sin fila en `organizador` funciona | `./gradlew :servicios:grupos:test --tests '*CU20*'` | HECHO |
| H1.S1.M2 | Test negativo: sin KYC → AP-CU20-05 | rechazo, sin grupo | `GruposControllerWebTest` (ya existía, 3 niveles NINGUNO/DESCONOCIDO/vacío) en la corrida de H1.M3 | HECHO |
| H1.S1.M3 | Suite completa de `grupos` | verde | `./gradlew :servicios:grupos:test` → `evidencia/h1-junit-grupos.txt` (145 tests, 0 fallos) | HECHO |

## H2 — Contrato y casos de uso
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | OpenAPI de grupos con versión nueva (AP-CU20-02/06 retirados) y CU-20 actualizado | `verificar_criterios.py` verde | `python3 scripts/verificar_criterios.py` → «Sin divergencias» | HECHO |
| H2.S1.M2 | Retirar CU-90/91/92 de `docs/CasosDeUso` | no quedan referencias vivas | `grep` | TODO — triage 2026-12-09 (dec3, D25): no se retiran solo los documentos mientras `servicios/organizador` conserve los casos de uso, controladores, tablas y semillas de CU-90/91/92 (dejar la documentación sin código —o el código sin documentación— abre la divergencia que `verificar_criterios.py` y la matriz de pruebas existen para impedir). Orden correcto: H4.S1.M2 (contracción con backup restaurado y la decisión sobre publicidad y CU-93, que D25 no nombra) → retirar los casos de uso del servicio con contrato `organizador` v2 → recién entonces los `CU-90/91/92`. Es trabajo de ejecución grande, no una decisión: queda para su propia sesión con el backup de TEST. |

## H3 — Pantallas
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Backoffice: retirar postulaciones y habilitación | rutas y menú sin ellas | `yarn lint` rc=0 y `yarn test:front` 227 archivos/1687 tests (`evidencia/h3-backoffice-*.txt`) | HECHO |
| H3.S1.M2 | Móvil: retirar habilitación básica | sin pantalla | `flutter analyze` 0 issues y `flutter test` 1420 tests (`evidencia/h3-movil-*.txt`) | HECHO |

## H4 — Servicio `organizador` y modelo
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | ADR: qué sobrevive del servicio `organizador` | ADR escrito | `docs/Arquitectura/ADR-072 Retiro del organizador profesional.md` (estado: propuesta) | HECHO |
| H4.S1.M2 | Contraer tablas con `CONTRAER_*` y regenerar | generadores sin diff | scripts | TODO (exige backup restaurado y decisión sobre publicidad y CU-93; no se hizo) |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| DROP sin backup | pérdida de datos | no se ejecuta en esta sesión; queda apagado |
