> **AVANCE: 8 / 8 — 100 %.**

# Reporte — Ninguna carga de saldo pagada se pierde (condición 123, partes d y e)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h18` (encima de #1079)
- Peldaño: `VERIFIED` contra un **doble** de la pasarela. Falta la CI del repositorio y, cuando exista, la pasarela real.

Si alguien paga el QR de una recarga sobre la hora o después de vencer, el saldo le llega igual. Lo que no se puede sumar queda en el libro y en la pantalla de Tesorería, y lo resuelven dos personas.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El defecto estaba fijado por dos pruebas: `pagoTardioNoAcredita` y `pagadoDespuesDeExpirada` exigían que la plata no llegara | `integrationTest --tests '*CU10*'` con el código nuevo | Rojas; se cambiaron junto con el criterio de CU-10 |
| H1.S1.M2 | La vencida se acredita una vez, con los topes y la fecha del día en que se pagó | `integrationTest --tests '*CU174*'` | PASS |
| H1.S1.M3 | Se pregunta cada 15 minutos hasta las 72 horas; tres réplicas a la vez preguntan una sola vez | ídem | PASS |
| H1.S2.M1 | R-BIL-42: lo recibido no se edita ni se borra, y quien propone no aprueba | ídem | PASS |
| H1.S2.M2 | Tope superado, otro importe, orden cerrada, billetera cerrándose y segundo pago: una fila y un asiento | ídem | PASS |
| H1.S2.M3 | Acreditar o anular entre dos personas, por HTTP y con `svc_nucleo_financiero` | `CU174ConRolRealTest`, `RecargasSinAcreditarWebTest` | PASS |
| H1.S3.M1 | Cuotas y recargas en la misma pantalla | `ng test`; `playwright test visual-pagos-sin-aplicar` | 1952 y 48 PASS; capturas miradas |
| H1.S4.M1 | Suites, guardias y recorrido con el servicio levantado | abajo | PASS |

## A medias
ninguna

## Pendiente
| Qué | Qué lo destraba |
|---|---|
| Recibir el aviso firmado de la pasarela en `nucleo-financiero` (partes a y b de la condición) | Sigue ahora, con doble |
| Adaptador real y conciliación con su extracto (c y f) | Que el usuario elija la pasarela |
| A dónde vuelve la plata que entró y no se puede acreditar | Decisión del usuario; no hay acción para eso |

## Evidencia
```text
nucleo-financiero: test 178 · webTest 186 · contractTest 16 · integrationTest 931 — 0 fallas
comun-pruebas:     test 70 · testBarrido 10 · integrationTest 22 — 0 fallas
backoffice:        320 archivos, 1952 pruebas — 0 fallas
```
Recorrido con el servicio real y sus trabajos programados: [evidencia/recorrido-real.txt](./evidencia/recorrido-real.txt).

**Dinero (91.6).** Una recarga de 200 que superaba el tope:
```text
PAGO CONFIRMADO       1.1.01 D200.00 H0.00 | 2.1.04 D0.00 H200.00     al cobrarla sin poder acreditarla
PAGO REVERSADO        2.1.04 D200.00 H0.00 | 1.1.01 D0.00 H200.00     reversa, al aprobar
BILLETERA CONFIRMADO  1.1.01 D200.00 H0.00 | 2.1.01 D0.00 H200.00     al saldo
```
- Idempotencia: confirmar dos veces la vencida deja el saldo en 100; la que quedó sin acreditar, repetida, deja una fila y un asiento; aprobar dos veces responde `AP-CU174-02`.
- Cuadre: «pagos por aplicar» pasó de 0 a 200 y volvió a 0. `sum(debe) = sum(haber)` del mayor: `t`.
- Redondeo: no hay divisiones.

**Seguridad (90.6).** Amenaza: que alguien de Tesorería se acredite plata, o que un cobro se sume dos veces. Control: permiso `TESORERIA_OPERAR`, dos personas en la web, en el caso de uso y en la base
(`ck_resolucion_recarga_cuatro_ojos`), y referencia del cobro única. Pruebas: 401 y 403 en las cuatro operaciones, y las de arriba. Riesgo residual: dos personas de Tesorería de acuerdo pueden acreditar un segundo pago
que no existió; queda en la bitácora y lo detecta la conciliación (f).

**Base ya existente.** El esquema se aplicó sobre una base con datos sin errores: una columna opcional y dos tablas nuevas.

- Artifact de capturas: no hay todavía; salen de `visual-pagos-sin-aplicar.e2e.ts` en la CI.

## No cubierto
- La pasarela real: todo se probó contra dobles. Un doble que tarda o que cambia de referencia no prueba al proveedor.
- Recargas en dólares: quedan registradas con `SIN_CUENTA_CONTABLE` por código, sin una prueba propia, porque la billetera puente es solo en bolivianos.
- La pantalla se probó con respuestas simuladas; el servidor, aparte y con el rol real.
- Un segundo pago solo se detecta si alguien vuelve a consultar esa orden. El aviso firmado (a) lo cubre.

## Desvíos del plan
- La recarga vencida se toma en una transacción corta y se consulta sin nada tomado, a diferencia de la consulta de las pendientes. Así una pasarela lenta no ocupa conexiones.
- La orden que ya se cobró y espera a Tesorería no pasa a vencida: sería decirle «venció» a quien pagó.
- La pantalla de #1079 se reorganizó para servir a las dos listas.

## Riesgos residuales
- **UIF:** el motor evalúa cada operación mirando hacia atrás. Un pago que entra tarde no hace reevaluar los días siguientes, y si el mes ya se informó cae en un período cerrado sin marca. Avisado a E18.
- **Topes:** si el pago es de antes de que rigiera el primer tope configurado, va a Tesorería.
- **Saldo máximo:** no se vuelve a controlar al acreditar, porque la decisión C lo exige antes de cobrar. Una recarga vencida puede dejar el saldo por encima.
- Falta una alarma para plata sin acreditar de más de 24 horas, en las dos listas.
- La persona recibe la respuesta en la app si vuelve a consultar, pero no un aviso (E12).

## Decisiones y ambigüedades
| Decisión | A quién confirmarla |
|---|---|
| 72 horas y 15 minutos, configurables | Orquestadora: provisorio hasta elegir pasarela |
| Un pago por otro importe entra por lo que se cobró, menos el costo del proveedor de esa orden | Contabilidad |
| Una billetera congelada o bloqueada por autoridad recibe la recarga, como hasta ahora; solo la cerrada o en cierre va a Tesorería | Cumplimiento |
| Contrato 3.13.0, CU-174 y R-BIL-42 | F1 |
