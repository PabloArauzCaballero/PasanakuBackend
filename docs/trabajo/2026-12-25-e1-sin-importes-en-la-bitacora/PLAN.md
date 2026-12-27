# Plan — Ningún saldo en los registros, y el disponible solo para su dueño

- Fecha: 2026-12-25 · `plataforma/comun-web`, `nucleo-financiero` · Predecesor: #1180 · Origen: dos P3 de R1 sobre #1180
- Resultado observable: el rechazo por saldo o por límite deja en la bitácora su código, no cuánta plata tiene la persona.
- Kill-test: transferir más de lo que hay y encontrar el saldo en la salida del servicio.

## Hallazgos (leídos en el código)
- `ManejadorGlobalDeErrores.reglaDeNegocio` escribe el mensaje entero. Varios mensajes traen el saldo: AP-CU12-01, AP-CU11-01, AP-CU13-01, AP-CU16.
- Los otros casos del manejador ya escriben solo el código.
- La app elige el texto por el código y nunca muestra el del servidor (`errores_del_dinero.dart`).
- Tesorería puede acreditar la recarga de otra persona (`RecargasConProveedor.forzarConsulta`): si la frena el límite, recibe el disponible del titular.

## Diseño
Se corrige donde se escribe, no en cada mensaje: vale para todos los servicios y para los mensajes que se agreguen después.

## Alcance
- IN: el manejador común y el detalle de AP-CU40-02. OUT: los textos, que siguen yendo solo a quien pidió.
- Ambigüedades: ninguna.

## H1 — Los registros no dicen cuánta plata tiene nadie
**CA:** Dado un rechazo que lleva un importe, cuando se registra, entonces queda el código y no el importe. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — El manejador y el detalle
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Solo el código | Ni el texto ni el detalle de una regla de negocio en la bitácora; la respuesta no cambia | `*BitacoraDeErroresSinContenido*`, `*CU40CuantoQueda*` | HECHO |
| H1.S1.M2 | El disponible, a su dueño | Quien opera por otro recibe AP-CU40-02 sin detalle | `*CU40Test*` | HECHO |
| H1.S1.M3 | Regresión | 0 fallas | `comun-web`, `nucleo-financiero`, `testBarrido` | HECHO |

## Cierre 2026-12-27 (rama `claude/f1-cierre-ramas-20261227`)
Bitácora (5), CU40CuantoQueda (4) y CU40Test (13) sin fallas; comun-web (273), nucleo-financiero (2092) y testBarrido sin fallas.
