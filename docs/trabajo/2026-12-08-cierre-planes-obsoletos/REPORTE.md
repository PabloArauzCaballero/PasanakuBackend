# Reporte — Cerrar lo que no sirve y no dejar entrar lo que rompe

> **AVANCE: 3 / 3 — 100 %.**

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `pablo/plataforma/cierre-planes-obsoletos`
- Peldaño de evidencia alcanzado: `DISCOVERED` para las decisiones (son de docs); la regresión de `dev` está en `2026-12-08-auditoria-cierres-nube`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | recarga-simulada-hexagonal cerrado: 48 DESCARTADO con motivo | `plan_status.py` | 1 HECHO, 54 DESCARTADO, 0 abiertas |
| H1.S1.M2 | #770 rechazado por romper el contrato de cobro | `gh pr view 770` | CLOSED |
| H1.S1.M3 | Nada de lo que está en `dev` necesita revertirse | auditoría + #780 | ver auditoría |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
#770: ck_pago_canal / ck_intento_pago_canal → (BILLETERA_MOVIL, QR_INTEROPERABLE)
      aportes.yaml EntradaCobro.canal enum → 7 valores (BILLETERA_MOVIL, COMPENSACION_INTERNA, EFECTIVO_AL_ORGANIZADOR,
      FONDO_GARANTIA, QR_INTEROPERABLE, TARJETA, TRANSFERENCIA_BANCARIA). TEST: aportes.pago 0 filas.
```

## No cubierto
- Lo bueno de #770 (CHECK `>= 0` en montos de grupos) se perdió al cerrarlo. Hay que rehacerlo desde el modelo y sin tocar los canales hasta que exista la versión nueva del contrato.

## Desvíos del plan
ninguno

## Riesgos residuales
- Los otros planes grandes abiertos (rediseño bancario, plan de correcciones, campaña) son trabajo vivo: no se descartaron.

## Decisiones y ambigüedades
- Criterio de «no sirve»: no pasó de planificación y otro plan entregó su resultado. Confirmar con Pablo si quiere aplicar el mismo criterio a otros planes.
