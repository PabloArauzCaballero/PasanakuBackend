# Plan — dec3: cierre de filas de campaña y recarga simulada

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: `2026-10-03-campania-cu-principales`, `2026-10-24-recarga-simulada-hexagonal`
- Rama: `claude/dec3-campania-recarga-20261209` (desde `origin/dev`)
- Resultado observable: cada una de las 8 filas queda HECHO (DoD corrido con salida en `evidencia/`), DESCARTADO (cita de D) o BLOQUEADO con simulación de tres niveles (regla 65).
- Kill-test: una fila en HECHO sin archivo en `evidencia/`.

## Alcance
- IN: las 8 filas de la tarea; verificación contra stack local (JAR + Postgres/Kafka/MinIO en Docker, como `2026-12-09-dec2-correcciones-resto`); correcciones mínimas si una verificación revela un defecto.
- OUT: cambios de decisión de negocio; TEST; filas que exigen a Pablo en persona.
- Ambigüedades: H4.S3.M3 EXCEDE_SALDO_MAXIMO (parámetro «saldo máximo» inexistente, regla 97.5.4) → se revisa si D30/D32 lo definieron.

## H1 — Campaña (planes 2026-10-03)
**CA:** Dado el stack local, cuando se corren los DoD de cada fila, entonces cada fila queda cerrada con evidencia.
**DoD:** salidas en `evidencia/`, `plan_status.py` sobre ambos planes.
**Estado:** A MEDIAS (ver filas)

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | H5.S4.M5 (B16/B22, D12/D25 aplicables) | CU63/CU64 integración en verde | `./gradlew :servicios:grupos:integrationTest --tests '*CU63*' --tests '*CU64*'` | HECHO |
| H1.M2 | H5.S5.M1 (B18 permiso+endpoint existen; B19 etiqueta) | B18 test PASS; B19 captura | test grupos + captura backoffice | HECHO |
| H1.M3 | H6.S8.M1 recorrido de campaña | campania_todo.py contra stack local | salida en `evidencia/` | A MEDIAS |
| H1.M4 | H7.S1.M3 login de cuenta aprobada | sesión abierta | curl login | HECHO |
| H1.M5 | H7.S2.M1 cola «Por decidir» con datos reales | captura con expediente | captura | HECHO |

## H2 — Recarga simulada (dinero, regla 91)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.M1 | H4.S3.M3 nueve escenarios | 9/9 o decisión registrada | `integrationTest --tests '*CU10SimulacionEscenariosTest'` | A MEDIAS |
| H2.M2 | H4.S4.M1 newman | 0 fallos | `yarn newman run …` | HECHO |
| H2.M3 | H7.S2.M4 recorrido con capturas en stack local | saldo 0→25 una sola vez, asientos cuadrados, idempotencia, reversa | `evidencia/h7-local.md` | A MEDIAS |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin red a registros de imágenes/dependencias | no corre Testcontainers/stack | mirror.gcr.io; BLOQUEADO con regla 65 |
