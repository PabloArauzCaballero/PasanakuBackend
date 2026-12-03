# Reporte — EJEC-3: la app móvil recorre el ciclo central del MVP

> **AVANCE: 123 / 126 — 97,6 %.** (3 DESCARTADO con motivo; 0 BLOQUEADO; 0 A MEDIAS en microtareas). Vuelta 12 (EJEC-3u, nube, 2026-12-03): **nice-mayer traída dos veces más** — 4e00e352a (EJEC-18, EJEC-19) en 974978efa y 4ffb760c4 (**con EJEC-10**, integración 30) en 12bd683b1 — y **todos los gates en verde con EJEC-10 adentro**: `ci_pasos.sh` **15/15 «FALLOS: ninguno»**, `test:front` **14/14**, `flutter test` completo `+3160 ~1`, goldens 6/6, `lint`+`typecheck` 23/23, `flutter analyze` sin issues, **`git merge-tree` con nice-mayer: 0 CONFLICT**. H7.S1.M5, H12.S4.M1, H13.S5.M1 y H14 cerrados. Fuera: EJEC-20 (nice-mayer la registra «en rojo, NO integrada»).

- Fecha: 2026-12-01/02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec3-movil-ciclo` (base `dev` @ da44e755)
- Peldaño por área: app «Cobrar mi turno» `VERIFIED_FUNCTIONAL_ONLY` contra doble + caminos de error reales; M-04 `TESTED`; ciclo real: ingreso y aporte `VERIFIED`, crear grupo/unirse parcialmente por API. Peldaño del trabajo: **`TESTED`** (el más bajo de lo que está en alcance).


## Vuelta 12 — EJEC-3u (relevo de 3v), nube (2026-12-03): EJEC-10 adentro y cierre

Rama `claude/mvp-ejec3y-cierre`. Toolchain del contenedor: Flutter 3.44.8 (tag, `/opt/flutter-sdk`, fuera del repo), corepack/yarn 4, clientes con `./gradlew generateOpenApiClients` + `apps/movil/scripts/generar-clientes.sh`, tokens/simulado/diseno-flutter con `yarn workspace … build` (como el paso f0d de la CI). Generados y ruido de builds NO commiteados (`clientes/dart/**`, `packages/simulado/ejemplos/**`, `registro.tsv`, `postman/**`, catálogos, `gradlew.bat`); el ruido de `ci_pasos.sh` quedó en `git stash` «ruido-generadores-ejec3u-r12».

**Coordinación:** otra corrida con el mismo encargo («EJEC-3u», commits 11afea3b9 y 0df4c9f9a) escribió en esta rama en paralelo. Se detectó por un push rechazado (non-fast-forward); NO se forzó: el commit local duplicado quedó en la rama local `respaldo/ejec3u-r12-local` (no empujada) y se siguió sobre el remoto. Su evidencia de la rama sin EJEC-10 está en `evidencia/r11/`.

Secuencia:
1. `git merge --no-ff origin/claude/nice-mayer-29szbv` → `Already up to date.` (nice-mayer en 66e4043a3). EJEC-10 sin integrar (`merge-base --is-ancestor` stepup→nice-mayer = NO).
2. Sobre la rama sin EJEC-10: `flutter test` `+3137 ~1`, goldens 6/6, lint+typecheck 23/23; `test:front` 13/14 y `ci_pasos` 11/15, **los 4 FALLOS ya solo de entregas** (los de grupos se fueron con nice-mayer) (evidencia/r12/ci_pasos-rama-sin-ejec10.txt, test-front-rama-sin-ejec10.txt).
3. A los ~60 min sin EJEC-10: **merge LOCAL de prueba** ba4d62208 = 0df4c9f9a + stepup 41b38f551, **no empujado**: `ci_pasos` 15/15, `test:front` 14/14, lint+typecheck 23/23, goldens 6/6, `flutter test` `+3137 ~1` (la 1.ª corrida dio `-55` por `loading`: ENVIRONMENT, build_runner corrido solo en entregas tras regenerar todos los clientes; reproducido — faltaba `nucleo-financiero/…/destino_de_retiro.g.dart` — y resuelto con `generar-clientes.sh` completo) (evidencia/r12/*-prueba-ejec10.txt).
4. nice-mayer avanzó a 4e00e352a (EJEC-18, EJEC-19): merge 974978efa. Conflicto único en `pantalla_aportar.dart`, solo imports (queda `panel_de_pago_simulado` de EJEC-18; `haptica` ya estaba; `tarjeta_del_monto_del_periodo` no se usa desde UX-M-02). `pago_simulado_capturas_test.dart` (EJEC-18) pasaba `montoDelPeriodo`, que EJEC-3 quitó (UX-M-02): se monta con el doble declarado `ObligacionesSimuladas(EscenarioDeObligaciones.correcto)` — clase `TEST_BUG` de integración, ninguna aserción tocada. Rama: `flutter test` `+3160 ~1`, goldens 6/6, lint+typecheck 23/23.
5. nice-mayer avanzó a 4ffb760c4 **con EJEC-10** (1dcb1cca3, integración 30): merge 12bd683b1. Conflictos solo en `entregas.yaml` y su cliente dart (de EJEC-10): quedan = nice-mayer (diff 0 líneas contra nice-mayer en contratos).
6. Gates finales en 12bd683b1, en serie, con todo regenerado (evidencia/r12/final/).

### Completado (vuelta 12)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H14.S2.M1 | Re-merge de nice-mayer | `git merge --no-ff origin/claude/nice-mayer-29szbv` | `Already up to date.` |
| H14.S2.M2 | Gates sobre merge local de prueba con EJEC-10 (no empujado) | ver paso 3 | 15/15, 14/14, 23/23, 6/6, `+3137 ~1` ([r12/](evidencia/r12/)) |
| H14.S2.M5 | Merges de nice-mayer 4e00e352a y 4ffb760c4 | `git merge --no-ff` | 974978efa, 12bd683b1; 0 marcadores |
| H14.S1.M6 | `test:front` completo con EJEC-10 | `yarn turbo run test:front --concurrency=1 --continue --force` | `Tasks: 14 successful, 14 total` ([final/test-front.txt](evidencia/r12/final/test-front.txt)) |
| H14.S1.M7 · H7.S1.M5 · H12.S4.M1 | `ci_pasos.sh` | `bash docs/trabajo/2026-12-02-pre-pr/evidencia/ci_pasos.sh` | 15/15 `FALLOS: ninguno` ([final/ci_pasos.txt](evidencia/r12/final/ci_pasos.txt)) |
| H13.S5.M1 · H14.S2.M3 | Merge-tree limpio | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | rc=0, 0 CONFLICT ([final/merge-tree.txt](evidencia/r12/final/merge-tree.txt)) |
| H14.S2.M4 | Commit `LISTO-INTEG:` | `git push origin claude/mvp-ejec3y-cierre` | sin force (SHA en el mensaje de cierre) |

### A medias (vuelta 12)
Ninguna.

### Pendiente (vuelta 12)
Ninguna microtarea. Fuera de alcance: EJEC-20 no está en nice-mayer (4ffb760c4 «integración 31 (EJEC-20) en rojo, NO integrada»); cuando entre, la rama deberá traer nice-mayer otra vez.

### Evidencia (vuelta 12, rama @ 12bd683b1 con EJEC-10)
```text
$ cd apps/movil && flutter analyze
No issues found!                                   rc=0
$ cd apps/movil && flutter test
11:25 +3160 ~1: All tests passed!                 rc=0
$ yarn turbo run test:goldens --concurrency=1 --continue
@aportaya/diseno-flutter:test:goldens: 00:06 +20: All tests passed!
@aportaya/movil:test:goldens: 01:13 +274: All tests passed!
 Tasks:    6 successful, 6 total                   rc=0
$ yarn turbo run lint typecheck --concurrency=1 --continue
 Tasks:    23 successful, 23 total                 rc=0
$ yarn turbo run test:front --concurrency=1 --continue --force
@aportaya/simulado:test:front:  Test Files  6 passed (6)
@aportaya/movil:test:front: 03:58 +1114: All tests passed!
@aportaya/backoffice:test:front:  Test Files  214 passed (214)
 Tasks:    14 successful, 14 total                 rc=0
$ bash docs/trabajo/2026-12-02-pre-pr/evidencia/ci_pasos.sh
exit=0 ×15
FALLOS: ninguno
$ git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD
6ef89734e4483de7113055d727320ba8b49a4f55          rc=0  CONFLICT: 0
```

### No cubierto (vuelta 12)
- El único skip de la suite es el preexistente «requiere backend identidad local y JWT sintético vencido».
- Sin stack real levantado en esta vuelta y sin recorrido en navegador/dispositivo: los cambios de la vuelta son de merge (imports y el montaje de un test de capturas), sin cambio de pantalla propio; las capturas del panel de EJEC-18 se regeneran en su carpeta sin cambio de archivo. Peldaño de la vuelta: `TESTED` (suites dirigidas y completas en verde), no `VERIFIED` contra servicios reales.
- EJEC-20 sin integrar en nice-mayer: no se probó contra ella.

### Desvíos / decisiones (vuelta 12)
- Corrida paralela con el mismo encargo sobre la misma rama (ver «Coordinación»): sin force; duplicado en `respaldo/ejec3u-r12-local` (local). Conviene que la orquestadora confirme que no queden dos tareas programadas iguales.
- Criterio de conflictos: contratos y clientes de entregas = nice-mayer (dueño EJEC-10); app = EJEC-3 + lo que trae nice-mayer.
- El merge local de prueba se hizo a los ~60 min (antes de los 90 que fija el encargo) para tener evidencia temprana; luego EJEC-10 entró de verdad y los gates finales se corrieron sobre la rama real.

## Vuelta 11 — EJEC-3v / relevo EJEC-3u, nube (2026-12-03): nice-mayer adentro, gates de la app

Rama `claude/mvp-ejec3y-cierre`. EJEC-3v hizo el merge `--no-ff` de nice-mayer (7176710c3) y clasificó los rojos (fddb676ce). EJEC-3u (relevo): toolchain del contenedor (Flutter 3.44.8 Linux, clientes con `./gradlew generateOpenApiClients` + `generar-clientes.sh`, generados NO commiteados) y gates sobre la rama. `git log origin/claude/nice-mayer-29szbv | grep -i ejec10` → solo 53d7c5f6b «integración 25 (EJEC-10) en rojo, NO integrada»; nice-mayer sigue en 66e4043a3 (ya ancestro de HEAD). La rama de EJEC-10 está en 41b38f551 «LISTO-INTEG».

### Completado (vuelta 11)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H14.S1.M1 | Merge de nice-mayer, 16 conflictos resueltos | `git merge --no-ff` + grep de marcadores | 0 marcadores ([r11/marcadores.txt](evidencia/r11/marcadores.txt)) |
| H14.S1.M2 | analyze | `flutter analyze` | `No issues found!` ([r11/flutter-analyze.txt](evidencia/r11/flutter-analyze.txt)) |
| H14.S1.M3 | Suite completa | `flutter test -r compact` | `07:43 +3137 ~1: All other tests passed!` rc=0 ([r11/flutter-test-completo.txt](evidencia/r11/flutter-test-completo.txt)) |
| H14.S1.M4 | Goldens Linux | `yarn turbo run test:goldens --concurrency=1 --continue` | `Tasks: 6 successful, 6 total` ([r11/goldens.txt](evidencia/r11/goldens.txt)) |
| H14.S1.M5 | Lint + typecheck | `yarn turbo run lint typecheck --concurrency=1 --continue` | `Tasks: 23 successful, 23 total` ([r11/lint-typecheck.txt](evidencia/r11/lint-typecheck.txt)) |

### A medias (vuelta 11)
Ninguna.

### Pendiente (vuelta 11)
| ID | Estado | Qué lo destraba |
|---|---|---|
| H14.S1.M6 | BLOQUEADO | `test:front` 13/14: `@aportaya/simulado` `fondeadaPor must match format "uuid"` (ejemplo de `entregas.yaml` 2.4.0). Lo corrige EJEC-10 (41b38f551); falta que la orquestadora lo integre en nice-mayer. |
| H14.S1.M7 / H7.S1.M5 / H12.S4.M1 | BLOQUEADO | `ci_pasos.sh` 11/15 (6f, Postman, catálogo, inventario): `git diff origin/nice-mayer HEAD -- contratos/` = solo `entregas.yaml`. Misma causa. |
| H13.S5.M1 | BLOQUEADO→ se cierra con el merge-tree final | Merge-tree contra nice-mayer: nice-mayer es ancestro de HEAD; se verifica al cierre. |

### Evidencia (vuelta 11)
```text
$ flutter test -r compact                     (apps/movil @ fddb676ce)
07:43 +3137 ~1: All other tests passed!       rc=0
$ yarn turbo run test:goldens --concurrency=1 --continue
@aportaya/diseno-flutter:test:goldens: 00:05 +20: All tests passed!
@aportaya/movil:test:goldens: 00:50 +274: All tests passed!
 Tasks:    6 successful, 6 total              rc=0
$ yarn turbo run lint typecheck --concurrency=1 --continue
 Tasks:    23 successful, 23 total            rc=0
$ yarn turbo run test:front --concurrency=1 --continue
@aportaya/simulado:test:front: AssertionError: ok (200): data/fondeo/fondeadaPor must match format "uuid"
 Tasks:    13 successful, 14 total  Failed: @aportaya/simulado#test:front   rc=1
$ bash docs/trabajo/2026-12-02-pre-pr/evidencia/ci_pasos.sh
FALLOS: [6f · verificar_pruebas_web.py] [contratos · Postman sin divergencia] [contratos · Catalogo de operaciones sin divergencia] [workflow boveda-y-esquema · inventario_endpoints --check]
```

### No cubierto (vuelta 11)
Recorrido en navegador/dispositivo (sin cambio de pantallas en esta vuelta salvo lo del merge); stack real.

### Desvíos / decisiones (vuelta 11)
El contenedor no traía Flutter: se instaló 3.44.8 en `/root/sdk/flutter` (fuera del repo). Los `.dart` generados y el ruido de builds (`packages/simulado/ejemplos`, `registro.tsv`, catálogos regenerados por `ci_pasos.sh`) se restauraron sin commitear.


## Vuelta 10 — EJEC-3w, nube (2026-12-03): consolidación de 3x y 3y y corrida de cierre

Rama `claude/mvp-ejec3y-cierre` (única sesión que escribe). Merge `--no-ff` de `origin/claude/mvp-ejec3x-recorrido` (f1b0bd4ac) sobre 743308e92 → 8104a92da. Conflicto solo en este REPORTE: se conservan las dos vueltas 9 y las dos vueltas 8, cada una con su evidencia (abajo, primero 3z2/3y y después 3x2/3x). `PLAN.md` se fusionó solo y quedó, fila por fila, en el estado más avanzado: H1.S1.* HECHO con la evidencia de H1.S2 (3x); H8/H9/H10/H12 HECHO con la corrida de 3y/3z2. Código de los dos lados conservado. Peldaño por área: app `TESTED` (suite completa + goldens en Linux, sin recorrido nuevo en navegador); integración `BLOQUEADO`. Peldaño del trabajo: **`TESTED`**.

### Completado (vuelta 10)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H13.S1.M1 | Consolidación sin perder filas ni evidencia | `git merge --no-ff` · `python3 .claude/hooks/plan_status.py --path …/PLAN.md` | 85/95 + 78/88 → 99/104 sin A MEDIAS; con H13: 108/114 |
| H13.S1.M2 | analyze en la rama consolidada | `flutter analyze` | `No issues found!` rc=0 ([r10/flutter-analyze.txt](evidencia/r10/flutter-analyze.txt)) |
| H13.S1.M3 | Suite completa | `flutter test` | `07:08 +3070 ~1: All tests passed!` rc=0 ([r10/flutter-test-completo.txt](evidencia/r10/flutter-test-completo.txt)) |
| H13.S1.M4 | Lint | `yarn turbo run lint --concurrency=1 --continue` | `Tasks: 10 successful, 10 total` rc=0 ([r10/lint.txt](evidencia/r10/lint.txt)) |
| H13.S1.M5 | Goldens Linux 3.44.8 | `yarn turbo run test:goldens --concurrency=1 --continue` | `+20` y `+274: All tests passed!`, 6/6 rc=0 ([r10/goldens.txt](evidencia/r10/goldens.txt)) |
| H13.S1.M6 | test:front corrido y rojo clasificado | `yarn turbo run test:front --concurrency=1 --continue` | 13/14; único rojo EXTERNAL (`simulado`, ejemplo de EJEC-10) ([r10/test-front.txt](evidencia/r10/test-front.txt)) |
| H13.S2.M1 | Filas contra decisión de diseño | lectura de filas y evidencias | M10 DESCARTADO, M6 HECHO, M11 HECHO + DECISION_REQUIRED (abajo) |
| H13.S3.M1 | EJEC-10: no integrado; merge local de prueba | `ci_pasos.sh` en worktree | 13/15 ([r10/ci_pasos-prueba-ejec10.txt](evidencia/r10/ci_pasos-prueba-ejec10.txt)) |
| H13.S4.M1 | Hallazgos para otros dueños | (abajo) | 6 hallazgos con evidencia |

### A medias (vuelta 10)
Ninguna.

### Pendiente (vuelta 10)
| ID | Estado | Qué lo destraba |
|---|---|---|
| H7.S1.M5 / H12.S4.M1 | BLOQUEADO | (1) EJEC-10 corrige su ejemplo `consultarEntrega.json` (UUID inválido) y la orquestadora integra EJEC-10 en nice-mayer; (2) esta rama trae nice-mayer y corre `ci_pasos.sh` 15/15 y `test:front` 14/14. Simulado en tres niveles contra dobles (vuelta 8). |
| H13.S5.M1 | BLOQUEADO (DECISION_REQUIRED) | Respuesta de la orquestadora/Pablo a la pregunta de abajo («¿se trae nice-mayer ahora?»). |

### Evidencia (vuelta 10)
```text
$ flutter analyze                       (apps/movil @ 8104a92da)
No issues found! (ran in 6.2s)          rc=0
$ flutter test
07:08 +3070 ~1: All tests passed!       rc=0
$ yarn turbo run lint --concurrency=1 --continue
 Tasks:    10 successful, 10 total      rc=0
$ yarn turbo run test:goldens --concurrency=1 --continue
@aportaya/diseno-flutter:test:goldens: 00:04 +20: All tests passed!
@aportaya/movil:test:goldens: 00:51 +274: All tests passed!
 Tasks:    6 successful, 6 total        rc=0
$ yarn turbo run test:front --concurrency=1 --continue
@aportaya/movil:test:front: 02:32 +1102: All tests passed!
@aportaya/simulado:test:front: FAIL entregas/consultarEntrega: data/fondeo/fondeadaPor must match format "uuid"
 Tasks:    13 successful, 14 total      rc=1
$ bash evidencia/r8/ci_pasos.sh         (rama consolidada)
FALLOS: [6f · verificar_pruebas_web.py] [contratos · Postman sin divergencia] [contratos · Catalogo de operaciones sin divergencia] [workflow boveda-y-esquema · inventario_endpoints --check]
$ bash evidencia/r8/ci_pasos.sh         (merge LOCAL de prueba con stepup 087dc9588 = a5e103754, NO empujado)
FALLOS: [contratos · Postman sin divergencia] [contratos · Catalogo de operaciones sin divergencia]
$ yarn workspace @aportaya/simulado test:front   (mismo merge de prueba)
 FAIL  … entregas/consultarEntrega   ·   Tests  1 failed | 437 passed (438)
$ git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD   (nice-mayer @ 53d7c5f6b)
16 × CONFLICT (apps/movil: acceso_a_rutas, detalle_del_grupo, opciones_de_grupo, organismos_crear_grupo, pantalla_crear_grupo, pantalla_turno [modify/delete], rutas, rutas_operacion, seccion_del_grupo, textos_detalle_del_grupo, 5 tests; servicios/grupos/…/grupos.yaml)   rc=1
$ git merge-tree … 743308e92 → 16 CONFLICT · … f1b0bd4ac → 16 CONFLICT   (ya estaban antes de consolidar)
```

### Hallazgos para otros dueños (registrados, NO corregidos: fuera del lote)
Severidad propuesta por esta sesión; la confirma el dueño.

| # | Severidad | Dueño | Qué | Evidencia |
|---|---|---|---|---|
| 1 | **Alta** (91.1.5: el saldo sale del mayor) | nucleo-financiero (CU-10/CU-11 vs CU-24) | Las recargas confirmadas no dejan asiento: 3 órdenes ACREDITADAS (`saldoDespues 150.00`), marca del mayor 25 antes y 25 después; `asiento_contable` BILLETERA = 12 (solo semilla). Los aportes sí asientan. Matiz: la confirmación vino por el doble de pasarela de dev del producto (`/recargas-de-prueba`); falta ver si el camino del webhook real asienta. | `evidencia/h1x-paso5.txt` líneas 7 y 87 |
| 2 | **Alta** (90.2: dato identificatorio en claro) | entregas (CU-18) | `cuenta_bancaria_beneficiario.titular_documento` se guarda en claro; el número de cuenta va cifrado + hash, e identidad cifra el documento. Confirmar con Pablo si es intencional. | `evidencia/h1x-paso6.txt` línea 38 |
| 3 | Media (98.5: trazabilidad) | nucleo-financiero (consumidor CU-24) | El asiento del aporte se registra con `traza=sin-traza`: el correlationId no viaja en el evento. | `evidencia/h1x-paso5.txt` líneas 88–89 |
| 4 | Media (consistencia del agregado) | grupos | Tras iniciar 3/4, queda 1 cupo LIBRE con `cupos_totales=3`, y la firma N+1 responde `grupoConformado=false` con `estadoDelGrupo=CONFORMADO`. | `evidencia/h1x-paso4.txt` líneas 6–12 |
| 5 | Baja (rompe un gate de CI) | EJEC-10 (entregas) | `packages/simulado/ejemplos/entregas/consultarEntrega.json` (cc723908e) trae `fondeadaPor: "93473614-6c08-4774-8-b0-6ea0ff4fdd88"`, UUID inválido: `simulado` falla aun con EJEC-10 integrado. | `evidencia/r10/simulado-prueba-ejec10.txt` |
| 6 | Media (coordinación) | orquestadora | 16 conflictos entre nice-mayer (EJEC-11, 884be0080) y EJEC-3 (e19d67a38) en `apps/movil` y `grupos.yaml`: los dos retiraron sorteo/permuta por separado. | `evidencia/r10/merge-tree.txt` |

### No cubierto (vuelta 10)
- Sin recorrido nuevo en navegador ni stack real en esta vuelta: la evidencia de recorrido es la de 3x (vueltas 8–9).
- `ci_pasos.sh` 15/15 y `test:front` 14/14 no se alcanzaron en ninguna variante (rama ni merge de prueba).
- Los 16 conflictos con nice-mayer no se resolvieron, ni siquiera en un merge de prueba: no se sabe si la app compila y pasa con EJEC-11.
- El merge de prueba con EJEC-10 no corrió `flutter test` (solo `ci_pasos.sh` y `simulado`).

### Desvíos del plan (vuelta 10)
- `git pull --rebase` antes del primer push intentó linealizar el merge (rebase sin `--rebase-merges`) y paró en un conflicto: se abortó con `git rebase --abort` sin cambios; el push fue fast-forward de 8104a92da. Los siguientes `pull` se hicieron con la rama ya publicada.
- El contenedor no traía Flutter ni clientes: Flutter 3.44.8 clonado del tag, `corepack` 4.18 por registro npm, `./gradlew generateOpenApiClients` + `yarn workspace … build` (igual que la CI). El ruido que dejan (`clientes/dart/**`, `packages/simulado/ejemplos/**`, `postman/**`, catálogos, `registro.tsv`, `gradlew.bat`) se descartó sin commitear.
- Se agregó el hito H13 (esta vuelta) con sus microtareas.

### Riesgos residuales (vuelta 10)
- Al integrar nice-mayer hay que resolver a mano 16 archivos de la app contra EJEC-11; sin eso, esta rama no se puede integrar.
- El HECHO de H8.S2.M11 depende de una decisión que Pablo no confirmó (abajo).

### Decisiones y ambigüedades (vuelta 10)
- **DECISION_REQUIRED (orquestadora/Pablo) — H13.S5.M1:** «¿Se trae `nice-mayer` (con EJEC-11 integrado, sin EJEC-10) a `claude/mvp-ejec3y-cierre` ahora para resolver los 16 conflictos de `apps/movil`, o se espera a que EJEC-10 esté integrado?» Esta sesión no lo hizo porque el encargo autoriza el merge de nice-mayer solo con EJEC-10 integrado.
- **DECISION_REQUIRED (Pablo) — H8.S2.M11 / UX-M-26:** la vuelta 8 activó `GoRouter.optionURLReflectsImperativeAPIs = true` (la URL refleja `push` en web), revirtiendo la decisión provisional de la vuelta 4 «no activar, pendiente de Pablo». Pregunta exacta: «¿En la versión web, la barra de direcciones debe mostrar la pantalla empujada (enlace directo, protegido por el test de acceso), o solo la ruta base como antes?» La fila queda HECHO por su evidencia; si Pablo dice que no, vuelve a DESCARTADO y se quita `url_en_web.dart`.
- H8.S2.M10 (UX-M-18) queda DESCARTADO por la decisión escrita de Pablo (`como_en_un_telefono.dart:8-16`, 9c2518d5a).
- Resolución del merge de prueba (no empujado): `entregas.yaml` del lado EJEC-10, `grupos.yaml` con `version: 2.0.0` de EJEC-11.

## Vuelta 9 — EJEC-3z2, nube (2026-12-03): UX-M-14 completo y corrida final

Relevo de EJEC-3z (cortada por límite de uso; no había dejado commits). Rama `claude/mvp-ejec3y-cierre`, commits 83a134ba5 → 47818db6d → 15c8a83d6 → el de cierre. Lote: `apps/movil` y `packages/diseno_flutter` (+ esta carpeta y las capturas de evidencia que los tests reescriben). Filas H1 no tocadas (EJEC-3x). Peldaño por área: UX-M-14 `TESTED` con prueba visual (capturas miradas en 3 anchos × 2 temas); no llega a `VERIFIED` porque no hubo recorrido en dispositivo ni navegador real; integración `BLOQUEADO`. Peldaño de la vuelta: **`TESTED`**.

### Completado (vuelta 9)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H12.S3.M5 | `CuerpoConPie` en contraseña, MFA, verificación profunda, subida del expediente, pedir cupo, unirse, invitar, retiro (antes no se desplazaba), traspaso, recarga y contrato de organizador; la molécula deja la lista perezosa para no perder lo escrito al bajar hasta el pie (95.3.3) | `flutter test test/widget/cuerpo_con_pie_test.dart` (paquete) | `+5`; el caso nuevo es rojo con la molécula anterior (`Found 0 widgets with text "Bs 150"`) ([r9/h12-s3-m5-m9-paquete.txt](evidencia/r9/h12-s3-m5-m9-paquete.txt)) |
| H12.S3.M6 | Test de texto 200 % por pantalla: a 2,0× el pie está dentro del desplazamiento y al final se ve y se toca; a 1,0× queda fijo; sin desborde | `flutter test test/capturas/pie_desplazable_200_test.dart` | `+132: All tests passed!` (11 pantallas × 3 anchos × 2 temas × 100/200 %) ([r9/h12-s3-m6-pie-200.txt](evidencia/r9/h12-s3-m6-pie-200.txt)) |
| H12.S3.M7 | Truncados al 200 %: barra con escala común (antes solo «Movimientos» se achicaba), acciones del saldo apiladas (se tocaban), fila «Estás en 1 grupo» apilada (se partía a mitad de palabra), chip de turno debajo del nombre (le dejaba un tercio de la tarjeta) | tests de barra, acciones y `truncados_200_test` | `+7`, `+3`, `+12`; los tres rojos sin el arreglo ([r9/h12-s3-m7-truncados.txt](evidencia/r9/h12-s3-m7-truncados.txt)) |
| H12.S3.M8 | Capturas 360/768/1280 × claro/oscuro con texto 200 % de todo lo tocado, miradas en hojas de contacto | los tres tests de capturas con `--update-goldens` en Linux 3.44.8 | 66 + 12 + 18 PNG en [r9/capturas/](evidencia/r9/capturas/) |
| H12.S3.M9 | `Casilla` y `GrupoRadio` dentro de una `Tarjeta`: la tinta del toque quedaba tapada (aserción de Flutter; preexistente, reproducida con el retiro de la rama inicial) | `flutter test test/widget/casilla_en_tarjeta_test.dart` (paquete) | `+2`; sin arreglo `+0 -2` |
| H12.S3.M10 | Desbordes al 200 % hallados por barrido de todas las rutas: tour 174 px, transparencia y reclamo 124 px | `flutter test test/capturas/desbordes_200_test.dart` | `+18`; sin arreglo `-6` (`overflowed by 174` / `111 pixels`) ([r9/h12-s3-m10-desbordes.txt](evidencia/r9/h12-s3-m10-desbordes.txt)) |
| H12.S3.M4 · H8.S2.M9 | UX-M-14 completo | suma de las anteriores + suite completa | ver H12.S5.M1 |
| H12.S5.M1 | Corrida final (excepción declarada en su CA) | `dart format`, `flutter analyze`, `dart analyze --fatal-infos`, `flutter test`, paquete unidad/widget/goldens/a11y, `test:a11y`, `yarn lint`, `yarn test:front`, `ci_pasos.sh` | 0 changed · No issues · No issues · **`+3067 ~1: All tests passed!`** · +191/+20/+16 · +6 · 10/10 · 13/14 · 11/15 ([r9/h12-s5-m1-final.txt](evidencia/r9/h12-s5-m1-final.txt), [r9/h12-s5-m1-ci_pasos.txt](evidencia/r9/h12-s5-m1-ci_pasos.txt)) |

**Clasificación de los rojos que aparecieron en la suite completa (regla 80.4)** — 8 en la primera corrida, todos causados por este trabajo y ninguno desborde:

| Test | Clase | Causa demostrada | Corrección |
|---|---|---|---|
| `h17_billetera_acciones` 2.0x ×2, `h10_texto_200` billetera, `h8_break_ui` billetera ×2 | cambio esperado | las acciones del saldo se apilan al 200 % | PNG regenerados en Linux 3.44.8 y mirados |
| `h10_texto_200` ingreso desplazado | cambio esperado | mismo contenido, 20 px de corrimiento tras el arrastre fijo del test (la molécula ya no es `ListView`) | PNG regenerado y mirado |
| `h8_subida_oscura` 320 × 200 % | cambio esperado | «Continuar» entró al desplazamiento (UX-M-14) | PNG regenerado y mirado; el localizador `find.byType(ListView)` pasó al `Scrollable` de `CuerpoConPie` (misma aserción) |
| `crear_grupo_etapa` «sobrevive a que el selector salga de pantalla» | TEST_BUG por requisito cambiado | la precondición exigía que el selector se desmontara; con la molécula nueva nada se desmonta, que es la garantía buscada | la precondición fija ahora que sigue montado; la aserción del requisito (`etapaMinima == INICIAL`) intacta |
| `h8_break_ui` «Todavía no estás en ningún pasanaku» (aparecía tras regenerar) | cambio esperado | con las acciones apiladas el vacío queda debajo de la primera vista | se baja hasta él con `dragUntilVisible` (el test ya lo hace para los movimientos) y se exige igual |
| `yarn lint` `@aportaya/diseno-flutter` | PRODUCT_BUG de este trabajo | `barra_pestanas.dart` llegó a 221 líneas (regla de 200) | la escala pasó a `barra_pestanas_escala.dart` (parte de la misma biblioteca); 10/10 |

### A medias (vuelta 9)
Ninguna de este lote.

### Pendiente (vuelta 9)
| ID | Estado | Qué lo destraba |
|---|---|---|
| H12.S4.M1 / H7.S1.M5 | BLOQUEADO | Igual que en la vuelta 8: la orquestadora integra EJEC-10 y EJEC-11 en `nice-mayer` (rama compartida, prohibida para esta sesión) y esta rama se actualiza desde ahí. Simulado en tres niveles contra dobles (ver vuelta 8). `test:front` (`@aportaya/simulado`, `entregas/consultarEntrega … fondeadaPor must match format "uuid"`) y `ci_pasos.sh` (mismos 4 FALLOS) siguen rojos por esto. |
| Filas H1.S1.* | fuera de esta sesión | EJEC-3x |

### Evidencia (vuelta 9)
```text
$ flutter test   (apps/movil, rama con los cambios de la vuelta 9)
08:16 +3067 ~1: All tests passed!
rc=0
$ flutter analyze
No issues found! (ran in 2.8s)
$ yarn turbo run lint --concurrency=1 --continue   (2.ª corrida)
 Tasks:    10 successful, 10 total
$ yarn turbo run test:front --concurrency=1 --continue
@aportaya/diseno-flutter:test:front: 00:29 +191: All tests passed!
@aportaya/movil:test:front: 02:49 +1099: All tests passed!
@aportaya/simulado:test:front:  Tests  1 failed | 433 passed (434)
 Tasks:    13 successful, 14 total
$ bash evidencia/r8/ci_pasos.sh
FALLOS: [6f · verificar_pruebas_web.py] [contratos · Postman sin divergencia] [contratos · Catalogo de operaciones sin divergencia] [workflow boveda-y-esquema · inventario_endpoints --check]
```

### No cubierto (vuelta 9)
- Sin dispositivo ni navegador real: todo es `flutter test` (VM) con fuentes reales cargadas; no hubo recorrido manual con el texto del sistema al 200 %.
- **Las capturas montadas con `montarRuta` (las de `pie_desplazable_200_test`, `desbordes_200_test` y las del rediseño) no se comparan**: pasan incluso contra una imagen negra (comprobado; con `montarParaCaptura` sí se compara: `Pixel test failed, 100.00%`). Es preexistente (lo mismo en `rediseno/capturas_test`) y la causa no quedó determinada. Lo que verifica en esos tests son las aserciones funcionales; las PNG son evidencia para mirar.
- Los títulos chicos de la cabecera compacta salen con «…» al 200 % en varias pantallas (p. ej. «Traspasar mi c…»): es el título que aparece al compactarse; el grande, que es el que se lee, baja de renglón. No se tocó.
- `packages/diseno_flutter/test/capturas/catalogo_capturas_test.dart` da `-16` (fuera de la CI); igual en el commit de partida 4c0f7770f (`+0 -16`): preexistente.
- El barrido de rutas fue a 360 × 200 % con el ejemplo `ok`; los estados vacío/error/peor caso de cada ruta al 200 % no se barrieron.

### Desvíos del plan (vuelta 9)
- El checkout principal dejaba `gradlew.bat` modificado (fin de línea) e impedía cambiar de rama: se trabajó en un worktree (`/home/user/wt-ejec3`); el cambio de `gradlew.bat` quedó en un `stash` del checkout principal, sin commitear.
- `CuerpoConPie` pasó de `ListView`/`CustomScrollView` a `SingleChildScrollView` + `Column` (mismo dibujo). No estaba pedido; se hizo porque con el pie al final del desplazamiento la lista perezosa desmontaba los campos de arriba (regla 95.3.3), con test rojo-antes/verde-después.
- Se agregaron H12.S3.M9 (tinta en `Tarjeta`) y H12.S3.M10 (desbordes del barrido): aparecieron en el camino, cada una con su CA y DoD.
- Umbral 1,3× centralizado en `atomos/texto_grande.dart` para las piezas nuevas; `SelectorSegmentado` conserva su literal (no se refactorizó).

### Riesgos residuales (vuelta 9)
- Con texto > 1,3× las acciones del saldo ocupan tres renglones: el inicio de la billetera es más largo y «Tus pasanakus» queda debajo de la primera vista a 360.
- La barra limita la escala de sus etiquetas a la que deja entrar «Movimientos» (a 360 ≈ 1,0×): crecen igual entre sí pero no hasta el 200 %. Es el compromiso de una barra de 5 casilleros; los íconos y la descripción accesible no cambian.
- `ci_pasos.sh` regenera `postman/**`, `servicios/auditoria/**/catalogo-operaciones.json` y `apps/backoffice/**/operaciones.json`, y una corrida de `test/capturas` reescribe `docs/trabajo/2026-10-21-rediseno-bancario/evidencia/antes/registro.tsv`: quedaron modificados sin commitear (fuera del lote).

### Decisiones y ambigüedades (vuelta 9)
- Con texto grande se apila (acciones, fila de grupos, chip de turno) en lugar de achicar la letra: el mismo criterio que ya usaban `SelectorSegmentado` y `CuerpoConPie`. Confirmar con diseño.
- Barra: escala común limitada por la etiqueta más larga (ver riesgos). Alternativa no tomada: abreviar «Movimientos». Confirmar con diseño (Pablo).
- H12.S5.M1 se cierra como HECHO porque su CA dice «todos rc=0 salvo lo declarado» y los dos rojos son los de H12.S4.M1; si se lee el CA sin esa excepción, vuelve a A MEDIAS. Confirmar con la orquestadora.

## Vuelta 8 — EJEC-3y, nube (2026-12-03): filas A MEDIAS de H7–H10

Rama `claude/mvp-ejec3y-cierre` (nueva, desde `origin/claude/mvp-ejec3-movil-ciclo` @ b471a2a61…). En paralelo con EJEC-3x (filas H1.S1.*, no tocadas acá). Peldaño por área: suite Flutter de la app y UX-M-24/26 `TESTED` (VM; UX-M-26 también en Chrome real); integración de contratos `BLOQUEADO`. Peldaño de la vuelta: **`TESTED`**.

### Completado (vuelta 8)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H12.S1.M1 | Preparación igual a la CI | `flutter analyze` | `No issues found!` rc=0 ([r8/h12-s1-m1-prep-analyze.txt](evidencia/r8/h12-s1-m1-prep-analyze.txt)) |
| H12.S1.M2 | Línea base clasificada | `flutter test --file-reporter json` | `+2718 ~1 -73: Some tests failed.` 73 = 69 base + 4 reloj ([r8/h12-s1-m2-fallos-rama-inicial.tsv](evidencia/r8/h12-s1-m2-fallos-rama-inicial.tsv)) |
| H12.S2.M1 | R3-33: inicio sugerido de crear grupo desde `relojDeSesionProvider` | `flutter test test/pasanaku/crear_grupo_plan_test.dart` + `test/capturas/ejec3_capturas_test.dart` | rojo sin arreglo (`Found 0 widgets with text containing empieza el 7 feb 2030`), verde con él `+7`; capturas `+78` ([r8/h12-s2-m1-reloj.txt](evidencia/r8/h12-s2-m1-reloj.txt)) |
| H12.S2.M2 | Los 69 de base, por grupo | `flutter test test/capturas` | `05:15 +1526: All tests passed!` ([r8/h12-s2-m2-*.txt](evidencia/r8/)) |
| H12.S3.M1 | UX-M-18 → DESCARTADO | `git log` de `como_en_un_telefono.dart` | decisión de Pablo Arauz Caballero, 9c2518d5a (2026-09-17) |
| H12.S3.M2 | UX-M-24: la nota de custodia nunca queda tapada por el pie | `flutter test test/identidad/nota_de_custodia_visible_test.dart` | `+18: All tests passed!`; capturas 360/768/1280 × claro/oscuro miradas ([r8/h12-s3-m2-custodia.txt](evidencia/r8/h12-s3-m2-custodia.txt), [r8/capturas/](evidencia/r8/capturas/)) |
| H12.S3.M3 | UX-M-26: URL refleja `push` en web | `flutter test test/unidad/url_refleja_push_test.dart` (+ `--platform chrome`) | `+5: All tests passed!` en VM y Chrome ([r8/h12-s3-m3-url.txt](evidencia/r8/h12-s3-m3-url.txt)) |
| H8.S4.M1 · H9.S1.M4 · H10.S3.M1 | Suite completa y gates de la app | `flutter analyze`, `flutter test`, `test:front` app, `test:a11y`, `dart format` | No issues · `+2905 ~1: All tests passed!` · +1099 · +6 / +16 · 0 changed ([r8/h12-s5-m1-*.txt](evidencia/r8/)) |

**Clasificación de los 73 (regla 80.4).** Ningún fallo era desborde ni excepción de la app; todos eran comparación de imagen, PNG inexistente o cobertura del inventario.

| Grupo | N | Clase | Causa demostrada | Corrección |
|---|---|---|---|---|
| `ejec3_capturas_test` crear grupo | 4 | PRODUCT_BUG menor + TEST_BUG | `crear_grupo_plan.dart` usaba `DateTime.now()`; la captura dependía del día | `hoy` inyectado desde `relojDeSesionProvider`; captura con reloj fijo; 4 PNG regenerados (miran «8 Diciembre 2026» = 1-dic + 7) |
| `rediseno/capturas_test` traspaso | 30 | DATA | PNG «antes» nunca generado (`Could not be compared against non-existent file`) | generados y mirados |
| `rediseno/inventario_test` | 1 | TEST_BUG (cobertura) | reglamento, integrante y unirse-a-un-grupo sin captura | agregadas a la matriz (+90 capturas, todas `sin-excepcion` en `registro.tsv`) |
| `h17_capturas_test` + `h17_billetera_acciones_test` | 30 | TEST_BUG | la billetera lee `/grupos/participaciones` desde el rediseño y el doble no contestaba: la captura nueva habría fijado un error de red | doble declarado con lista vacía (como `h8_break_ui_test`) y capturas del diseño actual; aserciones M7 (`textoCortado=false`, tres acciones) intactas |
| `continuar_alta_captura_test` | 4 | TEST_BUG (referencia vieja) | 1,7–3,1 % de diferencia: suavizado y franja de la build de prueba | regenerados y mirados |
| `movimiento/barra_de_pestanas_test` | 4 (28 cuadros) | TEST_BUG (referencia vieja) | íconos Lucide (ADR-053) y suavizado | regenerados y mirados |

Todo PNG se regeneró en Linux con Flutter 3.44.8 (el mismo tag de la CI), solo con filtros por archivo o por nombre, y se miró al menos una muestra por grupo.

### A medias (vuelta 8)
#### H12.S3.M4 / H8.S2.M9 — UX-M-14 (texto 200 %)
- Qué anda: `CuerpoConPie` (`packages/diseno_flutter/lib/moleculas/cuerpo_con_pie.dart`) deja el pie fijo hasta 1,3× y lo pasa al final del desplazamiento con más; `cuerpo_con_pie_test` `+3` (1,0× fijo, 1,3× exacto fijo, 2,0× dentro). Aplicado al ingreso y a crear grupo; goldens `ingreso-360-200{,-desplazado}` regenerados y mirados; `test/identidad` + crear grupo + `h10_texto_200` `+175`.
- Qué no anda: recarga (otro armado, `SingleChildScrollView`), la fila «Estás en 1…» de la billetera, el chip «Turno 1», la etiqueta «Movimientos» de la barra, y «Aportar Recargar» que quedan pegados al 200 % (visto en `m7-despues-movil-texto2.0x-*`).
- Qué falta exactamente: aplicar `CuerpoConPie` a recarga; decidir el tratamiento de la fila, el chip y la barra con texto 200 % (diseño); test de texto 200 % por cada una y capturas.
- Dónde quedó: rama `claude/mvp-ejec3y-cierre`, compila (`flutter analyze` No issues), suite completa en verde.

#### H12.S5.M1 — Corrida final
- Qué anda: `flutter analyze`, `dart format`, `flutter test` completo `+2905 ~1`, `yarn lint` 10/10, `test:a11y` +6/+16, `test:front` de 13 de 14 paquetes.
- Qué no anda: `yarn test:front` falla en `@aportaya/simulado` (1 test: `entregas/consultarEntrega … fondeadaPor must match format "uuid"`) y `ci_pasos.sh` da 11/15.
- Qué falta exactamente: integrar EJEC-10 y EJEC-11 (ver H12.S4.M1) y volver a correr los dos.
- Dónde quedó: [r8/h12-s5-m1-test-front.txt](evidencia/r8/h12-s5-m1-test-front.txt), [r8/h12-s5-m1-ci_pasos.txt](evidencia/r8/h12-s5-m1-ci_pasos.txt).

### Pendiente (vuelta 8)
| ID | Estado | Qué lo destraba |
|---|---|---|
| H12.S4.M1 / H7.S1.M5 | BLOQUEADO | La orquestadora integra EJEC-10 (`claude/mvp-ejec10-entregas-stepup`, entregas 2.10.0 con `consultarMiCobro` implementado y sus ejemplos) y EJEC-11 en `nice-mayer`; esta rama se actualiza desde ahí. Experimento: con EJEC-10 mergeado en un worktree descartable, ci_pasos pasa a 13/15 (quedan los 2 de grupos) ([r8/ci_pasos-experimento-con-ejec10.txt](evidencia/r8/ci_pasos-experimento-con-ejec10.txt)); el merge da 2 conflictos (contrato y cliente Dart de entregas) que se resuelven con la versión de EJEC-10. EJEC-11 da conflictos en `apps/movil` (vi los 10 primeros; REV-3 contó 16). La app ya está probada contra dobles del contrato en tres niveles (aceptado, límite, inválido). |
| Filas H1.S1.* | fuera de esta sesión | EJEC-3x |

### Evidencia (vuelta 8)
```text
$ flutter test   (apps/movil, rama 9b9b001d2)
06:11 +2905 ~1: All tests passed!
rc=0
$ yarn turbo run test:front --concurrency=1 --continue
@aportaya/movil:test:front: 02:15 +1099: All tests passed!
@aportaya/diseno-flutter:test:front: 00:22 +177: All tests passed!
@aportaya/simulado:test:front:  Tests  1 failed | 433 passed (434)
 Tasks:    13 successful, 14 total
