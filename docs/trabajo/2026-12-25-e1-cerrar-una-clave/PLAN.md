# Plan — Saber si una operación de plata se hizo, y que ya no se pueda hacer

- Fecha: 2026-12-25 · `nucleo-financiero` y `aportes` · Predecesor: `…-h46` · Origen: condición 194 (PRODUCCIÓN), contrato acordado con E2, E9 y E3
- Resultado observable: quien mandó un retiro, una transferencia o un pago y no recibió respuesta pregunta con la misma clave y recibe «se hizo, y así terminó» o «no se hizo y ya no se va a hacer».
- Kill-test: la app recibe «no se hizo», y el pedido original, demorado en la red, entra después y mueve plata.

## Hallazgos (leídos en el código)
- Todas las operaciones de `nucleo-financiero` toman el mismo candado antes de buscar su clave: `BloqueoDeIdempotencia.tomar`, un candado consultivo de PostgreSQL por operación, dueño y clave.
- La unicidad ya está en la base: `uq_retiro_idem` y `uq_tx_idem`.
- Pagar por QR a una persona y transferir usan el mismo alcance; pagar a un negocio, otro.
- El filtro de idempotencia de `comun-web` está apagado en los dos servicios: usar la misma clave en la cabecera del cierre no choca con él (precisión de E9).

## Diseño
1. Cerrar toma **el mismo candado** que la operación. Si la encuentra hecha, la devuelve. Si no, anota la clave como cerrada. La carrera la decide la base, y cerrar nunca gana sobre algo ya hecho.
2. Toda operación mira esa marca con el candado tomado: cerrada, 409 `AP-CU00-06`, definitivo. Además lo decide la base sola: los disparadores de las dos puntas toman un mismo candado antes de mirar, así que ningún camino que olvide el del servicio deja una clave cerrada **y** hecha (R-BIL-60; en `aportes`, R-BIL-61).
3. Si el candado está ocupado, la operación está corriendo: 409 `AP-CU00-02`, y se pregunta de nuevo. No espera.
4. Preguntar cierra. La app recién pregunta pasados 60 segundos.
5. `HECHA` quiere decir que existió: con `estado` RECHAZADA o REVERSADA la plata volvió. Trae importe y moneda del servidor.
6. Una clave ajena contesta igual que una que no existe: solo se mira y se cierra en lo propio.
7. Las marcas no se editan, no se borran ni se purgan.

## Alcance
- IN: retiro, transferencia y pago por QR de una persona; retiro de un negocio; pago de una cuota (`aportes`).
- OUT: la compra (la resuelve E3 con su consulta) y la recarga (no saca plata).
- Ambigüedades: ninguna. Códigos y reglas los dio F1.

## H1 — Se sabe cómo terminó
**CA:** Dado un pedido sin respuesta, cuando se pregunta por su clave, entonces la respuesta es definitiva y nada la contradice después. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — El núcleo
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La marca en la base | Una por clave; no se edita ni se borra; una operación con la clave cerrada no entra ni escribiendo directo | `*CU11CerrarClave*` | HECHO |
| H1.S1.M2 | Cerrar la de una persona | Hecha, cerrada, en curso y ajena; el envío tardío da AP-CU00-06 y no mueve nada | `*CU11CerrarClave*` | HECHO |
| H1.S1.M3 | La carrera | Cerrar y operar a la vez, muchas veces: nunca «cerrada» y hecha | `*CU11CerrarClave*` | HECHO |
| H1.S1.M4 | El retiro de un negocio | Ídem, con su permiso | `*CU149CerrarClave*` | HECHO |

### H1.S2 — La cuota y el cierre
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Pagar una cuota | Ídem en `aportes` | `*CU21CerrarClave*` | HECHO |
| H1.S2.M2 | El corte de 20 segundos en la cuota (R7) | Vencido, no queda pago; repetir lo hace una vez | `*CU21TopeDeDuracion*` | DESCARTADO: esta rama no tiene el tope (#1170); va en una propia, encima de él |
| H1.S2.M3 | Los códigos, escritos | 02, 03, 04 y 05 en el ADR-046 | `git grep AP-CU00-06` | HECHO |
| H1.S2.M4 | Regresión | 0 fallas | `nucleo-financiero`, `aportes`, `auditoria`, `testBarrido` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La app pregunta antes de tiempo | Anula un pedido que estaba por entrar; no mueve plata | 60 segundos, y el texto lo dice |

## Cierre 2026-12-27 (rama `claude/f1-cierre-ramas-20261227`)
17 pruebas de CerrarClave sin fallas; regresión de nucleo-financiero (2092), aportes (899), auditoria (518) y testBarrido sin fallas. El envío tardío responde AP-CU00-06 (AP-CU00-05 ya estaba tomado en dev).
