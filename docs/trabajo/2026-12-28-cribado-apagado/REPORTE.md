# Reporte — Unir el cribado de personas contra listas, apagado

> **AVANCE: 0 / 8 — 0 %.**

- Fecha: 2026-12-28 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/f1-cierre-dinero-20261227
- Peldaño: compila. No está verificado; trabajo detenido por orden del dueño. No fusionar.

## Completado
ninguna

## A medias
### H1.S1.M1 — Etapa base (hasta 68cf945347)
- Qué anda: unión resuelta, esquema aplicado y sembrado sobre base nueva, compileJava y compileTestJava con código 0.
- Qué no anda: la verificación con pruebas no está completa.
- Qué falta exactamente: dejar en verde las suites de los servicios tocados, testBarrido y verificar_*.py; revisar la semántica de comparación de documentos con quien revise (una expectativa de CotejoDeCribadosTest se actualizó a la condición 125).
- Dónde quedó: en esta rama, un solo commit de unión.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 freno (hasta 98b038c395, con 49cfa68de2) | TODO | orden de seguir |
| H1.S1.M3 encendido, bandeja y resto (hasta 2db18f79d6) | TODO | orden de seguir |
| H1.S1.M4 renumerar R-UIF-23 y R-UIF-25 | TODO | M3 |
| H1.S2.M1 a M4 verificación | TODO | S1 |

## Evidencia
compileJava compileTestJava: código 0 (antes del último ajuste de una prueba).

## No cubierto
Todo lo posterior a la compilación.

## Desvíos del plan
ninguno

## Riesgos residuales
La etapa base sola no debe desplegarse.

## Decisiones y ambigüedades
La comparación de documentos sigue la condición 125 del trabajo de origen. A confirmar por el dueño del producto.