$ yarn turbo run lint --concurrency=1 --continue
 Tasks:    10 successful, 10 total
$ bash evidencia/r8/ci_pasos.sh
FALLOS: [6f · verificar_pruebas_web.py] [contratos · Postman sin divergencia] [contratos · Catalogo de operaciones sin divergencia] [workflow boveda-y-esquema · inventario_endpoints --check]
```

### No cubierto (vuelta 8)
- Sin backend real ni stack: todo contra dobles declarados (sintéticos).
- `url_en_web.dart` se llama en `app.dart`; el test ejercita la función y el enrutador real, no el arranque completo de `AppAportaYa`. No hubo recorrido manual en un navegador con la app servida.
- UX-M-14: recarga, fila de grupos, chip de turno y barra (arriba).
- El `~1` de la suite es `e2e_local/cliente_refresco_backend_test` (skip condicional preexistente: «requiere backend identidad local»).
- Una corrida completa de `test/capturas` reescribe `docs/trabajo/2026-10-21-rediseno-bancario/evidencia/antes/registro.tsv` (+1110 renglones por el `tearDownAll` que acumula): comportamiento preexistente; se descartó ese cambio salvo las 120 líneas de las pantallas nuevas.

### Desvíos del plan (vuelta 8)
- `yarn` 4.18 por `COREPACK_NPM_REGISTRY=https://registry.npmjs.org` (repo.yarnpkg.com no resuelve en la nube).
- `yarn test:front` y `yarn lint` corridos con `turbo --concurrency=1` (regla 70: un runner a la vez); en paralelo `diseno-flutter` falló por un archivo temporal de `flutter_tools` borrado por otra corrida.
- UX-M-26: se activa `optionURLReflectsImperativeAPIs`, revirtiendo la decisión provisional de la vuelta 4 («no activar», pendiente de Pablo): el CA pedía que la URL refleje `push` y el riesgo que advierte go_router se cubre con el test de enlace directo protegido.
- `h10_texto_200_test` (ingreso): «Ingresar a la vista» pasó a «Ingresar existe y al final del desplazamiento se ve y se toca», porque UX-M-14 cambió el requisito (pie dentro del scroll a 200 %).

