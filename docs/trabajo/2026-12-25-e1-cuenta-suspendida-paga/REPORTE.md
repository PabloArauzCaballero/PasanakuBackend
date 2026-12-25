> **AVANCE: 6 / 6 — 100 %.**

# Reporte — Con la cuenta suspendida se puede ver y pagar la propia cuota

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h21`, encima de #1060 (8b516fd6e)
- **Preparado, sin fusionar: espera la decisión del usuario.** Peldaño: `TESTED`; falta el recorrido con los servicios reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Código AP-SEG-02 para la cuenta suspendida, sin decir el motivo; AP-SEG-01 no cambia | `*GuardiaDeRestriccion*` | PASS |
| H1.S1.M2 | Ve sus participaciones, el detalle de su grupo y sus cuotas; `aportes` ya puede preguntarle a `grupos` si la cuota es suya | `*CuentaSuspendida*`, `*ObligacionesDelParticipante*`, `*GruposSolicitudes*` | PASS |
| H1.S1.M3 | El desafío se abre solo para PAGO_CUOTA; los demás propósitos, AP-SEG-02 | `*SesionesStepUpWeb*` | PASS |
| H1.S1.M4 | Retirar, transferir, recargar y retener: AP-SEG-02. Una prueba por servicio fija la lista exacta de lo abierto | `*CuentaPropiaWeb*`, `*CuentaSuspendida*` | PASS |
| H1.S1.M5 | Regresión: identidad 995, aportes 680, grupos 810 | cinco corredores | 0 fallas |
| H1.S1.M6 | `CUENTA_SUSPENDIDA_PAGA_CON_SALDO` (encendido) y `CUENTA_SUSPENDIDA_PAGA_POR_QR` (apagado); si falta o no dice `true`, la ruta queda cerrada | `*GuardiaDeRestriccion*` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt) y [evidencia/regresion.txt](./evidencia/regresion.txt). Sin cambio visual.

## No cubierto
- El pago completo de una persona suspendida con los servicios reales y la app (lo ofreció E2).
- Que una billetera congelada rechace el débito ya tenía sus pruebas en `nucleo-financiero`; no se repitieron.

## Desvíos del plan
- Se sumaron los dos interruptores (pedido de la orquestadora) y `consultarEstadoDelParticipante` (pedido de E2: la app lo usa para llegar a la cuota).

## Riesgos residuales y deuda
- El contrato OpenAPI todavía no nombra AP-SEG-02: se escribe cuando se decida, con el número de versión que dé F1.
- Pagar por QR existe hoy solo como simulación, en `local` y `test`: su interruptor abre esas dos rutas. La del QR real se suma cuando exista.
- La app trata hoy todo 403 igual: E2 y E17 tienen que leer el código nuevo.

## Decisiones y ambigüedades
- **A confirmar con el usuario:** si una persona suspendida puede ver y pagar su cuota.
- **A confirmar con el usuario:** si no tiene saldo tampoco puede pagar, porque recargar no se abrió. Cargar saldo sigue cerrado.
- El código AP-SEG-02 está propuesto a E2 y E17.
