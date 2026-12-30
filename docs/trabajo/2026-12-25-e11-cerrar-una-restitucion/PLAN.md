# Plan — E11: cerrar una restitución pendiente (condición 200, CU-245)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`nucleo-financiero`, base, `apps/backoffice`, alarma ALR-19) · Predecesor: la 180 (43250719c) unida a la unión 8+9 (4452dfc2a)
- Rama: `claude/e11-libro-asientos-20261225-h23` · CU-245, R-BIL-62 y R-BIL-63 (números a confirmar con F1)
- Resultado observable: Tesorería abre un reverso que no se pudo hacer por falta de saldo y lo cierra: lo que se recuperó, un acuerdo en pagos con el saldo que falta, o la pérdida de la empresa. Siempre dos personas, con motivo, constancia y asiento.
- Kill-test: que la misma persona pida y autorice, o que se registren pagos por más de lo que falta. Si algo de eso pasa, esto no está hecho.

## Descubrimiento (hechos, con ruta)
| # | Hecho | Dónde |
|---|---|---|
| D1 | La restitución es un reverso `EJECUTADO` sin transacción espejo; hoy no hay operación que lo cierre | `RestitucionDelReverso`, `docs/operacion/alarmas/ALR-19` |
| D2 | La alarma la cuenta mientras no tenga espejo: no puede dejar de sonar nunca | `fn_ops_restituciones_pendientes` |
| D3 | El plan de cuentas no dice a dónde va lo recuperado ni la pérdida, y el patrón de la casa es dejar la cuenta lógica vacía y rechazar | `CuentasLogicasConfiguradas`, `application.yml` |
| D4 | El reverso ya guarda quién lo pidió y quién lo autorizó | `solicitud_reverso`, `reverso_transaccion` |

## Diseño
Una tabla de actos (`acto_de_restitucion`), todos con el mismo camino: lo pide una persona de Tesorería y lo autoriza otra.
| Acto | Qué dice | Asiento | Baja lo que falta |
|---|---|---|---|
| `RECUPERADA` | Volvió todo lo que faltaba | sí | sí, a cero |
| `ACUERDO` | Va a volver en pagos, con fecha e importe de cada uno | no | no |
| `PAGO` | Volvió una parte del acuerdo | sí | sí |
| `ASUMIDA` | Lo que falta es pérdida de la empresa | sí | sí, a cero |
| `CORRECCION` | Un acto autorizado estaba mal | contra-asiento | vuelve a subir |

## Alcance
- IN: lo de arriba; la alarma, su guía y el indicador que dependían del reverso sin espejo.
- OUT: descontar del saldo de nadie; cobrarle, bloquear o marcar mora; adjuntar el archivo de la constancia.
- Ambigüedades:
  - **A1** Con qué cuentas se asienta lo recuperado y la pérdida: `DECISION_REQUIRED` de Contabilidad. Sin esas cuentas ningún acto se puede pedir, y la pantalla lo dice.
  - **A2** Cómo cobra la persona a la que se le debía el reverso: `DECISION_REQUIRED` de Tesorería y Contabilidad. Esto registra lo recuperado; no le acredita nada a nadie.
  - **A3** Quién participa en el caso. Supuesto: quien pidió o autorizó el reverso y quien tiene una billetera en la operación, propia, de su negocio o de su grupo → usuario.
  - **A4** Cuántos días de atraso se toleran en un acuerdo. Supuesto: se elige en cada acuerdo, de 0 a 30 → usuario.

## H1 — Tesorería cierra lo que quedó pendiente
**CA:** Dada una restitución pendiente, cuando una persona de Tesorería pide un acto y otra lo autoriza, entonces queda su asiento, baja lo que falta y nadie pudo hacerlo solo.
**DoD:** integración con el rol real, matriz negativa, mutaciones y regresión. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Base y reglas
**CA:** la base rechaza lo que el servicio rechaza. **DoD:** `integrationTest --tests '*CU245*'`. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir la 180 y la unión 8+9 | La regresión de núcleo pasa | `:servicios:nucleo-financiero` completo, 0 fallos | HECHO (2026-12-30, plata-hecha): `:servicios:nucleo-financiero:integrationTest` completo: 1589 de integración, 0 fallas (con `test`, `webTest`, contratos y barrido en verde). `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU245CerrarRestitucionTest.java:21`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M2 | R-BIL-62: dos personas, ninguna del caso, lo resuelto no se edita | La inserción directa se rechaza | `*CU245Base*` PASS | HECHO (2026-12-30, plata-hecha): `:servicios:nucleo-financiero:integrationTest` `*CU245*`: 0 fallas; la inserción directa se rechaza con R-BIL-62: `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU245RechazosTest.java:164`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M3 | R-BIL-63: nunca más de lo que falta, y un acuerdo suma justo lo que falta | ídem | ídem | HECHO (2026-12-30, plata-hecha): `:servicios:nucleo-financiero:integrationTest` `*CU245*`: 0 fallas; R-BIL-63 en servicio y en la base: `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU245RechazosTest.java:164`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M4 | El esquema se aplica dos veces y sobre una base existente | 0 diferencias | tres bases, `evidencia/` | HECHO (2026-12-30, plata-hecha): `aplicar.sql` + semillas sobre base vacía y otra vez encima: 0 diferencias (664 tablas, 3510 restricciones, 617 políticas, 441 permisos en las dos). La «base existente» es la misma versión con semillas, no una anterior a la 180. `sql/aplicar.sql:1`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |

