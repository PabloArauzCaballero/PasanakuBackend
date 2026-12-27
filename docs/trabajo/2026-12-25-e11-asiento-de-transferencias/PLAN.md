# Plan — La transferencia entre personas tiene su asiento (E11)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: libro de asientos (`2026-12-25-e11-libro-asientos`)
- Rama: `claude/e11-libro-asientos-20261225-h5`, sobre la del libro; PR propio a `dev`
- Resultado observable: Contabilidad abre el libro y ve el asiento de cada transferencia nueva, con la billetera de cada lado.
- Kill-test: transferir Bs 10 y buscar su asiento: hoy el control dice «Todavía no genera asiento».

## Alcance
- IN: asiento en la misma transacción para la transferencia entre personas y de una persona a un grupo; auxiliar por billetera en la
  línea; garantía en la base; que el reverso lo corrija; verlo en el libro y en la exportación.
- OUT: asentar las transferencias viejas, la inversión y su rescate (ADR-094), dólares, cuentas nuevas en el plan.
- Pedido del usuario: que toda operación tenga su asiento. Decisión de la orquestadora: hacerlo dentro del pasivo con usuarios,
  provisorio hasta que Contabilidad confirme.
- Ambigüedad: el auxiliar es la **billetera** y no la persona. Una persona puede tener más de una y el libro ya usa la billetera.
  Lo confirma Contabilidad.

## Hechos
| # | Hecho | Dónde |
|---|---|---|
| T1 | La transferencia escribe el libro de billetera y ningún asiento | `CU12TransferirSaldo` |
| T2 | Retiro y pago a negocio ya nacen con su asiento, en la misma transacción | `AsientoEspejoDeSalida` |
| T3 | El QR de una persona termina en la misma transferencia | `PagarAPersonaPorQr` |
| T4 | Las dos líneas caen en 2.1.01: sin auxiliar no se sabe de quién a quién | `movimiento_contable` |
| T5 | Hacia un grupo el pasivo sí cambia de cuenta: de 2.1.01 a 2.1.02 | cuenta declarada por la billetera del grupo |

## H1 — La transferencia asentada
**CA:** Dada una transferencia, cuando se ejecuta, entonces su asiento existe, cuadra y dice de qué billetera a cuál; si no se puede asentar, no se mueve plata.
**DoD:** pruebas con PostgreSQL, regresión, controles. **Estado:** A MEDIAS

### H1.S1 — Servidor
**CA:** ninguna transferencia nueva queda sin asiento, ni por fuera del servicio. **DoD:** `integrationTest --tests '*Transferencia*'`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `auxiliar_id` en `movimiento_contable` y regla R-CTB en la base | La base rechaza una transferencia nueva sin asiento | `integrationTest` | HECHO |
| H1.S1.M2 | Asiento de persona a persona y de persona a grupo | Debe = haber, con auxiliar | ídem | HECHO |
| H1.S1.M3 | Sin cuenta del plan no se transfiere | AP-CU24-02 y saldos iguales | ídem | HECHO |
| H1.S1.M4 | Reintento y dos a la vez | Un solo asiento | ídem | HECHO |
| H1.S1.M5 | El reverso escribe el contra-asiento con el auxiliar | Inverso exacto | ídem | HECHO |

### H1.S2 — Lo que ve Contabilidad
**CA:** el auxiliar se ve en el asiento y en la planilla; una transferencia vieja no aparece como falla nueva. **DoD:** `test:front`. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Contrato, detalle del asiento y exportación | Billetera de cada línea a la vista | `webTest`, `test:front` | HECHO (cierre 2026-12-27): `CU12AsientoDeTransferenciaTest`, `pantalla-de-asiento.spec` |
| H1.S2.M2 | El control distingue las transferencias anteriores | Texto propio | ídem | HECHO (cierre 2026-12-27): `pantalla-de-operacion-contable.spec` |

## H2 — Entrega
**CA:** nada se rompe. **DoD:** regresión y PR. **Estado:** A MEDIAS
### H2.S1 — Gates
**CA:** verde. **DoD:** salidas pegadas. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | ADR marcado como provisorio | `verificar_boveda.py` en verde | ídem | DESCARTADO: la orquestadora pasó este trabajo a E15 |
| H2.S1.M2 | Regresión, capturas y PR | 0 fallos y URL | suites | DESCARTADO: la orquestadora pasó este trabajo a E15 |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin mapeo de `SALDO_USUARIOS` ninguna transferencia pasa | Se corta una función que hoy anda | Es la misma condición que ya exige la recarga: sin mapeo tampoco hay saldo |
| Tests o semillas que insertan transferencias a mano | La regla las rechaza | Se busca y se ajusta la fixtura |
