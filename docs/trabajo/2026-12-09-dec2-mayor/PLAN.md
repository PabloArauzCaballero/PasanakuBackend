# Plan — Mayor: decisiones D21–D24 (continuación de `2026-12-08-mayor-otras-operaciones`)

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-08-mayor-otras-operaciones` (PR #798, rama `claude/impl4-mayor-20261208`)
- Resultado observable: con D21–D24 tomadas, la comisión lleva el código de cuenta; el reembolso vuelve a `SALDO_USUARIOS`; la entrega deduce solo la deuda propia cubierta por el fondo (una línea, vuelve al fondo, nunca supera la bolsa) y la devolución del fondo de garantía asienta en el mayor.
- Kill-test: un evento `garantia.fondo_devuelto` entregado dos veces deja dos asientos, o una entrega con deuda cubierta no explica la deducción en su asiento.

## Alcance
- IN: `servicios/{tarifas,nucleo-financiero,entregas,garantia}` y este directorio.
- OUT: esquema (ninguna tabla nueva: `deduccion_entrega` y `movimiento_fondo` ya existen); crédito de la billetera de cada participante por la devolución del fondo (necesita el usuario de cada `participanteId`, regla 98.1); adaptador HTTP real de la deuda cubierta (`garantia` no expone el endpoint todavía).
- Decisiones (Pablo): D21–D24 en `docs/trabajo/2026-12-09-decisiones-pablo-2/DECISIONES.md` (rama `origin/pablo/docs/decisiones-2-20261209`).
- Ambigüedades: A1 la devolución del fondo se asienta agregada (D `RESERVA_RESPALDO` / H `SALDO_USUARIOS`); la billetera de cada participante queda para cuando `grupos` exponga el usuario. A2 el tipo de la deducción es `REPOSICION_FONDO_GARANTIA` (la deuda propia cubierta por el fondo que vuelve al fondo); confirmar con contabilidad.

## H1 — D21–D24 en el mayor
**CA:** Dado cada decisión, cuando se ejercita su operación con Postgres real, entonces deja su asiento cuadrado, el mismo evento dos veces no duplica y la reversa es un contra-asiento.
**DoD:** `integrationTest` de los cuatro servicios + gates de CI del módulo.
**Estado:** HECHO

### H1.S1 — D21 comisión con código de cuenta
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `tarifas.comision_devengada` lleva `cuentaCodigo` (1.2.01 / 4.1 / 2.2.01) y `nucleo-financiero` lo valida contra el plan | Evento con código existente asienta; código inexistente → AP-CU24-02 sin asiento; mismo evento 2 veces → 1 asiento | `:servicios:tarifas:test`, `:servicios:nucleo-financiero:integrationTest --tests '*CU24ComisionEventosTest'` | HECHO (D21) · `evidencia/nucleo-integracion.txt` |

### H1.S2 — D22 reembolso a la billetera
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Reverificar que el reembolso acredita `SALDO_USUARIOS` (ya hecho en #798) | `CUConsumoDeReembolsosTest` pasa | `:servicios:nucleo-financiero:integrationTest --tests '*CUConsumoDeReembolsosTest'` | HECHO (D22) · `evidencia/nucleo-integracion.txt` |

### H1.S3 — D23 deducción de la entrega
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Puerto `DeudaCubiertaPorElFondo` en `entregas` con doble (correcto, límite, inválido) | deuda con 2 líneas; deuda 0; deuda = bolsa; servicio caído | `:servicios:entregas:test --tests '*DeduccionesDeLaEntregaTest'` | HECHO (D23) · puerto + domain, 4 pruebas |
| H1.S3.M2 | La creación de la entrega inserta una `deduccion_entrega` por línea, tope la bolsa, idempotente | neto = bruto − deudas; nunca negativo; segunda corrida no duplica | `:servicios:entregas:test --tests '*CU22DeduccionDeLaEntregaTest'` | HECHO (D23) · `evidencia/m3-entregas.txt` |
| H1.S3.M3 | El asiento acredita `RESERVA_RESPALDO` por `REPOSICION_FONDO_GARANTIA` | asiento cuadrado con la línea al fondo | `:servicios:entregas:test --tests '*CU22DeduccionDeLaEntregaTest'`, `:servicios:nucleo-financiero:integrationTest --tests '*CU24EntregaConReposicionTest'` | HECHO (D23) · `evidencia/nucleo-integracion.txt` |

### H1.S4 — D24 fondo de garantía
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | `garantia.fondo_devuelto` lleva su asiento propuesto | total devuelto > 0 → D/H cuadrado; 0 → sin asiento | `:servicios:garantia:test --tests '*CU29AsientoDelFondoTest'` | HECHO (D24) |
| H1.S4.M2 | `ConsumidorDeAsientosKafka` vuelve a escuchar `garantia.fondo_devuelto` | evento 2 veces → 1 asiento; sin mapeo → AP-CU24-02 | `:servicios:nucleo-financiero:integrationTest --tests '*CU24FondoDevueltoEventosTest'` | HECHO (D24) · `evidencia/nucleo-integracion.txt` |

### H1.S5 — Cierre
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | Gates de CI del módulo y reporte | spotless, testBarrido, verificar_criterios, generadores sin diff | comandos del encargo | HECHO · `evidencia/gates.txt` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El adaptador real de la deuda no existe | La entrega no deduce en producción | Adaptador por omisión declarado «sin garantía conectada»; A MEDIAS |
