> **AVANCE: 2 / 3 — 66,7 %.** H1.S1.M3 está A MEDIAS hasta que el CI del PR confirme que OSV-Scanner pasa.

# Reporte — Triage de GHSA-549f-4rpc-3rw9 (spring-web 6.2.19)

- Fecha: 2026-12-04 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/osv-ghsa-549f` · Peldaño: TESTED

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Sin `EscapedErrors`, escape HTML ni motores de vistas en producción; `ManejadorGlobalDeErrores:188` lee `BindingResult` y responde JSON | `git grep` (ver evidencia) | exit 1, sin coincidencias · `evidencia/aplicabilidad.txt` |
| H1.S1.M2 | El barrido detecta `EscapedErrors`, `setDefaultHtmlEscape` y `defaultHtmlEscape` | `./gradlew :plataforma:comun-pruebas:testBarrido --tests '*SpringSinSuperficieVulnerableBarridoTest'` | verde (exit 0); con la mutación, rojo (exit 1) |

## A medias
### H1.S1.M3 — Excepción en `osv-scanner.toml`
- Qué anda: la entrada está escrita, con motivo, evidencia e `ignoreUntil = 2026-12-21`, la misma fecha que las H17.
- Qué no anda: todavía no se vio pasar el job de OSV-Scanner.
- Qué falta exactamente: el CI del PR en verde.
- Dónde quedó: `claude/osv-ghsa-549f`, compila.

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
