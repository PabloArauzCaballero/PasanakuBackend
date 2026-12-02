# Reporte — REV-7 · Revisión de EJEC-7 (importe con moneda)

> **AVANCE: 39 / 39 — 100 %.** Quinta pasada (EJEC-7b `16450ae1`): **FAIL** — R7-19 Alta introducida (organizador hereda moneda) + R7-20/21/22 Altas que ya existían o son una decisión sin registrar; ejecutable en verde (2079/2079, ci 15/15, sumas rojo→verde). Cuarta pasada (`6e035c79`): **PASS con observaciones** — R7-14..17 cerrados; 0 Bloqueante/Alta/Media; R7-18 Baja nueva. Tercera vuelta (`8f48d8ce`, B-47): **PASS con observaciones** — 0 Bloqueante/Alta/Media, R7-14 Baja + 3 Info. Segunda vuelta (`845f4682`): **PASS con observaciones** — R7-01..11 cerrados y re-verificados; abierto 0 Bloqueante/Alta/Media, R7-05b (preexistente) + 2 Info. Primera vuelta (`2119b2aa`): FAIL. Detalle en [INFORME.md](./INFORME.md).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-rev7-moneda` (solo docs)
- Peldaño de evidencia de esta revisión: cada veredicto con salida reproducida en esta sesión (`evidencia/`).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.M1 | Diff vs alcance clasificado | `git diff --stat origin/dev...2119b2aa` | PASS · INFORME §1 |
| H1.M2 | Regresión 738/738 reproducida | `./gradlew :servicios:nucleo-financiero:test webTest integrationTest` | PASS · `evidencia/R2-regresion.txt` |
| H1.M3 | Compatibilidad: modelos regenerados inspeccionados | `./gradlew :servicios:nucleo-financiero:generarClientes` exit 0 | PASS condicionado · INFORME §3 |
| H1.M4 | Dos monedas → AP-CU51-07 | test en la regresión | PASS |
| H1.M5 | JOIN de reversos | DDL + `pg_class.relrowsecurity` | PASS |
| H1.M6 | Mutante BOB + 3 propios | `evidencia/R6-mutantes.txt` | PASS (4/4 muertos) |
| H1.M7 | Esquema dev→rama ×2 | `psql -f sql/aplicar.sql` | FAIL parcial (R7-05, R7-09) |
| H1.M8 | CI catálogo de operaciones | `generar_catalogo_operaciones.py` + diff | FAIL confirmado (+3 rojos más) |
| H1.M9 | Muestra del barrido | `sed -n` por línea | PASS 7/7 |
| H1.M10 | Palabras vs evidencia | lectura cruzada | FAIL (R7-06) |
| H1.M11 | INFORME, REPORTE, push, aviso | `git push` | ver commit |
| H2.M1..M8 | Segunda vuelta: CI (6d, 6i, operaciones, postman, ddl, 12, f0–f2) en verde, esquema ×2 + CHECK, 739/739, vitest 427/427 y 1434/1434, mutante sin CHECK muerto | ver `evidencia/segunda-vuelta/` | PASS |
| H3.M1..M8 | Tercera vuelta B-47: rojo→verde (6 FAIL→12/12), falla a mitad = rollback total, concurrencia 5/5, R-AUD-15 sobre duplicados (aborta atómico), evento compatible (garantia 9/9), 745/745, CI python exit 0 | ver `evidencia/tercera-vuelta/` | PASS |
| H4.M1..M6 | Cuarta pasada: adopción adversarial A/B/C (C → R7-18), bloques DO con duplicados reales, 11/11, 750/750 --rerun-tasks, ci_pasos FALLOS: ninguno | ver `evidencia/cuarta-pasada/` | PASS |
| H5.M1..M6 | Quinta pasada EJEC-7b: esquema ×2 sin deriva, rojo→verde de las 2 sumas, 2079/2079 en 6 servicios, ci 15/15, revisión estática con 2 subagentes y Altas re-verificadas | ver `evidencia/quinta-pasada/` | FAIL (R7-19..22) |

## A medias
ninguna

## Pendiente
ninguna (las correcciones R7-01..R7-11 son de la rama EJEC-7, no de esta revisión)

## Evidencia
Índice en INFORME.md. Datos sintéticos; ningún dato personal en las salidas.

## No cubierto
Tercera vuelta: datos reales de TEST (reversos sin contra-asiento, duplicados previos), consumidor de `aportes` (no existe), CU-14 por HTTP de punta a punta.
Segunda vuelta: Flutter/Dart (sin SDK; sin consumidor Dart de estos modelos), E2E del backoffice, despliegue en TEST.
vitest real (arnés ajv equivalente), compilación Dart (sin SDK), integración real con `aportes`, 500 por HTTP de R7-05, UI.

## Desvíos del plan
Se agregaron verificaciones no pedidas pero necesarias: pasos de CI 6d y 6i y la prueba de contrato del simulado.

## Riesgos residuales
El arnés del simulado puede diferir del spec real en detalles de `resolver`; el resultado (clave requerida ausente) no depende de ellos.

## Decisiones y ambigüedades
Severidad Alta (no Bloqueante) para los rojos de CI: se corrigen regenerando derivados, sin cambiar lógica. Confirmar con la orquestadora.
