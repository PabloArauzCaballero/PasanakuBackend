> **AVANCE: 7 / 7 — 100,0 %.**

# Reporte — Transferir dice la verdad cuando no puede, y un aviso si cambia la cuenta del negocio

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h9`, sobre #1052
- Peldaño de evidencia: `TESTED`, por HTTP y con el rol real de la base; `grupos` es un doble declarado

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Si no se pudo comprobar el alias, se dice eso (AP-CU12-19) y no que el destino no existe | `*ResolverDestino*`, `*HechosPorHttpAlias*` | PASS |
| H1.S1.M2 | Transferirse a una misma se rechaza antes de confirmar (AP-CU12-21) | `*CU12TransferenciaConfirmada*` | PASS |
| H1.S1.M3 | Importe cero: AP-CU12-22. Un concepto con caracteres de control: 400 en ese campo | `*CU12TransferenciaConfirmada*` | PASS |
| H1.S1.M4 | Una transferencia que dice qué cuota paga se rechaza (AP-CU12-23) sin mover nada (condición 79) | `*CU12Test*` | PASS |
| H1.S1.M5 | Sale un aviso cuando se registra o cambia la cuenta donde cobra un negocio, sin número ni titular | `*CU149CuentaDelNegocio*` | PASS |
| H1.S1.M6 | A un grupo no se le transfiere (AP-CU12-24), ni confirmada (condición 83). Consulta para las viejas en `docs/operacion/transferencias-a-grupos-sin-cuota.md` | `*CU12TransferenciaConfirmada*` | PASS |
| H1.S1.M7 | Regresión: `nucleo-financiero` 1.268 pruebas y `auditoria` 315, 0 fallas | los cinco corredores | PASS |

Salida: `evidencia/pruebas.txt`.

## A medias
ninguna.

## Pendiente
ninguna microtarea.

## Dinero (regla 91.6)
| Punto | Dónde se ve |
|---|---|
| Asientos | Este cambio no agrega ni cambia ninguno: solo rechaza antes de mover. El asiento de transferencias entre personas sigue siendo una decisión abierta |
| Idempotencia | Ocho envíos iguales a la vez: una transferencia y los ocho la ven. Repetir la clave de una transferencia a un grupo hecha antes devuelve la original |
| Cuadre | Los rechazos dejan los dos saldos como estaban; la transferencia suma cero |
| Reversa | No aplica: ningún rechazo mueve plata |
| Redondeo | No hay divisiones |

## Entre servicios (regla 98.8)
- Saltos: `nucleo-financiero` → `grupos`, el alias, que ya existía. Si no contesta, no se transfiere y se dice.
- Contrato 3.1.0 de `nucleo-financiero`: la forma no cambia. `GRUPO` y `obligacionId` quedan, obsoletos, para que un cliente viejo reciba el motivo y no un 400.
- Evento nuevo: `nucleo_financiero.cuenta_de_negocio_registrada`. Se retira `nucleo_financiero.obligacion_pagada`: nadie lo consumía.

## Seguridad (regla 90.6)
- Amenaza: que una app vieja, o un pedido armado a mano, meta plata en un pozo sin imputarla. Control: se rechaza en la ruta y otra vez dentro del caso de uso (`CU12TransferirSaldo`), que también usa el pago por QR.
- Amenaza: que alguien cambie la cuenta donde cobra un negocio sin que el negocio se entere. Control: el evento de aviso. El envío es de E3 y E12.

## No cubierto
- La consulta de las transferencias viejas no se corrió contra datos reales: la corre D1.
- La app sigue ofreciendo «Grupo» hasta que E2 lo retire. Mientras tanto, la persona ve el mensaje del rechazo.
- Kafka y los servicios reales juntos.

## Desvíos del plan
- La condición 83 se agregó con el trabajo empezado (H1.S1.M6).

## Riesgos residuales
- Las transferencias viejas a grupos siguen ahí hasta que Tesorería las resuelva.

## Decisiones y ambigüedades
- Rechazar la transferencia a un grupo es una decisión provisional de la orquestadora, que la informa al usuario.
