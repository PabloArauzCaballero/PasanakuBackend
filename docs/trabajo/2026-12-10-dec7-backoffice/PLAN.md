# Plan — dec7: filas abiertas de backoffice (rastro de lectura D9, cumplimiento, triage)

- Fecha: 2026-12-10 · Repos: PasanakuBackend · Rama: `claude/dec7-backoffice-20261210` (desde `origin/pablo/tren2-20261210` + merge de `claude/dec6-backoffice-20261210`)
- Resultado observable: las lecturas de datos de personas del inventario D9 (30 filas) escriben su rastro en `comun.registro_acceso_datos`, en la misma transacción y sin importes; las demás filas abiertas de los 8 planes de origen quedan HECHO o con su causa dentro de lo permitido (Pablo en persona/TEST, parámetros sin fuente, destructivo).
- Kill-test: un test con PostgreSQL real que lee con un operador privilegiado y cuenta 0 filas nuevas en `registro_acceso_datos` → la fila sigue abierta.

## Alcance
- IN: filas A MEDIAS/TODO de 10-16-backoffice-carril-a (H7.S5.M2), 10-24-backoffice-correccion-y-atlas, 2026-12-09-dec4-backoffice, 2026-12-10-dec5-backoffice-cierres, dec3-cierres, dec3-cierres-2 (10-16-tableros-por-rol y 10-17-acceso: sin filas abiertas propias; H6.S3.M4 se sigue por dec4 H1.S4.M3).
- OUT: corridas contra TEST con credencial del operador (solo Pablo), iPhone, parámetros regulatorios sin fuente (97.5.4), acciones destructivas.
- **Decisión tomada (a confirmar con Pablo, opción recomendada):** cada servicio escribe su rastro con su propio rol (patrón ya vigente en 5 servicios; todos tienen `INSERT` sobre la tabla y la política `pol_registro_acceso_datos_reservado` exige operador privilegiado). En listados de varias personas se escribe **una fila por persona listada**, con `usuario_afectado_id` = esa persona, y sin importes en `datos_accedidos`.

## H1 — Rastro de lectura D9 (carril-a H7.S5.M2)
**CA:** Dado un operador privilegiado, cuando consulta cualquiera de las 30 lecturas del inventario, entonces queda una fila por persona afectada con consultor, afectado, tipo de dato, operación y justificación; y si no hay origen de la petición, la lectura falla cerrada.
**DoD:** test con PostgreSQL real por servicio tocado (correcto / límite / inválido) · `test`, `webTest`, `integrationTest` dirigidos del servicio · `testBarrido`.
### H1.S1 — identidad y nucleo-financiero (helpers existentes)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Inventario: leer helper y patrón vigente y fijar cómo se atribuye cada fila | tabla fila→(helper, tipo_dato, afectado) en `evidencia/h1-diseno.md` | existe el archivo | HECHO (`evidencia/h1-diseno.md`) |
| H1.S1.M2 | identidad filas 1, 2, 10, 11, 12, 13 | 1 fila de rastro por lectura | `integrationTest` dirigido | A MEDIAS — **Qué anda:** fila 12 (informe de accesos), `CU08BajaYVencimientoTest` 7/7. **Qué no anda:** 1, 2 (sesión de participante: RLS), 10, 11, 13 sin rastro. **Falta:** patrón idéntico a la 12 en 10, 11, 13; política `INSERT` de sistema para 1 y 2. **Dónde quedó:** rama dec7, compila y verde |
| H1.S1.M3 | nucleo-financiero filas 5–9 | idem | `integrationTest` dirigido | A MEDIAS — **Qué anda:** 5, 6 y 9 (`CU11BandejaTest` 8/8, `CU10BandejaDeRecargasTest` 5/5, `CU17ListadoTest` 5/5). **Qué no anda:** 7 y 8 (afectado = socio comercial, no persona). **Falta:** decidir a qué usuario del socio se atribuye. **Dónde quedó:** rama dec7, compila y verde |
### H1.S2 — servicios sin helper
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | garantia 14–16 | idem | `integrationTest` dirigido | A MEDIAS — **Qué anda:** 14 y 15 (`CU25LecturaDeExpedienteTest` 8/8). **Qué no anda:** 16 (`consultarRestriccion` lo llama `grupos` con sesión de participante/organizador: RLS). **Falta:** política `INSERT` de sistema. **Dónde quedó:** rama dec7, verde |
| H1.S2.M2 | grupos 17, 18, 29 · organizador 23 | idem | `integrationTest` dirigido | A MEDIAS — sin cambios de código: sesión de organizador/participante (RLS) y D25 retira el organizador profesional (fila 23). Causa en `evidencia/h1-diseno.md` |
| H1.S2.M3 | cumplimiento 19–22 | idem | `integrationTest` dirigido | A MEDIAS — sin cambios de código: operador-facing, mismo patrón que `ConsultarExpediente`; no se alcanzó en la sesión |
| H1.S2.M4 | publicidad 24–26 · auditoria 27 · transparencia 28 · kyc 30 | idem (28–30: servicio a servicio, el rastro lo escribe el llamador; se declara) | `integrationTest` dirigido | A MEDIAS — sin cambios de código; 24–27 operador-facing sin alcanzar, 28 y 30 servicio a servicio (RLS) |

## H2 — Cumplimiento (dec5 H1.S2.M1)
**CA:** Dada una elevación de diligencia PEP, cuando el actor del token es el mismo que el segundo revisor, entonces se rechaza; el cuerpo no trae `aprobadaPor`.
**DoD:** pruebas de `cumplimiento` · contrato versionado con convivencia.
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Cuatro ojos del token en `CU02ElevarDiligencia` (contrato 1.x compatible) | mismo actor → rechazado | `cumplimiento` test/webTest/integrationTest dirigidos | A MEDIAS — sin cambios de código: contrato versionado + estado + CHECK por modelo; no se alcanzó. Decisión recomendada registrada en dec5 H1.S2.M1 |

## H3 — Triage honesto de filas ajenas y de TEST
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Re-triage de dec3-cierres M6–M8, dec3-cierres-2 M3–M4, 10-24 H1.S1.M2/M3/H6.S1.M3/H2.S0–S10 y dec4 H1.S4.M3 contra el estado actual | cada fila con causa actual y evidencia | `evidencia/h3-triage.md` | HECHO (`evidencia/h3-triage.md` + nota dec7 en cada fila de origen) |

## H4 — Cierre
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Gates, merge de `origin/dev`, regenerados sin diff, REPORTE, UN PR a `dev` | gates en verde | salidas en `evidencia/` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Cada `integrationTest` de servicio tarda minutos | tiempo | un servicio por corrida, tests dirigidos con `--tests` |
| Un `INSERT` en una transacción `readOnly` falla | lectura rota | quitar `readOnly` solo en esa operación (patrón dec4) |
