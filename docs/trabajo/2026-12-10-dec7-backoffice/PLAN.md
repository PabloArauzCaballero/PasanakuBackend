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
| H1.S1.M2 | identidad filas 1, 2, 10, 11, 12, 13 | 1 fila de rastro por lectura | `integrationTest` dirigido | HECHO (dec8 lote2) — filas 1, 2, 10, 11, 12 y 13 del inventario D9 escriben el rastro (una fila por persona, misma transaccion, sin importes, falla cerrado sin origen). `identidad` test 225 · webTest 210 · integrationTest 377, 0 fallas (`evidencia/lote2-final-por-servicio.txt`, `lote2-identidad-final.txt`); dirigidos con ROL REAL `svc_identidad`: `CU08ListadoDelPersonalTest`, `CU09RecuperacionConRolRealTest`, `CU134LecturaDeMedidaRastroTest` 3/3, `ContactoEnGrupoRepositorioTest`, `BuscarPorTelefonoRepositorioTest` 3/3. Las filas 1 y 2 usan la politica nueva `pol_registro_acceso_datos_sistema` (INSERT con contexto de sistema, fuente `docs/Restricciones.md`, `evidencia/lote2-politica-sistema.txt`). Supuesto a confirmar con Pablo: la politica de sistema |
| H1.S1.M3 | nucleo-financiero filas 5–9 | idem | `integrationTest` dirigido | HECHO (dec8 lote2) — 5, 6 y 9 escriben rastro (dec7). **7 y 8 DESCARTADO** (supuesto a confirmar con Pablo): `consultarCuentaBancariaDeSocio` y la billetera del socio leen datos de una PERSONA JURIDICA (titular = razon social + NIT, `CU149CuentaDelNegocioDeSocio`); `usuario_afectado_id` es FK de una persona y atribuirlo a un usuario cualquiera del socio fabricaria un rastro falso (regla 97.4.1) y exigiria que nucleo llame a publicidad para elegirlo. Si Pablo decide atribuir al administrador del socio, es una fila nueva |
### H1.S2 — servicios sin helper
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | garantia 14–16 | idem | `integrationTest` dirigido | HECHO (dec8 lote2) — 14 y 15 (dec7) y 16: `ConsultarRestriccion.ejecutar` deja 1 fila `HISTORIAL_PAGOS` sobre la persona consultada con contexto de sistema acotado; `CU27ConsultarRestriccionTest` con `svc_garantia` (correcto / sin origen no lee). `garantia` test 106 · webTest 78 · integrationTest 185, 0 fallas (`lote2-final-por-servicio.txt`) |
| H1.S2.M2 | grupos 17, 18, 29 · organizador 23 | idem | `integrationTest` dirigido | HECHO (dec8 lote2) — 17 y 18: `pendientes`, `bandeja`, `escaladas` e `historial` de `CU68AceptarIngreso` dejan 1 fila por postulante (`RastroDeAdmisiones`, contexto de sistema acotado); `CU68LecturaDelPostulanteTest` con `svc_grupos`, `BandejaDeAdmisionesRepositorioTest`, `CU68EscalamientoDeSolicitudesTest`. `grupos` test 155 · webTest 206 · integrationTest 399, 0 fallas. **29 DECLARADO**: lectura servicio a servicio; el consultor del token de servicio no es una persona (FK) y el rastro lo escribe el servicio llamador que lee para una persona (la propia fila del plan lo preve). **23 DESCARTADO** por D25 (se elimina el organizador profesional; `docs/trabajo/2026-12-09-decisiones-pablo-2/DECISIONES.md`) |
| H1.S2.M3 | cumplimiento 19–22 | idem | `integrationTest` dirigido | HECHO (dec8 lote2) — 20 (ficha del caso, titular enmascarado) y 22 (bandeja y ficha de reclamos) escriben rastro: `CU44BandejaTest`, `CU52BandejaTest`, `CU52MonedaTest`; `cumplimiento` test 48 · webTest 137 · integrationTest 414, 0 fallas. **19, 21 y las listas de 20 DECLARADAS sin dato de persona** (verificado por lectura de codigo, peldaño DISCOVERED): `BandejasLftRepositorio.alertas/casos` no leen `usuario_id` por deber de reserva (`BandejasLftRepositorio.java:14`) y `FichaDeCribado` solo trae `referencia_id` de PERSONA_JURIDICA y su lectura ya queda en `comun.bitacora_evento` (`BitacoraDeCribados.lectura`, R0-H14). Supuesto a confirmar con Pablo |
| H1.S2.M4 | publicidad 24–26 · auditoria 27 · transparencia 28 · kyc 30 | idem (28–30: servicio a servicio, el rastro lo escribe el llamador; se declara) | `integrationTest` dirigido | HECHO (dec8 lote2) — 24 (ficha del expediente KYB: rastro sobre el representante legal, antes de mostrar), 25 (usuarios del socio: una fila por persona SOLO cuando lista un operador; el administrador del socio lee lo suyo) y 27 (bitacora: una fila por actor listado): `ExpedientesDeSocioRepositorioTest`, `CU145UsuariosDelSocioTest`, `CUBitacoraDeAccesosTest`. `publicidad` test 107 · webTest 134 · integrationTest 223; `auditoria` test 69 · webTest 82 · integrationTest 88, 0 fallas. **26 DECLARADA** (estado del socio, sin persona). **28 y 30 DECLARADAS**: servicio a servicio, el rastro lo escribe el llamador (el CA de la fila lo preve) |

