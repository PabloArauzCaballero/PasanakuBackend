> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Varios toques al pagar un QR muestran todos el mismo comprobante

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h24` (sale de `dev` 9046448f5)
- Peldaño: `TESTED` con PostgreSQL y rol reales, por HTTP dentro del servicio. Falta el recorrido con los servicios reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducido sobre `dev`: el envío que esperaba recibe AP-CU12-09, y en seis toques a la vez alguno también | `*CU12TocarVariasVeces*` | 2 de 2 fallan, [evidencia/rojo-sobre-dev.txt](./evidencia/rojo-sobre-dev.txt) |
| H1.S1.M2 | Todos reciben el mismo comprobante, con un solo cobro. Otra clave sobre un QR usado se sigue rechazando | `*CU12TocarVariasVeces*` | PASS |
| H1.S1.M3 | Regresión de `nucleo-financiero` | cinco corredores | 0 fallas |

## A medias
ninguna

## Pendiente
ninguna

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos | No cambian. Antes también se cobraba una sola vez: lo que estaba mal era la respuesta |
| Idempotencia | Diez vueltas de seis envíos a la vez: diez pagos, sesenta comprobantes |
| Cuadre | Saldo final 900,00 después de diez pagos de 10,00 sobre 1.000,00 |
| Reversa | No aplica |
| Redondeo | No hay divisiones |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- Seis toques contra los servicios reales: lo repite T2.
- El QR de una persona usa el mismo camino, sin una prueba de varios toques propia.

## Desvíos del plan
- La primera versión de la prueba fallaba por el tiempo de espera de `publicidad` y no por el QR usado. Se corrigió y se volvió a correr en rojo.

## Riesgos residuales y deuda
- Si `publicidad` tarda más que el tiempo de espera, ese envío sigue recibiendo «volvé a intentar». Es correcto: repetirlo devuelve el comprobante.

## Decisiones y ambigüedades
- Ante cualquier rechazo se busca el pago de esa misma clave, en vez de enumerar los rechazos posibles. Si no hay pago, sale el rechazo original.
- Ambigüedades: ninguna.
