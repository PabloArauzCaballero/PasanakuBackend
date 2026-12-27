> **AVANCE: 0 / 13 — 0 %.**

# Reporte — Mora, tope del recargo por grupo y grupo perfecto

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-g3-mora-20261227` · Base: `b192dbb85`
- Destino: la tanda siguiente a la del domingo. Peldaño de evidencia: `IMPLEMENTED`; las pruebas de integración están corriendo.

## Qué hace cada pieza
1. **Expediente solo a quien debe (R-GAR-30, R-GAR-31).** El aviso de mora entra a una cola propia de `garantia`, una fila por cuota. El
   expediente se abre, se le vuelve a preguntar a `aportes` y recién entonces se avisa y se muestra. Guarda la moneda de lo que se debía.
2. **Tope del recargo por grupo (R-GRP-24).** Cada grupo fija su tope al crearse, en su moneda, hasta 100. Sin tope propio rige el de la
   política general, leído en la moneda del grupo. La tasa y el límite de la cuota (R-GRP-22) no cambian.
3. **Grupo perfecto.** Un ciclo que cierra con un descargo abierto queda pendiente y se revisa cada hora hasta que el expediente se cierre.
