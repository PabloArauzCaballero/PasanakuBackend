# Reporte — EJEC-17 · Gates `testBarrido` y `spotlessCheck` de garantía en verde

> **AVANCE: 3 / 6 — 50,0 %.** Línea base tomada: `testBarrido` y `spotlessJavaCheck` en ROJO (confirmado); regresión 41/49/104 en verde. Correcciones en curso.

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec17-gates-garantia` (base `origin/claude/nice-mayer-29szbv` `70dc90d7c`)
- Peldaño de evidencia alcanzado: línea base `DISCOVERED` con salidas pegadas; correcciones sin escribir.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | PostgreSQL 16 local en 127.0.0.1:5433 con `00-arranque.sql` + `sql/aplicar.sql` (lo pide `generateJooq`) | `psql ... -f sql/aplicar.sql` | PASS exit 0 (`evidencia/H1-S1-M1-base-local.txt`) |
| H1.S1.M2 | Gates antes: `testBarrido` FAILED (`CU25RolRealTest.java 366 lineas (limite 300)`), `spotlessJavaCheck` FAILED (5 archivos) | `./gradlew :servicios:garantia:testBarrido :servicios:garantia:spotlessCheck --continue` | Rojo confirmado (`evidencia/antes-gates.txt`) |
| H1.S1.M3 | Regresión antes: test 41, webTest 49, integrationTest 104, 0 fallos | `./gradlew :servicios:garantia:test webTest integrationTest --continue` | BUILD SUCCESSFUL (`evidencia/antes-regresion.txt`) |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M1 | TODO | — |
| H1.S2.M2 | TODO | — |
| H1.S3.M1 | TODO | — |

## Evidencia
```text
$ ./gradlew :servicios:garantia:testBarrido :servicios:garantia:spotlessCheck --continue   (ANTES)
BarridoTest > tamano-archivo: ningun archivo llega a 300 lineas FAILED
    Expecting empty but was: ["test/java/bo/aportaya/garantia/CU25RolRealTest.java  366 lineas (limite 300)"]
2 tests completed, 1 failed
> Task :servicios:garantia:testBarrido FAILED
> Task :servicios:garantia:spotlessJavaCheck FAILED
BUILD FAILED in 22s
```
- `evidencia/antes-gates-sin-base.txt`: primera corrida sin base local (generateJooq: conexión rechazada a 5433).

## No cubierto
Ninguno todavía.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- Conflicto posible con EJEC-7b (moneda) en garantía: lista de archivos tocados abajo.

## Archivos tocados en `servicios/garantia`
Ninguno todavía.

## Decisiones y ambigüedades
- Ver PLAN A1, A2.
