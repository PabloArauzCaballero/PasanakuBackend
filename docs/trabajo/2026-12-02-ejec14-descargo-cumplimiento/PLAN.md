# Plan — EJEC-14 · El descargo (CU-25) lo resuelve cumplimiento desde el backoffice (P-12)

- Fecha: 2026-12-02 · Repos afectados: PasanakuBackend (monorepo) · Rama: `claude/mvp-ejec14-descargo-cumplimiento` (desde `origin/claude/nice-mayer-29szbv`)
- Predecesor: `docs/trabajo/2026-12-01-mvp-ciclo-central/` (P-12 en INVENTARIO.md, EJ1-N2; «Decisiones de Pablo del 2026-12-02» en REPORTE.md)
- Resultado observable: un operador de cumplimiento (OFICIAL_CUMPLIMIENTO o ANALISTA_CUMPLIMIENTO) con sesión de backoffice resuelve el descargo de un expediente con `POST /incumplimientos/{id}/descargo/resolucion`; un organizador recibe 403, sin token 401.
- Kill-test: `IncumplimientosControllerWebTest` con `Sesiones.como("ORGANIZADOR","GRUPO_ADMINISTRAR")` sobre la resolución responde 200 → no está hecho.

## Hechos (descubrimiento)

- Endpoint: `servicios/garantia/src/main/java/bo/aportaya/garantia/web/IncumplimientosController.java:119` — `@Permiso("GRUPO_ADMINISTRAR")` sobre `resolverDescargo`.
- Caso de uso: `servicios/garantia/.../aplicacion/CU25DeclararIncumplimiento.java:202` — bloquea el expediente, exige descargo presentado, rechaza al imputado (AP-CU25-05), escribe la resolución con precondición (`resolverDescargo` devuelve false si ya estaba resuelto), registra la transición en `historial_estado_incumplimiento` con `ejecutado_por` y emite `garantia.descargo_resuelto` por outbox.
- Guardia: `plataforma/comun-web/.../seguridad/GuardiaDePermiso.java` — pasa si el token trae el permiso o el rol es el código; si no, 403. Sin token, 401.
- Sesión de operador: `servicios/identidad/.../web/SesionesController.java:55` — todo operador abre sesión con `rol = BACKOFFICE` (privilegiado en RLS: `fn_seg_rol_privilegiado()` en `sql/40_reglas/restricciones.sql:1659`); los permisos viajan en el token.
- RLS: `registro_incumplimiento` lectura para privilegiado/sistema/titular; `descargo_participante` UPDATE solo privilegiado/sistema; trigger R-GAR-16 impide que el imputado figure como `resuelto_por` (`sql/40_reglas/restricciones.sql:3063-3140`).
- Catálogo de permisos: **ya existe** `INCUMPLIMIENTO_RESOLVER` («Resolución de declaraciones de incumplimiento y descargos probatorios (CU-25, CU-26)», `requiere_mfa=TRUE`, CRITICO) en `seeders/minimos/10-roles-y-permisos.json` → `sql/60_semillas/10-roles-y-permisos.sql:103`, concedido hoy a `OPERATIONS_MANAGER` y `COLLECTIONS_MANAGER`. Ningún código lo exige. No se crea un permiso nuevo (regla 97.4.6).
- Generador de semillas: `python3 scripts/generar_semillas.py` (JSON → SQL). Patrón de revocación re-ejecutable: bloque `sql` con `DELETE FROM rol_permiso` (P-3) al final del JSON.
- Backoffice: ninguna operación del portal llama `resolverDescargo` (solo aparece en el catálogo generado `operaciones.json`, que toma `permiso` de `security` del OpenAPI y hoy da `REQUIERE_SESION` para 390 de 399 operaciones). No hay cliente que regenerar.
- Tests existentes: `IncumplimientosControllerWebTest` (capa web, CU mockeado), `CU25RolRealTest` (integración, rol real `svc_garantia` + RLS), `CU25Test`, `CU25RechazosTest`.

## Alcance

