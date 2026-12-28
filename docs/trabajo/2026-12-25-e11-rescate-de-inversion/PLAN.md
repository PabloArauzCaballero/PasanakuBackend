# Plan — El rescate de una inversión no se paga con capital de otra persona (E11, P0)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ninguno (sale de `dev`); hallazgo de T2 y C-5 del inventario
- Rama: `claude/e11-libro-asientos-20261225-h4`, desde `dev`, con PR propio (autorizada por el usuario el 2026-12-25)
- Resultado observable: cada persona cobra su propio capital; el rendimiento que el aliado no entregó queda pendiente y a la vista,
  y nadie puede ordenar inversiones nuevas hasta que se encienda a propósito.
- Kill-test: dos personas invierten 1000; la primera rescata con ganancia; la segunda no puede cobrar sus 1000.

## Alcance
- IN: tope por orden de inversión en la base y en `CU12AcreditarRescate`; separar capital y rendimiento en `inversiones`;
  interruptor de invertir, apagado por omisión; ADR para Contabilidad.
- OUT: asientos de inversión y rescate (falta una cuenta del plan), registrar el rendimiento recibido, apagar o tocar TEST, la app.
- Decisiones del usuario: inversiones cerradas al público hasta resolver el rescate; los rescates siguen hasta el capital propio.

## Hechos
| # | Hecho | Dónde |
|---|---|---|
| D1 | La custodia es una sola cuenta por moneda y el rescate se compara contra ese total común | `CU12AcreditarRescate`, R-BIL-25 |
| D2 | El pedido de rescate no dice de qué inversión sale: el libro no puede saber de quién es el capital | `EntradaAcreditacionRescate` |
| D3 | No existe ningún movimiento que registre rendimiento recibido del aliado | solo `INVERSION` y `RESCATE_INVERSION` tocan la custodia |
| D4 | La prueba `CU12RescateTest.idaYVuelta` daba por bueno rescatar 412,50 de una inversión de 400 | esa prueba |
| D5 | Con un tope solo por el total, un rescate parcial con ganancia comería el capital restante de la misma persona | razonado, con prueba |
| D6 | El plan de cuentas no tiene cuenta para la custodia de inversión | `01-plan-de-cuentas`, propuesta en el REPORTE del libro |

## H1 — Contención
**CA:** Dadas dos inversiones de 1000, cuando la primera se rescata con ganancia, entonces cobra 1000, su rendimiento queda pendiente y la segunda cobra sus 1000.
**DoD:** pruebas con PostgreSQL en los dos servicios, pacto entre ambos, regresión. **Estado:** HECHO

### H1.S1 — El libro (`nucleo-financiero`)
**CA:** ningún rescate supera el capital de su orden, tampoco en simultáneo. **DoD:** `integrationTest --tests '*CU12*Rescate*'`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir con dos personas y el rol real | La segunda no cobra | prueba en rojo en `evidencia/` | HECHO |
| H1.S1.M2 | Columna `orden_inversion_id` y regla R-BIL-39 en la base | La base rechaza el exceso y el rescate sin orden | `integrationTest` | HECHO |
| H1.S1.M3 | `CU12AcreditarRescate`: orden obligatoria, del mismo titular, hasta su capital | Rechazos con código propio | ídem | HECHO |
| H1.S1.M4 | Que un reverso (CU-14) no pague dos veces el mismo capital; lo encontró R1 en `645df763a` | Rescate y reverso, en cualquier orden o a la vez, pagan uno | `*CU14ReversoDeInversion*` | HECHO |

### H1.S2 — El servicio (`inversiones`)
**CA:** capital y rendimiento son dos instrucciones. **DoD:** `:servicios:inversiones:integrationTest`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Separar capital y rendimiento al liquidar | Suman el neto del comprobante | `integrationTest --tests '*CU125*'` | HECHO |
| H1.S2.M2 | El rendimiento queda pendiente con motivo y la persona lo lee | Mensaje con los dos importes | ídem | HECHO |
| H1.S2.M3 | Mandar la orden al libro; pacto actualizado | Los dos lados pasan el mismo pacto | `contractTest` y `*Pacto*` | HECHO |
| H1.S2.M4 | Interruptor de invertir, apagado por omisión | Orden nueva rechazada; rescates y órdenes ya creadas siguen | `*CU121*` | HECHO |

## H2 — Entrega
**CA:** nada existente se rompe. **DoD:** regresión y PR. **Estado:** A MEDIAS
### H2.S1 — Gates
**CA:** verde. **DoD:** salidas pegadas. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | ADR para Contabilidad con las opciones | Sin inventar cuentas | `verificar_boveda.py` | HECHO |
| H2.S1.M2 | Generados y regresión de los dos servicios | 0 fallos | suites y scripts | HECHO |
| H2.S1.M3 | REPORTE, PR y avisos | PR abierto | URL | HECHO (cierre 2026-12-27): en `dev` (#1196); `CU12Rescate*`, `CU14ReversoDeInversionTest`, `CU125*` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Rescates ya acreditados antes de la columna no dicen su orden | El tope no los ve | Consulta de verificación para antes de desplegar |
| `inversiones` y `nucleo-financiero` se despliegan en momentos distintos | El rescate queda pendiente y se reintenta | Falla cerrado; se documenta el orden |
