# Plan — Todo movimiento de billetera con su asiento

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend · Predecesor: la rama -h5 (R-CTB-19) y `2026-12-25-e15-cierre-diario`
- Resultado observable: Contabilidad abre cualquier movimiento de billetera en CU-192 y ve su asiento, o el motivo escrito de por qué falta.
- Kill-test: transferir entre dos personas y buscar su asiento: si no está, o el control dice «no coincide», no está hecho.
- Nota: el plan se escribió con el código ya empezado sobre la rama -h5; es un desvío y consta en el reporte.

## Alcance
- IN: transferencias, compras sin negocio detrás, inversión y rescate en `nucleo-financiero`; interruptor de rescates en `inversiones`; R-CTB-24; control previo y su script.
- OUT: definir cuentas del plan; el rendimiento de las inversiones; rechazar rescates.
- Ambigüedades registradas: qué cuenta lleva lo invertido (Contabilidad, ADR-094) y si los rescates siguen hasta que exista (usuario). Supuesto: siguen, que es lo que el usuario ya había decidido.

## H1 — Ningún movimiento queda sin asiento sin que se note
**CA:** Dado cualquier tipo de movimiento que escribe el servicio, cuando ocurre, entonces nace con su asiento, le llega por evento, se rechaza, o el control lo informa.
**DoD:** suites de `nucleo-financiero` e `inversiones` en verde y evidencia 91.6 en `evidencia/`.
**Estado:** A MEDIAS: las microtareas están; falta la suite completa en la punta final

### H1.S1 — Los asientos
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Transferencia entre personas | Un asiento cuadrado, enlazado, uno solo ante ocho envíos a la vez | `integrationTest --tests '*CU12AsientoDeTransferenciaTest'` → 0 fallas | HECHO |
| H1.S1.M2 | Compra sin negocio detrás | Nace con su asiento y el consumidor no agrega otro | `--tests '*CU13PagoAlAliadoTest' --tests '*CU148MayorDelSocioRechazosTest'` → 0 fallas | HECHO |
| H1.S1.M3 | Inversión y rescate | Sin la cuenta: no se invierte, el rescate se paga y el control lo informa; con la cuenta, los dos se asientan | `--tests '*CU12RescateTest'` → 0 fallas | HECHO |
| H1.S1.M4 | Recorrido de todos los tipos | Un tipo o un escritor nuevo sin clasificar rompe la prueba | `test --tests '*TodoMovimientoConAsientoTest'` → 0 fallas | HECHO |

### H1.S2 — El control y lo anterior
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | CU-192 no marca «no coincide» un asiento de una sola cuenta | La transferencia figura ASENTADA | `--tests '*CU192*'` → 0 fallas | HECHO |
| H1.S2.M2 | Script que agrega lo que falta de antes | Solo agrega, una vez, todo o nada, con fecha de hoy | `--tests '*CU24ControlPrevioDelLibroTest'` → 0 fallas | HECHO |
| H1.S2.M4 | Un filtro que no existe en el control responde 400 | `INVENTADA` y `ASENTADA` dan 400 | `--tests '*CU192UnaSolaCuentaTest'` → 0 fallas | HECHO |
| H1.S2.M3 | R-CTB-24 cubre todo lo que suma la alarma de custodia | El banco propio contra cualquiera de esas cuentas se rechaza | `--tests '*CU24MasasSeparadasTest' --tests '*CustodiaClasificadaTest'` → 0 fallas | HECHO |

### H1.S3 — La hora del cierre de una retención
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Débito y cierre de la retención con la misma hora | A los dos lados de la medianoche, el día no queda en negativo | `--tests '*CU51HoraDeLaRetencionTest'` → 0 fallas | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La versión anterior sigue corriendo con la base nueva | Rechaza transferencias | Desplegar base y servicio juntos; la regla mira solo las nuevas |
| Una prueba comparte la base con otra | Falla según el orden | Medir por diferencia y con datos propios |