### Riesgos residuales (vuelta 8)
- Las capturas regeneradas de otros trabajos (H17, continuar alta, barra, rediseño) reemplazan su evidencia histórica por el diseño actual; la versión anterior queda en el historial de git.
- Observación en capturas nuevas (no son defectos de layout): con los ejemplos `ok` del contrato, traspaso se ve vacío, el reglamento muestra «texto» y el integrante, el candado.
- El build deja modificados `packages/simulado/ejemplos/**` y `clientes/dart/aportes/**` (R3-31): no se commitearon.

### Decisiones y ambigüedades (vuelta 8)
- UX-M-18 DESCARTADO por la decisión escrita de Pablo (web «dentro de un teléfono»). Una tablet nativa con ancho de lectura sería decisión nueva: Pablo.
- UX-M-26 activado (ver desvíos): confirmar con Pablo.
- Umbral del pie desplazable = 1,3×, el mismo de `SelectorSegmentado` (R3-30 lo cuestiona): confirmar con diseño.

## Vuelta 9 — EJEC-3x2, nube (2026-12-03): cierre del recorrido real H1 (relevo de EJEC-3x), rama `claude/mvp-ejec3x-recorrido`

Peldaño por área: recorrido de la app contra el stack real **`VERIFIED`** en pasos 1–5 (UI real + persistencia real + consola y red revisadas + capturas miradas), paso 6 **`VERIFIED` en el registro de la cuenta y contra doble en la lectura de la entrega** (regla 65); H1.S2.M9 **`VERIFIED`** (test rojo→verde + capturas en 4 viewports y 2 temas). Peldaño del trabajo: sigue **`TESTED`** (las A MEDIAS de vueltas anteriores).

