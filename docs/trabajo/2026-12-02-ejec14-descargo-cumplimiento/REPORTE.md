# Reporte — EJEC-14 · El descargo (CU-25) lo resuelve cumplimiento (P-12)

> **AVANCE: 2 / 7 — 28,6 %.**

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec14-descargo-cumplimiento`
- Peldaño de evidencia alcanzado: semillas `VERIFIED` (base real descartable); backend `WRITTEN` (build pendiente: otras sesiones ocupan Gradle)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S2.M1 | `INCUMPLIMIENTO_RESOLVER` pasa a OFICIAL_CUMPLIMIENTO y ANALISTA_CUMPLIMIENTO en el JSON fuente; DELETE re-ejecutable retira OPERATIONS_MANAGER y COLLECTIONS_MANAGER; SQL regenerado | `python3 scripts/generar_semillas.py` + `git diff --stat -- sql/ seeders/` | PASS — solo los dos archivos de roles (`evidencia/H1-S2-M1-diff-sql.txt`) |
| H1.S2.M2 | Esquema aplicado ×2 sin error; siembra ×2; base vieja simulada → la nueva siembra borra las 2 concesiones viejas y la 3ª corrida no toca nada; 0 huérfanos, 0 duplicados, ORGANIZADOR sin el permiso; `verificar_boveda.py` TODO OK | `psql -f sql/aplicar.sql` ×2, `sembrar.sql` ×2, `matriz.sql` | PASS (`evidencia/H1-S2-M2-semillas.txt`, `-esquema-x2.txt`, `-verificar_boveda.txt`) |

## A medias
### H1.S1.M1 — `@Permiso("INCUMPLIMIENTO_RESOLVER")` + matriz web
- Qué anda: código escrito y empujado: `IncumplimientosController.resolverDescargo` exige `INCUMPLIMIENTO_RESOLVER`; `ResolucionDeDescargoWebTest` (nuevo, <300 líneas) cubre cumplimiento 200, organizador 403, operador sin el permiso 403, participante 403, sin permisos 403, sin token 401; `IncumplimientosControllerWebTest` actualizado (la resolución feliz usa BACKOFFICE + INCUMPLIMIENTO_RESOLVER).
- Qué no anda: no se corrió. El único intento (`./gradlew :servicios:garantia:webTest ...`) falló en `generateJooq` por falta de base en 127.0.0.1:5433 (ENVIRONMENT, no producto).
- Qué falta exactamente: levantar la base (`docker compose -f despliegue/compose/base.yml --profile base up -d --wait` o `BD_URL_ADMIN` a una base con `sql/aplicar.sql`) y correr `./gradlew :servicios:garantia:webTest --tests '*ResolucionDeDescargoWebTest' --tests '*IncumplimientosControllerWebTest'`.
- Dónde quedó: rama `claude/mvp-ejec14-descargo-cumplimiento`; compilación no verificada.

### H1.S1.M2 — contrato OpenAPI 1.3.1
- Qué anda: `garantia.yaml` 1.3.0 → 1.3.1; descripción de `resolverDescargo` con el permiso y P-12; respuestas 401/403. La generación OpenAPI corrió sin error en el intento de build (`Successfully generated code`).
- Qué no anda / falta: `compileJava` no llegó a correr (bloqueado por `generateJooq`). Correr `./gradlew :servicios:garantia:compileJava`.
- Dónde quedó: misma rama.

### H1.S3.M1 / H1.S3.M2 — integración con rol real y RLS
- Qué anda: `CU25ResolucionPorCumplimientoTest` (nuevo, corredor `integrationTest`): cumplimiento (`app.rol=BACKOFFICE`, `svc_garantia`) resuelve con rastro (historial con `ejecutado_por`, `resuelto_por`, evento `garantia.descargo_resuelto`); organizador («no existe», descargo sigue PRESENTADO); sin descargo → AP-CU25-02; segunda resolución rechazada. `verificar_criterios.py --servicio garantia` sin divergencias.
- Qué no anda / falta: no se corrió. Correr `./gradlew :servicios:garantia:integrationTest --tests '*CU25ResolucionPorCumplimientoTest' --tests '*CU25RolRealTest'` (Testcontainers, Docker).
- Dónde quedó: misma rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S4.M1 | TODO | regresión `./gradlew :servicios:garantia:test webTest integrationTest testBarrido` + `spotlessCheck` tras cerrar los A MEDIAS |

## Evidencia
- `evidencia/H1-S2-M1-diff-sql.txt` — diff de seeders y sql.
- `evidencia/H1-S2-M2-semillas.txt` — siembra ×2, base vieja simulada, DELETE 1+1, tercera corrida DELETE 0/INSERT 0 0, matriz final (2 roles de cumplimiento, 176 filas, 0 huérfanos, 0 duplicados).
- `evidencia/H1-S2-M2-esquema-x2.txt`, `evidencia/H1-S2-M2-verificar_boveda.txt` (TODO OK).

## No cubierto
- Ningún test Java de este trabajo se ejecutó (web ni integración). Sesión detenida por el coordinador: se relanza en nube.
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