- IN: `@Permiso` del endpoint; concesión de `INCUMPLIMIENTO_RESOLVER` a los roles de cumplimiento y retiro de la concesión a OPERATIONS_MANAGER y COLLECTIONS_MANAGER en el JSON fuente + SQL regenerado; descripción y 401/403 del contrato OpenAPI de `resolverDescargo`; tests web (matriz negativa) e integración (rol real + RLS + rastro de auditoría).
- OUT: step-up MFA en el acto (el permiso tiene `requiere_mfa=TRUE`; el endpoint no pide evidencia MFA y agregarla rompe el contrato — se registra como deuda); pantalla del backoffice para resolver descargos (no existe; no se crea); `declararIncumplimiento` (sigue con GRUPO_ADMINISTRAR); RLS (no cambia: ya es coherente con la decisión).
- Ambigüedades registradas:
  - A1 «rol CUMPLIMIENTO» → supuesto: los roles del departamento CUMPLIMIENTO que resuelven expedientes, `OFICIAL_CUMPLIMIENTO` y `ANALISTA_CUMPLIMIENTO` (mismo reparto que `VERIFICACION_RESOLVER`). No `SUPERVISOR_CUMPLIMIENTO` ni `PUNTO_RECLAMO`. Confirmar con Pablo.
  - A2 «el descargo lo resuelve CUMPLIMIENTO» → supuesto: exclusivo; se retira `INCUMPLIMIENTO_RESOLVER` de OPERATIONS_MANAGER y COLLECTIONS_MANAGER (cobranza resolviendo la defensa contra su propia cobranza es conflicto de funciones). Reversible borrando el DELETE. Confirmar con Pablo.
  - A3 «plazo de descargo cumplido antes de resolver» → supuesto: la etapa de descargo está cumplida cuando el imputado presentó su descargo (uno por expediente, no se amplía); sin descargo presentado no se resuelve (AP-CU25-02). La resolución de un expediente sin descargo con plazo vencido es otro flujo, no este endpoint. Confirmar con Pablo.

## H1 — Cumplimiento resuelve el descargo; el organizador no
**CA:** Dado un expediente con descargo presentado, cuando un operador de cumplimiento lo resuelve desde el backoffice, entonces queda resuelto con su rastro (historial con `ejecutado_por`, `resuelto_por`, evento outbox); cuando lo intenta un organizador, un participante u otro operador sin el permiso, recibe 403 sin efecto; sin token, 401.
**DoD:** `./gradlew :servicios:garantia:test --tests '*IncumplimientosControllerWebTest' --tests '*CU25*'` en verde (salida pegada) · semillas aplicadas dos veces sin cambios en la segunda · REPORTE.md.
**Estado:** A MEDIAS — 11/11 microtareas HECHO; el hito no pasa a HECHO porque los gates `testBarrido` y `spotlessCheck` del módulo siguen en rojo por deuda de la base `d0e7323aa` (los arregla EJEC-17, PASS en REV-14, todavía no integrada en nice-mayer). Re-verificado tras el merge del 2026-12-02 (H1.S5.M4)

### H1.S1 — Autorización del endpoint
**CA:** El endpoint exige `INCUMPLIMIENTO_RESOLVER` y la matriz negativa responde 403/401.
**DoD:** test web en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `@Permiso("INCUMPLIMIENTO_RESOLVER")` en `resolverDescargo` + tests web: cumplimiento 200; organizador (GRUPO_ADMINISTRAR) 403; operador BACKOFFICE sin el permiso 403; participante 403; sin token 401; en los rechazos el caso de uso no se invoca | todos los casos responden lo esperado | `./gradlew :servicios:garantia:test --tests '*IncumplimientosControllerWebTest'` → BUILD SUCCESSFUL | HECHO (`evidencia/H1-S1-M1-webTest.txt`, 14/14) |
| H1.S1.M2 | Contrato OpenAPI: descripción con el permiso y respuestas 401/403 en `resolverDescargo`; versión 1.3.0 → 1.3.1 | el contrato compila (generación OpenAPI en el build) | `./gradlew :servicios:garantia:compileJava` → BUILD SUCCESSFUL | HECHO (`evidencia/H1-S1-M2-compileJava.txt`) |

### H1.S2 — Catálogo de roles y permisos
**CA:** OFICIAL_CUMPLIMIENTO y ANALISTA_CUMPLIMIENTO tienen `INCUMPLIMIENTO_RESOLVER`; OPERATIONS_MANAGER y COLLECTIONS_MANAGER ya no; la segunda aplicación no cambia nada.
**DoD:** generador + aplicación ×2 + consulta de verificación.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | JSON fuente: concesiones nuevas + bloque DELETE re-ejecutable; regenerar SQL con `scripts/generar_semillas.py` | el SQL generado contiene las concesiones y el DELETE; el generador no deja otras diferencias | `python3 scripts/generar_semillas.py && git diff --stat sql/` → solo `sql/60_semillas/10-roles-y-permisos.sql` | HECHO (`evidencia/H1-S2-M1-diff-sql.txt`) |
| H1.S2.M2 | Esquema + semillas aplicados dos veces en una base descartable; verificación de deriva y de la matriz | 1ª y 2ª aplicación sin error; consulta devuelve exactamente los dos roles de cumplimiento; la 2ª corrida inserta/borra 0 | `psql -f sql/aplicar.sql` ×2 + `SELECT r.codigo FROM rol_permiso …` (salida en `evidencia/`) | HECHO (`evidencia/H1-S2-M2-*.txt`) |

