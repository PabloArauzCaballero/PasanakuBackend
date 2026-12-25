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
| H2.S1.M2 | Retirar CU-90/91/92 de `docs/CasosDeUso` | no quedan referencias vivas | `grep` 2026-12-10 (dec6-corr-h12): CU-90/91/92 se intentaron mover a `retirados/` y se revirtió: rompe `verificar_boveda.py` (CI) mientras existan las tablas y R-ORG; `organizador` 2.0.0 ya no los expone (dec5-correcciones-pares), `verificar_criterios.py` «Sin divergencias». Quedan referencias en narrativa (`docs/entidades/07_organizador_automatizacion.md`, `Flujo funcional`, planes históricos) y la marca `CU-90` del cliente `kyc`; CU-93 se conserva (supuesto S1 del plan dec6). Pasa a A MEDIAS por esas referencias. | HECHO · dec10-lote4: CU-90/91/92 movidos a `docs/CasosDeUso/retirados/` (con aviso de retiro y sin wikilinks rotos), `verificar_boveda.py` verde (salida literal en la evidencia) y `verificar_criterios.py` «Sin divergencias» (`../2026-12-10-dec10-lote4/evidencia/verificar_boveda.txt`, `../2026-12-10-dec10-lote4/evidencia/verificar_criterios.txt`); lo que lo impedía (tablas y R-ORG vivas en la bóveda) se resolvió quitando las notas de las 6 tablas (ya fuera del `.puml`) y marcando RETIRADA a R-ORG-01/02/03/08, con una prueba real de R-ORG-04 (`CU93RechazosTest` 7/7); la narrativa de `docs/entidades/07` y los flujos de pantallas llevan su aviso de retiro. Contracción de las tablas: `CONTRAER_H5S1M3` (TEST: pg_dump + `psql -f sql/aplicar.sql` ×2, la aplica el orquestador, 97.3.6) · (historial) parcial · dec9-lote4 2026-12-10: sin cambios, el bloqueo es una accion destructiva. Qué anda: `organizador` 2.0.0 ya no expone CU-90/91/92 y `verificar_criterios.py` da «Sin divergencias» (re-corrido hoy). Qué no anda: CU-90/91/92 siguen en `docs/CasosDeUso`; moverlos a `retirados/` rompe `verificar_boveda.py` mientras existan las tablas `solicitud_organizador`, `decision_habilitacion`, `requisito_habilitacion`, `capacitacion_organizador` y las R-ORG. Qué falta exactamente: DROP de esas tablas y retiro de las R-ORG (D25 no lo autoriza; solo D27 autoriza DROP de las de subastas), con respaldo restaurado (97.3.6), y recien despues mover los tres casos y limpiar las referencias de narrativa. Dónde quedó: sin cambios en `docs/CasosDeUso`. TEST/decision: Pablo autoriza el DROP en TEST/produccion · (historial) parcial · dec8-lote7 2026-12-10: reintentado el movimiento a `retirados/`: `verificar_boveda.py` da 5 FALLAS (4 entidades sin caso de uso, 5 R-ORG sin caso, índice de casos y cifras citadas) mientras existan las tablas `solicitud_organizador`, `decision_habilitacion`, `requisito_habilitacion`, `capacitacion_organizador` y las R-ORG. Retirarlas exige DROP de tablas de `organizador`, que D25 NO autoriza (solo D27 autoriza DROP de las de subastas): acción destructiva, queda para Pablo. Revertido, sin cambios en `docs/CasosDeUso`. Sigue parcial |

## H3 — Pantallas
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Backoffice: retirar postulaciones y habilitación | rutas y menú sin ellas | `yarn lint` rc=0 y `yarn test:front` 227 archivos/1687 tests (`evidencia/h3-backoffice-*.txt`) | HECHO |
| H3.S1.M2 | Móvil: retirar habilitación básica | sin pantalla | `flutter analyze` 0 issues y `flutter test` 1420 tests (`evidencia/h3-movil-*.txt`) | HECHO |

## H4 — Servicio `organizador` y modelo
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | ADR: qué sobrevive del servicio `organizador` | ADR escrito | `docs/Arquitectura/ADR-072 Retiro del organizador profesional.md` (estado: propuesta) | HECHO |
| H4.S1.M2 | Contraer tablas con `CONTRAER_*` y regenerar | generadores sin diff | scripts 2026-12-10 (dec6-corr-h12): decisión sobre CU-93 tomada (se conserva) y `publicidad` decidida (S2, sin implementar); sigue TODO porque `CONTRAER_*` aplicado es una acción destructiva que exige respaldo restaurado (97.3.6) y la firma de Pablo. | HECHO · 2026-12-10: contracción aplicada en TEST; generadores sin diff en la puerta del tren 7. `docs/trabajo/2026-12-10-dec6-corr-h12/evidencia/H5S1M3-contraccion-en-test.txt` |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| DROP sin backup | pérdida de datos | no se ejecuta en esta sesión; queda apagado |
