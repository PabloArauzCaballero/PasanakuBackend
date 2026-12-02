# Informe REV-14 — Descargo por cumplimiento (EJEC-14) y gates de garantía (EJEC-17)

> **VEREDICTO EJEC-14 (`claude/mvp-ejec14-descargo-cumplimiento` @`224318332`): FAIL** — 0 altas, **1 media**, 3 bajas.
> **VEREDICTO EJEC-17 (`claude/mvp-ejec17-gates-garantia` @`3ba28bccd`): PASS** — 0 altas, 0 medias, 2 bajas.

- Fecha: 2026-12-02 · Revisora: REV-14 (independiente, sesión de nube sin interlocutor) · Base: `origin/claude/nice-mayer-29szbv` @`bb3c621b0`
- No se modificaron las ramas revisadas ni código de producción. Todo lo ejecutado corrió en worktrees descartables.
- La media de EJEC-14 es documental (no de comportamiento): el cambio de autorización en sí quedó verificado (ver §1.2). Se arregla revirtiendo un hunk de un único archivo.

## 0. Qué se ejecutó (entorno)

| Paso | Comando | Resultado |
|---|---|---|
| Docker | `dockerd` a mano; `postgres:16` desde `mirror.gcr.io` re-etiquetada; `TESTCONTAINERS_RYUK_DISABLED=true` | OK |
| Base para `generateJooq` | contenedor `postgres:16` en 127.0.0.1:5433 + `00-arranque.sql` + `sql/aplicar.sql` (rama ejec14) | exit 0 / exit 0 |
| Gates EJEC-14 | `./gradlew :servicios:garantia:test webTest integrationTest testBarrido spotlessCheck --continue` | BUILD FAILED (solo gates estáticos, ver §1.2) — `evidencia/ejec14-gates.txt` |
| Gates EJEC-17 | ídem | BUILD SUCCESSFUL — `evidencia/ejec17-gates.txt` |
| Integración local 14+17 | base + merge 17 + merge 14 (no subido) y mismo comando | BUILD SUCCESSFUL — `evidencia/integracion-14-17-gates.txt` |
| Semillas EJEC-14 | `psql -f sql/60_semillas/10-roles-y-permisos.sql` ×4, con base vieja simulada | idempotente — `evidencia/ejec14-semillas.txt` |
| Partición EJEC-17 | comparación por cuerpo de método normalizado + conteos | 9/9 idénticos — `evidencia/ejec17-particion.txt` |

---

## 1. EJEC-14 — P-12: `resolverDescargo` lo resuelve CUMPLIMIENTO

### 1.1 Hallazgos

| ID | Sev. | Dónde | Hallazgo |
|---|---|---|---|
| R14-01 | **Media** | `docs/trabajo/2026-12-01-mvp-ciclo-central/REPORTE.md:10-22` (base `bb3c621b0`), borrado en el commit `30bd069c4` | La rama **borra la sección «Reanudación del 2026-12-02»** del REPORTE del coordinador (la tabla de las 7 sesiones de nube y lo que queda para después). Está fuera del alcance de P-12 (regla 00 §3.1) y elimina contenido ajeno de un reporte (regla 40 §6). Consecuencia observada: `git merge-tree` contra la base y contra EJEC-17 da **CONFLICT** en ese archivo (`evidencia/ejec14-merge-tree.txt`); quien resuelva con la versión de la rama pierde la tabla de coordinación sin enterarse. **Arreglo:** revertir ese hunk (`git checkout origin/claude/nice-mayer-29szbv -- docs/trabajo/2026-12-01-mvp-ciclo-central/REPORTE.md`) en la rama. |
| R14-02 | Baja | `docs/trabajo/2026-12-02-ejec14-descargo-cumplimiento/REPORTE.md:3,54` | El REPORTE se contradice: «AVANCE 7/7 — 100 %» con «Hito H1 en A MEDIAS» en la misma línea, y en Riesgos residuales sigue «Hasta correr los tests, el cambio de `@Permiso` está en `WRITTEN`», cuando la misma rama pegó webTest e integrationTest en verde. Texto viejo sin actualizar (regla 40 §5.4). |
| R14-03 | Baja | `servicios/garantia/src/main/java/bo/aportaya/garantia/web/IncumplimientosController.java:125` | `INCUMPLIMIENTO_RESOLVER` tiene `requiere_mfa = t` en el catálogo (comprobado en la base), pero el endpoint no pide step-up en el acto. Es un área de máxima sensibilidad (regla 90.5: sanciones y debido proceso). Está declarado como deuda en «No cubierto» y no es una regresión (antes, con `GRUPO_ADMINISTRAR`, tampoco se pedía). Queda abierto para una rama que pueda cambiar el contrato. |
| R14-04 | Baja | `docs/CasosDeUso/CU-25*.md` (Actores) · `servicios/auditoria/src/main/resources/catalogo/catalogo-operaciones.json:15726` · `apps/backoffice/.../operaciones.json:15726` | La documentación quedó desfasada respecto de P-12: la bóveda dice «quien decide es el grupo o el organizador» y los catálogos de operaciones dicen `REQUIERE_SESION` y no el permiso. Declarado en «No cubierto»; no se regeneró. |

