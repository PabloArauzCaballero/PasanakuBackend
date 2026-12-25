# Reporte — #883/#864 al día con dev: solo `saldo-del-pozo`

> **AVANCE: 6 / 6 — 100 %.**

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-corr-h3-20261210`
- Peldaño: `TESTED` (pruebas dirigidas y regresión de los dos servicios en verde, local). Falta el CI del PR y el
  despliegue con la cuenta de servicio real para `VERIFIED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.M1–M6 | La rama queda = dev + saldo-del-pozo | ver `evidencia/resultados.txt` | PASS |

## A medias
ninguna

## Pendiente
ninguna dentro del alcance.

## Evidencia
Ver `evidencia/resultados.txt` y los extractos `evidencia/*.txt`. Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Sin credencial `APORTES_SERVICIO_*` en el entorno, aportes no pregunta y el cuadre sigue diciendo `SIN_MAYOR`
  (como hoy con `SaldoDelPozoNoDisponible`). La llamada real servicio a servicio en TEST no se ejercitó.
- Traza con correlationId entre aportes y nucleo-financiero (regla 98.8.5): no ejercitada.

## Desvíos del plan
Lo que la rama traía de pago automático, disolución, desembolso automático, cobro QR y tarifas se descartó: dev ya lo
tiene con otra implementación (trenes 3 y 5) y la versión de la rama no compilaba contra dev.

## Riesgos residuales
- Rol nuevo `SERVICIO_APORTES`: hay que aprovisionar su cuenta en identidad y cargar `APORTES_SERVICIO_*` en TEST.
- `aportaya.servicios.credencial-obligatoria` no se mapea en aportes: sin credencial, aportes arranca igual (falla
  cerrado en la lectura), para no romper el despliegue actual.

## Decisiones y ambigüedades
- Saldo del pozo = solo `SALDO_GRUPOS` (H3.S1.M5 original); la «masa» de dev usa además `POZO_GRUPO`. Confirmar con Pablo.
- Contrato `nucleo-financiero` 2.0.0 → 2.1.0 (operación nueva, compatible).
