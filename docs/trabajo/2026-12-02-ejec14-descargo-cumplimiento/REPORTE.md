# Reporte — EJEC-14 · El descargo (CU-25) lo resuelve cumplimiento (P-12)

> **AVANCE: 6 / 7 — 85,7 %.**

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec14-descargo-cumplimiento`
- Peldaño de evidencia alcanzado: semillas `VERIFIED` (base real descartable); capa web `TESTED` (compileJava + webTest en verde, sesión de nube); integración con rol real + RLS `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S2.M1 | `INCUMPLIMIENTO_RESOLVER` pasa a OFICIAL_CUMPLIMIENTO y ANALISTA_CUMPLIMIENTO en el JSON fuente; DELETE re-ejecutable retira OPERATIONS_MANAGER y COLLECTIONS_MANAGER; SQL regenerado | `python3 scripts/generar_semillas.py` + `git diff --stat -- sql/ seeders/` | PASS — solo los dos archivos de roles (`evidencia/H1-S2-M1-diff-sql.txt`) |
| H1.S1.M1 | `resolverDescargo` exige `INCUMPLIMIENTO_RESOLVER`: cumplimiento 200; organizador (GRUPO_ADMINISTRAR) 403; BACKOFFICE sin el permiso 403; participante imputado 403; rol sin permisos 403; sin token 401; los 8 casos existentes de debido proceso siguen en verde | `./gradlew :servicios:garantia:webTest --tests '*ResolucionDeDescargoWebTest' --tests '*IncumplimientosControllerWebTest'` | PASS 14/14 + 3 de ReclamoEnCurso, BUILD SUCCESSFUL (`evidencia/H1-S1-M1-webTest.txt`) |
| H1.S1.M2 | Contrato `garantia.yaml` 1.3.1 (permiso, P-12, 401/403) genera y compila | `./gradlew :servicios:garantia:compileJava` | PASS exit 0 (`evidencia/H1-S1-M2-compileJava.txt`) |
| H1.S3.M1 | Con `svc_garantia` y `app.rol=BACKOFFICE` (operador de cumplimiento) el descargo se resuelve con rastro: historial con `ejecutado_por`, `resuelto_por`, evento `garantia.descargo_resuelto` en outbox; segunda resolución no cambia la primera | `./gradlew :servicios:garantia:integrationTest --tests '*CU25ResolucionPorCumplimientoTest' --tests '*CU25RolRealTest'` | PASS 4/4 (`evidencia/H1-S3-integrationTest.txt`) |
| H1.S3.M2 | Con rol real el organizador no ve el expediente («no existe», descargo sigue PRESENTADO); sin descargo presentado no se resuelve (AP-CU25-02); los 9 casos previos de `CU25RolRealTest` (RLS, R-GAR-16, concurrencia) siguen en verde | ídem | PASS 9/9 + 4/4, BUILD SUCCESSFUL |
| H1.S2.M2 | Esquema aplicado ×2 sin error; siembra ×2; base vieja simulada → la nueva siembra borra las 2 concesiones viejas y la 3ª corrida no toca nada; 0 huérfanos, 0 duplicados, ORGANIZADOR sin el permiso; `verificar_boveda.py` TODO OK | `psql -f sql/aplicar.sql` ×2, `sembrar.sql` ×2, `matriz.sql` | PASS (`evidencia/H1-S2-M2-semillas.txt`, `-esquema-x2.txt`, `-verificar_boveda.txt`) |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S4.M1 | TODO | regresión `./gradlew :servicios:garantia:test webTest integrationTest testBarrido` + `spotlessCheck` tras cerrar los A MEDIAS |

## Evidencia
- `evidencia/H1-S3-integrationTest.txt` — integración con Testcontainers (postgres:16 desde `mirror.gcr.io` por el 429 de Docker Hub; `TESTCONTAINERS_RYUK_DISABLED=true`).
- `evidencia/H1-S1-M1-webTest.txt` — matriz web (nube, 2026-12-02).
- `evidencia/H1-S1-M2-compileJava.txt` — generación OpenAPI + compilación.
- Entorno de nube: Docker Hub respondió `429 Too Many Requests` a `docker pull postgres:16`; la base para `generateJooq` es un PostgreSQL 16 local (`/usr/lib/postgresql/16/bin`, 127.0.0.1:5433) con `despliegue/compose/init/00-arranque.sql` + `sql/aplicar.sql` (exit 0).
- `evidencia/H1-S2-M1-diff-sql.txt` — diff de seeders y sql.
- `evidencia/H1-S2-M2-semillas.txt` — siembra ×2, base vieja simulada, DELETE 1+1, tercera corrida DELETE 0/INSERT 0 0, matriz final (2 roles de cumplimiento, 176 filas, 0 huérfanos, 0 duplicados).
- `evidencia/H1-S2-M2-esquema-x2.txt`, `evidencia/H1-S2-M2-verificar_boveda.txt` (TODO OK).

## No cubierto
- Los tests web corren con el caso de uso mockeado: prueban la guardia, no la persistencia. La persistencia/RLS la cubre H1.S3 (integración).
- Step-up MFA en el acto: `INCUMPLIMIENTO_RESOLVER` tiene `requiere_mfa=TRUE` y el endpoint no pide evidencia MFA (deuda; agregarlo cambia el contrato).
- No existe pantalla/operación del backoffice que llame `resolverDescargo`: no había cliente que regenerar. `operaciones.json` toma `permiso` de `security` del OpenAPI (390/399 = REQUIERE_SESION); no se regeneró.
- La bóveda `docs/CasosDeUso/CU-25 ...md` (Actores: «quien decide es el grupo o el organizador») queda desactualizada frente a P-12; fuera de alcance, anotado.

## Desvíos del plan
- Los tests nuevos van en archivos nuevos (`ResolucionDeDescargoWebTest`, `CU25ResolucionPorCumplimientoTest`) en vez de ampliar los existentes: `testBarrido` bloquea archivos ≥300 líneas (`CU25RolRealTest` ya tiene 366).
- Sesión detenida por el coordinador (corría en la Mac de Pablo, no en la nube).

## Riesgos residuales
- Hasta correr los tests, el cambio de `@Permiso` está en `WRITTEN`.
- Bases ya sembradas: OPERATIONS_MANAGER y COLLECTIONS_MANAGER pierden `INCUMPLIMIENTO_RESOLVER` al re-sembrar (ningún código lo exigía antes de este cambio).

## Decisiones y ambigüedades
- A1: «rol CUMPLIMIENTO» = OFICIAL_CUMPLIMIENTO y ANALISTA_CUMPLIMIENTO (mismo reparto que VERIFICACION_RESOLVER). Confirmar con Pablo.
- A2: exclusivo de cumplimiento; se retira el permiso a OPERATIONS_MANAGER y COLLECTIONS_MANAGER. Confirmar con Pablo.
- A3: «plazo de descargo cumplido» = descargo presentado (sin descargo no se resuelve, AP-CU25-02). Confirmar con Pablo.
- Se reusó el permiso existente `INCUMPLIMIENTO_RESOLVER` (catálogo `seeders/minimos/10-roles-y-permisos.json`), no se creó uno nuevo.
- Procesos: contenedor `ejec14-pg` eliminado; no quedó nada lanzado por esta sesión. Docker Desktop se reinició (estaba con el demonio caído).
