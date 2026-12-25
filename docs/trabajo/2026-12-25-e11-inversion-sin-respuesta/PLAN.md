# Plan — Lo apartado para invertir no vuelve solo mientras el aliado no responda (E11, condición 150)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: R-BIL-39 (el rescate devuelve capital propio)
- Rama: `claude/e11-libro-asientos-20261225-h16`, sobre la cabeza de #1169 (8c647da7f). Para PRODUCCIÓN: es requisito para reabrir inversiones, hoy cerradas.
- Resultado observable: una orden enviada al aliado termina de una sola forma, confirmada y cobrada o rechazada y liberada. Mientras no se
  sepa, la persona ve «estamos confirmando tu inversión» y Tesorería la ve con su antigüedad.
- Kill-test: hoy, una retención de inversión con más de 30 días vuelve sola al saldo con la orden todavía abierta.

## Hallazgos
- `RetencionRepositorio.vencerLasCaducadasDevolviendo` exceptúa el retiro y no la inversión.
- El titular puede cerrar su propia retención de inversión por el endpoint genérico: `cerrar` solo excluye las compras a un aliado.
- `CU122ConfirmarPosicion.avanzar` corre al ordenar o cuando la persona lo pide. Ningún trabajo vuelve a consultar una orden sin respuesta.
- Al confirmar el aliado nace la posición y el débito queda como instrucción aparte: puede haber una inversión confirmada sin cobrar.

## Alcance
- IN: `nucleo-financiero` (la retención), `inversiones` (consulta, cobro antes de confirmar, revisión de Tesorería, alarma), backoffice.
- OUT: reabrir inversiones; la app (hoy no tiene pantallas de inversión: el mensaje viaja en el contrato); cuentas contables que faltan;
  adjuntar el archivo del comprobante (se guarda su número o referencia).
- Ambigüedades: la salida de una orden que el aliado nunca contesta es una decisión provisoria de la orquestadora; la confirma el usuario
  antes de reabrir. Quién la resuelve: dos personas distintas con `TESORERIA_OPERAR` (Tesorería y Finanzas), hasta que se decida otro cargo.

## Cambios al plan
- Que el titular no cierre su retención ya lo resolvió T1 (ff6ff2ec8) en la ruta: acá queda además en la base (H1.S1.M2).
- `INVERSION_OPERAR` lo tienen los participantes: no sirve para resolver órdenes ajenas. Se usa `TESORERIA_OPERAR`.
- Se agregó descartar un pedido de cierre: sin eso, uno equivocado trababa la orden para siempre.

- Revisión de R1: se autoriza recién un minuto después del pedido, y un cobro rechazado por saldo no deja trabada la orden.

## Despliegue
`nucleo-financiero` va **antes** que `inversiones`. Al revés: `inversiones` ya no confirma sin cobrar, pero núcleo todavía deja vencer lo
apartado a los 30 días; una orden que espere más que eso queda sin plata que cobrar. Con inversiones cerradas no pasa, y no hay que
reabrirlas hasta que estén los dos. Antes de desplegar se corre `evidencia/retenciones-vencidas-con-orden-abierta.sql`: tiene que dar 0.

## H1 — La plata apartada espera a la orden
**CA:** Dada una orden sin respuesta, cuando pasan 29, 30, 31 días o más, entonces el importe sigue apartado y nadie salvo `inversiones`
lo suelta. **DoD:** pruebas con PostgreSQL y rol real. **Estado:** HECHO
### H1.S1 — nucleo-financiero
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La retención de una orden de inversión no vence, tampoco las que ya existen | Días 29, 30 y 31: sigue vigente y se puede cobrar | `*CU13RetencionDeInversion*` | HECHO |
| H1.S1.M2 | El titular no la cierra; `inversiones` sí | Rechazo al titular, en el servicio y en la base | la misma | HECHO |

## H2 — No hay inversión confirmada sin cobro
**CA:** Dado un aliado que confirma, cuando el libro no cobra, entonces no nace la posición y no hay rendimiento.
**DoD:** pruebas. **Estado:** HECHO
### H2.S1 — inversiones
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Confirmada por el aliado, primero se cobra y después nace la posición | Libro caído: sin posición; al volver, una posición y un débito | `*CU122*` | HECHO |
| H2.S1.M2 | Un trabajo consulta las órdenes abiertas con espera creciente y tope | No consulta antes de tiempo; dos réplicas, una consulta | `*CU122OrdenesSinRespuesta*` | HECHO |
| H2.S1.M3 | La persona ve «estamos confirmando tu inversión» | Mensaje en los estados sin respuesta | la misma | HECHO |

## H3 — Lo que no se resuelve lo ve y lo cierra Tesorería
**CA:** Dada una orden con más de 24 h sin respuesta, cuando dos personas la resuelven con el comprobante del aliado, entonces se cobra y
confirma, o se libera completa, una sola vez. **DoD:** pruebas. **Estado:** HECHO
### H3.S1 — inversiones y backoffice
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Lista por antigüedad, con permiso y bitácora | 401 y 403; sin datos de la persona más que su identificador | web e integración | HECHO |
| H3.S1.M2 | Pedir y autorizar son dos personas, con comprobante | La misma persona, rechazo en servicio y base | `*CU122ResolverSinRespuesta*` | HECHO |
| H3.S1.M3 | Si el aliado contesta mientras tanto, gana su respuesta | La resolución pendiente se cierra sin efecto | la misma | HECHO |
| H3.S1.M4 | Una confirmación que llega después de liberar queda como diferencia | No se debita ni se confirma | la misma | HECHO |
| H3.S1.M5 | Función para la alarma de 24 h | Cuántas y desde cuándo, sin importes | prueba y E6 | HECHO |
| H3.S1.M6 | Pantalla de Tesorería | Cuatro estados, sin permiso no entra, capturas miradas | suites del backoffice | HECHO |

## H4 — Cierre
**CA:** 0 fallos y reportado. **DoD:** suites, esquema desde test y dev, REPORTE. **Estado:** HECHO
### H4.S1 — Regresión
**CA:** el del hito. **DoD:** la fila. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Regresión de los dos servicios y del backoffice | 0 fallos | suites | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El aliado de hoy es un simulador | El comportamiento real puede ser otro | El contrato del puerto dice qué significa cada respuesta; se declara |
| `inversiones` cambia también en #1105 | Conflictos | Se une cuando entre |