### 1.2 Ataques ejercitados y resultado

| Ataque | Evidencia | Resultado |
|---|---|---|
| Organizador (`GRUPO_ADMINISTRAR`) → 403 | `ResolucionDeDescargoWebTest.elOrganizadorNoResuelve` (+ `verifyNoInteractions`) | PASS (6/6 de la clase en verde) |
| Otro rol de backoffice (`CUMPLIMIENTO_CASOS`, `RECLAMO_ATENDER`, `COBRANZA_GESTIONAR`, sin el permiso) → 403 | `otroOperadorNoResuelve` | PASS |
| Participante imputado → 403 · rol sin permisos → 403 · sin token → 401 | `elParticipanteNoResuelve`, `sinPermisosNoResuelve`, `sinTokenNoResuelve` | PASS |
| Cumplimiento con `INCUMPLIMIENTO_RESOLVER` → 200, y la decisión llega entera al caso de uso | `cumplimientoResuelve` (captor) | PASS |
| IDOR / otro objeto con el **rol real** `svc_garantia` + RLS: el organizador no ve el expediente ajeno («no existe»), el descargo sigue PRESENTADO y no se escribe historial | `CU25ResolucionPorCumplimientoTest.elOrganizadorNoVeNiResuelve` | PASS (4/4 de la clase en verde) |
| Debido proceso: sin descargo presentado no se resuelve (AP-CU25-02) y no sale evento | `sinDescargoNoSeResuelve` | PASS |
| Doble resolución: la segunda falla con «ya fue resuelto» y el historial tiene una sola transición | `noSeResuelveDosVeces` | PASS |
| Auditoría: historial con `ejecutado_por`, descargo con `resuelto_por`/`resuelto_en`, evento `garantia.descargo_resuelto` en el outbox | `cumplimientoResuelveConRastro` | PASS |
| El imputado no se resuelve a sí mismo (AP-CU25-05) | código `CU25DeclararIncumplimiento.java` (precondición antes de escribir) + `CU25RolRealTest.elImputadoNoSeResuelveASiMismo` (ya en la base) | PASS |
| Semillas: 2 roles de cumplimiento; base vieja → `DELETE 1` ×2; corridas siguientes `DELETE 0`/`INSERT 0 0`; 0 duplicados; ORGANIZADOR sin el permiso | `evidencia/ejec14-semillas.txt` | PASS |
| Separación de funciones: declara el organizador (`GRUPO_ADMINISTRAR`) y resuelve cumplimiento; cobranza ya no resuelve la defensa contra su propia gestión | semillas + `IncumplimientosController.java:63,125` | PASS |
| Contrato OpenAPI 1.3.1: descripción P-12, 401 y 403 agregados, compila (`generate`+`compileJava` dentro del build) | `garantia.yaml:157-185` | PASS |
| Regresión del módulo | test 41/0 · webTest 55/0 · integrationTest 108/0 | PASS |
| Gates del módulo en la rama | `testBarrido` FAILED (`CU25RolRealTest.java 366 lineas`) · `spotlessJavaCheck` FAILED en `CU29DevolverFondo`, `FondoRepositorio`, `CU25RolRealTest`, `CUIngresoAlFondoTest`, `FondoRepositorioTest` | FAIL previo, **ninguno de esos archivos lo toca EJEC-14**; los archivos nuevos de la rama pasan spotless. Con EJEC-17 integrado: verde (abajo) |
| Integración 14+17 sobre la base | test 41 · webTest 55 · integrationTest 108 · testBarrido 2/2 · spotlessCheck OK, BUILD SUCCESSFUL | PASS |

**Debido proceso (regla 91.4) — sin hallazgo, con observación.** `resolverDescargo` no mira el vencimiento del plazo: exige un descargo PRESENTADO (único por expediente) y resuelve una sola vez. Resolver antes de que venza el plazo no le quita al imputado un derecho que no haya ejercido ya, porque el descargo se presenta una sola vez. La lectura de la ambigüedad A3 («plazo cumplido» = descargo presentado) sigue pendiente de confirmar con Pablo. Si el negocio quiere que el imputado pueda **complementar** la prueba hasta el vencimiento, esto pasa a ser un hallazgo y hace falta una precondición de fecha en la escritura.