### Completado (vuelta 9)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S2.M8 | Entorno re-creado (contenedor NUEVO): stack 16/16, Flutter 3.44.8, clientes, build web; estado de P1–P3 re-creado por API con el guion existente | `ciclo_central_stack.sh` · `flutter build web` · `stack/arnes/preparar_estado.py` | 16/16, 1849=1849, rc=0, P1/P2/P3 PASS ([h1x-entorno-v9.txt](evidencia/h1x-entorno-v9.txt)) |
| H1.S2.M5b | Paso 4 por la UI: «Iniciar el grupo» → «Sí, iniciar» → CONFORMADO 3 cupos/3 periodos; 3 firmas N+1 por la UI; aportes crea las 3 cuotas; la app muestra «Aportar Bs 100,00 · vence el 16 dic 2026» | `node stack/arnes/paso4.js` | `POST /inicio` 200 CONFORMADO; periodo 1 ABIERTO; 3 obligaciones PENDIENTE 100.00 ([h1x-paso4.txt](evidencia/h1x-paso4.txt)) |
| H1.S2.M6 | Paso 5 por la UI con el código actual: lectura de la cuota y pago con saldo de las 3 integrantes; doble toque = 1 POST | `node stack/arnes/paso5.js` + `python3 stack/arnes/paso5.py post` | 3 × `pago-con-saldo` 201 PAGADO; duplicado 200 mismo pagoId esNuevo=false, 1 fila; cuota ajena 422 AP-CU21-06; sin clave 400; mayor 3 asientos 100/100, Σ 300.00 = 300.00 ([h1x-paso5.txt](evidencia/h1x-paso5.txt)) |
| H1.S2.M7 | Paso 6 por la UI: cuenta bancaria REAL (carnet ajeno 422 AP-CU18-01 en el campo; propio 201 PENDIENTE; misma cuenta otra vez 200 esNueva=false; disponibilidad ajena 422) + `GET /entregas/mi-cobro` contra doble de red en límite/correcto/inválido (503 y sin `neto`) | `ESC=… node stack/arnes/paso6.js` + `python3 stack/arnes/paso6.py` | todo como el contrato; capturas miradas ([h1x-paso6.txt](evidencia/h1x-paso6.txt)) |
| H1.S2.M9 | (bug destapado) «Los 1 cupos libres se cierran» → «El cupo libre se cierra» | `flutter test test/pasanaku/inicio_confirmacion_texto_test.dart` | rojo `+2 -1` → `+3: All tests passed!`; `test/pasanaku`+`iniciar_grupo_test` `+224`; analyze No issues; capturas 390/360/768/1280 ([h1x-m9-texto-inicio.txt](evidencia/h1x-m9-texto-inicio.txt)) |
| H1.S1.M1–M3, M5 | Cerradas con la evidencia de H1.S2 (M3, M4, M5, M6) | ver filas | ver PLAN |
| H1.S1.M6 | Cerrada contra doble declarado en la lectura (registro real) | H1.S2.M7 | ver PLAN |

### A medias (vuelta 9)
Ninguna de H1. Siguen A MEDIAS, sin cambio en esta vuelta: H7.S1.M5, H8.S2.M6, H8.S2.M9, H8.S2.M10, H8.S2.M11, H8.S4.M1, H9.S1.M4, H10.S3.M1 (detalle en sus vueltas, abajo).

### Pendiente (vuelta 9)
| ID / tema | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 / H1.S2.M4 contra lo real sin adaptador | cerrado con adaptador declarado | integrar grupos 2.0.0 (EJEC-11) y repetir el paso 2 sin el adaptador |
| H1.S1.M6 / H1.S2.M7 lectura real | cerrado contra doble | integrar entregas 2.4.0 (EJEC-10: `GET /entregas/mi-cobro`) y repetir los 3 niveles sin `page.route` |

### Hallazgos para otros dueños (registrados, NO corregidos: fuera del lote `apps/movil`)
| # | Dónde | Qué | Evidencia |
|---|---|---|---|
| 1 | nucleo-financiero (CU-10/11 vs CU-24) | **Las recargas confirmadas no dejan asiento en el mayor**: 3 órdenes ACREDITADAS (saldo 150.00 cada una) y la marca del mayor siguió en 25; `asiento_contable` BILLETERA = 12 (las de la semilla). Choca con 91.1.5 (el saldo sale del mayor). | h1x-paso5.txt |
| 2 | entregas (CU-18) | `cuenta_bancaria_beneficiario.titular_documento` se guarda **en claro** (el número de cuenta va cifrado + hash). A confirmar con Pablo si es intencional (90.2). | h1x-paso6.txt |
| 3 | nucleo-financiero (consumidor) | CU-24 registra los asientos del aporte con `traza=sin-traza`: el correlationId no llega por el evento (98.5). | h1x-paso5.txt |
| 4 | grupos | Tras iniciar 3/4, la base deja 1 cupo en LIBRE con `cupos_totales=3`; la firma N+1 responde `grupoConformado=false` con el grupo CONFORMADO. | h1x-paso4.txt |
| 5 | app (UX, para EJEC-3z2) | (a) participante sin grupos propios: el nombre accesible de la tarjeta del grupo empieza con «Todavía no organizás ningún grupo.»; (b) segunda «manija» de hoja dibujada fuera de la hoja de confirmación; (c) «Tu aporte quedó registrado» sin acción para volver; (d) disponibilidad `false` con `restanteSegundos=0` se muestra como «Espera de seguridad · Vencido» sin el motivo del servidor. | h1x-paso4/5/6, h1x-m9 |

### Evidencia (vuelta 9)
`evidencia/h1x-entorno-v9.txt`, `h1x-paso4.txt`, `h1x-paso5.txt`, `h1x-paso6.txt`, `h1x-m9-texto-inicio.txt`; capturas en `evidencia/capturas/h1x/` (`h1x-paso4-*`, `h1x-paso5-*`, `h1x-paso6-*`, `m9/`); arnés en `evidencia/stack/arnes/` (`preparar_estado.py`, `paso4.js`, `paso5.js`/`.py`, `paso6.js`/`.py`).
```text
$ flutter test test/pasanaku/inicio_confirmacion_texto_test.dart
00:00 +3: All tests passed!
$ flutter test test/widget/iniciar_grupo_test.dart test/pasanaku
00:47 +224: All tests passed!
DUPLICADO (LIMITE): 200 pagoId igual=True esNuevo=False · filas aportes.pago de esa obligacion=1
total del tramo: Σdebe=300.00 Σhaber=300.00
POST /api/v1/cuentas-bancarias -> 201 {"cuentaId":"cecfe0b7-…","numeroEnmascarado":"***","estado":"PENDIENTE","esNueva":true}
```

### No cubierto (vuelta 9)
- Pasos 1–3 NO se repitieron por la UI en esta vuelta (el contenedor era nuevo): su estado se re-creó por API con el guion existente; la evidencia por la UI es la de la vuelta 8 (h1x-paso1..3).
- Almacén: en esta vuelta, doble s3mock del guion (MinIO real ya probado en la vuelta 8); solo sirvió para re-crear el estado.
- Saldo previo al aporte: recarga por API con el «QR de PRUEBA» (doble de la pasarela de dev del producto), no por la UI de la billetera.
- Reversa del aporte (contra-asiento), conciliación con la pasarela real, verificación de la cuenta por AportaYa, espera de seguridad real y desembolso: no ejercitados.
- «Misma clave con otro cuerpo» en `pago-con-saldo`: no se puede ejercitar (cuerpo vacío; el 400 es por la lista blanca).
- Prueba visual de pasos 4–6 solo en 390×844 claro (M9 sí en 4 viewports y 2 temas). Sin lector de pantalla.
- `flutter test` completo no se corrió (solo los dirigidos).

### Desvíos del plan (vuelta 9)
- Se agregaron H1.S2.M5b (paso 4 por la UI, el «resto» de M5), H1.S2.M8 (re-crear el entorno: el contenedor se reinició) y H1.S2.M9 (bug destapado).
- Los jars de entregas/grupos se construyeron con los dos yaml de `e41918a62^` en el árbol de trabajo solo durante `bootJar` (mismo desvío de M1); restaurados con `git checkout HEAD` y no commiteados.
- `clientes/dart/aportes/lib/aportaya_cliente_aportes.dart` queda modificado por el generador (R3-31, de otro dueño): no se commiteó.

### Decisiones y ambigüedades (vuelta 9)
- El duplicado se probó repitiendo por API el pedido EXACTO que mandó la app (URL, cuerpo y la Idempotency-Key capturada del navegador): es la misma operación, no una sintética.
- El doble de `mi-cobro` se puso a nivel de red del navegador (no con `COBRO_SIMULADO`) para que el registro de la cuenta y la disponibilidad sigan siendo reales. A confirmar con EJEC-10 que los cuerpos sintéticos coinciden con su 2.4.0.
- `titular_documento` en claro: se registra como hallazgo, no se decide (Pablo).

## Vuelta 8 — EJEC-3x, nube (2026-12-03): recorrido real de punta a punta (H1.S2), rama `claude/mvp-ejec3x-recorrido`

Estado por fila (se actualiza tras cada paso): ver tabla H1.S2 del PLAN.

### Completado (vuelta 8)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S2.M1 | Stack real 16/16 + MinIO real compilado del código oficial (quay.io, Docker Hub y mirror.gcr.io sin la imagen) | `bash despliegue/ensayos/ciclo_central_stack.sh --sin-build` + `mc version info` | 16/16 healthy, nginx 200, bucket versionado y privado ([h1x-entorno.txt](evidencia/h1x-entorno.txt)) |

### A medias (vuelta 8)
Cerradas en la vuelta 9 (ver arriba).

### Pendiente (vuelta 8)
Ninguna: H1.S2.M2–M5 se cerraron en la vuelta 8 y M5b–M9 en la vuelta 9 (ver PLAN y arriba).

**Desvío:** `servicios/entregas` y `servicios/grupos` NO compilan en esta rama (e41918a62 trajo solo los OpenAPI de EJEC-10/11). Sus jars se construyeron en un worktree descartable con esos dos yaml en `e41918a62^`; nada de `servicios/**` se commiteó.

## Vuelta 7 — relevo d, nube (2026-12-02/03): R3-27 de REV-3 vuelta 2

Informe: `origin/claude/mvp-rev3-movil:docs/trabajo/2026-12-02-rev3-movil/INFORME.md` (FAIL: 1 Media R3-27, 4 Bajas). Peldaño del área «acceso al aporte en mi estado y en el grupo»: **`TESTED`** contra doble declarado (proveedores sobreescritos con datos sintéticos, `cuotasDeGolden`); sin `aportes` real.

### Completado (vuelta 7)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H11.S1.M1 | La sonda de REV-3 como test con aserciones, en tres niveles (correcto: cae y vuelve por botón y por deslizar; límite: solo cae la cuota, cargando al abrir y al reintentar; inválido: 404 sin reintento, sigue caído) — **rojo en a2edfe87b** | `flutter test test/pasanaku/r3_27_reintento_cuotas_test.dart` | `+1 -6: Some tests failed.` EXIT=1, los de la sonda `Expected: <2> Actual: <1>` ([r7/h11-s1-m1-rojo.txt](evidencia/r7/h11-s1-m1-rojo.txt)) |
| H11.S1.M2 | `PantallaMiEstado` invalida `obligacionesAbiertasProvider` en «Volver a intentar» y al deslizar (y espera las dos lecturas); `PantallaDelGrupo` la invalida al deslizar; `AccesoAlAporte` muestra «Pagar mi cuota» apagado con «Buscando tu cuota» mientras se pide (antes no mostraba nada) y, ante una caída, su propio «Volver a intentar» (no ante 404 / lectura inexistente / rechazo de regla, como R3-12) | mismo test + `test/pasanaku` | `+7: All tests passed!`; `test/pasanaku` `+210: All tests passed!` ([r7/h11-s1-m2-verde.txt](evidencia/r7/h11-s1-m2-verde.txt)) |
| H11.S2.M1 | Gates de la CI de la app; 6 goldens regenerados | `flutter analyze`, `dart format --set-exit-if-changed`, `typecheck`, `verificar_frontend.py movil`, `test:front`, `test:a11y`, `test:goldens` (movil y diseno-flutter) | todos EXIT=0: No issues · 0 changed · `TODO OK` · +1075 · +6 · +274 · +20 ([r7/gates-final.txt](evidencia/r7/gates-final.txt)) |
| H11.S2.M2 | Bajas R3-28..31 evaluadas | lectura del informe | ninguna cabe en el lote (ver abajo) |

**Por qué cambiaron goldens (6 PNG, todos «mi estado · cargando»):** `h10-grupos-mi-estado-cargando-{claro-360,claro-412,claro-600,oscuro-412,oscuro-600}-130.png` y `h8-grupos-mi-estado-cargando-oscuro-360-130.png` (en `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/`). Antes, mientras se leía la cuota, el acceso al aporte no se dibujaba; ahora se ve «Pagar mi cuota» apagado con «Buscando tu cuota» (el estado cargando que pide la tarea). Diferencia acotada a y≥280 (el botón nuevo y el corrimiento de lo de abajo). Regenerados en Linux con Flutter 3.44.8 (`flutter test --update-goldens` de los dos archivos) y mirados antes y después, claro y oscuro: [r7/goldens/](evidencia/r7/goldens/).

**Desvío dentro del hito:** la primera corrida de goldens dio 12 rojos ([r7/gates-1.txt](evidencia/r7/gates-1.txt)). 6 eran los de arriba; los otros 6 («error») fallaban por la aserción existente «un solo Volver a intentar»: el arreglo dibujaba dos (el del estado y el de la cuota). No se tocó la aserción: con el estado caído, su «Volver a intentar» ya pide la cuota, así que `AccesoAlAporte(conReintentoPropio: !estado.hasError)` no repite el suyo. Esos 6 PNG quedaron **sin cambio**, y el test de R3-27 fija que en la sonda hay exactamente un «Volver a intentar».

### A medias (vuelta 7)
Ninguna de H11. Siguen A MEDIAS las de vueltas anteriores (H1.S1.*, H7.S1.M5, H8.*, H9.S1.M4, H10.S3.M1), sin cambio.

