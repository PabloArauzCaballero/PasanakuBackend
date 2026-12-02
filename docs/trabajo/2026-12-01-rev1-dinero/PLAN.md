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

## H2 — Segunda vuelta: EJEC1 @ 8f47afcd
**CA:** Dado lo cambiado desde bf9f5616, cuando se reproduce cada corrección (R1-01…R1-09, EJ1-N1, CU-31, CU-25), entonces cada una tiene veredicto con evidencia en `evidencia2/`.
**DoD:** sección «Segunda vuelta» en `INFORME.md`; push; mensaje a la orquestadora.
**Estado:** HECHO

### H2.S1 — Reproducción
**CA:** salida literal por ítem. **DoD:** archivos en `evidencia2/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | R1-01 por caso de uso (svc_tarifas, 16 hilos) y por SQL directo antes/después | 1 fila después; >1 antes | `rev2-temporales-resumen.txt`, `r101-carrera-sql.txt` | HECHO |
| H2.S1.M2 | R1-02: CHECK, semillas ×2, re-siembra, VALIDATE | 23514 sin clave; semillas exit 0 | `semillas.txt` | HECHO |
| H2.S1.M3 | Barrido FOR UPDATE independiente (privilegio + RLS) | tabla por candado | `barrido-independiente.txt` | HECHO |
| H2.S1.M4 | Esquema: generación sin diff, deriva, aplicación ×2 | git status vacío; DERIVA 0 | `esquema-*.txt` | HECHO |
| H2.S1.M5 | Regresión 5 servicios | 0 FAIL | `regresion-resumen.txt` | HECHO |
| H2.S1.M6 | Nota de crédito según rol (hallazgo R2-01) | reproducido con BACKOFFICE vs RESPONSABLE_RIESGOS | `rev2-rol-nota-resumen.txt` | HECHO |
| H2.S2.M1 | INFORME + push + mensaje | rama remota actualizada | `git push` | HECHO |

## H3 — Tercera vuelta: EJEC1 @ f87d0c42
**CA:** Dado lo cambiado desde 8f47afcd (R2-01/03/04, B-36, B-39), cuando se reproduce cada punto y se corre la CI replicada, entonces cada uno tiene veredicto con evidencia en `evidencia3/`.
**DoD:** sección «Tercera vuelta» en `INFORME.md`; push; mensaje a la orquestadora.
**Estado:** HECHO

### H3.S1 — Reproducción
**CA:** salida literal por ítem. **DoD:** archivos en `evidencia3/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | CI replicada `ci_pasos.sh` | FALLOS listados | `ci_pasos.txt` | HECHO |
| H3.S1.M2 | Regresión 5 servicios `--rerun-tasks` | 0 FAIL | `regresion-resumen.txt` | HECHO |
| H3.S1.M3 | R2-01 con mi test de rol | notas=1 con RESPONSABLE_RIESGOS | `rev3-temporales-resumen.txt` | HECHO |
| H3.S1.M4 | R2-03 VALIDATE + re-aplicar | sigue validado | `r203-validate.txt` | HECHO |
| H3.S1.M5 | B-36 RLS con rol real | aislamiento + columnas + hijas | `b36-rls-expediente.txt` | HECHO |
| H3.S1.M6 | B-39 inexistente / ajena sin obligaciones | misma respuesta que ajena | `rev3-temporales-resumen.txt` | HECHO |
| H3.S2.M1 | INFORME + push + mensaje | rama remota actualizada | `git push` | HECHO |

### H3.S3 — Adenda sobre 2598aa18
**CA:** R3-01 reverificado. **DoD:** `evidencia3b/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S3.M1 | CI replicada sobre 2598aa18 | FALLOS: ninguno | `ci_pasos.txt` | HECHO |
| H3.S3.M2 | Regresión aportes/tarifas/garantía `--rerun-tasks` | 0 FAIL | `regresion-resumen.txt` | HECHO |

## H4 — Cuarta pasada: EJEC1 @ 58739ac5
**CA:** R3-02, R3-03 y R3-05 reproducidos; CI y regresión re-ejecutadas. **DoD:** `evidencia4/`, INFORME § Cuarta pasada, push. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | CI replicada | FALLOS: ninguno | `ci_pasos.txt` | HECHO |
| H4.S1.M2 | Regresión `--rerun-tasks` ×5 | 0 FAIL | `regresion-resumen.txt` | HECHO |
| H4.S1.M3 | R3-03 con svc_garantia (imputado, BACKOFFICE, ORGANIZADOR) | auto-aceptación 0 y resolutor 1 | `r303-descargo-rls.txt` | HECHO |
| H4.S1.M4 | R3-02 con mis tests | 404 en los tres casos | `rev4-r302-resumen.txt` | HECHO |
| H4.S1.M5 | INFORME + push + mensaje | rama remota | `git push` | HECHO |
