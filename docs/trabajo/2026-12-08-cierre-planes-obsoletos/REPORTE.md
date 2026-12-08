# Reporte — Cerrar lo que no sirve y no dejar entrar lo que rompe

> **AVANCE: 5 / 5 — 100 %.** Corrección: recarga-simulada NO se cierra en bloque. La recarga funciona en TEST, pero el plan tiene 28 faltas reales, la principal el asiento en el mayor.

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `pablo/plataforma/cierre-planes-obsoletos`
- Peldaño de evidencia alcanzado: `DISCOVERED` para las decisiones (son de docs); la regresión de `dev` está en `2026-12-08-auditoria-cierres-nube`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | recarga-simulada: veredicto fila por fila con prueba | gradle (116 tests) + recarga en vivo | 7 HECHO, 18 DESCARTADO, 2 A MEDIAS, 28 TODO |
| H1.S1.M4 | Billetera BOB sembrada para las cuentas sintéticas A y B | `sembrar_test.sh` ×2 | 2 filas, 2.a corrida «cambios: 0» |
| H1.S1.M5 | Recarga en vivo en TEST | `node vivo/m6.mjs` + psql | acredita una vez; sin asiento en el mayor |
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
- El primer cierre de recarga-simulada (48 DESCARTADO en bloque) estuvo mal: Pablo avisó que la recarga ya estaba hecha (CORR-A). Se revirtió y se decidió fila por fila, con prueba.
- La semilla también restituyó en TEST un factor MFA que la semilla declara y que faltaba (factores activos 6 → 7).

## Riesgos residuales
- **El mayor contable está vacío en TEST** (`asiento_contable` = 0 filas). Los saldos cuadran a nivel billetera, pero ningún total se puede sacar del mayor como pide la regla 91.1.5. No es de hoy; queda como recarga-simulada H3.S1.M3.
- Los otros planes grandes abiertos (rediseño bancario, plan de correcciones, campaña) son trabajo vivo: no se descartaron.

## Decisiones y ambigüedades
- Criterio de «no sirve»: no pasó de planificación y otro plan entregó su resultado. Confirmar con Pablo si quiere aplicar el mismo criterio a otros planes.