### Pendiente (vuelta 7)
| ID / hallazgo | Estado | Qué lo destraba |
|---|---|---|
| R3-28 (Baja) | fuera del lote | Contrato `grupos.yaml` (P-19) e integración de EJEC-11 antes que EJEC-3: decisión de orden de merge de la orquestadora |
| R3-29 (Baja) | fuera del lote | `RestriccionVigente` sin moneda: contrato de `garantia` |
| R3-30 (Baja) | fuera del lote | Umbral `1.3` en `packages/diseno_flutter/lib/atomos/selector_segmentado.dart` (el lote es `apps/movil`) |
| R3-31 (Baja) | fuera del lote | El build de la app deja `packages/simulado/ejemplos` y `clientes/dart/aportes` modificados (reproducido: 7 modificados, 8 sin seguir). No se commitearon. Dueño de `packages/simulado` |

### No cubierto (vuelta 7)
- `flutter test` completo no se corrió (solo `test:front`, `test:a11y`, `test:goldens` y `test/pasanaku`). La comparación 69 = 69 contra la base es de la vuelta 6 / REV-3.
- Sin `aportes` real ni stack: verificado contra doble. Sin lector de pantalla real; el botón apagado lleva el motivo en texto visible.
- `PantallaDelGrupo`: el cambio de deslizar no tiene test propio (su `AccesoAlAporte` sí queda cubierto por el reintento propio).
- No se tocaron los archivos retirados por EJEC-11 (ni hizo falta).

## Vuelta 6 — relevo c, nube (2026-12-02): los 101 fallos de `flutter test`

Peldaño del área «goldens y tests de la app»: **`TESTED`** (gates de la CI y tests dirigidos en verde, suite completa con 0 fallos propios). No `REGRESSION_VERIFIED`: la suite completa no da «All tests passed» por los 69 de la base.

### Completado (vuelta 6)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H10.S1.M1–M4 | Flutter 3.44.8, dos corridas completas (base y rama) y clasificación | `flutter test --reporter json` (×2) | base 69 · rama 101 · solo rama 32 · solo base 0 ([r6/clasificacion-101.md](evidencia/r6/clasificacion-101.md)) |
| H10.S2.M1 | C3: el ejemplo del campo vuelve a 1 línea con elipsis (regresión de UX-M-06); el lector sigue sin leerlo como nombre | `flutter test test/goldens/h10_texto_200_test.dart` (sin update) | `+3: All tests passed!`; `diseno_flutter` +174/+16/+20 ([r6/h10-s2-m1-ejemplo-una-linea.txt](evidencia/r6/h10-s2-m1-ejemplo-una-linea.txt)) |
| H10.S2.M2 | C1: los goldens de «mi estado» fijan las cuotas con un doble sintético declarado (`test/goldens/cuotas_de_golden.dart`); 25 PNG regenerados porque «Aportar» como principal, «Invitar» secundario (UX-M-01, R3-14) y el «al día» sin «Por aportar Bs 0,00» (UX-M-10) son cambios intencionales de las vueltas 2–3; la aserción «Invitar queda dentro de la vista» se conserva y usa `showOnScreen` | `flutter test` de los 2 archivos, sin update | `+24: All tests passed!` ([r6/h10-s2-m2-mi-estado.txt](evidencia/r6/h10-s2-m2-mi-estado.txt)) |
| H10.S2.M3 | C2: 6 PNG de la lámina 3 del tour regenerados por el texto nuevo «Tu turno sale de tu calificación…» (e19d67a38, sorteo retirado por decisión de negocio) y mirados | `flutter test` de los 2 archivos, sin update | `+25: All tests passed!` ([r6/h10-s2-m3-tour.txt](evidencia/r6/h10-s2-m3-tour.txt)) |
| H10.S2.M4 | Los 69 de la base evaluados por grupo con causa (decisión: no regenerar evidencia de otros trabajos) | `flutter test` completo en la base | 69 = 69 ([r6/clasificacion-101.md](evidencia/r6/clasificacion-101.md)) |
| H10.S2.M5 | `inventario_test`: `/cobrar` (ruta de esta rama) y `/pasanaku/grupos/:grupoId` cubiertas con motivo (capturadas en `ejec3_capturas_test`) | `flutter test test/capturas/rediseno/inventario_test.dart` | faltan solo las 3 de la base ([r6/h10-s2-m5-inventario.txt](evidencia/r6/h10-s2-m5-inventario.txt)) |

### A medias (vuelta 6)
#### H10.S3.M1 / H9.S1.M4 / H8.S4.M1 — `flutter test` completo de `apps/movil`
- Qué anda: análisis, formato, `verificar_frontend` y los tres jobs de tests de la CI (`test:front` +1068, `test:a11y` +6, `test:goldens` +274). La suite completa: `success 2715 · fallos 69`, y los 69 son exactamente los de la base ([r6/final-flutter-test.txt](evidencia/r6/final-flutter-test.txt)).
- Qué no anda: `flutter test` sin filtro termina rc=1.
- Qué falta exactamente: que el dueño de cada evidencia regenere o retire sus capturas (tabla «Los 69 de la base»). No es de esta rama.
- Dónde quedó: rama `claude/mvp-ejec3-movil-ciclo`, compila, analyze limpio.

### Los 69 de la base (no corregidos, con causa)
| Conteo | Archivo | Causa | Quién |
|---|---|---|---|
| 30 | `test/capturas/rediseno/capturas_test.dart` | Las referencias de `grupos/traspaso` no existen («non-existent file»): la pantalla entró al inventario sin generar sus capturas | dueño del rediseño bancario / traspaso |
| 24 | `test/capturas/h17_capturas_test.dart` | Evidencia histórica (2026-10-08) de billetera/login/MFA/selector de fecha anteriores al rediseño bancario: la pantalla actual es otra | dueño de H17 (endurecimiento integral) |
| 6 | `test/capturas/h17_billetera_acciones_test.dart` | Ídem: billetera con saldo/no activa en el diseño viejo | ídem |
| 4 | `test/capturas/continuar_alta_captura_test.dart` | Evidencia del 2026-10-30; el alta cambió después (diferencia de página entera) | dueño de continuar-alta |
| 4 | `test/capturas/movimiento/barra_de_pestanas_test.dart` | Cuadros de animación que el propio archivo dice que «NO son goldens de comparación» pero usan `matchesGoldenFile` | dueño del rediseño bancario |
| 1 | `test/capturas/rediseno/inventario_test.dart` | `reglamento`, `integrante/:cupoId` y `unirse-a-un-grupo` no tienen captura en ninguna suite | dueño de las pantallas de pasanaku |

### Pendiente (vuelta 6)
Ninguno: H9.S3.M1 pasó a DESCARTADO, reemplazada por H10.

### Evidencia de la vuelta 6
Todo en [evidencia/r6/](evidencia/r6/): `flutter-version.txt`, `clasificacion-101.md`, `fallos-base-bde5d0fe7.tsv`, `fallos-rama-816ed3bca.tsv`, `fallos-solo-rama.tsv`, `h10-s2-m1-ejemplo-una-linea.txt`, `h10-s2-m2-mi-estado.txt`, `h8-invitar-ensurevisible-experimento.txt`, `h10-s2-m3-tour.txt`, `h10-s2-m5-inventario.txt`, `final-analyze.txt`, `final-gates-estaticos.txt`, `final-gates-ci.txt`, `final-flutter-test.txt`, `fallos-rama-final.tsv`.
```text
$ flutter analyze
No issues found! (ran in 15.2s)
$ dart format --output=none --set-exit-if-changed lib test
Formatted 711 files (0 changed) in 1.50 seconds.
$ flutter test test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion --timeout 60s
02:50 +1068: All tests passed!
$ flutter test test/a11y --timeout 60s
00:02 +6: All tests passed!
$ flutter test test/goldens --timeout 60s
00:53 +274: All tests passed!
$ flutter test --reporter json      # rama, al cerrar
success 2715 · error 68 · failure 1 · skip 1  → 69 fallos; en la rama y no en la base: (ninguno)
```

### No cubierto (vuelta 6)
- Los 31 PNG regenerados (25 «mi estado» + 6 tour) se hicieron en este contenedor (Linux, Flutter 3.44.8), no en el runner de la CI; el job `App — goldens (Linux)` no corrió para esta rama. Los 243 goldens que no se tocaron pasan píxel a píxel acá, lo que indica el mismo render.
- Se miraron 9 de los 31 PNG regenerados (cargando/error/deuda/al día en 360, deuda 600, h8 deuda «acciones», tour 360 oscuro y 600 claro), no los 31.
- No hubo recorrido contra el backend real en esta vuelta.

### Desvíos del plan (vuelta 6)
- Se agregó H10.S2.M5 (inventario) al ver que una de las rutas faltantes era `/cobrar`, de esta rama.
- La aserción de layout de `h8_grupos_mi_estado_oscuro_test` ahora trae «Invitar» con `showOnScreen` en vez de `Scrollable.ensureVisible`. La aserción (dentro de la vista) es la misma; el experimento muestra que `ensureVisible` no movía nada en `NestedScrollView` (784→784) y `showOnScreen`, que es lo que usan el foco de teclado y el lector, sí lo trae (676).
- El generador de clientes vuelve a tocar `clientes/dart/aportes/lib/aportaya_cliente_aportes.dart`, y la suite completa agrega líneas a `docs/trabajo/2026-10-21-rediseno-bancario/evidencia/antes/registro.tsv`. Ninguno de los dos se commitea.

### Decisiones y ambigüedades (vuelta 6)
- A-H10-1: los 25 PNG de «mi estado» y los 6 del tour viven en `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/` (otro trabajo) y se regeneraron igual: son referencias del job de la CI, y el cambio visual es intencional y ya estaba registrado (UX-M-01, UX-M-10, R3-14, decisión de retirar el sorteo). Confirmar con Pablo.
- A-H10-2: los 69 de `test/capturas` no se regeneran porque reescribirían la evidencia de otros trabajos sin que esta rama haya cambiado esas pantallas. Confirmar con Pablo y la orquestadora a quién se asignan.
- A-H10-3: el doble `cuotas_de_golden.dart` usa una cuota EN_MORA de Bs 4,44 que vence el 5 nov 2026 (sintética), coherente con el «Por aportar Bs 4,44» del fixture.
- Observación de UX, sin cambio: con error de `aportes`, «mi estado» muestra dos avisos (el general con «Volver a intentar» y el del botón apagado «No pudimos leer tu cuota»), y el reintento no recarga las cuotas.

### Clasificación (regla 80.4) — [evidencia/r6/clasificacion-101.md](evidencia/r6/clasificacion-101.md)
| Grupo | Tests | Dónde | Clase | Causa |
|---|---|---|---|---|
| Base | 69 | `test/capturas/**` | ya fallan en bde5d0fe7 | ver H10.S2.M4 |
| C1 | 24 | `h10_grupos_mi_estado_visual` 20 + `h8_grupos_mi_estado_oscuro` 4 | TEST_BUG + cambio intencional | `PantallaMiEstado` suma «Aportar» (UX-M-01) e «Invitar» secundario (R3-14); el golden no aísla `obligacionesAbiertasProvider` y el adaptador real falla en el test: «No pudimos leer tu cuota» hasta en el fixture «cargando» |
| C2 | 7 (6 PNG) | `h10_tour_visual` 6 + `h8_tour_oscuro` 1 | cambio intencional | lámina 3: «El turno se sortea…» → «Tu turno sale de tu calificación…» (e19d67a38, sorteo retirado por decisión de negocio) |
| C3 | 1 | `h10_texto_200` (`ingreso-360-200-desplazado`) | PRODUCT_BUG | UX-M-06 (57d97b5f8) cambió `hintText` por `hint: Text(...)` sin `maxLines`/elipsis: el ejemplo «Mínimo 8 caracteres» se parte en 2 líneas y el campo crece |

## Estado por paso del ciclo

| Paso | Resultado | Cómo |
|---|---|---|
| 1 Alta/KYC/ingreso | **A MEDIAS** — ingreso PASS real; alta nueva + KYC BLOQUEADO | CU-04 por la UI web real (`POST /sesiones 200`, billetera 200). Alta CU-01/02 necesita minio (quay.io bloqueado por el proxy) y verificación de correo. |
| 2 Grupo | **A MEDIAS** — PASS real por API + contrato de organizador por UI | Contrato de organizador aceptado por la UI (habilitado=true). `POST /grupos` 202 y reintento con la misma clave → mismo `grupoId`. El formulario web de Flutter no aceptó el texto automatizado (Playwright). |
| 3 Unirse | **A MEDIAS** — PASS real (API + UI) | Enlace 201, 3 solicitudes 201, 3 aprobaciones 200 por API; firma del reglamento por la **UI real** (`POST …/reglamento/firma 200`). La pantalla `/g/:codigo` no se recorrió. |
| 4 Inicio y sorteo | **DESCARTADO (sorteo)** — decisión de negocio | La orquestadora informó que el orden deja de ser por sorteo. Se observó el grupo en `CONFORMADO` real (4/4 y todas las firmas); `iniciar` responde AP-CU69-17 coherente en el reintento. |
| 5 Aporte | **PASS real SOLO con el código de la vuelta 1** (corregido por REV-3 R3-07a) | Vuelta 1: UI real `pago-con-saldo → 201`, asiento 26 cuadrado, duplicado 422. Desde UX-M-02 la pantalla lee la cuota por id; con el código actual el paso 5 NO se recorrió contra el real. |
| 6 Cobrar mi turno | **A MEDIAS** — PASS contra doble; real: errores PASS, feliz BLOQUEADO | Real: `GET /entregas/mi-cobro → 404` (no existe) y la app lo dice sin inventar; `POST /cuentas-bancarias → 422 AP-CU18-01` pegado al campo titular, datos conservados. Feliz real imposible: ver «Bugs/huecos de backend». |

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0.S1.M1 | Infra base (postgres, pgbouncer, redis, kafka) | `docker compose -f despliegue/compose/base.yml --profile base up -d --wait postgres pgbouncer redis kafka` | rc=0, 4 healthy |
| H0.S1.M2 | Esquema + catálogos + semillas dev | `psql -f aplicar.sql`, `60_semillas/sembrar.sql`, `61_dev/sembrar_dev.sql` | 0/0/0; 463 tablas |
| H0.S1.M3 | (M-06) QR_INTEROP activo en dev | `select codigo, activo from aportes.proveedor_pago` | `QR_INTEROP | t` |
| H0.S1.M4 | 11 jars (+ cumplimiento) | `./gradlew :servicios:<s>:bootJar …` | rc=0 |
| H0.S1.M5 | Clientes Dart regenerados + baseline | `./gradlew generateOpenApiClients` + `dart analyze --fatal-infos` | No issues found |
| H0.S1.M6 | 11 servicios healthy | readiness por servicio | [evidencia/entorno-servicios.txt](evidencia/entorno-servicios.txt) |
| H0.S1.M7 | App web compilada contra el stack | `flutter build web --profile --no-web-resources-cdn --dart-define=API=http://localhost:4200/api/v1` | rc=0 |
| H0.S1.M8 | Tópicos Kafka (276) + cuentas de servicio | `kafka-topics --create` (kafka:9092) + `aprovisionar_cuentas_servicio_test.sh` | sin 401; garantia healthy |
| H2.S1.M1–M6, M8 | Puerto, adaptador real, doble, pantalla, formulario, ruta+acceso, integration_test, aviso sin lectura | `flutter test test/pasanaku/cobrar_mi_turno_test.dart` | +11 All tests passed ([evidencia](evidencia/test-cobrar-mi-turno.txt), re-corrida tras cambios: +11) |
| H2.S1.M7 | Capturas cobro (4 anchos × 2 temas × 6 estados) | `flutter test test/capturas/ejec3_capturas_test.dart --update-goldens` | +54, sin desborde con texto 130 % |
| H3.S1.M1–M2 | (M-04) AP-CU60-11 → «Esperando la primera cuota: faltan N de M», quiénes, sorteo apagado con motivo | `flutter test test/pasanaku/detalle_del_grupo_test.dart` | +18 ([evidencia](evidencia/test-detalle-del-grupo.txt)) |
| H4.S1.M1 | (F-01) Matriz `PantallaDelGrupo` 360/768/1280 × claro/oscuro × datos/cargando/error | ídem capturas | 18 PNG miradas |
| H1.S1.M5 | Paso 5 aporte real con asiento | UI + SQL de solo lectura | [evidencia/paso5-dinero.txt](evidencia/paso5-dinero.txt) |
| H5.S1.M1 | Gates | ver abajo | [evidencia/gates.txt](evidencia/gates.txt) |
| H5.S1.M2 | Reporte, push y mensaje | `git push` | rama con SHA (ver mensaje de cierre) |
| H8.S1.M1 | Merge de `origin/claude/nice-mayer-29szbv` sin conflictos | `git merge --no-commit --no-ff origin/claude/nice-mayer-29szbv` | «Automatic merge went well»; commit d7795280 empujado |

