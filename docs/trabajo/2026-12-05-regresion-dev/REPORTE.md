# Reporte — Regresión de dev tras #613 y #609

> **AVANCE: 4 / 8 — 50,0 %.** (parcial: etapas 4–6 en ejecución)

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/regresion-dev-20261205`
- Base: `origin/dev` @ `8a2643b8bf4d44d61c12c5904113a8b6d9a4ffe3`
- Peldaño alcanzado: etapas 1–3 `TESTED`; etapas 4–6 `UNKNOWN` (en curso).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Esquema desde cero en PG16 + semillas + dev | ver evidencia 01–03 | PASS |
| H1.S1.M2 | Segunda corrida idempotente | ver evidencia 04 | PASS |
| H1.S2.M1 | Generadores sin deriva | ver evidencia 07 | PASS |
| H1.S3.M1 | Gates fuera de :test | ver evidencia 08–09 | PASS |

## A medias
### H1.S4.M1 — Gradle por servicio
- Qué anda: en ejecución, servicio por servicio.
- Qué no anda: sin datos todavía.
- Qué falta exactamente: terminar los 16 servicios y clasificar rojos.
- Dónde quedó: script local, sin cambios de código.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S5.M1 | EN CURSO (install y lint OK; tests esperan a Gradle) | fin de H1.S4.M1 |
| H1.S6.M1 | TODO (Flutter 3.44.8 instalado) | clientes OpenAPI generados por Gradle |
| H1.S7.M1 | TODO | etapas anteriores |

## Evidencia
Ver `evidencia/`.

## No cubierto
Se completa al cierre.

## Desvíos del plan
Se completa al cierre.

## Riesgos residuales
Se completa al cierre.

## Decisiones y ambigüedades
Se completa al cierre.
