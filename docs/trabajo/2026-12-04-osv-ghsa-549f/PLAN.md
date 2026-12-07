# Plan — Triage de GHSA-549f-4rpc-3rw9 (spring-web 6.2.19, XSS vía EscapedErrors)

- Fecha: 2026-12-04 · Repos: PasanakuBackend · Predecesor: excepciones H17 de `.github/osv-scanner.toml`
- Resultado observable: el job de dependencias (OSV-Scanner) de `dev` vuelve a verde con una excepción justificada y con fecha, y un barrido que falla si el código empieza a usar el mecanismo vulnerable.
- Kill-test: si algún código de producción usa `EscapedErrors` o renderiza errores de binding en HTML, la excepción no corresponde.

## Alcance
- IN: análisis de aplicabilidad, entrada en `.github/osv-scanner.toml` y ampliación de `SpringSinSuperficieVulnerableBarridoTest`.
- OUT: migración a Spring Boot 4 / Spring Framework 7 (único arreglo open source: 7.0.9; 6.2.20 es solo con soporte comercial), que ya está planificada.

## H1 — Excepción justificada
**CA:** Dado el aviso GHSA-549f-4rpc-3rw9, cuando corre OSV-Scanner, entonces no bloquea, porque hay una excepción con motivo verificado y fecha de revisión ≤ 30 días, y el barrido impide que la superficie aparezca.
**DoD:** `./gradlew :plataforma:comun-pruebas:test --tests '*SpringSinSuperficieVulnerableBarridoTest'` en verde; `rg` sin usos de producción; CI del PR en verde.
**Estado:** HECHO (falta el CI del PR)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Aplicabilidad: buscar `EscapedErrors`, escape HTML y motores de vistas | 0 usos de producción | `git grep` en `evidencia/aplicabilidad.txt` | HECHO — exit 1, sin usos |
| H1.S1.M2 | Agregar `EscapedErrors` y `setDefaultHtmlEscape` al barrido | el test falla si aparece | test en verde + prueba de mutación | HECHO — `barrido-verde.txt` exit 0; `barrido-mutacion-rojo.txt` exit 1 |
| H1.S1.M3 | Excepción en `osv-scanner.toml` | entrada con motivo y `ignoreUntil` | CI del PR | HECHO — entrada en `.github/osv-scanner.toml` (#592, mergeado); en el PR el job OSV se salteó por filtro de rutas, así que se verifica en dev: OSV-Scanner success en 4fa1a02c0 con la excepción presente · `evidencia/ci-osv-dev.txt` |
