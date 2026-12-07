> **AVANCE: 3 / 3 — 100,0 %.** H1.S1.M3 cerrada: OSV-Scanner pasa en dev con la excepción presente (`evidencia/ci-osv-dev.txt`); en el PR #592 el job se había salteado por filtro de rutas.

# Reporte — Triage de GHSA-549f-4rpc-3rw9 (spring-web 6.2.19)

- Fecha: 2026-12-04 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/osv-ghsa-549f` · Peldaño: TESTED

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Sin `EscapedErrors`, escape HTML ni motores de vistas en producción; `ManejadorGlobalDeErrores:188` lee `BindingResult` y responde JSON | `git grep` (ver evidencia) | exit 1, sin coincidencias · `evidencia/aplicabilidad.txt` |
| H1.S1.M2 | El barrido detecta `EscapedErrors`, `setDefaultHtmlEscape` y `defaultHtmlEscape` | `./gradlew :plataforma:comun-pruebas:testBarrido --tests '*SpringSinSuperficieVulnerableBarridoTest'` | verde (exit 0); con la mutación, rojo (exit 1) |
| H1.S1.M3 | Excepción con motivo e `ignoreUntil` en `.github/osv-scanner.toml` | job OSV-Scanner en dev con la excepción presente | PASS — success en 4fa1a02c0 (job 146313709034) · `evidencia/ci-osv-dev.txt` |

## A medias

ninguna

## Pendiente
ninguno

## Evidencia
`evidencia/aplicabilidad.txt`, `evidencia/barrido-verde.txt`, `evidencia/barrido-mutacion-rojo.txt`.

## No cubierto
El análisis cubre `servicios/` y `plataforma/` (backend). Los fronts no usan Spring.

## Desvíos del plan
El barrido corre en `testBarrido`, no en `test`: la tarea `test` excluye `*BarridoTest`.

## Riesgos residuales
Arreglo open source solo en Spring 7.0.9: la excepción vence el 2026-12-21, junto con las H17. La migración a Spring Boot 4 tiene que llegar antes.

## Decisiones y ambigüedades
La excepción sigue la política AMB-9 (MEDIUM, sin ruta de explotación, ≤ 30 días) y la renovación de las H17 por decisión de Pablo del 2026-11-21.