## A medias

### H1.S1.M1 — Paso 1 alta/KYC
- Qué anda: ingreso CU-04 real por la UI web (captura `paso1-ingreso-390-light.png`), sin MFA (cuentas semilla).
- Qué no anda: alta de una persona nueva y su KYC.
- Qué falta exactamente: minio (la imagen está en quay.io, bloqueado por el proxy de la nube; Docker Hub no la tiene) para subir documento y selfie; código de verificación de correo; aprobar el KYC con la cuenta de backoffice `+59171000091`.
- Dónde quedó: sin código propio; receta del stack en `evidencia/stack/override_jars.py`.

### H1.S1.M2 / H1.S1.M3 — Crear grupo y unirse por la UI
- Qué anda: contrato de organizador (UI real), `POST /grupos` (API real, idempotente), enlace + 3 solicitudes + 3 aprobaciones (API real), firma del reglamento (UI real), grupo `CONFORMADO`.
- Qué no anda: completar por automatización los campos de texto de Flutter web (`fill`/`type`/`insertText` pierden caracteres: el nombre llegó como «P»). No es un defecto de la app comprobado: es del arnés.
- Qué falta exactamente: recorrer el formulario y `/g/:codigo` a mano o en un dispositivo (Patrol), o con un arnés que escriba en el `<input>` de edición de Flutter.
- Dónde quedó: `evidencia/pasos-2-3-4-api.txt`, capturas `paso2-*`, `paso3-*`.

### H1.S1.M6 — Paso 6 «Cobrar mi turno» contra el backend real
- Qué anda: contra el real, la ruta abre; `GET /entregas/mi-cobro` 404 → aviso honesto + formulario de cuenta; `POST /cuentas-bancarias` 422 AP-CU18-01 → mensaje en el campo «Nombre del titular», datos preservados (`paso6-cuenta-titular-no-coincide-390-light.png`). Contra el doble: los cinco escenarios y registrar → confirmar → espera de seguridad.
- Qué no anda: registrar una cuenta real con éxito y ver una entrega real.
- Qué falta exactamente: (1) EJEC-1/2 publican la lectura (contrato propuesto en [evidencia/contrato-propuesto-mi-cobro.yaml](evidencia/contrato-propuesto-mi-cobro.yaml)); (2) una persona con documento hasheado con pimienta (alta+KYC real, o arreglar la semilla en el generador); (3) una entrega fondeada (portal, EJEC-4).
- Dónde quedó: `apps/movil/lib/pantallas/pasanaku/cobro/**`, compila, tests verdes.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | DESCARTADO | Decisión de negocio (orquestadora, 2026-12-01): orden por calificación, no por sorteo. M-04 (H3) quedó escrito y probado **antes** del aviso; puede quedar obsoleto. |

## Evidencia
- Tests: [test-cobrar-mi-turno.txt](evidencia/test-cobrar-mi-turno.txt), [test-detalle-del-grupo.txt](evidencia/test-detalle-del-grupo.txt), [gates.txt](evidencia/gates.txt):
```text
$ dart analyze --fatal-infos          → No issues found!
$ dart format --set-exit-if-changed   → Formatted 689 files (0 changed)
$ verificar_frontend.py movil         → TODO OK
$ flutter test test/pasanaku test/unidad test/navegacion   → 00:58 +531: All tests passed!
$ flutter test test/widget test/contrato test/identidad test/billetera → 02:08 +449: All tests passed!
```
- Entorno: [entorno-servicios.txt](evidencia/entorno-servicios.txt) (readiness 200 × 10, entrada pública sin token 401).
- Red y consola del recorrido real: [red-y-consola-recorrido.txt](evidencia/red-y-consola-recorrido.txt).
- Dinero (regla 91.6) del paso 5, [paso5-dinero.txt](evidencia/paso5-dinero.txt):
```text
obligación: PAGADO | esperado 500.00 | pagado 500.00 | pendiente 0.00 | BOB
asiento 26 (PAGO, CONFIRMADO):
  2.1.01 Dinero electrónico por pagar — usuarios | debe 500.00 | haber 0.00   | BOB
  2.1.02 Dinero electrónico por pagar — grupos   | debe 0.00   | haber 500.00 | BOB
cuadre: debe 500.00 = haber 500.00, diferencia 0.00
duplicado (misma cuota, clave nueva): 422 AP-CU21-01; asientos en la ventana: 1
```
  Redondeo: no aplica (importe exacto en centavos; la app no calcula importes: muestra los del servidor como cadena). Reversa: no ejercitada (ver «No cubierto»).

### Índice de capturas (todas miradas)
| Paso / pantalla | Archivo(s) en `evidencia/capturas/` | Lo que se vio |
|---|---|---|
| 1 ingreso real | `paso1-ingreso-390-light.png` | Billetera real tras ingresar; tutorial encima |
| 2 crear grupo | `paso2-contrato-organizador-390-light.png`, `paso2-crear-grupo-formulario-390-light.png`, `paso2-organizador-no-habilitado-390-light.png` | Contrato de organizador; formulario (nombre truncado por el arnés) |
| 3 unirse | `paso3-integrante-debe-firmar-390-light.png`, `paso3-reglamento-390-light.png`, `paso3-integrante-firmo-390-light.png` | 4/4 cupos; reglamento real; «Firmó» |
| 5 aporte | `paso5-aportar-390-light.png` (Bs 0,00, defecto previo), `paso5-aportar-antes-390-light.png`, `paso5-aporte-registrado-390-light.png` | «Tu aporte quedó registrado · Pagado» |
| 6 cobrar real | `paso6-cobrar-real-390-light.png`, `paso6-cuenta-titular-no-coincide-390-light.png` | Aviso de lectura ausente; error en el campo titular |
| 6 cobrar (doble) | `app/cobrar-{datos,neto-cero}-{360,390,768,1280}-{light,dark}.png`, `app/cobrar-{sin-cuenta,vacio,error,cargando}-{360,1280}-{light,dark}.png` | Pozo, cada descuento, neto; espera de seguridad; vacío orienta; error con reintento; esqueleto |
| M-04 | `app/primera-cuota-{360,1280}-{light,dark}.png` | «faltan 2 de 3», quiénes, botón apagado con motivo |
| F-01 | `app/grupo-{datos,cargando,error}-{360,768,1280}-{light,dark}.png` | 18 capturas, sin desborde |

## No cubierto
- Camino feliz real de CU-18 (registrar → verificar → disponibilidad) y cualquier entrega real: solo contra el doble.
- `designarCuentaPrincipal`: la app no lo llama (la primera cuenta queda principal según CU18RegistrarCuentaDestino:81).
- Idempotencia con la **misma** clave en el aporte: la clave la genera la app; se probó el duplicado con clave nueva (422) y la idempotencia de `POST /grupos` con la misma clave.
- Reversa / contra-asiento de un aporte: no ejercitada.
- Recarga por QR (QR_INTEROP): no recorrida; el aporte de la app es con saldo.
- Patrol (`integration_test/entrega_test.dart`): solo analizado, no ejecutado (no hay dispositivo).
- Capturas reales en 768/1280 y tema oscuro: solo las de la app con doble; el recorrido real fue a 390 claro.
- Lector de pantalla real: no; solo semántica de Flutter vista en el árbol de accesibilidad.

## Desvíos del plan
- H3.S1.M1: no se usó `aportes.consultarPrimeraCuota` porque exige `@Permiso("SERVICIO_GRUPOS")` (AportesController:115); se usa `detalle.cuposPendientes` del 422 AP-CU60-11.
- Stack: jars en `eclipse-temurin:21-jre` en vez de las imágenes del Dockerfile (receta en `evidencia/stack/override_jars.py`); 3 particiones por tópico en vez de 1 (orden por clave igual); proxy local de mismo origen para la web (CORS); `cumplimiento` agregado (la licencia de CU-20 la responde ese servicio).
- `EstadoDeTramite` se cambió por `BarraDePasos`: desborda 28 px a 390 dentro de una tarjeta (pasos de 88 px fijos, paquete de diseño fuera de alcance).
- Se agregó `extra` (overrides) a `test/capturas/ayudas_de_captura.dart` (compatible).

## Bugs y huecos de backend (registrados, NO corregidos — fuera de alcance)
1. **Falta la lectura del beneficiario** en `entregas.yaml` 2.2.0: no hay GET de mi entrega ni de mis cuentas. Repro: `GET /api/v1/entregas/mi-cobro?grupoId=<id>` con token → 404 AP-VAL-05. Propuesta: `evidencia/contrato-propuesto-mi-cobro.yaml`.
2. **Semillas dev sin pimienta en el documento**: `sql/61_dev/02-usuarios-y-billeteras.sql:37` guarda `sha256('USR000001')`, pero `VerificarTitularidad` compara `sha256(numero + pimienta)`. Repro: `POST /api/v1/cuentas-bancarias` con el nombre y el documento de la semilla → 422 AP-CU18-01. Se corrige en el generador de semillas.
3. **CORS del gateway local sin `Idempotency-Key`**: desde `http://localhost:4200` el preflight de `POST /grupos` falla («Request header field idempotency-key is not allowed»). Afecta a cualquier cliente web.
4. **`entregas` registra dato del usuario en `usr=` del MDC**: `CuentasBancariasController:51` llama `Traza.marcarCasoDeUso("CU-18", cuerpo.getEntidadFinanciera())`; el log muestra `usr=Banco de prueba`.
5. **`aportaya.identidad.revocacion` no está en `listar_topicos.py`** (lo crea `despliegue/host/crear-topicos.sh`): sin él todos los servicios responden 401.
6. **`/grupos/participaciones` devuelve `nombre: null`** para grupos semilla (visto por API).
7. `verificarCuentaDestino` acepta un `metodo` libre del propio titular: la persona se auto-verifica (supuesto de la app: `DECLARACION_TITULAR`).

## Riesgos residuales y deuda
- Defectos previos de la app vistos y **no** corregidos: `/pasanaku/obligaciones/:id/aportar` sin `?monto=` muestra «Aportar Bs 0,00» (rutas_operacion.dart:79); el tutorial de la billetera queda superpuesto al navegar a otra ruta; `GET /usuarios/yo/foto-de-perfil` 404 ensucia la consola.
- `RelojDePlazo` a 360 con texto 130 % queda apretado y repite «Faltan 20 h» (paquete de diseño).
- `DesgloseDeCobro` fija la etiqueta «Neto» (no parametrizable sin tocar el paquete).
- A 1280 las pantallas nuevas ocupan todo el ancho, igual que las existentes.
- M-04 puede quedar obsoleto con el orden por calificación.

## Decisiones y ambigüedades
- Contrato propuesto `GET /entregas/mi-cobro` (EJEC-1/2 y Pablo).
- `metodo = DECLARACION_TITULAR` para verificar la cuenta (Pablo).
- Línea de tiempo de 4 pasos (Programada → Autorizada → Depositando → Entregada) que agrupa los 11 estados de `entrega_fondo`; bloqueos y anulaciones como aviso (Pablo).
- Sin turno: el texto dice «cuando el grupo tenga su orden de cobro» (sin «sorteo», por pedido de la orquestadora).

## Seguridad (regla 90.6) — superficie tocada en la app
- Amenaza: mostrar el número de cuenta o datos de otros; inventar importes. Control: solo `numeroEnmascarado` (CuentaEnmascarada), importes del servidor como cadena (`esCero` compara texto), sin montos de otros en M-04 (test «Sin montos de otros»). El número viaja en claro solo en el cuerpo del POST (contrato SEG-007), nunca en URL ni log (test «sin cifrado»: el cuerpo no lleva `numeroCifrado`).
- Riesgo residual: la autorización la decide el servidor; la UI no la reemplaza.
- Secretos: clave dev, huella y cuentas de servicio viven solo en el scratchpad de la sesión, fuera del repo. Las capturas muestran nombres e importes **sintéticos** de las semillas.

## Vuelta 2 — Auditoría UX REV-UX-1 (2026-12-02)

Pedido de la orquestadora sobre `docs/trabajo/2026-12-01-revux1-movil/INFORME-UX.md` (rama `claude/mvp-revux1-movil` @ 992289ff). Tres subagentes con archivos disjuntos y `flutter test` serializado con `flock`; la sesión principal integró y verificó.

| Hallazgo | Estado | Qué cambió / por qué no |
|---|---|---|
| UX-M-01 (Bloqueante) | HECHO contra doble | «Aportar» de la billetera va a la cuota que vence primero (`proxima_cuota.dart`); «mi aporte» y el detalle del grupo muestran «Aportar Bs X · vence el …» (`aporte/acceso_al_aporte.dart`). |
| UX-M-02 (Bloqueante, dinero) | HECHO contra doble | `PantallaAportar` lee la cuota por id (`aporte/dominio/`); sin `?monto` en la ruta; botón apagado con motivo (pagada / sin lectura / no se leyó). **Hueco de contrato**: no hay lectura de la obligación de una persona → propuesta `evidencia/contrato-propuesto-obligaciones.yaml`. Contra el real hoy: 404 AP-VAL-05 → «no te dejamos pagar a ciegas». |
| UX-M-03 (Bloqueante) | HECHO | Cupos 3–40, día 1–28 e inicio elegibles con sugeridos visibles y resumen (bolsa bruta sin double). Se envía exactamente lo elegido. |
| UX-M-04 | Parcial (honesto) | Pozo por período (multiplicación exacta en centavos) + «Las fechas de cobro y de tu turno todavía no están disponibles en la app». Fechas: cambio de backend en `DetalleDelGrupo` (no tocado). |
| UX-M-05 | HECHO | Enlace (AP-CU69-11) → «Este enlace ya no sirve» + «Escanear otro QR», sin reintento; crear grupo: AP-CU20-07 al campo monto/cupos. |
| UX-M-06 | REGISTRADO | Causa en `packages/diseno_flutter/lib/atomos/campo.dart:91-109` (fuera de alcance). |
| UX-M-07 | HECHO | Chip de turno: superficie + texto + punto de color; test de contraste ≥4,5:1 en 10 turnos × 2 temas. |
| UX-M-08 | ~~NO REPRODUCIDO~~ REPRODUCIDO por REV-3 (cambio de tema en caliente) y corregido en la vuelta 3 | `PantallaConCabecera` pinta con `t.bg` y en test oscuro sale oscuro; hipótesis: falta `AnnotatedRegion<SystemUiOverlayStyle>` (paquete). Requiere dispositivo. |
| UX-M-09 / M-21 | NO APLICA | Sorteo eliminado. Textos «sorteo» quitados de detalle, refirma y crear grupo (opción «Sorteo al azar» retirada; default «Orden de ingreso»). Quedan en las pantallas de sorteo, que ya no se invierten. |
| UX-M-10 | ~~HECHO~~ parcial en la vuelta 2 (REV-3 R3-14/R3-13); completado en la vuelta 3 | Estado único: deuda > cuota por pagar > al día; CTA primario «Aportar». |
| UX-M-11 | HECHO | Un solo primario según el paso (`detalle_siguiente_paso.dart`), también «Iniciar». |
| UX-M-12 | HECHO | Tope 0 → «Todavía no podés organizar grupos con tu cuenta» + «Revisar mi verificación»; contadores desde la lista. |
| UX-M-13 | Parcial | Resumen con lo que trae el contrato; faltan en `DetalleEnlaceDelGrupo`: `cuposTotales`, inicio, día de cobro, organizador. |
| UX-M-15 | HECHO | (con M-05) error en el campo. |
| UX-M-19 | HECHO | Título del servidor. |
| UX-M-14, M-16, M-17, M-18, M-24 | REGISTRADO | Paquete de diseño / shell (foco, apertura de marca, layout tablet). |
| UX-M-20, M-22, M-23, M-25, M-26 | REGISTRADO | Sin tocar en esta vuelta (Media/Baja). |

