# Plan — El reembolso de una cuota lo aprueba otra persona que la que la pagó

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`aportes`, `apps/backoffice`) · Predecesor: `2026-12-25-e5-autorizar-reversos`
- Resultado observable: quien pagó una cuota, o es titular de ella, no aprueba su reembolso aunque lo haya pedido otra persona.
- Kill-test: la prueba `CU19QuienPagoNoApruebaTest`.

## Alcance
- IN: aprobar en `aportes` (servicio y base), aviso en la lista «Por autorizar».
- OUT: pedir y retirar el propio reembolso, que siguen igual.
- Ambigüedades registradas: ninguna.

## H1 — La misma regla que ya tienen los reversos y las comisiones
**CA:** Dado un reembolso pedido por otra persona, cuando lo quiere aprobar quien pagó la cuota, entonces se rechaza y no se mueve plata.
**DoD:** suites de `aportes` y del backoffice, prueba negativa, base nueva y evolucionada iguales.
**Estado:** HECHO

### H1.S1 — Control
**CA:** igual al del hito. **DoD:** igual al del hito. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El servicio lo rechaza | AP-CU19-09 y el reembolso sigue pedido | integración → PASS | HECHO |
| H1.S1.M2 | La base lo impide aunque se escriba sin pasar por el servicio | R-BIL-57 | integración → PASS | HECHO |
| H1.S1.M3 | Si no se sabe de quién es la cuota, no se aprueba | `grupos` caído → se rechaza | integración y web → PASS | HECHO |
| H1.S1.M4 | La lista lo dice antes de intentarlo | `TENES_PARTE` y sin botón de aprobar ni rechazar | integración y unitaria → PASS | HECHO |
| H1.S1.M5 | Revisar las demás autorizaciones de dinero | lista con lo que tiene y lo que falta | informe a la orquestadora | HECHO |

### H1.S2 — Solo se reembolsa lo que se pagó con la billetera
**CA:** Dada una cuota que no se pagó con la billetera, cuando se pide o se aprueba su reembolso, entonces se rechaza y sigue pagada.
**DoD:** integración, web y backoffice. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Rechazo al pedir y al aprobar, con interruptor apagado | AP-CU19-20; ni la cuota ni el libro cambian | `CU19CanalSinReembolsoTest` → PASS | HECHO |
| H1.S2.M2 | Un pedido de antes se rechaza o se retira, y la lista lo dice | sin botón de autorizar | integración y unitaria → PASS | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El pago automático no guarda quién pagó | la base no lo sabe | el servicio pregunta a `grupos` de quién es la cuota |
