# Plan — dec5: cierres de las filas abiertas de backoffice y tanda2

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend (solo docs) · Predecesor: `2026-12-09-dec3-cierres-2`
- Resultado observable: cada fila abierta de los nueve planes de origen tiene un estado real, con evidencia o con el motivo exacto por el que no se cierra.
- Kill-test: una fila marcada con más de lo que la evidencia respalda.

## Alcance
- IN: re-triage de las filas abiertas, ejecución de los specs de bitácora y catálogos operativos, actualización de las filas.
- OUT: contratos y esquema de cumplimiento (diligencia PEP, controles regulatorios), recorridos en TEST, firmas de Pablo.
- Ambigüedades registradas: (1) ¿la no objeción regulatoria la registra quién y dónde? → Pablo/cumplimiento. (2) Tabla Atlas→Pasanaku de los 8 roles → Pablo/Seguridad (ya en 10-17 H5.S1.M1).

## H1 — Re-triage con evidencia de las filas abiertas
**CA:** Dado el backlog abierto, cuando se revisa contra `pablo/tren-20261209`, entonces cada fila tiene estado y causa verificables.
**DoD:** specs ejecutados con salida pegada; `plan_status.py` sin errores.
**Estado:** A MEDIAS

### H1.S1 — Bitácora y catálogos operativos (como-atlas H5.S1, H5.S2)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ejecutar los specs de las dos pantallas | 9 archivos de spec en verde | `yarn ng test --include=...` → 27/27 (`evidencia/H1-S1-M1-specs-bitacora-catalogos.txt`) | HECHO |

### H1.S2 — Filas de cumplimiento (impl4-tanda2 H2.S1.M4, M5)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Re-triage de diligencia PEP con cuatro ojos y controles regulatorios | causa de no cierre escrita en las dos filas | lectura de `CU02ElevarDiligencia` y `cumplimiento.yaml` (lectura, no ejecución) | HECHO — triage escrito; el cambio exige contrato versionado y decisión de negocio (regla 65: no es bloqueo de ejecución en M4, sí `DECISION_REQUIRED` en M5) · **2026-12-10 (dec7):** sin cambio de código: la diligencia PEP con cuatro ojos cambia el contrato de `cumplimiento` (se retira `aprobadaPor` del cuerpo: versión nueva y convivencia, regla 96.4) y agrega un estado y un CHECK por modelo; no se alcanzó. Decisión recomendada a confirmar con Pablo: el segundo revisor sale del token y se rechaza si es el mismo actor que el primero. · **dec8 lote6 (2026-12-10):** las dos filas origen (impl4-tanda2 H2.S1.M4 y M5) figuran HECHO desde dec6 con su evidencia (`H1S1M2-pep-cuatro-ojos.txt`, `H1S1M3-controles-regulatorios.txt`). Re-ejecutado contra Postgres 16 real: `./gradlew :servicios:cumplimiento:test --tests *CU02SegundaRevisionTest --tests *CU02Test` → BUILD SUCCESSFUL (`docs/trabajo/2026-12-10-dec8-lote6/evidencia/H1S2M1-cumplimiento-test.txt`). Supuesto a confirmar con Pablo: el segundo revisor sale del token y se rechaza si es el mismo actor. |
