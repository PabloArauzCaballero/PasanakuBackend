# Plan — REV1: revisión estricta de EJEC1 (dinero e idempotencia)

- Fecha: 2026-12-01 · Repos afectados: PasanakuBackend (solo docs en `claude/mvp-rev1-dinero`) · Predecesor: EJEC1 `claude/mvp-ejec1-dinero-idempotencia` @ `bf9f5616`
- Resultado observable: la orquestadora recibe un `INFORME.md` con veredicto por ítem (B-01, cada tabla de B-02, esquema, contrato, reporte), reproducido con comandos y salidas literales.
- Kill-test: un ítem del INFORME con veredicto sin comando + salida pegada.

## Alcance
- IN: revisar `git diff origin/dev...bf9f5616`; reproducir tests dirigidos, regresión de 5 servicios, idempotencia (serie y ≥8 hilos), colisión de clave, NULL en UNIQUE, deriva/DDL/2.ª aplicación, contrato, reporte.
- OUT: corregir código de producto (solo se reporta). Tests temporales no se commitean.
- Ambigüedades: ninguna propia; se evalúan A1–A4 de la ejecutora.

## H1 — Informe de revisión
**CA:** Dado el diff de EJEC1, cuando se reproduce cada afirmación, entonces cada ítem tiene PASS/FAIL/BLOCKED con evidencia.
**DoD:** `INFORME.md` escrito con evidencia en `evidencia/`; push a `claude/mvp-rev1-dinero`.
**Estado:** HECHO

### H1.S1 — Reproducción y análisis
**CA:** cada verificación pedida (1–9) tiene salida literal.  **DoD:** archivos en `evidencia/`.  **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Diff por archivo vs alcance | cada archivo clasificado | `git diff --name-only` en evidencia | HECHO |
| H1.S1.M2 | Tests dirigidos | salida pegada | `gradlew ... --tests` | HECHO |
| H1.S1.M3 | Regresión 5 servicios en serie | salida pegada | `gradlew :servicios:<s>:test webTest integrationTest` | HECHO |
| H1.S1.M4 | Idempotencia SQL serie + 8 hilos y NULL | 1 fila por clave; NULL duplica | script psql en evidencia | HECHO |
| H1.S1.M5 | Esquema: 2.ª generación y aplicación, deriva | exit 0 ×2, diff vacío | `generar_ddl.py`, `psql -f aplicar.sql` ×2 | HECHO |
| H1.S1.M6 | Contrato OpenAPI / errores | generación y lectura | `generarApi` | HECHO |
| H1.S2.M1 | INFORME + REPORTE + push | archivos en rama remota | `git push` | HECHO |