### Evidencia de la vuelta 2
```text
$ dart analyze --fatal-infos                 → No issues found!
$ dart format --set-exit-if-changed lib test → Formatted 710 files (0 changed)
$ verificar_frontend.py movil                → TODO OK
$ flutter test test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion
                                              → 02:39 +1015: All tests passed!
$ flutter test test/capturas/ejec3_capturas_test.dart --update-goldens → +70
```
Fallo encontrado y corregido en el camino: `test/widget/crear_grupo_etapa_test.dart` (TEST_BUG: el formulario creció y el toque caía bajo el pie fijo; se agregó un scroll, aserciones intactas).
Capturas nuevas miradas: `capturas/app/aportar-{cuota,pagada,sin-lectura}-{360,1280}-{light,dark}.png`, `crear-grupo-{360,1280}-{light,dark}.png`, `grupo-*` regeneradas (chips, pozo, aviso de fechas).

### No cubierto (vuelta 2)
- Nada de la vuelta 2 se recorrió contra el stack real (lo apagué al cierre de la vuelta 1); las lecturas de cuota no existen en el backend.
- `clientes/dart/grupos` serializa `fechaDeInicio` con hora aunque el contrato pide `date` (lo reportó el subagente; sin verificar contra el real).
- Ambigüedades para negocio: el resumen de crear grupo muestra la bolsa bruta sin tarifas; «día de cobro» en periodicidad semanal/quincenal.

## Vuelta 3 — REV-3 FAIL (2026-12-02), contratos reales

Encargo: `docs/trabajo/2026-12-01-rev3-movil/INFORME.md` (rama `claude/mvp-rev3-movil` @ 46604ca6). Cuatro subagentes con archivos disjuntos (`flutter test` serializado con `flock`); la sesión principal integró, corrigió 4 fallos de integración y verificó.

**Integración de contratos.** ejec1 mergeada entera (aportes 1.1.0). ejec10 y ejec11 chocan con ejec1 en archivos de backend ajenos (sql/15_infra, scripts/generar_ddl.py, metadata, catálogo, planes, docs/Seguridad.md): NO resueltos (son de sus dueños). De esas dos se trajeron SOLO `entregas.yaml` 2.4.0 y `grupos.yaml` 2.0.0, para generar los clientes. La orquestadora confirmó la rama de integración `claude/nice-mayer-29szbv`; cuando entren ejec10/ejec11 se rebasa esta rama, se levanta el stack real y se corre `ci_pasos.sh`.

