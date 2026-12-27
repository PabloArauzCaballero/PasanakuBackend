# Plan — Cierre del ERP

- Fecha: 2026-12-27 · Repo: PasanakuBackend · Rama: `claude/f1-cierre-erp-20261227` (desde `dev` 01862b914)
- Predecesor: `2026-12-25-e14-erp-comercial` (rama `claude/e14-erp-comercial-20261225`) y `2026-12-25-e7-kyp-proveedores`. El criterio de cada tarea es el de su plan de origen.
- Corte: 19:00 de Bolivia. Se termina una tarea antes de abrir la siguiente.
- Resultado observable: una factura muestra su asiento, una cuenta por cobrar se corrige con una nota de crédito y la cuenta bancaria de un proveedor se cambia entre dos personas.
- Kill-test: pedir una nota de crédito y confirmarla con la misma persona; tiene que rechazarse.

## Alcance
- IN: las siete tareas de abajo y, si queda tiempo, la consulta del freno de un negocio y sus dos avisos.
- OUT: `dev`, `test`, `main`, ramas ajenas; encender `SOCIOS_RETIROS_HABILITADOS`; la corrección de la factura de publicidad (la hace `claude/f1-cierre-links-20261227`).

## H1 — Pendientes del ERP
**CA:** el de cada fila. **DoD:** su comando en verde, y en rojo sin el cambio. **Estado:** HECHO

| ID | Origen (E14) | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|---|
| H1.S1.M1 | H2.S2.M49 | La alarma de hechos sin asentar falla si le falta el parámetro de minutos | Con minutos vacíos da error | `integrationTest --tests '*AlarmaHechosSinAsentar*'` | HECHO |
| H1.S1.M2 | H2.S2.M50 | El ensayo de alarmas provoca el incidente de `ALR-59` | Suena, y calla al asentarse | `ensayo_alarmas.sh` | HECHO |
| H1.S1.M3 | H2.S2.M55 | Cobrar cero tiene su código; al pagar se mira el importe y no la moneda del alta | 422 con código propio; factura vieja en otra moneda se paga en la suya | `CU104*Test` y `CU103*Test` | HECHO |
| H1.S1.M4 | H2.S2.M54 | Los P3 del archivo de la factura | Repetir el quinto devuelve la lista; en una anulada no entra otro | `CU212ArchivoDeFacturaTest` | HECHO |
| H1.S1.M5 | H2.S3.M5 | Ficha de la factura con su asiento | «Todavía sin asiento» o el enlace | prueba de la pantalla | HECHO |
| H1.S1.M6 | H2.S2.M31 | Nota de crédito sobre una cuenta por cobrar, con su asiento inverso | Baja el saldo, una vez, entre dos personas | pruebas de `erp` y de `nucleo-financiero` | HECHO |
| H1.S1.M7 | H2.S2.M53 | Cuenta bancaria del proveedor, cifrada y enmascarada | Cambiarla pide dos personas y una espera antes de pagarle | pruebas del servicio y de la pantalla | HECHO |

## H2 — Freno de un negocio (E7), si queda tiempo
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Consulta interna del freno y avisos `socio_frenado` y `socio_liberado` | Un negocio frenado se lee frenado y su aviso sale una vez | pruebas de `publicidad` | DESCARTADO: la toma la sesión de los vínculos |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El archivo de la factura vive en `claude/e14-archivo-de-factura-20261225`, 1.383 commits detrás de `dev` | La tarea 4 exige traerla | Unirla y correr la suite entera de `erp` |
| Máquina compartida | Lentitud | Un proceso pesado a la vez, con candado |
