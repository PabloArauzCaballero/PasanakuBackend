# Reporte — dec6: filas abiertas de backoffice, cierres y correcciones

> **AVANCE: 6 / 6 — 100,0 %.** (microtareas HECHO / total del plan `2026-12-10-dec6-backoffice`. Las filas de los 9 planes de origen que siguen A MEDIAS se listan abajo.)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-backoffice-20261210` (desde `origin/pablo/tren-20261209` + merge de `dec5-backoffice-cierres`)
- Peldaño de evidencia alcanzado: `TESTED` en identidad (tests dirigidos con base real y rol real) y backoffice (specs, typecheck, lint). Ninguna fila subió a `VERIFIED`: no se recorrió contra TEST ni con navegador.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 (origen 10-17 H5.S1.M1) | Los 7 roles nuevos de Atlas con equivalente heredan sus permisos; `MERCHANT_OPERATIONS` sin permisos | `generar_semillas.py` ×2 + `SegregacionDeFuncionesTest` | PASS 25/25 (`evidencia/h1-*.txt`) |
| H2.S1.M1–M4 (origen 10-24 H4.S1.M4) | Progreso de tutoriales en el servidor y backoffice contra él | `integrationTest` 8/8, `webTest` 6/6, `yarn ng test` 99/99, `yarn typecheck`, `yarn lint` | PASS (`evidencia/h2-*.txt`); regresión de identidad: `integrationTest` 365/0 fallos, `test`, `webTest`, `testBarrido` OK |

## A medias
(ver plan; se completa al cierre)

## Pendiente
(ver plan)

## Evidencia
`docs/trabajo/2026-12-10-dec6-backoffice/evidencia/`

## No cubierto
Nada se corrió contra TEST ni en navegador real; sin capturas por viewport y tema (95.7).

## Desvíos del plan
Ninguno todavía.

## Riesgos residuales
El reparto de permisos de los roles de Atlas (D6) quedó confirmado por Pablo 2026-12-10; el modelo del progreso de tutoriales sigue como supuesto a confirmar con Pablo/Seguridad.

## Decisiones y ambigüedades
- D6: los 7 roles nuevos heredan los permisos de su equivalente declarado; `MERCHANT_OPERATIONS` queda sin permisos (comercios fuera de alcance). **Confirmado por pablo 2026-12-10.**
- ADR-045: se implementó el contrato de `Motor de tutoriales.md` §11; reiniciar deja la fila en `pendiente` (el rol no tiene DELETE). A confirmar con Pablo.
