# Plan — E11: reembolsos y reversos a la vista de Contabilidad (condición 180)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`nucleo-financiero`, `aportes`, semilla de permisos, `apps/backoffice`) · Predecesor: la rama de E5 (#1174, c8a576eb2) con el Libro (#1076) unido encima
- Rama: `claude/e11-libro-asientos-20261225-h20` · CU-14, CU-19, CU-192
- Resultado observable: Contabilidad y Finanzas abren «Devoluciones», ven cada reverso y cada reembolso con su estado, motivo, quién lo pidió y quién lo resolvió, hace cuánto, la cuota y el asiento; y piden un reverso desde la operación del libro.
- Kill-test: rechazar un reverso y buscarlo. Hoy no aparece en ningún listado del backoffice; si después tampoco, esto no está hecho.

## Descubrimiento (hechos, con ruta)
| # | Hecho | Dónde |
|---|---|---|
| D1 | `/operacion/reversos` lista solo lo ejecutado y exige el permiso de la bitácora, que Finanzas y Contabilidad no tienen. Lo pedido y lo rechazado no se ve | `TesoreriaRepositorio.reversos` |
| D2 | `/operacion/por-autorizar` muestra lo pendiente a quien firma; lo resuelto desaparece | `ReversosPendientesRepositorio`, `ReembolsosPendientesRepositorio` |
| D3 | Pedir un reverso solo existe por API y exige el permiso de autorizarlos | `RutasDeReversosDeLaBilletera.solicitarReverso` |
| D4 | El movimiento de un reembolso lleva `origen_tipo = OBLIGACION_APORTE` y como origen el reembolso | `ConsumoDeReembolsos.ORIGEN_TRANSACCION` |
| D5 | Un reembolso cobrado por fuera de la billetera no deja asiento | `ConsumoDeReembolsos.Resultado.CANAL_SIN_BILLETERA` |
| D6 | Los reversos de antes de las solicitudes no guardaron quién los pidió | `reverso_transaccion` no tiene esa columna |
| D7 | `aportes` no conoce el usuario dueño de una cuota (lo sabe `grupos`): el rastro de un reembolso nombra a quien lo pidió, que por la ruta es su dueño | `PertenenciaDelParticipante`, `CU19ReembolsarPago.solicitar` |

## Alcance
- IN: las dos lecturas nuevas, el permiso de pedir, la pantalla, y pedir desde la operación del libro.
- OUT: autorizar y rechazar (ya están en «Devoluciones por autorizar», de E5); devolver comisiones (CU-33); cerrar una restitución (condición 200); cambios de esquema.
- Ambigüedades:
  - **A1** Quién pide un reverso. Supuesto: Contabilidad y Finanzas, con un permiso nuevo que solo pide (`REVERSO_SOLICITAR`). Tesorería también lo recibe: la regla D6 exige que Finanzas tenga los mismos permisos que Tesorería y no se debilita; la segunda firma no cambia de manos → usuario, y E13 por la semilla.
  - **A2** Quién ve el listado. Supuesto: los que ya leen el libro (`CONTABILIDAD_LIBRO_LEER`) → usuario.
  - **A3** Con qué asiento queda un reembolso pagado por fuera de la billetera: `DECISION_REQUIRED` de Contabilidad. La pantalla lo dice.

## H1 — Lo que pasó con cada devolución se puede consultar
**CA:** Dado un operador que lee el libro, cuando abre Devoluciones, entonces ve lo pedido, lo hecho y lo rechazado, y queda registrado que lo miró.
**DoD:** integración con los roles `svc_*`, matriz negativa, regresión de los dos servicios. **Estado:** HECHO

### H1.S1 — Núcleo
**CA:** ninguna consulta escribe en el mayor. **DoD:** `integrationTest --tests '*CU14*' --tests '*CU192*'` y `webTest`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Listado de solicitudes de reverso, con las viejas sin solicitud | Los cuatro estados, sin repetir ni saltear entre páginas | `integrationTest --tests '*CU14SolicitudesDeReverso*'` PASS | HECHO |
| H1.S1.M2 | Cada lectura deja su rastro, y sin permiso no lee | 401, 403 y cero rastro | la misma, y `webTest --tests '*SolicitudesDeReverso*'` PASS | HECHO |
| H1.S1.M3 | Un reembolso se abre en el libro por su identificador | Encuentra su asiento | `integrationTest --tests '*CU192*'` PASS | HECHO |
| H1.S1.M4 | La operación dice si se puede pedir su reverso, y si no por qué | Cuota con QR: con su impedimento; devuelta o ya pedida: también | `integrationTest --tests '*CU14PedirDesdeElLibro*'` PASS | HECHO |
| H1.S1.M5 | Permiso que pide y no autoriza | Pide: 201; autorizar o rechazar lo ajeno: 403 | `webTest --tests '*ReversoCuatroOjos*'` PASS | HECHO |

### H1.S2 — Aportes
**CA:** el estado sale del historial, no de la fila. **DoD:** `integrationTest --tests '*CU19*'` y `webTest`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Listado de reembolsos en todos sus estados | Pedido, hecho y rechazado con su motivo y quién | `integrationTest --tests '*CU19Listado*'` PASS | HECHO |
| H1.S2.M2 | Rastro y matriz negativa | 401, 403, cero lectura | `webTest --tests '*Reembolsos*'` PASS | HECHO |

## H2 — La pantalla
**CA:** Dado un contador, cuando mira una devolución, entonces entiende en qué está y llega a su cuota y a su asiento sin copiar identificadores.
**DoD:** `yarn lint`, `yarn test:front`, a11y, e2e con capturas miradas en tres anchos y dos temas. **Estado:** HECHO

### H2.S1 — Devoluciones y pedir un reverso
**CA:** cuatro estados resueltos en cada listado; lo escrito no se pierde. **DoD:** los de H2. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Los dos listados, cada uno con su carga | Si uno falla el otro se ve | spec de la pantalla PASS | HECHO |
| H2.S1.M2 | Pedir un reverso desde la operación | Con impedimento no hay botón y se dice por qué; un reintento usa la misma clave | spec del diálogo PASS | HECHO |
| H2.S1.M3 | Menú, ruta, explicaciones y accesibilidad | Sin permiso no aparece | specs de menú y a11y PASS | HECHO |
| H2.S1.M4 | Capturas | Tres anchos, dos temas, miradas | e2e PASS | HECHO |

## H3 — Cierre
**CA:** nada de lo de E5 ni del Libro se rompe. **DoD:** abajo. **Estado:** HECHO

### H3.S1 — Regresión
**CA:** cero fallas. **DoD:** la salida en `evidencia/`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Regresión de núcleo, aportes, auditoría e identidad | 0 fallos | `./gradlew :servicios:<s>:check` | HECHO |
| H3.S1.M2 | Todos los verificadores | exit 0 | `python3 scripts/verificar_*.py` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Quien pide y quien autoriza terminan siendo la misma persona por acumular roles | Una sola persona reversa | La base y el servidor comparan personas, no roles (R-BIL-27): se prueba con las dos autorizaciones en la misma persona |
| Choque de contratos al unir con otras ramas de `nucleo-financiero` | Versión repetida | La versión la da F1 |
