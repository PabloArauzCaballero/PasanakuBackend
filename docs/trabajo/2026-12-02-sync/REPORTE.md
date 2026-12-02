SYNC: 1/3 (claude/mvp-ejec8-apertura-periodo); conflictos: ejec10-entregas-stepup (10 archivos), ejec11-orden-por-calificacion (7 archivos)

> **AVANCE: 5 / 5 — 100 %.** Una de tres ramas sincronizada y empujada; dos con conflictos contra nice-mayer, sin resolver (prohibido por encargo).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Base: `origin/claude/nice-mayer-29szbv` @ `8a1a6ba4f`
- Peldaño de evidencia: ejec8 sincronizada → `TESTED` (ci_pasos 15/15 + regresión `aportes` sobre el árbol mezclado). Resto: `DISCOVERED`.

## Resultado por rama

| Rama | HEAD antes | Merge de nice-mayer | ci_pasos | Regresión | Push |
|---|---|---|---|---|---|
| `claude/mvp-ejec8-apertura-periodo` | `edf298c41` | **limpio** | 15/15, «FALLOS: ninguno» | `aportes` test 95 · integrationTest 229 · webTest 121 · testBarrido 4 · 0 fallos, BUILD SUCCESSFUL | **sí**, `edf298c41..e3b1d1e68` (sin force) |
| `claude/mvp-ejec10-entregas-stepup` | `fcdf80a84` | **CONFLICTO** → `merge --abort` | no aplica | no aplica | no |
| `claude/mvp-ejec11-orden-por-calificacion` | `6284dff4f` | **CONFLICTO** → `merge --abort` | no aplica | no aplica | no |

### Conflictos de ejec10 con nice-mayer (10)
- docs/Restricciones.md
- docs/Seguridad.md
- planes/00 Plan maestro.md
- planes/05 Fases 12 a 16 · Plataforma, reputación y cumplimiento.md
- planes/06 Fase 17 · Endurecimiento, E2E y despliegue.md
- scripts/generar_ddl.py
- scripts/metadata_enriquecida.json
- servicios/auditoria/src/main/resources/catalogo/catalogo-datos.json (generado)
- servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml
- sql/15_infra/columnas_agregadas.sql (generado)

### Conflictos de ejec11 con nice-mayer (7)
- docs/Seguridad.md
- planes/00 Plan maestro.md
- planes/05 Fases 12 a 16 · Plataforma, reputación y cumplimiento.md
- planes/06 Fase 17 · Endurecimiento, E2E y despliegue.md
- scripts/metadata_enriquecida.json
- servicios/grupos/src/main/java/bo/aportaya/grupos/aplicacion/CU69IniciarGrupo.java  ← código
- servicios/transparencia/src/main/java/bo/aportaya/transparencia/infraestructura/ReputacionRepositorio.java  ← código

## Choques anticipados entre ramas (`git merge-tree --write-tree --name-only`)

Ramas tal como están en origin; ejec8 ya incluye nice-mayer.

| Par | Resultado | Archivos en conflicto |
|---|---|---|
| ejec10 × ejec8 (sincronizada) | conflicto | los mismos 10 que ejec10 × nice-mayer |
| ejec10 × ejec11 | conflicto | docs/Seguridad.md, planes/00, planes/05, planes/06, scripts/metadata_enriquecida.json, sql/50_verificacion/prueba_humo.sql |
| ejec10 × ejec7 | conflicto | los mismos 10 que ejec10 × nice-mayer |
| ejec10 × ejec12 | **limpio** | — |
| ejec8 (sincronizada) × ejec11 | conflicto | los 7 de ejec11 × nice-mayer + catalogo-datos.json + servicios/grupos/.../openapi/grupos.yaml |
| ejec8 (sincronizada) × ejec7 | conflicto | scripts/metadata_enriquecida.json |
| ejec8 (sincronizada) × ejec12 | **limpio** | — (antes del sync chocaban en 6 archivos de `servicios/notificaciones`; nice-mayer ya los resuelve) |
| ejec11 × ejec7 | conflicto | despliegue/ensayos/ciclo_central_stack.sh, docs/Seguridad.md, planes/00, planes/05, planes/06, scripts/ciclo_central_recorrido.py, scripts/metadata_enriquecida.json, ReputacionRepositorio.java |
| ejec11 × ejec12 | conflicto | servicios/transparencia/.../ReputacionRepositorio.java |
| ejec7 × ejec12 | conflicto | 6 archivos de servicios/notificaciones (CU80DespacharNotificacion, CU83DespacharLote, EnvioRepositorio, NotificacionRepositorio, application.yml, CU83DespachoDeLaColaTest) |
| ejec7 × nice-mayer | limpio | — |
| ejec12 × nice-mayer | limpio | — |