### H1.S2 — Servicio
**CA:** repetir no duplica y nada toca una billetera. **DoD:** ídem. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Pedir, autorizar y rechazar cada acto | Asiento que cuadra; saldo que falta exacto | `*CU245CerrarRestitucion*` PASS | HECHO (2026-12-30, plata-hecha): `:servicios:nucleo-financiero:integrationTest` `CU245CerrarRestitucionTest` 10, `CU245RechazosTest` 7: 0 fallas. `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU245CerrarRestitucionTest.java:21`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S2.M2 | Sin cuentas de Contabilidad no se pide nada | AP-CU245-05 | ídem | HECHO (2026-12-30, plata-hecha): `:servicios:nucleo-financiero:integrationTest` `CU245RechazosTest`: 0 fallas. `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU245RechazosTest.java:13`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S2.M3 | Corregir con contra-asiento | El saldo que falta vuelve | ídem | HECHO (2026-12-30, plata-hecha): `:servicios:nucleo-financiero:integrationTest` «compensa · un cierre no se deshace»: en verde. `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU245CerrarRestitucionTest.java:114`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S2.M4 | Dos autorizaciones a la vez | Un solo asiento | ídem | HECHO (2026-12-30, plata-hecha): `:servicios:nucleo-financiero:integrationTest` seis pedidos y seis autorizaciones a la vez, un solo asiento. `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU245CerrarRestitucionTest.java:169`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S2.M5 | Listado con actos, acuerdo y rastro de lectura | 401 y 403 sin leer | `webTest --tests '*Restituciones*'` PASS | HECHO (2026-12-30, plata-hecha): `:servicios:nucleo-financiero:webTest` `RestitucionesWebTest` 5/5. `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/web/RestitucionesWebTest.java:55`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |

### H1.S3 — Lo que dependía del reverso sin espejo
**CA:** un acuerdo al día no alarma y uno atrasado sí. **DoD:** ídem, con `rol_alarmas`. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Alarma ALR-19 y su guía | Cerrada o al día no cuenta; atrasada o solo pedida, sí | `*CU245Alarma*` y `probar_con_el_rol.py` | HECHO (2026-12-30, plata-hecha): `CU245CerrarRestitucionTest` (conteo de ALR-19) y `probar_con_el_rol.py`: 86 consultas, 0 fallas. `despliegue/alertas/reglas.yml:576`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S3.M2 | Listados de reversos e indicador del mayor | Cerrada deja de figurar pendiente; lo recuperado baja, lo asumido no | `*CU14*`, `*Indicadores*` PASS | HECHO (2026-12-30, plata-hecha): `*CU14*` (559) e `*Indicadores*` (216): 0 fallas. `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU14ReversoDeCuotaPorQrTest.java:48`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |

## H2 — La pantalla
**CA:** Dada Tesorería, cuando mira una restitución, entonces ve cuánto falta y qué hacer, y no puede equivocarse de saldo.
**DoD:** specs, a11y, e2e con capturas miradas. **Estado:** HECHO (2026-12-30, plata-hecha)

### H2.S1 — Restituciones
**CA:** cuatro estados resueltos. **DoD:** los de H2. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Listado y ficha | Muestra lo que falta y cada acto | spec PASS | HECHO (2026-12-30, plata-hecha): `yarn test:front` backoffice 2890/2890. `apps/backoffice/src/app/rutas/contabilidad/restituciones/pantalla-de-restituciones.spec.ts:18`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H2.S1.M2 | Pedir, autorizar, rechazar | Lo escrito no se pierde; sin doble envío | spec PASS | HECHO (2026-12-30, plata-hecha): `yarn test:front` backoffice 2890/2890. `apps/backoffice/src/app/rutas/contabilidad/restituciones/registrar-paso.spec.ts:39`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H2.S1.M3 | Capturas | Tres anchos y dos temas | e2e PASS | HECHO (2026-12-30, plata-hecha): `playwright test e2e/restituciones.e2e.ts` 33/33, 3 anchos × 2 temas, capturas miradas (API simulada, declarada). `apps/backoffice/e2e/restituciones.e2e.ts:62`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |

## H3 — Cierre
**CA:** nada se rompe. **DoD:** abajo. **Estado:** HECHO (2026-12-30, plata-hecha)

### H3.S1 — Regresión
**CA:** 0 fallos. **DoD:** salidas en `evidencia/`. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Regresión, front y verificadores | 0 fallos | `check` de los servicios tocados, `yarn test:front`, `verificar_*` | HECHO (2026-12-30, plata-hecha): Regresión completa del backend, `yarn lint`, `typecheck`, `test:front`, `test:a11y` y los 19 `verificar_*.py` en verde. `scripts/regenerar.sh:1`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Contabilidad no define las cuentas | Nada se puede cerrar | Queda apagado y a la vista; se prueba con cuentas de ensayo |
| Un acuerdo apaga la alarma y nadie cobra | Plata perdida en silencio | Vuelve a contar apenas se atrasa |
