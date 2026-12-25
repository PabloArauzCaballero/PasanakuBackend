> **AVANCE: 7 / 7 — 100 %.**

# Reporte — Con la cuenta suspendida se puede ver y pagar la propia cuota

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h21`, encima de #1060 (8b516fd6e)
- **Preparado, sin fusionar: espera la decisión del usuario.** Peldaño: `TESTED`; falta el recorrido con los servicios reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Código AP-SEG-02 para la cuenta suspendida, sin decir el motivo; AP-SEG-01 no cambia | `*GuardiaDeRestriccion*` | PASS |
| H1.S1.M2 | Con el interruptor, ve sus participaciones y sus cuotas; `aportes` ya puede preguntarle a `grupos` si la cuota es suya | `*CuentaSuspendida*`, `*ObligacionesDelParticipante*`, `*GruposSolicitudes*` | PASS |
| H1.S1.M3 | El desafío se abre solo para PAGO_CUOTA; los demás propósitos, AP-SEG-02 | `*SesionesStepUpWeb*` | PASS |
| H1.S1.M4 | Retirar, transferir, recargar y retener: AP-SEG-02. Una prueba por servicio fija la lista exacta de lo abierto | `*CuentaPropiaWeb*`, `*CuentaSuspendida*` | PASS |
| H1.S1.M5 | Regresión: identidad 995, aportes 680, grupos 810 | cinco corredores | 0 fallas |
| H1.S1.M6 | `CUENTA_SUSPENDIDA_PAGA_CON_SALDO`, encendido. Si falta o no dice `true`, la ruta queda cerrada. El de QR se sacó junto con sus rutas | `*GuardiaDeRestriccion*` | PASS |
| H1.S1.M7 | Quedan solo las lecturas que hacen falta para saber qué se paga (`listarMisParticipaciones`, `listarMisObligacionesAbiertas`, `consultarMiObligacion`), detrás de `CUENTA_SUSPENDIDA_VE_SUS_CUOTAS`, **apagado por omisión, también en TEST**. El detalle del grupo, el estado del participante y el pago simulado por QR se cerraron (A-4) | `*CuentaSuspendida*`, `*ObligacionesDelParticipante*`, `*GruposSolicitudes*` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt) y [evidencia/regresion.txt](./evidencia/regresion.txt). Sin cambio visual.

## No cubierto
- Las pruebas de integración no se repitieron después del último recorte, que solo toca la capa web. Una prueba de `nucleo-financiero` superó los 5 s con la máquina cargada y pasó sola.
- El pago completo de una persona suspendida con los servicios reales y la app (lo ofreció E2).
- Que una billetera congelada rechace el débito ya tenía sus pruebas en `nucleo-financiero`; no se repitieron.

## Desvíos del plan
- Se sumaron los interruptores y se recortó la lista de lecturas (pedidos de la orquestadora).
- La primera versión dejaba abierto ver las cuotas sin interruptor. La orquestadora aclaró que eso sigue sin decidirse.

## Riesgos residuales y deuda
- El contrato OpenAPI todavía no nombra AP-SEG-02: se escribe cuando se decida, con el número de versión que dé F1.
- La app usaba el estado del participante y el detalle del grupo para llegar a la cuota: si se enciende «ver», E2 tiene que llegar solo con las tres lecturas.
- La app trata hoy todo 403 igual: E2 y E17 tienen que leer el código nuevo.

## Decisiones y ambigüedades
- Pagar la cuota con saldo ya está decidido (CU-134, D-6). **A confirmar con el usuario:** si puede ver sus cuotas y grupos en la app. Mientras esté apagado, la app no le muestra qué pagar.
- **A confirmar con el usuario:** si no tiene saldo tampoco puede pagar, porque recargar no se abrió. Cargar saldo sigue cerrado.
- El código AP-SEG-02 está propuesto a E2 y E17.