Puntos calientes: `scripts/metadata_enriquecida.json` (choca en casi todos los pares), los planes 00/05/06 y `docs/Seguridad.md`; en código, `ReputacionRepositorio.java` (ejec11 vs nice-mayer, ejec7 y ejec12) y `CU69IniciarGrupo.java`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | ejec10: conflicto detectado y abortado | `git merge --no-ff origin/claude/nice-mayer-29szbv` | exit 1, 10 archivos, `merge --abort` |
| H1.S1.M2 | ejec8 sincronizada y empujada | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh`; `./gradlew --continue --rerun-tasks :servicios:aportes:{test,integrationTest,webTest,testBarrido,check}`; `git push` | PASS — `evidencia/ci_pasos_ejec8_tras_merge.txt`, `evidencia/regresion_aportes_ejec8_tras_merge.txt` |
| H1.S1.M3 | ejec11: conflicto detectado y abortado | `git merge --no-ff origin/claude/nice-mayer-29szbv` | exit 1, 7 archivos, `merge --abort` |
| H1.S2.M1 | Matriz de choques | `git merge-tree --write-tree --name-only` | tabla de arriba |
| H1.S3.M1 | Este reporte | push de `claude/mvp-sync` | ver git log |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Sync de ejec10 | BLOQUEADO (decisión de los dueños) | La sesión dueña de ejec10 resuelve los 10 conflictos (resolverlos acá cambiaría código en revisión) |
| Sync de ejec11 | BLOQUEADO (decisión de los dueños) | La sesión dueña de ejec11 resuelve los 7 conflictos, 2 de ellos en código Java |

## Evidencia
```text
$ bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh   (árbol = merge e3b1d1e68)
... 15 pasos exit=0
FALLOS: ninguno

$ ./gradlew --continue --rerun-tasks :servicios:aportes:test :servicios:aportes:integrationTest :servicios:aportes:webTest :servicios:aportes:testBarrido :servicios:aportes:check
BUILD SUCCESSFUL in 2m 6s
junit: test 95, integrationTest 229, webTest 121, testBarrido 4 — 0 fallos/errores

$ git push -u origin claude/mvp-ejec8-apertura-periodo
   edf298c41..e3b1d1e68  claude/mvp-ejec8-apertura-periodo -> claude/mvp-ejec8-apertura-periodo
```

## No cubierto
- Regresión de otros servicios tocados por el diff de nice-mayer en ejec8 (solo se corrió `aportes`, el servicio de la rama).
- El CI de GitHub sobre `e3b1d1e68` no se consultó.
- La base local se levantó solo con el contenedor `postgres` del compose (`docker compose ... up -d --wait postgres`) + `psql -f /repo/sql/aplicar.sql`; `bd:levantar` completo falla porque quay.io (minio) está bloqueado por el proxy de la nube.

## Desvíos del plan
- Un `gradlew.bat` con diferencia solo de fin de línea (`.gitattributes` eol=crlf) bloqueaba `git switch` en el checkout principal; los merges se hicieron en un worktree aparte. Un primer intento de merge corrió sobre el HEAD despegado (`e2093c9b1`, no es ninguna de las ramas) porque el switch falló; se abortó sin commit y no se usa como resultado.
- `ci_pasos.sh` se corrió antes de enmendar el mensaje del commit de merge (solo cambió el mensaje; el árbol es el mismo).

## Riesgos residuales
- Cada vez que nice-mayer avance, ejec8 puede volver a divergir.
- `scripts/metadata_enriquecida.json` y los archivos generados chocan en casi todos los pares: conviene que el que integre regenere en vez de mezclar a mano.

## Decisiones y ambigüedades
- Para ejec8 se tomó «regresión del servicio» = `aportes`, igual que su propio REPORTE (H11.S3.M1).