### H1.S3 — Integración con RLS y rol real
**CA:** con `svc_garantia` y la sesión que tiene un operador de cumplimiento (`app.rol=BACKOFFICE`), la resolución se guarda con rastro; con la sesión de un organizador (`app.rol=ORGANIZADOR`) el expediente no es visible y no se escribe nada; sin descargo no se resuelve.
**DoD:** `CU25RolRealTest` en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Test: cumplimiento resuelve con rol real; historial con `ejecutado_por` = operador, `resuelto_por` = operador, evento `garantia.descargo_resuelto` en outbox | asserts verdes | `./gradlew :servicios:garantia:integrationTest --tests '*CU25ResolucionPorCumplimientoTest' --tests '*CU25RolRealTest'` | HECHO (`evidencia/H1-S3-integrationTest.txt`, 13/13) |
| H1.S3.M2 | Test: organizador con rol real no ve el expediente («no existe») y el descargo sigue PRESENTADO; sin descargo presentado no se resuelve (AP-CU25-02) | asserts verdes | ídem | HECHO (`evidencia/H1-S3-integrationTest.txt`) |

### H1.S4 — Regresión del módulo
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Suite de garantía completa | 0 fallos | `./gradlew :servicios:garantia:test` → BUILD SUCCESSFUL | HECHO: test 41/41, webTest 55/55, integrationTest 108/108 (`evidencia/H1-S4-M1-regresion.txt`); gates testBarrido y spotlessCheck en rojo por archivos que esta rama no toca (deuda de la base) |

### H1.S5 — Relevo c (EJEC-14c): R14-01 e integración con la base actual
**CA:** la rama integra `origin/claude/nice-mayer-29szbv` sin cambiar nada de `docs/trabajo/2026-12-01-mvp-ciclo-central/`; la réplica de CI no tiene fallos causados por esta rama.
**DoD:** `git diff origin/claude/nice-mayer-29szbv...HEAD -- docs/trabajo/2026-12-01-mvp-ciclo-central/` vacío · `ci_pasos.sh` → `FALLOS: ninguno` · gates de garantía corridos tras el merge.
**Estado:** HECHO (`evidencia/H1-S5-ci-pasos.txt`: `FALLOS: ninguno`)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S5.M1 | `git merge --no-ff origin/claude/nice-mayer-29szbv`; el conflicto en el REPORTE del coordinador se resuelve con la versión de la base (revierte R14-01) | la carpeta del coordinador es idéntica a la base | `git diff origin/claude/nice-mayer-29szbv...HEAD -- docs/trabajo/2026-12-01-mvp-ciclo-central/ \| wc -l` → `0` | HECHO (merge `3e290ee86`, `evidencia/H1-S5-M1-diff-coordinador.txt`) |
| H1.S5.M2 | Regenerar Postman y catálogo de operaciones desde `garantia.yaml` 1.3.1 (derivados del contrato que esta rama cambió; atiende en parte R14-04) | los generadores no dejan diff | pasos «contratos · Postman» y «contratos · Catalogo de operaciones» de `ci_pasos.sh` → `exit=0` | HECHO (`evidencia/H1-S5-M2-derivados.txt`, exit=0 ×2) |
| H1.S5.M3 | `CU25ResolucionPorCumplimientoTest`: SQL de las aserciones en text block (sin `"SELECT…" +`), sin cambiar la consulta ni la aserción | `verificar_seguridad.py` sin FALLA de patrones prohibidos | `python3 scripts/verificar_seguridad.py` → `exit 0` + integrationTest de la clase en verde | HECHO (`evidencia/H1-S5-M3-seguridad.txt`: exit 0; `CU25ResolucionPorCumplimientoTest` 4/4) |
| H1.S5.M4 | Gates y regresión de garantía tras el merge | test/webTest/integrationTest en verde; testBarrido y spotlessCheck en el estado que traiga la base | `./gradlew :servicios:garantia:test webTest integrationTest testBarrido spotlessCheck --continue` (salida en `evidencia/H1-S5-M4-gates.txt`) | HECHO (`evidencia/H1-S5-M4-gates.txt`: 41/55/108 en verde; testBarrido y spotless en rojo igual que la base, solo archivos ajenos) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Docker no corre (Testcontainers) | sin integración | arrancar Docker Desktop; si no, simular según regla 65 y declarar |
| Otros servicios corren Gradle en la misma máquina | timeouts espurios | un build a la vez (CLAUDE.md) |
| Bases ya sembradas conservan la concesión vieja (DO NOTHING) | OPERATIONS/COLLECTIONS seguirían resolviendo | DELETE re-ejecutable en la semilla (patrón P-3) |
