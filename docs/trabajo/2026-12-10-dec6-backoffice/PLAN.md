# Plan — dec6: filas abiertas de backoffice, cierres y correcciones

- Fecha: 2026-12-10 · Repos: PasanakuBackend · Rama: `claude/dec6-backoffice-20261210` (desde `origin/pablo/tren-20261209`, + merge de `dec5-backoffice-cierres`)
- Resultado observable: cada fila abierta de los 9 planes queda HECHO (con salida literal) o con su causa de no cierre dentro de lo permitido (iPhone/firma de Pablo en persona, parámetros sin fuente, destructivo sobre TEST/producción).
- Kill-test: `python3 -I scripts/generar_semillas.py` dos veces sin diff y `rol_permiso` de los 8 roles nuevos > 0.

## Alcance
- IN: filas A MEDIAS/TODO/BLOQUEADO de: 10-24-backoffice-correccion-y-atlas, 10-16-backoffice-carril-a, 10-16-tableros-por-rol, 10-17-acceso-por-correo-y-backoffice, dec4-backoffice, dec3-cierres, dec3-cierres-2, dec3-correcciones-a, dec3-correcciones-c.
- OUT: corridas contra TEST/producción, firma de Pablo en persona, iPhone, parámetros financieros sin fuente (97.5.4), contracciones destructivas.
- Supuestos «a confirmar con Pablo» (decisión tomada por la consigna autónoma, opción recomendada): ver REPORTE.

## H1 — Roles nuevos de Atlas con permisos (10-17 H5.S1.M1)
**CA:** Dado el catálogo sembrado, cuando se consulta `rol_permiso` de los 7 roles nuevos con equivalente declarado, entonces cada uno tiene exactamente los permisos de su equivalente y ninguno reúne funciones incompatibles (P-3, P-12).
**DoD:** `generar_semillas.py` ×2 sin diff · test de equivalencia/SoD en verde.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reparto de los 8 roles nuevos por equivalencia declarada | 7 roles = permisos del equivalente; `MERCHANT_OPERATIONS` sin permisos (comercios fuera de alcance) | `python3 -I scripts/generar_semillas.py` ×2 + `SegregacionDeFuncionesTest` 25/25 | HECHO (`evidencia/h1-roles-permisos.txt`, `evidencia/h1-segregacion.txt`) |
