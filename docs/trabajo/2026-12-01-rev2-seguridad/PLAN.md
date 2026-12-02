# Plan — REV2: revisión ultra estricta de `claude/mvp-ejec2-seguridad-rls` (77e073b9)

- Fecha: 2026-12-02 · Repos: PasanakuBackend (solo lectura de producto; escritura solo en este directorio) · Predecesor: EJEC2
- Resultado observable: la orquestadora recibe un INFORME con veredicto por ítem (PASS/FAIL/BLOCKED) reproducido.
- Kill-test: un ítem del informe sin comando + salida literal.

## Alcance
- IN: revisar el diff `origin/dev...77e073b9`, reproducir tests dirigidos, regresión identidad/notificaciones, barrido con rol real, muestras.
- OUT: corregir código de producto (prohibido por encargo). Ninguna escritura fuera de `docs/trabajo/2026-12-01-rev2-seguridad/`.

## H1 — Informe de revisión
**CA:** Dado el encargo de 8 puntos, cuando termina la revisión, entonces cada punto tiene veredicto con evidencia.
**DoD:** INFORME.md en disco + push a `claude/mvp-rev2-seguridad`.
**Estado:** HECHO

### H1.S1 — Verificaciones
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Diff vs alcance y desvíos | cada archivo clasificado | `git diff --stat` | HECHO |
| H1.S1.M2 | Tests dirigidos + regresión identidad/notificaciones | salida pegada | `./gradlew …` | HECHO |
| H1.S1.M3 | Muestra ≥10 de los 48 fallos del barrido | clasificados con evidencia | barrido `-Paportaya.pruebas.rol=svc_identidad` | HECHO |
| H1.S1.M4 | Rojo sin arreglo + contraejemplo IDOR de `comoSistema` | veredicto | revert temporal + test | HECHO |
| H1.S1.M5 | TOTP/factor_mfa: DELETE vs GRANT, append-only | veredicto | grep + psql | HECHO |
| H1.S1.M6 | B-06 idempotencia, PII, plantilla APROBADA | veredicto | test + lectura | HECHO |
| H1.S1.M7 | B-05 llamadores rehecho | veredicto | grep | HECHO |
| H1.S1.M9 | Segunda vuelta sobre 9cc186fc | cada hallazgo con veredicto | regresión + rojo/verde | HECHO |
| H1.S1.M8 | Palabras del reporte vs evidencia | veredicto | lectura cruzada | HECHO |