**Observación fuera de alcance (no puntúa):** `cubrirIncumplimiento`, `ejecutarAval`, `restringirDeudor` y `proponerReemplazo` siguen con `GRUPO_ADMINISTRAR` (`IncumplimientosController.java:150-192`). Si la RLS de `registro_incumplimiento` también le oculta el expediente al organizador en esos caminos, tienen el mismo problema que motivó P-12 («nadie puede usarlo»). Hay que confirmarlo con el dueño de garantía.

### 1.3 Veredicto EJEC-14: **FAIL** por R14-01 (media)
El cambio funcional de P-12 está en `TESTED` (web + integración con rol real y RLS + semillas verificadas en una base real descartable). El FAIL se debe solo al borrado de contenido ajeno, que además provoca conflicto de merge. Si se revierte ese hunk, la rama queda en condición de PASS.

---

## 2. EJEC-17 — gates `testBarrido` y `spotlessCheck` de garantía

### 2.1 Comprobaciones

| Pregunta | Cómo | Resultado |
|---|---|---|
| ¿Se perdió algún test? | `@Test` en `servicios/garantia/src/test`: base 172 → rama 172. `CU25RolRealTest` 9 → 3 + `CU25DescargoRolRealTest` 6 | PASS |
| ¿Se perdió alguna aserción? | `assertThat` sin el import: 20 → 6 + 14. `assertThatThrownBy`: 4 → 0 + 4 | PASS |
| ¿Cambió algún test? | `@DisplayName` y cuerpo de cada `@Test`, con espacios normalizados: **9/9 idénticos**. Ayudantes idénticos salvo `conDescargo()`, donde solo hay un comentario partido y argumentos en líneas separadas | PASS |
| ¿Cambió comportamiento en `src/main`? | `git diff -w`: `CU29DevolverFondo.java:134` partió un comentario en dos líneas y `FondoRepositorio.java:96` quitó una línea en blanco. Nada ejecutable | PASS |
| ¿Umbrales movidos a constantes? | No se movió ninguno: `BarridoTest` y la configuración del barrido no se tocaron (el límite sigue en 300 líneas, comprobado por la salida del gate). `HILOS = 4` se conserva en `CU25RolRealTest` | PASS (N/A) |
| Gates y regresión en la rama | test 41/0 · webTest 49/0 · integrationTest 104/0 · testBarrido 2/0 · spotlessCheck OK; los conteos coinciden con el «antes» de su REPORTE | PASS |
| Alcance | `git diff --stat`: 6 archivos de `servicios/garantia` y los docs del lote | PASS |

### 2.2 Hallazgos

| ID | Sev. | Dónde | Hallazgo |
|---|---|---|---|
| R17-01 | Baja | `docs/trabajo/2026-12-02-ejec17-gates-garantia/REPORTE.md:6` | Declara `REGRESSION_VERIFIED`, pero su propio «No cubierto» dice que no corrió `check` completo (JaCoCo, mutación) ni el barrido agregado del monorepo. El peldaño 6 exige los gates aplicables (regla 30). Para un cambio que solo toca formato el riesgo es mínimo, pero la palabra sobre-afirma: lo que corresponde es `TESTED` + gates del lote en verde. |
| R17-02 | Baja | `servicios/garantia/src/test/java/bo/aportaya/garantia/CU25DescargoRolRealTest.java:26-34` | Duplica `limpiar()` y `corto()` de `CU25RolRealTest`. Está declarado. Además, el comentario de `CU25RolRealTest.java:50-51` («el endpoint pide GRUPO_ADMINISTRAR») queda desactualizado cuando entre EJEC-14. |

### 2.3 Veredicto EJEC-17: **PASS**

---

## 3. Para el coordinador (orden de integración sugerido)
1. Integrar EJEC-17 primero: no tiene conflictos con la base.
2. Integrar EJEC-14 **después de revertir R14-01**. Sin ese revert, el único conflicto es `docs/trabajo/2026-12-01-mvp-ciclo-central/REPORTE.md` y hay que resolverlo con la versión de la base.
3. Con las dos integradas, los gates de garantía quedan en verde (comprobado localmente, `evidencia/integracion-14-17-gates.txt`).

## No cubierto por esta revisión
- No hubo E2E de backoffice: no existe pantalla que llame a `resolverDescargo`.
- No se probó step-up MFA (no está implementado en el endpoint, R14-03).
- No se corrió `check` completo (JaCoCo/mutación) en ninguna de las dos ramas, ni gates de otros servicios.
- Los tests web corren con el caso de uso mockeado. La persistencia la cubren los tests de integración con Testcontainers (postgres:16 desde un mirror), no un stack completo.

## Procesos
Se dejan bajados al cierre: el contenedor `rev14-pg`, los contenedores de Testcontainers y `dockerd`. Los worktrees de scratch se eliminan.
