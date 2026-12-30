# Plan — De un negocio frenado por Cumplimiento no sale plata

- Fecha: 2026-12-25 · Servicio: `nucleo-financiero` · Predecesor: condición 108 (`…-h25`) · Origen: condición 84 (PRODUCCIÓN)
- Resultado observable: con el negocio frenado, el retiro se rechaza con «tu cuenta está en revisión, escribinos», el saldo no se mueve y lo que cobra queda retenido. Al liberarlo vuelve a estar disponible.
- Kill-test: el freno llega mientras se pide un retiro, y la plata sale igual.

## Hallazgos
- `publicidad` (E7, `claude/e7-kyp-proveedores-20261225`, todavía fuera de `dev`) avisa con `socio_frenado` y `socio_liberado` {socioId, version} y responde `GET /socios/interno/{socioId}/freno`. La versión solo crece y puede saltear números.
- De la billetera de un negocio sale plata por un solo camino: pedir el retiro (CU-149) y despacharlo (`CU11InstruirRetiro`). Transferir y pagar por QR exigen que la billetera sea de quien paga, y la de un negocio no es de ninguna persona.
- Los dos pasos ya trabajan con la billetera bloqueada o pueden bloquearla: ahí va la precondición.

## Diseño
1. Dos columnas en `cuenta_billetera`: `freno_version` (la más alta conocida; vacía = no se sabe) y `frenada_en` (vacía = libre). El libro no se toca.
2. El aviso las escribe con la condición de que la versión sea mayor: repetido o tardío no cambia nada.
3. Pedir un retiro pregunta SIEMPRE a `publicidad`, antes de la transacción, y anota la respuesta adentro. Si no contesta, no sale plata.
4. Despachar mira lo anotado con la billetera bloqueada: si el freno llegó después del pedido, la orden espera y sale al liberarse.
5. La consulta de la billetera muestra disponible 0,00 y lo retenido aparte. El mensaje, el contrato y el log no dicen el motivo.

## Alcance
- IN: `nucleo-financiero`, su contrato, las dos columnas y las dos mitades consumidoras de los pactos. OUT: `publicidad` (E7), el portal, frenar a una persona.
- Ambigüedades: devolverle al comprador una venta de un negocio frenado sigue permitido, porque no es plata que saque el negocio. A confirmar con Cumplimiento (orquestadora).

## H1 — El freno
**CA:** Dado un negocio frenado, cuando pide un retiro o tenía uno pedido, entonces no sale nada y el libro no cambia. **DoD:** los de abajo, con PostgreSQL y rol reales. **Estado:** HECHO

### H1.S1 — Los cambios
**CA:** sin saber si está frenado tampoco sale. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Columnas y su bóveda | Aplican dos veces sobre `dev` y `test` sin error | `base.sh`, verificadores | HECHO · 2026-12-30: `sql/aplicar.sql` dos veces, rc=0; `sql/10_tablas/10_billetera_custodia/cuenta_billetera.sql:18` (evidencia/cierre-2026-12-30.txt) |
| H1.S1.M2 | Enterarse | Frenar, liberar, repetido, tardío y salteado; pactos | `*FrenoDeSocio*` | HECHO · 2026-12-30: `CU149NegocioFrenadoTest`, `FrenoDeSocioPactoContratoTest` PASS; `aplicacion/FrenoDelNegocio.java:73` |
| H1.S1.M3 | Pedir un retiro | Frenado 409, sin saberlo 503, nada retenido; libre, sale | `*CU149NegocioFrenado*` | HECHO · 2026-12-30: `CU149NegocioFrenadoTest`, `FrenoPorHttpTest` PASS; `aplicacion/FrenoDelNegocio.java:96` |
| H1.S1.M4 | Despachar uno ya pedido | Espera y sale al liberarse | `*CU149NegocioFrenado*` | HECHO · 2026-12-30: `CU149NegocioFrenadoTest` PASS; `aplicacion/FrenoDelNegocio.java:109` |
| H1.S1.M5 | Carrera | El freno y el retiro a la vez: o la orden es anterior y no se despacha, o se rechaza | `*CU149NegocioFrenado*` | HECHO · 2026-12-30: `CU149NegocioFrenadoTest` PASS (carrera); `infraestructura/FrenoDeSocioRepositorio.java:1` |
| H1.S1.M6 | Lo que se ve | Disponible 0,00, lo retenido aparte y sin motivo; lo cobrado después entra retenido | `*CU149NegocioFrenado*` | HECHO · 2026-12-30: `CU149NegocioFrenadoTest` PASS; `socios/aplicacion/CU148ConsultarBilleteraDeSocio.java:100` |
| H1.S1.M7 | Regresión | 0 fallas | cinco corredores y `testBarrido` | HECHO · 2026-12-30: nucleo-financiero, auditoria y `testBarrido`: 0 fallas (evidencia/cierre-2026-12-30.txt) |