| Hallazgo | Estado | Qué cambió |
|---|---|---|
| R3-01 (Bloq.) | HECHO contra doble del contrato real | Aporte con `consultarMiObligacion` / `listarMisObligacionesAbiertas` (primera página, `limite=20`, la que vence primero); 404 → «No encontramos esa cuota»; AP-VAL-05 → lectura no disponible. Pagar desde la UI contra el real: **no demostrado** (bloqueado por la integración). |
| B-34 / mi-cobro | HECHO contra doble del contrato real | `consultarMiCobro`; 403 AP-CU22-19 → «Solo los integrantes del grupo ven su cobro» sin reintento; 503 AP-CU22-18 con reintento; `turnoNumero` nulo → «Tenés turno asignado». |
| R3-02 | HECHO | Importe/moneda ausentes o inválidos → «No pudimos leer…» con reintento (cuota y cobro); `pagada` solo por estado PAGADO. R3-26: monedas mezcladas → error de contrato. |
| R3-03 | HECHO | Disponibilidad: «Comprobando…», error con reintento; «Lista para recibir» solo con `disponible == true` del servidor. |
| R3-04 | HECHO | Sin botón de auto-verificación ni `DECLARACION_TITULAR`; la cuenta PENDIENTE dice que la verifica AportaYa con el banco. No se pudo registrar request/response del backend aceptando la auto-declaración (sin stack real esta vuelta): queda la nota de la vuelta 1 (bug de backend #7). |
| R3-05 | HECHO | Sin lectura: aviso honesto con reintento, nunca «no tenés cuenta» ni formulario. |
| R3-06 / R-02 | HECHO | Sorteo retirado (cu60/61/62, pantallas, ruleta, turno, permuta, verificar, rutas, `puedeSortear`, `grupoConformado`, `modalidadTurnos`, AP-CU60-*, M-04). Agregados «Orden de cobro» y «Mi calificación» (solo la propia; sin historial «vas al final»), «Iniciar» tras la última firma y AP-CU137-01 con reintento con la misma clave. El texto del desempate («fecha de ingreso al grupo») sale de `grupos.yaml` 2.0.0 (líneas 352 y 1918); si la decisión pendiente lo cambia, cambia el texto. `grep -rni sorteo lib` = 0 salvo el nombre de clase `ArteSorteoALaVista` (ilustración del paquete, no texto visible). |
| R3-07 | HECHO | Este reporte: paso 5, UX-M-08 y UX-M-10 corregidos arriba. |
| R3-08 / UX-M-08 | HECHO (paquete) | `PantallaConCabecera` lee los tokens en `build` y el delegate los compara; test claro→oscuro→claro en ruta apilada. |
| R3-19 / UX-M-06, R3-11 | HECHO (paquete) | `Campo`: un nodo, nombre = etiqueta, ejemplo como pista, error anunciado; `Boton` sin `Semantics` anidado; `CampoDeSeleccion` anuncia el error. |
| R3-10, R3-12, R3-13, R3-14, R3-15, R3-16, R3-17, R3-18, R3-20, R3-21, R3-22 | HECHO | Ver informes de los subagentes resumidos en el PLAN (H7). |
| R3-09 | REGISTRADO | `fechaDeInicio` con hora: es del generador del cliente Dart (troncal). |
| R3-23, R3-24, R3-25 | REGISTRADO | Sin cambio. |

**Fallos de integración encontrados y corregidos (sesión principal):** `acceso_a_rutas_test` (42→39 rutas por el retiro), `campos_del_alta_test` y `pantalla_sesion_prefijo_test` (TEST_BUG: el ejemplo pasó de `hintText` a `hint`; requisito igual), `portada_test` (PRODUCT_BUG mío: el texto nuevo de la lámina 3 desbordaba 7 px; acortado).

### Evidencia de la vuelta 3
```text
$ dart analyze --fatal-infos → No issues found!
$ dart format --set-exit-if-changed lib test → Formatted 705 files (0 changed)
$ verificar_frontend.py movil → TODO OK
$ flutter test test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion → 02:11 +1053: All tests passed!
$ grep -rni sorteo lib (sin ArteSorteoALaVista) → 0
paquete diseno_flutter: analyze sin issues; unidad+widget +167; a11y +16; goldens +20
$ flutter test test/capturas/ejec3_capturas_test.dart --update-goldens → +78 (aportar, cobrar, orden-de-cobro, mi-calificacion, crear-grupo, grupo)
$ bash ci_pasos.sh → FALLOS: [6f] [Postman] [Catálogo de operaciones] [inventario_endpoints --check]  (evidencia/ci_pasos-r3.txt)
```
Causa única de los 4 FALLOS: `entregas.yaml` 2.4.0 está en esta rama sin la implementación de ejec10 (p. ej. «consultarMiCobro (GET /entregas/mi-cobro) y ningún controlador lo implementa»). No se regeneraron Postman/catálogo/`operaciones.json` del backoffice porque están fuera del alcance; se cierran con el rebase sobre la integración.

### No cubierto (vuelta 3)
- Pagar una cuota y ver «mi cobro» desde la UI contra el backend real: **BLOQUEADO** hasta que ejec10 y ejec11 entren en `claude/nice-mayer-29szbv`.
- Goldens de macOS desactualizados por los cambios de UI (h10/h8 «mi estado», h10 texto 200 % «ingreso»): no se regeneran en Linux (el CI de macOS es su autoridad).
- Patrol (`integration_test/entrega_test.dart`): no ejecutado.

## Vuelta 4 — sesión de nube (2026-12-02): integración, 11 UX abiertos, P-19, P-22

Encargo: tarea programada EJEC-3 (sin persona que conteste; supuestos registrados acá y en el PLAN H8).

### Entorno (literal)
```text
$ which flutter dart docker
/usr/bin/docker                       (flutter y dart: no están)
$ docker ps
failed to connect to the docker API at unix:///var/run/docker.sock; ... no such file or directory
$ git clone --depth 1 --branch 3.44.8 https://github.com/flutter/flutter.git <scratchpad>/flutter
(rechazado por el control de permisos del entorno; también en /opt). Receta del repo: apps/movil/docker/Dockerfile.movil-web:24-31
```
Consecuencia: `flutter analyze`, `flutter test` y goldens **NO COMPROBADOS** en esta vuelta. Goldens no regenerados (sin Docker ni imagen `pasanaku-flutter-linux`).

### Estado por microtarea (vuelta 4)
| ID | Estado | Detalle |
|---|---|---|
| H8.S1.M1 | HECHO | Merge `origin/claude/nice-mayer-29szbv` → d7795280, sin conflictos; no cambió `apps/movil` ni `packages/diseno_flutter`. |
| H8.S2.M2 (UX-M-20) | A MEDIAS (`WRITTEN`) | Qué anda: nada demostrado. Qué cambió: los 9 estados de participación y los 9 del grupo tienen texto; el desconocido dice «Estado no disponible» (antes: código crudo en el detalle y «En proceso» en la lista). Qué falta: `flutter test test/pasanaku/estados_visibles_test.dart`. Dónde: `lib/pantallas/pasanaku/{tarjeta_de_mi_grupo,textos_detalle_del_grupo}.dart`. |
| H8.S2.M3 (UX-M-23) | A MEDIAS (`WRITTEN`) | En el alta la regla de la clave queda solo en la ayuda («Ocho caracteres o más.»); se quitó el ejemplo «Mínimo 8 caracteres» del campo. El test `paso_contrasena_test.dart` cambió su aserción al requisito nuevo (la regla una vez, en la ayuda): no es debilitarlo, el requisito cambió por UX-M-23. En el ingreso no hay ayuda, así que el ejemplo se conserva (no hay repetición). Falta: `flutter test test/identidad`. |
| H8.S2.M4 (UX-M-25) | A MEDIAS (`WRITTEN`) | Hipótesis (no reproducida en esta vuelta): con `backgroundImage` y sin `child`, una foto que no decodifica dejaba el círculo vacío. Cambio: `packages/diseno_flutter/lib/atomos/avatar.dart` usa `foregroundImage` sobre las iniciales (siempre presentes) y `AvatarDelIntegrante` trata un cuerpo vacío como «sin foto». Riesgo: goldens del paquete con avatar pueden cambiar (no regenerados). Falta: `flutter test test/widget/avatar_sin_foto_valida_test.dart` en el paquete y goldens en Linux. |
| H8.S3.M1 (P-19) | A MEDIAS (`WRITTEN`) | Contrato: `grupos.yaml` 2.0.0 NO cambió (sigue diciendo «empate por fecha de ingreso» y no expone el sorteo del desempate); la regla sale de la implementación de EJEC-11 (`claude/mvp-ejec11-orden-por-calificacion` @ 32cc78a1, `OrdenPorCalificacion.java`: con historial por puntaje; sin historial, después y entre sí por `DesempateSorteado`; empate con historial por fecha de ingreso, A8 abierta). La app: «Orden de cobro» explica el sorteo verificable para quien no tiene historial; «Mi calificación» sin historial ya no dice «vas al final» (no promete posición); lámina 3 del tour «Sin historial, decide un sorteo verificable» (más corta que antes: la vuelta 3 desbordó 7 px). Doble en tres niveles (dioSimulado del detalle): correcto (con historial y factores), límite (sin historial; grupo sorteado anterior), inválido (con historial y `puntaje` nulo → no inventa número). Sin enlace «verificar el sorteo»: el contrato no trae su id (A-H8-1). Falta: `flutter test test/pasanaku/orden_de_cobro_p19_test.dart test/pasanaku/detalle_del_grupo_test.dart test/identidad` (portada) y goldens de `orden-de-cobro`/`mi-calificacion`. |
| H8.S3.M2 (P-22) | A MEDIAS (`WRITTEN`) | Contrato: `aportes.yaml` 1.2.0 (nice-mayer) no cambia de forma; P-22 lo implementa EJEC-8 (`claude/mvp-ejec8-apertura-periodo` @ fe4c54f6, CU-14) devolviendo la cuota a PENDIENTE/EN_MORA. La app no inventa un estado «Reversada» (A-H8-3): una cuota EN_MORA o VENCIDO muestra «Aportar Bs X · venció el …», «Venció el … y sigue pendiente» en la pantalla de pago y «Esta cuota ya venció y todavía se puede pagar.» en vez de «Si no la pagás hasta…»; sigue admitiendo pago. Doble declarado del puerto (`obligaciones_simuladas.dart`) con dos escenarios nuevos: `reversadaPendiente` (correcto) y `reversadaEnMora` (límite); inválido: EN_MORA sin `pendiente` → no hay monto ni botón habilitado. Falta: `flutter test test/pasanaku/cuota_reversada_p22_test.dart test/pasanaku/aportar_obligacion_test.dart test/pasanaku/aporte_pantalla_aportar_test.dart`. Pendiente contra el real: que el `aportes` integrado (EJEC-8) devuelva el estado tras la reversa. |
| H8.S2.M5 (UX-M-22) | A MEDIAS (`WRITTEN`) | Con retenido > 0, bajo el saldo: «Lo retenido sigue siendo tuyo, pero está reservado para algo que ya aceptaste (un aporte en curso o una garantía del grupo). No está disponible para otros pagos y se libera cuando esa operación termina.» (`billetera/explicacion_del_retenido.dart`, mismo contenido que el paso «retenido» del tutorial). Lo que pedía REV-UX-1 (hoja con cada reserva: «Bs 150 para tu aporte del 5/12 en …») NO se puede: `consultarSaldo` solo trae el total retenido; hace falta una lectura de retenciones (contrato de `nucleo-financiero`, fuera de alcance). Falta: `flutter test test/billetera/explicacion_del_retenido_test.dart`. |
| H8.S2.M6 (UX-M-24) | A MEDIAS (diagnóstico, sin cambio) | Mirada la captura de REV-UX-1 (`alta-ingreso-360-claro.png`, 360×800): la nota de custodia queda en el borde del área con scroll. Código: `pantalla_sesion.dart:117-158` es `Column(Expanded(ListView), BarraDeAccion)` y `BarraDeAccion` no se superpone (`packages/diseno_flutter/lib/moleculas/barra_de_accion.dart`): el texto NO está tapado, está debajo del pliegue y se alcanza con scroll. Lo que sí es cierto es que el pie ocupa ~¼ de la pantalla a 360 (cuatro renglones) — es el mismo problema que UX-M-14 (H8.S2.M9). Falta: decisión de diseño sobre qué sale del pie (p. ej. «Continuar mi registro» al cuerpo) y captura a 360. |
| H8.S2.M7 (UX-M-17) | A MEDIAS (`WRITTEN`) | Causa raíz (leída en el código, no reproducida en esta vuelta): `ComoEnUnTelefono` (solo web) devolvía `child` suelto por debajo de 600 px y dentro del marco por encima; al cruzar el umbral el árbol cambia de forma, Flutter recrea todo el estado de la app y `CapaDeApertura` vuelve a `_mostrando = true` (además se pierde lo escrito en un formulario). Cambio: `ComoEnUnTelefono` pasa a `StatefulWidget` y envuelve la app en `KeyedSubtree(GlobalKey)` para que se mueva en vez de recrearse. En nativo no aplica (el marco solo existe en web). Falta: `flutter test test/widget/como_en_un_telefono_estado_test.dart` en el paquete y la prueba web con `--platform chrome` (la VM tiene `kIsWeb == false`). |
| H8.S2.M11 (UX-M-26) | A MEDIAS (`WRITTEN`) | Dos síntomas. (1) Enlace directo ignorado — causa leída en `lib/navegacion/acceso_a_rutas.dart`: con la sesión `desconocida` (restaurándose) una ruta privada iba a `/ingreso` SIN `volver`; al activarse la sesión, `/ingreso` (solo sin sesión) mandaba a `/billetera/inicio`. Cambio: `desconocida` se comporta como `anonima` (guarda `volver`) y con sesión activa una pantalla de ingreso lleva a `destinoTrasIngresar(volver)` (la validación existente: solo rutas privadas internas; `//x`, `https://x` y `/portada` → inicio). El test que fijaba `'/ingreso'` exacto pasó a `startsWith('/ingreso?volver=')` porque el requisito cambió (UX-M-26), y se agregaron dos tests (ida y vuelta del enlace; `volver` ajeno). (2) La URL no refleja `push` en web: NO se activa `GoRouter.optionURLReflectsImperativeAPIs` — existe en go_router 17.5.0 (`lib/src/router.dart:340`, verificado en el tag) pero su documentación lo desaconseja («strongly suggested against… not always deeplink-able»); queda como decisión registrada (REV-UX-1 admitía declararlo). Falta: `flutter test test/unidad/acceso_a_rutas_test.dart` y un recorrido web. |
| H8.S2.M8 (UX-M-16) | A MEDIAS (`WRITTEN`) | `packages/diseno_flutter`: `OpcionSeleccionable` (periodicidad en crear grupo) y cada acceso de `AccionesRapidas` (círculos de la billetera) pasan a `StatefulWidget` y, con foco de teclado (`FocusHighlightMode.traditional`), dibujan un borde de `Borde.foco` (3) en `t.accent`; al tocar con el dedo no cambia nada. Tokens existentes, sin literales. Falta: `flutter test test/widget/anillo_de_foco_test.dart` en el paquete, y goldens del paquete. Contraste del anillo MEDIDO (evidencia/r4/contraste-anillo-de-foco.txt): 4,03–8,73:1 contra bg, surface y brandBg en claro y oscuro (mínimo 3:1). |
| H8.S2.M9 (UX-M-14) | A MEDIAS (`WRITTEN`, parcial) | Hecho: `packages/diseno_flutter/lib/atomos/selector_segmentado.dart` apila las opciones a lo ancho cuando `textScaler` > 1,3 (al 200 % «Transferencia» se leía «Transf…»); el cuerpo de cada opción pasó a `_opcion` sin cambiar su aspecto. Test `selector_segmentado_texto_grande_test.dart` (100 % lado a lado; 200 % apiladas y sin desborde a 360). NO hecho: el pie fijo que ocupa ~¼ de pantalla al 200 % (crear grupo, recarga, ingreso — UX-M-24), la fila «Estás en 1…» de la billetera, el chip «Turno 1» y la etiqueta «Movimientos» de la barra. El pie exige reestructurar cada pantalla (pie dentro del scroll con escala > 1,3) y no lo hago sin poder correr las capturas. Goldens de texto 200 % (`test/goldens/h10_texto_200_test.dart`, recarga) cambiarán: no regenerados. |
| H8.S2.M1 (UX-M-06) | A MEDIAS (sin cambio) | Ya corregido en la vuelta 3 (H7.S1.M4, R3-19): `packages/diseno_flutter/lib/atomos/campo.dart:80-84` usa la etiqueta como nombre accesible y el ejemplo como pista. El merge no tocó el paquete (`git diff --stat e19d67a3 HEAD -- packages/diseno_flutter` vacío antes de esta vuelta). No va a COMPLETADO porque la salida literal de los tests del paquete de la vuelta 3 no quedó pegada; falta re-correr `semantica_de_campos_test.dart` y `campo_de_ejemplo_test.dart`. |
| H8.S2.M10 (UX-M-18) | A MEDIAS (sin cambio, contradicción registrada) | REV-UX-1 pide dos columnas a ≥1024 y ~600 px a 768. Pero en web `ComoEnUnTelefono` muestra la app DENTRO de un teléfono de 430 pt a propósito («esto es la app móvil corriendo en el navegador, no una versión de escritorio», `packages/diseno_flutter/lib/moviles/como_en_un_telefono.dart`). Son dos decisiones que chocan: no la resuelvo por conveniencia (regla 00.1.7). En tablet nativa el marco no existe: sin verificar (no hay dispositivo). Confirmar con Pablo. |
| H8.S4.M1 | A MEDIAS | `python3 scripts/verificar_frontend.py movil` → «TODO OK», rc=0 (`evidencia/r4/verificar_frontend.txt`). `flutter analyze` y `flutter test` de `apps/movil`: NO CORRIDOS (ver «Entorno»). Goldens: no regenerados. |

### Evidencia de la vuelta 4
```text
$ git merge --no-commit --no-ff origin/claude/nice-mayer-29szbv
Automatic merge went well; stopped before committing as requested
$ git diff --stat e19d67a38 HEAD -- packages/diseno_flutter apps/movil clientes/dart packages/tokens   (tras el merge)
(sin salida: el merge no tocó la app ni el paquete)
$ python3 scripts/verificar_frontend.py movil
TODO OK   (rc=0; antes de compactar un comentario dio «1 FALLAS»: textos.dart 202 líneas → corregido)
$ python3 (contraste WCAG del anillo de foco desde tokens.json)
claro 4,03–4,62:1 · oscuro 4,70–8,73:1 (mínimo 3:1) → evidencia/r4/contraste-anillo-de-foco.txt
```

### No cubierto (vuelta 4)
- NINGÚN test de Dart/Flutter de esta vuelta se ejecutó: todo lo escrito está en `WRITTEN`. Riesgo concreto: un error de compilación o de formato (`dart format --set-exit-if-changed`) que no pude ver; revisé a mano los renglones de más de 80 columnas en el código tocado.
- Goldens que van a cambiar y no se regeneraron: avatar del paquete (M-25, si alguno pinta un avatar con foto), selector segmentado al 200 % (M-14), lámina 3 del tour (P-19), orden de cobro y mi calificación (P-19), aportar con cuota vencida (P-22, solo si hay golden de ese estado).
- Nada contra el backend real (stack no levantado; sin Docker).
- El caso web de UX-M-17 (cruzar 600 px) solo se prueba con `--platform chrome`.

### Decisiones y ambigüedades (vuelta 4)
- A-H8-1/A-H8-2/A-H8-3: ver PLAN H8 (P-19 sin campo de verificación en el contrato; empate con historial por fecha de ingreso; P-22 sin estado «reversada»). A confirmar con EJEC-11, EJEC-8 y Pablo.
- UX-M-18 contra el diseño «app dentro de un teléfono» en web: Pablo.
- UX-M-26: no activar `optionURLReflectsImperativeAPIs` (la librería lo desaconseja): Pablo.
- P-19 reintroduce la palabra «sorteo» en la app a propósito (sorteo verificable del desempate); el kill-test de la vuelta 3 «`grep -rni sorteo lib` = 0» ya no aplica.

## Vuelta 5 — relevo b, nube (2026-12-02): correr el DoD de la vuelta 4

Peldaño del área «vuelta 4»: **`TESTED`** (tests dirigidos y gates de la CI en verde, goldens regenerados y mirados). No llega a `VERIFIED`: no se recorrió la app contra el backend real en esta vuelta.

### Entorno (literal)
- `git clone https://github.com/flutter/flutter.git -b 3.44.8 --depth 1 $HOME/flutter` → `EXIT 0`. Se eligió la tag **3.44.8** porque la fijan `apps/movil/.fvmrc` y `.github/workflows/ci.yml`. `flutter --version` → `Flutter 3.44.8 … Tools • Dart 3.12.2` (cumple `sdk: ^3.12.2`).
- Generados que arma la CI en el paso f0d y que faltaban acá: `tokens.dart` (`node packages/tokens/scripts/a-dart.mjs` → `generado/tokens.dart · 549 lineas`, copiado a `packages/diseno_flutter/lib/tokens/`) y clientes Dart (`./gradlew generateOpenApiClients --no-parallel --no-build-cache` rc=0 + `apps/movil/scripts/generar-clientes.sh` rc=0). Sin ellos, el primer `flutter analyze` dio **3240 issues**, todos por los generados ausentes y ninguno por la vuelta 4.
- El clon principal tenía un falso cambio de fin de línea en `gradlew.bat` que impedía el `git switch`, y forzar el switch fue rechazado por el control de permisos. Se trabajó en un worktree (`/home/user/wt-ejec3`) y `gradlew.bat` no se tocó.

### Completado (vuelta 5)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H9.S1.M1 | Flutter 3.44.8 instalado | `flutter --version` | `Dart 3.12.2` ([r5/flutter-version.txt](evidencia/r5/flutter-version.txt)) |
| H9.S1.M2 | Dependencias | `flutter pub get` | `Got dependencies!` rc=0 |
| H9.S1.M5 | Generados de la CI (tokens + clientes) | gradle + `generar-clientes.sh` | rc=0 / rc=0 |
| H9.S1.M3 | Análisis estático | `flutter analyze` · `dart analyze --fatal-infos` | `No issues found!` rc=0 (los dos) |
| H9.S1.M6 | Formato de la app (5 archivos de la vuelta 4) | `dart format --output=none --set-exit-if-changed lib test` | antes `5 changed` rc=1 → `0 changed` rc=0 |
| H9.S2.M1 | `pantalla_perfil_foto_test`: la foto pasó a `foregroundImage` (UX-M-25); el test leía `backgroundImage` y sus `isNull` pasaban sin probar nada. Ahora las 3 aserciones leen la propiedad real | `flutter test test/widget/pantalla_perfil_foto_test.dart` | `+4: All tests passed!` |
| H9.S2.M2 | Separar los fallos de la vuelta 4 de los anteriores | misma lista sobre `d7795280` | 101 anteriores, 21 nuevos, 0 solo en la base ([r5/linea-base-goldens.txt](evidencia/r5/linea-base-goldens.txt)) |
| H9.S2.M3 | 21 goldens/capturas de la vuelta 4 regenerados y **mirados** | `flutter test` de los 4 archivos, sin update | `+87: All tests passed!` |
| H9.S2.M4 | Formato de `diseno_flutter` (2 archivos de la vuelta 4) | `dart format … lib test` | `0 changed` rc=0; tests +174 / a11y +16 / goldens +20 |
| H8.S2.M1–M5, M7, M8 · H8.S3.M1–M2 | Tests de la vuelta 4 | ver [r5/tests-h8.txt](evidencia/r5/tests-h8.txt) | todos `All tests passed!` rc=0; UX-M-17 también con `--platform chrome` `+1` |

### A medias (vuelta 5)
#### H9.S1.M4 / H8.S4.M1 — `flutter test` de `apps/movil`
- Qué anda: `test:front` de la CI (`test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion`) `+1068: All tests passed!`; `test:a11y` `+6`; los goldens y capturas que tocó la vuelta 4 `+87`.
- Qué no anda: la suite completa. La primera corrida dio `08:45 +2661 ~1 -123: Some tests failed.`; después de esta vuelta quedan los 101 fallos que ya existían en `d7795280`.
- Qué falta exactamente: H9.S3.M1 (abajo).
- Dónde quedó: rama `claude/mvp-ejec3-movil-ciclo`; compila y analyze está limpio.

#### H8.S2.M9 (UX-M-14) y H8.S2.M11 (UX-M-26)
- Qué anda: los tests escritos pasan (`+2` y `+10`).
- Qué no anda: UX-M-14: el pie fijo, la fila de grupos, el chip de turno y la barra de pestañas con texto al 200 % siguen sin cambio. UX-M-26: la URL no refleja un `push`.
- Qué falta exactamente: el ajuste de layout de esas cuatro piezas, y que Pablo decida qué hacer con la URL tras `push` (go_router lo desaconseja).
- Dónde quedó: lo mismo que en la vuelta 4.

### Pendiente (vuelta 5)
| ID | Estado | Qué lo destraba |
|---|---|---|
| H9.S3.M1 | TODO | Hay que decidir si se regeneran goldens que viven en carpetas `docs/trabajo/` de OTROS trabajos (rediseño bancario, alta Atlas, h17, continuar-alta) y cuyas diferencias vienen de cambios anteriores a esta rama. La aserción de layout `h8_grupos_mi_estado_oscuro_test:116` («Invitar a alguien a mi grupo» en y=776 > 740) es un posible defecto real de pantalla, no un golden. `inventario_test` pide capturas para 5 rutas de pasanaku. Faltan los 30 goldens de `grupos/traspaso`. Decide Pablo/la orquestadora |

### Evidencia de la vuelta 5
Todo en [evidencia/r5/](evidencia/r5/): `flutter-version.txt`, `pub-get.txt`, `generar-clientes.txt`, `analyze.txt`, `dart-analyze-fatal-infos.txt`, `dart-format.txt`, `dart-format-tras-fix.txt`, `flutter-test.txt` (corrida completa, -123), `test-perfil-foto.txt`, `linea-base-goldens.txt`, `update-goldens-v4.txt`, `goldens-v4-recorrida.txt`, `test-front.txt`, `test-a11y.txt`, `diseno-flutter.txt`, `diseno-flutter-tras-formato.txt`, `tests-h8.txt`, `como-en-un-telefono-chrome.txt`.
```text
$ flutter analyze
No issues found! (ran in 7.7s)
$ flutter test test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion --timeout 60s
02:50 +1068: All tests passed!
$ flutter test test/a11y --timeout 60s
00:03 +6: All tests passed!
$ flutter test   # suite completa, ANTES de los arreglos de esta vuelta
08:45 +2661 ~1 -123: Some tests failed.
```

### No cubierto (vuelta 5)
- No se volvió a correr la suite completa después de los arreglos. Lo que se espera (101 fallos, los anteriores a la vuelta 4) se deduce de las corridas dirigidas y de la línea base; no se observó en una corrida completa.
- Los goldens se regeneraron en este contenedor (Linux, Flutter 3.44.8), no en la imagen `pasanaku-flutter-linux` de la CI. El render coincide porque los ~150 goldens existentes pasan píxel a píxel, pero el job `App — goldens (Linux)` de la CI no corrió para esta rama.
- No hubo recorrido contra el backend real ni capturas por viewport de las pantallas de UX-M-14, 16 y 26.
- Observación de diseño, sin cambio: en oscuro, el aviso de «mi calificación» sin historial queda todo en negrita y pesa mucho (`mi-calificacion-sin-historial-360-dark.png`).

### Desvíos del plan (vuelta 5)
- Se agregaron H9.S1.M5 (generados), H9.S1.M6 y H9.S2.M4 (formato), H9.S2.M1–M3 y H9.S3.M1 al descubrir los fallos.
- Se tocó `packages/diseno_flutter` fuera de `apps/movil`, pero solo para formatear 2 archivos que escribió esta misma rama en la vuelta 4. Ese paquete no está en la lista de prohibidos (servicios, backoffice, sql).
- El generador de gradle agrega 1 línea a `clientes/dart/aportes/lib/aportaya_cliente_aportes.dart` (versionado). Queda **sin commitear** a propósito: está fuera del lote y es salida del generador.
- La corrida completa le agregó 1110 líneas al `registro.tsv` de `2026-10-21-rediseno-bancario`; se devolvió a HEAD.

### Decisiones y ambigüedades (vuelta 5)
- A-H9-1: «Corregí lo que la vuelta 4 rompió» se leyó como no regenerar los 101 goldens que ya fallaban antes. Supuesto: arreglarlos es otro trabajo. Confirmar con Pablo.
- A-H9-2: se regeneraron goldens fuera de la imagen Docker de la CI porque la versión es exactamente 3.44.8 y el render coincide (ver No cubierto). Confirmar con el job `App — goldens (Linux)` en la próxima corrida de CI.
