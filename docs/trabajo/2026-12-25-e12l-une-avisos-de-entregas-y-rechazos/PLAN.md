# Plan — Un solo PR para «entrega en espera» y «plata que no llegó»

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesores: `2026-12-25-e12h-entrega-en-espera` y `2026-12-25-e12k-plata-que-no-llego`
- Resultado observable: los avisos de los dos trabajos conviven, y un pago automático que falla no avisa todos los días
- Kill-test: `LecturaDeMovimientosTest` en rojo, o la segunda siembra inserta filas

## Alcance
- IN: unir `-h8` (e861b3659) y `-h11` (717309504); respetar `avisar` en `aportes.aporte_compensado`
- OUT: encender el pago automático (E1); los avisos del descargo (`-h9`)
- Ambigüedades registradas: ninguna

## H1 — Las dos ramas unidas
**CA:** dadas las dos ramas, cuando se unen, entonces no se pierde ningún aviso. **DoD:** suites y controles en verde. **Estado:** HECHO
### H1.S1 — Unión
**CA:** todas las filas y pruebas de ambas. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir la semilla fila por fila | la segunda siembra no cambia nada | `sembrar.sql` dos veces → mismos conteos | HECHO |
| H1.S1.M2 | Con `avisar: false` no se avisa; sin el campo, sí | tres casos | `LecturaDeMovimientosTest.aporteRechazadoSinAviso` → verde | HECHO |
| H1.S1.M3 | Regresión de los cuatro servicios | 0 fallos | suites completas | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Entra antes que `-h6` | arrastra sus cambios | el PR se abre después de `-h6` |
