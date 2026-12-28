> **AVANCE: 0 / 15 — 0,0 %.** Este trabajo sigue en la octava tanda; acá no se cerró ninguna microtarea.

# Reporte — E11: cerrar una restitución pendiente (CU-245)

- Fecha: 2026-12-28 · Plan: [PLAN.md](./PLAN.md) · Rama de origen: `claude/e11-libro-asientos-20261225-h23`
- Continúa en: [octava tanda](../2026-12-28-reversos-octava/REPORTE.md), rama `claude/f1-reversos-octava-20261228`
- Peldaño de evidencia: `WRITTEN`. El trabajo original no dejó reporte ni evidencia en disco; este lo escribió quien trajo el código.

## Completado
ninguna

## A medias
### H1, H2 y H3 (las quince microtareas)
- Qué anda: base, servicio y pantalla traídos y adaptados; compilan. `integrationTest --tests '*CU245*'` dio BUILD SUCCESSFUL antes de unir la séptima.
- Qué no anda: ninguna falla vista en CU-245; esa corrida ya no vale como evidencia final.
- Qué falta exactamente: repetir la integración con la séptima unida, esquema dos veces sobre base con volumen, specs, accesibilidad, `restituciones.e2e.ts` con capturas, y la regresión.
- Dónde quedó: en la rama de la octava, compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| A1 y A2 del plan | `DECISION_REQUIRED` | Contabilidad define las cuentas; Tesorería y Contabilidad, cómo cobra la persona |

## Evidencia
[pruebas.txt de la octava](../2026-12-28-reversos-octava/evidencia/pruebas.txt). Artifact de capturas: ninguno, no se tomaron.

## No cubierto
Todo lo listado en «Qué falta exactamente».

## Desvíos del plan
Asumir la pérdida tiene además su propia llave, apagada, hasta que el dueño decida.

## Riesgos residuales
Sin las cuentas de Contabilidad no se puede pedir ningún acto.

## Decisiones y ambigüedades
A3 y A4 siguen como supuestos del plan, a confirmar con el usuario.
