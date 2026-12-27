# Plan — Reembolsar un recargo por mora también descuenta el fondo de garantía

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Rama: `claude/e6-observabilidad-proveedores-20261225-h5` · Predecesor: #1002 (va apilada sobre él)
- Resultado observable: al reembolsar un recargo, el saldo del fondo en `garantia` baja igual que su billetera en `nucleo-financiero`.
- Kill-test: cobrar un recargo de Bs 25, reembolsarlo con CU-19 y comparar los dos saldos.

## Alcance
- IN: `nucleo-financiero` (`ConsumoDeReembolsos` avisa lo que aplicó), `garantia` (lo consume), el pacto entre los dos, y un diagnóstico de solo lectura.
- OUT: `aportes` (CU-19 no cambia), corregir datos.

## Hechos (con ruta)
| Hecho | Dónde |
|---|---|
| CU-19 no mira el tipo de la obligación: acepta un `RECARGO_MORA` | `CU19ReembolsarPago.solicitar`, `PagoReembolsable` |
| Núcleo debita la cuenta a la que fue el cobro (el fondo) y no publica nada | `ConsumoDeReembolsos.procesar` |
| `garantia` no escucha ningún evento de reembolso | `servicios/garantia/.../consumo/` |
| Admite varios reembolsos parciales del mismo pago | `PagoRepositorio.reembolsadoDe` |
| El recargo ya tiene clave única por transacción original | `IngresoAlFondo.claveDelRecargo` |

## Decisiones
| Decisión | Por qué |
|---|---|
| Avisa núcleo, no `aportes` | Núcleo es quien mueve la plata; si el reembolso espera por falta de saldo, el fondo tampoco debe bajar todavía |
| Si el recargo no llegó, se anota con los datos del aviso | Es el mismo hecho con la misma clave: cuando llegue el suyo, no suma otra vez. Sin tabla ni reintentos |

## H1 — El fondo se entera del reembolso
**CA:** Dado un recargo cobrado, cuando se reembolsa entero o en partes, antes o después de anotarse, entonces el fondo queda igual que su billetera.
**DoD:** pruebas con PostgreSQL y rol real, y el recorrido con los tres servicios y Kafka. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducirlo con servicios reales | La billetera baja y el fondo no | recorrido sobre el código actual | HECHO |
| H1.S1.M2 | Núcleo publica `reembolso_aplicado` | Un aviso por reembolso, en la misma transacción | `CUConsumoDeReembolsosTest` | HECHO |
| H1.S1.M3 | Garantía lo descuenta en cualquier orden | Mismo saldo en todo orden, repetido o a la vez | `CUReembolsoDeRecargoTest` | HECHO |
| H1.S1.M4 | Pacto productor y consumidor | Los dos lados leen el mismo ejemplo | pruebas de contrato | HECHO |
| H1.S1.M5 | Consulta de fondos ya afectados | Encuentra uno sembrado y no marca los sanos | consulta corrida | HECHO |
| H1.S1.M6 | Recorrido con servicios reales, ya arreglado | Los dos saldos coinciden | recorrido | HECHO |
| H1.S1.M7 | Guardias, reporte y PR | Todo en verde | guardias | HECHO |
| H1.S1.M8 | El destino sale de la billetera que recibió el cobro (R1, P1) | El recargo de quien esperó no toca el fondo | pruebas en los dos servicios y recorrido | HECHO |
| H1.S1.M9 | Impedir la reversa de un reembolso (R1, P2) | AP-CU14-01 y nada se mueve | `CUReembolsoDeRecargoTest` | HECHO |

SIMULACION-65: no aplica doble: se usa la dependencia real. Casos `aceptado` (reembolso total y parcial), `limite` (antes que el recargo, repetido, a la vez) e `invalido` (otra moneda, más que el recargo).