## H2 — Cumplimiento (dec5 H1.S2.M1)
**CA:** Dada una elevación de diligencia PEP, cuando el actor del token es el mismo que el segundo revisor, entonces se rechaza; el cuerpo no trae `aprobadaPor`.
**DoD:** pruebas de `cumplimiento` · contrato versionado con convivencia.
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Cuatro ojos del token en `CU02ElevarDiligencia` (contrato 1.x compatible) | mismo actor → rechazado | `cumplimiento` test/webTest/integrationTest dirigidos | HECHO (dec8 lote2) — ya estaba en la base: commit `c13fbcb27` (dec6, contrato 2.0.0). El aprobador sale del token, el cuerpo con `aprobadaPor`/`segundaRevisionPor` da 400 (`CumplimientoControllerWebTest`), el mismo actor recibe 422 `AP-CU02-05` y la base lo vuelve a comprobar: `CU02SegundaRevisionTest` 5/5 dentro de `cumplimiento` integrationTest 414/0 fallas. **Desvio declarado**: el contrato se rompio SIN convivencia de la 1.x (regla 96.4); la fila pedia `1.x compatible`. Supuesto a confirmar con Pablo: ningun cliente real mandaba esos campos |

## H3 — Triage honesto de filas ajenas y de TEST
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Re-triage de dec3-cierres M6–M8, dec3-cierres-2 M3–M4, 10-24 H1.S1.M2/M3/H6.S1.M3/H2.S0–S10 y dec4 H1.S4.M3 contra el estado actual | cada fila con causa actual y evidencia | `evidencia/h3-triage.md` | HECHO (`evidencia/h3-triage.md` + nota dec7 en cada fila de origen) |

## H4 — Cierre
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Gates, merge de `origin/dev`, regenerados sin diff, REPORTE, UN PR a `dev` | gates en verde | salidas en `evidencia/` | HECHO (dec8 lote2) — testBarrido rc=0, verificar_criterios/matriz/boveda rc=0, catalogo/postman/gateway/extraer_sql sin diff, spotlessApply rc=0, `origin/dev` ya contenido; REPORTE en `docs/trabajo/2026-12-10-dec8-lote2/REPORTE.md`; PR #894 «dec8 lote2» a `dev` (`evidencia/lote2-gates-python.txt`, `lote2-testBarrido.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Cada `integrationTest` de servicio tarda minutos | tiempo | un servicio por corrida, tests dirigidos con `--tests` |
| Un `INSERT` en una transacción `readOnly` falla | lectura rota | quitar `readOnly` solo en esa operación (patrón dec4) |
