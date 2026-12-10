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

## H2 — Progreso de tutoriales en el servidor (10-24 H4.S1.M4, ADR-045)
**CA:** Dado un operador o participante con sesión, cuando guarda su avance en un tutorial y vuelve a entrar desde otro navegador, entonces lo ve; nadie lee ni escribe el de otra persona; reiniciar lo deja como si nunca se hubiera empezado.
**DoD:** esquema aplicado y deriva en cero · `ProgresoDeTutorialRepositorioTest` y `TutorialesWebTest` en verde · regresión de identidad · specs del backoffice y lint.
**Decisión tomada (a confirmar con Pablo):** se implementa lo que ya documentaba `docs/Frontend/Motor de tutoriales.md` §11; `DELETE` reinicia (`pendiente`) y no borra porque el rol del servicio no tiene DELETE.
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Modelo `progreso_tutorial` (.puml, Restricciones.md) y DDL regenerado | tabla con UQ(usuario, tutorial), CK de estado, RLS por titular | `generar_ddl.py` + `aplicar.sql` sin error | HECHO (`evidencia/h2-aplicar.txt`) |
| H2.S1.M2 | Contrato `identidad.yaml` 1.5.0 + caso de uso, repositorio y rutas | 3 operaciones, dueño de la sesión | `compileJava` | HECHO (`evidencia/h2-compila.txt`) |
| H2.S1.M3 | Pruebas: integración con rol real y RLS, web con matriz negativa | 8 + 6 en verde | `integrationTest`/`webTest` dirigidos | HECHO (`evidencia/h2-integracion-identidad.txt`, `h2-web-identidad.txt`) |
| H2.S1.M4 | Backoffice usa `AlmacenRemoto` y su spec de contrato | typecheck, 99 specs de tutoriales/ayuda y lint en verde | `yarn typecheck`, `yarn ng test`, `yarn lint` | HECHO (`evidencia/h2-front-*.txt`) |
| H2.S1.M5 | Regresión de identidad (test, webTest, integrationTest, testBarrido) | sin fallos | `evidencia/h2-regresion-2.txt`, `h2-barrido.txt`, `h2-regresion-3.txt` | A MEDIAS — Qué anda: `test` y `webTest` de identidad en verde (BUILD SUCCESSFUL, tras corregir 2 regresiones propias: `ArquitecturaTest` por `Fila` en infraestructura → movida a `dominio`, y 14 web tests sin el doble de `ProgresoDeTutoriales`) y `testBarrido` en verde. Qué no anda/falta: `integrationTest` completo de identidad lanzado (`h2-regresion-3.txt`), sin resultado todavía; al terminar, HECHO si no hay fallos. Dónde quedó: rama `claude/dec6-backoffice-20261210`, compila. |
