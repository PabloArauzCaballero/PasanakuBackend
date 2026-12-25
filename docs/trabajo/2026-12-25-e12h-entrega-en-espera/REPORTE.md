> **AVANCE: 7 / 8 — 87,5 %.** La que falta se descartó acá: la hace E17.

# Reporte — Quien espera su entrega sabe por qué no le llega (E12 · condición 62)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h8`, encima de `-h6` · Peldaño: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `aportes` avisa que un período venció sin completarse, una sola vez; no avisa con un pago QR en camino ni el mismo día del vencimiento | `PeriodosSinCompletarRepositorioTest` | PASS |
| H1.S1.M2 | `entregas` resuelve a quién le toca; no avisa si el pago ya se pidió | `EntregaEnEsperaRepositorioTest` | PASS |
| H1.S1.M3 | El pedido de pago dice de quién es y de qué período | `EntregaEnEsperaRepositorioTest` | PASS |
| H1.S2.M1–M2 | «Tu entrega está en espera» y, solo a quien esperó, «Ya se pidió el envío de tu entrega» | `AvisosDeEntregaRepositorioTest` | PASS |
| H3.S1.M1–M2 | Regresión, pactos y reporte | ver Evidencia | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1 | DESCARTADO | Lo hace E17: ya modifica esa clase en su rama |

## Evidencia
```text
servicio pruebas fallos errores salteadas
entregas 477 0 0 0
aportes 638 0 0 0
notificaciones 459 0 0 0
semilla 1 rc=0 61|190|204
semilla 2 rc=0 61|190|204
```
- **Entre servicios (regla 98.8).** `aportes` → `entregas` → `notificaciones`, por Kafka. Cada paso probado con el mismo evento dos veces.
  Si `entregas` no conoce el turno, falla y reintenta; si nunca llega, el evento queda en la cola de fallos.
- **Dinero (regla 91.6).** No mueve ni calcula importes.
- **Seguridad (regla 90).** El aviso no dice quién debe ni cuánto; en la pantalla bloqueada solo «Novedades de tu turno».
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- El recorrido con los tres servicios y Kafka levantados juntos.
- **Producción:** `entregas` recibe los turnos solo con la entrega automática encendida. Apagada, este aviso no sale.
- La pantalla de la app que muestra el estado: la hace E2.

## Desvíos del plan
- El trabajo corre cada hora de 9:20 a 19:20, no una vez por día: así un pago que estaba en camino se vuelve a mirar pronto.
- R3 encontró dos defectos y se corrigieron: un período con datos rotos frenaba a todos (ahora hay una transacción por período), y
  «en espera» podía salir después de pedido el pago si los mensajes llegaban en otro orden.
- La primera consulta comparaba una fecha con un texto y PostgreSQL la rechazó; lo encontró la prueba.

## Riesgos residuales
- Al encenderlo por primera vez salen los avisos de todos los períodos vencidos sin completar, hasta 200 por hora. El tope es sintético.
- Un período con un QR nuevo cada hora podría postergar el aviso. Es raro y se corrige solo cuando el QR vence.

## Decisiones y ambigüedades
- «Al vencer» es el día siguiente al vencimiento, sin esperar la gracia. A confirmar con la orquestadora.
- Es un aviso obligatorio, como el del orden de turnos: no se apaga con los avisos comerciales.
