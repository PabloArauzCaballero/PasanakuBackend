> **AVANCE: 55 / 63 — 87,3 %.**

> **AVANCE: 42 / 63 — 66,7 %.** (`plan_status.py`). **CIERRE-T2 (2026-12-03): VERDE** — `origin/dev` fusionada en `claude/nice-mayer-29szbv` (`febc870f7`, sin rebase ni force) y todos los gates reproducibles en Linux en verde: ci_pasos 15/15, esquema ×2 + semillas ×2 + humo 166/0, código (spotless/check/testBarrido/criterios), regresión completa `--rerun-tasks` 5984 pruebas 0 fallos, frontend (lint, typecheck, test:front, flutter test). Lista para los PR a `dev` y `test` (los abre la orquestadora). Antes: INTEG-T2d integró toda la cola de tanda 2 (última, 34 → `5d8945b09`). Intermitentes preexistentes H3.S3.M6 (grupos CU64) y H3.S3.M9 (núcleo CU11) siguen abiertos con su dueño; en esta regresión pasaron (10/10 y 5/5). Nada fusionado a `dev` ni `test` desde esta sesión.

CIERRE-T2: VERDE @febc870f7
CIERRE-T1: VERDE @d467b12a5

- Fecha: 2026-12-01 → 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Inventario: [INVENTARIO.md](./INVENTARIO.md) · Preguntas: [preguntas.html](./preguntas.html)
- Rama de integración: `claude/nice-mayer-29szbv` (PR en borrador a `dev`). Ramas pendientes de integrar: ver «A medias».
- Peldaño de evidencia alcanzado: integración en `RUNS`+`TESTED` sobre el conjunto (réplica de CI `ci_pasos.sh` «FALLOS: ninguno» y esquema aplicado ×2, integración 12); cada rama integrada tiene `TESTED` + revisión independiente PASS. Ciclo de punta a punta en stack local real (EJEC-5/EJEC-8, verificado por REV-5/REV-8). Móvil: `WRITTEN`/`TESTED` en su rama, sin integrar. Ningún área en `REGRESSION_VERIFIED` (no hay merge a dev ni E2E de regresión del conjunto).
- Tablero: https://claude.ai/artifact/A1YVXa6pX7moE85ki5zhXz (alimentado desde este PLAN.md con `avance_json.py`).

## Reanudación del 2026-12-02 (sesiones de nube en paralelo)
Relanzadas siete sesiones de nube. Cada una trabaja solo en su rama, sube sin force después de cada microtarea y no abre ni fusiona PR:
| Sesión | Rama | Lote |
|---|---|---|
| EJEC-10 | `claude/mvp-ejec10-entregas-stepup` | R10-21/R10-23 si siguen abiertos, B6, **P-25** (verificación de cuenta por operador con step-up v2) |
| EJEC-13 | `claude/mvp-ejec13-stepup-v2` | B5, B7 y el tercer bajo de REV-13 |
| EJEC-12 | `claude/mvp-ejec12-notificaciones` | R12-14..17 y avisos del ciclo contra B-58 |
| EJEC-7b | `claude/mvp-ejec7-importe-con-moneda` | inversiones, cumplimiento, R7-23..26, CI final (P-27 sigue abierta) |
| EJEC-8 | `claude/mvp-ejec8-apertura-periodo` | **P-22** (la cuota vuelve a PENDIENTE/EN_MORA), regresión y recorrido en stack |
| EJEC-11 | `claude/mvp-ejec11-orden-por-calificacion` | **P-19** (sorteo verificable entre quienes no tienen historial), B-56 |
| EJEC-14 (nueva) | `claude/mvp-ejec14-descargo-cumplimiento` | **P-12** (los descargos los resuelve CUMPLIMIENTO) |
**Corrección (18:47 UTC):** la primera tanda corrió por error en la Mac de Pablo (el aislamiento «remote» del subagente cayó a worktrees locales). Las siete pararon y empujaron su WIP: ejec7 `a918964e4`, ejec10 `37ee8d090`, ejec13 `d49378241`, ejec12 `5fedab127`, ejec8 `077b1f0e7`, ejec11 `32cc78a12`, ejec14 `41fd75ed2`. Se relanzaron como **tareas de nube de una sola corrida** (entorno «Pasanaku», Opus 5.5, 2026-12-02T18:57Z), que retoman desde esos commits:
EJEC-10 trig_01R2bMAozYmnKh9Zipnve3N6 · EJEC-13 trig_01EMzWEsvT148NMBashgwdAL · EJEC-12 trig_01BDfgJbDfndPpnXsjM1DCPS · EJEC-7b trig_01JG2XEkHwWHJjHYZ4enfJvd · EJEC-8 trig_01NjuHcRu4yM1A66BY7chsuY · EJEC-11 trig_014td7G6qvBk3VepHrbHhTov · EJEC-14 trig_01GrbmB7Fr78w9uuwBjvXLjD (https://claude.ai/code/routines/<id>).
Segunda oleada (2026-12-02T19:05Z): EJEC-3 móvil trig_012TDGzYzkmDhz9Q3qD2GwVT · EJEC-15 portal step-up v2 (B-59) trig_01LcFdtv974cKUJuZ8HC3iGb · EJEC-16 planes malformados (D-02) trig_01MefGnLSkJR92WSujqErBBm.
Tercera oleada (2026-12-02T19:55Z): EJEC-11b grupos P-17.2/P-17.3 y sin grupos viejos trig_01V8xp3GJApdiX1QjSuf6h5S · EJEC-17 gates testBarrido/spotlessCheck de garantía (deuda de la base) trig_01CzxjVJeNFinUjkiWFmbX2L · EJEC-3b móvil verificado con Flutter trig_01TzpzbsLij1GBMhRtWTkLPZ · REV-13 revisión final trig_01ELFN9mU2FxQf9WEbpotVk4. Nada fusionado todavía a dev ni test.
Estado 2026-12-02T20:39Z: EJEC-10 90/91 · EJEC-13 35/36 (REV-13 PASS, 0A/0M/3B) · EJEC-12 39/44 · EJEC-7 19/20 · EJEC-8 53/54 · EJEC-11 43/45 (relevo b corriendo) · EJEC-14 7/7 · EJEC-17 6/6 (gates de garantía en verde) · EJEC-3 51/65 (Flutter 3.44.8, analyze limpio, corriendo) · EJEC-15 8/11 · EJEC-16 9/9.
Cuarta oleada (2026-12-02T20:42Z): REV-10 trig_01NVbccvd8kZRYx5y8sRkYJu · REV-12 trig_01QGgcBvXNHkCr72WEv2Zs92 · REV-8 trig_01VFN4RkcBpbZfmD6yn8jsNJ · REV-14 (EJEC-14 + EJEC-17) trig_01GTdeSUMCmP4gBXfGMKeJ4x · EJEC-7c P-27 + R7-27 trig_01FxUBGWAs6CYhyZtNQH767K · INTEG-1 integra EJEC-13 y EJEC-16 en esta rama trig_01UGVaVuGAgCr4NNU3UuxGUy.
Veredictos 2026-12-02T21:14Z: REV-10 FAIL (0A·3M: R10-26 emisor del acto sin monto, R10-27, R10-28) · REV-12 FAIL (0A·1M: R12-18 test intermitente de comun-mensajeria) · REV-8 FAIL (0A·2M: R8-23 carrera reembolso/reversa, R8-24 reversa no aplicada sin rastro) · REV-14: EJEC-14 FAIL (R14-01: borró la sección «Reanudación» de este REPORTE), EJEC-17 PASS. INTEG-1 integró EJEC-13 y EJEC-16 (plan 22/36).
Quinta oleada (2026-12-02T21:18Z): EJEC-10d trig_017CpFBnX6MPKbQDEH9ZT32H · EJEC-13c acto VERIFICAR_CUENTA_DESTINO sin monto trig_012rpNC7K2oi2Jx4bfqmqmLQ · EJEC-8c trig_01V6bW87VHfP5SPbTUqnMtc2 · EJEC-12c trig_01HXCTdfJJzaDVBrgLd9BLT7 · EJEC-14c trig_01NGsxU1FCB7i8vjBBbi3zmH · EJEC-11c catálogo de operaciones trig_01MT2j7qgwASxTompK5bPSNB · INTEG-2 integra EJEC-17 trig_016cnKX6m64WhpFYoYQ47TJb.
2026-12-02T21:21Z: EJEC-7c cerró 25/25 (ci_pasos sin fallos) → REV-7 trig_019F96Mtws9yCqi5RdcNSBAz. EJEC-3 vuelta 5: analyze limpio y gates de CI verdes, pero 101 fallos de `flutter test` → EJEC-3c los clasifica y corrige trig_01NmkpoBPyZifNBMSzcoMUuJ.
Integración 15 (INTEG-2, 2026-12-02): EJEC-17 `3ba28bccd` (REV-14 PASS) fusionada con `--no-ff` → `e5209741c`; réplica `ci_pasos.sh` «FALLOS: ninguno», `testBarrido`+`spotlessCheck` de garantía BUILD SUCCESSFUL, esquema ×2 exit 0 (463 tablas). EJEC-17 no tiene fila propia en el PLAN (deuda de la base): avance sin cambios, 22/36.
2026-12-02T21:29Z: INTEG-2 integró EJEC-17 (integración 15 en verde). EJEC-11 45/45 con ci_pasos 15/15 → REV-11 trig_01WLtqQgYatsqmDTopwpsK3N. EJEC-14 11/11 (R14-01 revertido) → REV-14 2.ª pasada trig_01Eh44TNPDnBxtgHTkrjP4t1. En curso: EJEC-10d (R10-28 hecho, P-25b en esquema), EJEC-13c (3/4), EJEC-8c (test de carrera R8-23 en rojo, reproduce), EJEC-12c (R12-18), REV-7, EJEC-3c.
2026-12-02T22:09Z: REV-14 2.ª pasada PASS → INTEG-3 integra EJEC-14 trig_01KyzTqCkj7Mj4EtXWSksmCv. REV-7 6.ª FAIL (R7-31 Media: garantía 1.5.0 manda montoQueLaLevanta null y grupos hace new BigDecimal(null); P-27 PASS). REV-11 FAIL (2 Alta: R11H9-01 consumidores en simulado y apps/movil usan operaciones quitadas; R11H9-02 traspasos concurrentes; 3 Media). EJEC-11d corrige REV-11 + R7-31 del lado consumidor trig_01RgAn5E5dv8aERQdcQeV8JF (EJEC-7 se integra después o junto con EJEC-11). EJEC-13d catálogo y ci 15/15 trig_01BSYsLgnJsUMbaj867cCoDH. REV-10 7.ª trig_01Nh6TGx6A9fqAWGtRV3K6aM · REV-8 nueva pasada trig_01LC6mnbWZAumoqkdpeCaxJf · REV-12 4.ª trig_01QsxnAoaCAEP7HPsnhVFZAo.
Integración 16 (INTEG-3, 2026-12-02): EJEC-14 `042144294` (REV-14 2.ª pasada PASS) fusionada con `--no-ff` → `548d68842`, sin conflictos (el REPORTE del coordinador no se tocó: R14-01 cerrado); réplica `ci_pasos.sh` «FALLOS: ninguno»; garantía test/webTest/integrationTest/testBarrido/spotlessCheck BUILD SUCCESSFUL (206 pruebas, 0 fallos; incluye CU25ResolucionPorCumplimientoTest 4/4 y ResolucionDeDescargoWebTest 6/6); cumplimiento test/webTest/integrationTest BUILD SUCCESSFUL (464, 0 fallos); esquema ×2 exit 0 (463 tablas) y semillas ×2 idempotentes (rol_permiso 176→176; INCUMPLIMIENTO_RESOLVER solo en OFICIAL_CUMPLIMIENTO y ANALISTA_CUMPLIMIENTO); `yarn test:front`: vitest 2301 pruebas en verde tras generar clientes como CI, flutter no instalado (ENVIRONMENT, no cubierto). EJEC-14 no tiene fila propia en el PLAN: avance sin cambios, 22/36.
2026-12-02T23:01Z: integración 16 (EJEC-14) en verde. REV-12 4.ª PASS → INTEG-4 integra EJEC-12 trig_01Cvz2USpL8GgiKG3UiqB6cs. EJEC-13d cerró H7 (ci_pasos 15/15) → REV-13 4.ª pasada trig_01VkJyHJ5Pwo9iYQQEH6uKkJ. REV-10 7.ª FAIL solo por R10-33 Media (agotar intentos TIMEOUT libera el saldo) → EJEC-10e trig_017bjM1qq7xgh5VKvNJwHiZB. REV-8 FAIL solo por R8-27 Media (reembolso sobre plata ya devuelta) → EJEC-8d trig_014FX8zeyX4fiTCxXKRVPmU3. EJEC-3 vuelta 6 (gates CI verdes, 69 fallos de base) → REV-3 trig_01Lq3KAgnhBqDFq1SHR44hHY. EJEC-11d sigue trabajando.
Integración 17 (INTEG-4, 2026-12-02): EJEC-12 `735fa3136` (REV-12 4.ª PASS) **no se integró**: el merge da conflicto en 6 archivos de código de notificaciones contra EJEC-9 (R9-07/R9-09); merge abortado, ver «A medias · EJEC-12» y `evidencia/integracion-17-merge-conflictos.txt`. Avance sin cambios, 22/36.
2026-12-02T23:44Z: integración 17 (EJEC-12) FAIL por 6 conflictos de código → EJEC-12e fusiona nice-mayer en su rama y resuelve trig_01Wkav5WYbnBgDFzVtWUQKgj. REV-13 4.ª PASS → INTEG-5 integra EJEC-13 H7 trig_019fY3JxogeNiSvpHoDguLZ1. EJEC-11 cerró H10 54/54 (R11H9-01..05 y R7-31) → REV-11 nueva pasada trig_01XZmS6njikFQ4nZwYFdU1pF. EJEC-10 cerró R10-33 (fcdf80a84) → REV-10 8.ª trig_01Kuyx1TBRohLfU1BnzaYa4q. EJEC-8 cerró R8-27/28 (edf298c41) → REV-8 trig_01XKoiK1qnTLGaqfgktiogWS. REV-3 FAIL 1 Media (mi estado con aportes caído no reintenta; 69 fallos idénticos a la base) → EJEC-3d trig_01LN58ZaqG3FMw42xw1ahjDp.
2026-12-02T23:48Z (Pablo pide más paralelismo): PRE-PR regresión completa + yarn lint + choque con dev/test trig_018gvCwvFzHbbkmVTAxhGgYP · EJEC-7d moneda al día con nice-mayer + contrato productor de garantía 1.5.0 trig_01FJtdmzFn3gM4PFTSZefRjW · EJEC-15e portal contra doble de entregas (regla 65) trig_01AGPGkYpRvtGi2rc46BqAak · SYNC de EJEC-10/8/11 contra nice-mayer, solo merges limpios trig_013m8FfXJsZfsjDgVMV7Q4nX. Seguimiento automático cada 15 min en la sesión de la Mac.
Integración 18 (INTEG-5, 2026-12-02): EJEC-13 H7 `90d0c0197` (REV-13 4.ª pasada PASS, 0A·0M·2Bj) fusionada con `--no-ff` sobre `71701c356` → `2bad446c6`, sin conflictos (catálogo de operaciones del backoffice y de auditoría auto-fusionados); réplica `ci_pasos.sh` 15/15 «FALLOS: ninguno» (incluye catálogo de operaciones sin divergencia); regresión de identidad `check`+`integrationTest` BUILD SUCCESSFUL (test 195 · webTest 237 · integrationTest 329 · testBarrido 3, 0 fallos; incluye StepUpV2SinDineroTest y StepUpV2ContratoVerificarCuentaTest; spotless y jacoco sin fallo); esquema ×2 exit 0 (463 tablas) y semillas ×2 idempotentes (rol_permiso 176→176, 0 INSERT en la 2.ª); `yarn test:front`: vitest 2301 pruebas en verde (11/11 tareas) tras generar clientes como CI, flutter no instalado (ENVIRONMENT, no cubierto). Deriva previa de 6 clientes Dart versionados y ejemplos de simulado restaurada sin commitear (igual que la integración 16). EJEC-13 no tiene fila propia en el PLAN: avance sin cambios, 22/36. Evidencia: `evidencia/integracion-18-*.txt`.
2026-12-03T00:03Z: integración 18 (EJEC-13 H7) en verde. REV-8 7.ª PASS y SYNC dejó EJEC-8 al día sin conflictos → INTEG-6 trig_012FHcgZMsyDLZaUZaReTxuT. SYNC: EJEC-10 choca en 10 archivos (docs, planes, generados, OpenAPI núcleo) → EJEC-10f trig_01B6PgmuJtr9ZBgPB6bU6RqX; EJEC-11 en 7 (2 de código) → EJEC-11f trig_01Lres8oayHt25m7H7HkEiDY. EJEC-3 corrigió R3-27; EJEC-12e, EJEC-7d, EJEC-15e y PRE-PR siguen.
Integración 19 (INTEG-6, 2026-12-03) — **FAIL, merge NO empujado a `claude/nice-mayer-29szbv`.** Rama `origin/claude/mvp-ejec8-apertura-periodo` @ `e3b1d1e68`: verificado que entre `edf298c41` (REV-8 7.ª pasada PASS) y `e3b1d1e68` solo está el merge de SYNC (`git log --first-parent` = 1 commit; parents `edf298c41` + `8a1a6ba4f`, ancestro de nice-mayer; `git merge-tree --write-tree edf298c41 8a1a6ba4f` = `6376ccce6` = árbol de `e3b1d1e68`, merge sin cambios a mano). `git merge --no-ff` sobre `d89dcaed1` → `907c6614b` **sin conflictos** (ningún archivo de `docs/trabajo/2026-12-01-mvp-ciclo-central/`; catálogos de operaciones auto-fusionados). Réplica `ci_pasos.sh` 15/15 «FALLOS: ninguno». Esquema ×2 exit 0/0 (463 tablas) y semillas ×2 idempotentes (rol_permiso 176→176, 0 INSERT en la 2.ª). Regresión `--rerun-tasks` de aportes y núcleo: **aportes verde** (test 95 · webTest 121 · integrationTest 229 · testBarrido 4, 0 fallos; spotless y jacoco sin fallo); **núcleo: test 109 · webTest 113 · integrationTest 528 en verde, pero `testBarrido` FAILED** — salida literal: `BarridoTest > tamano-archivo: ningun archivo llega a 300 lineas FAILED … ["main/java/bo/aportaya/nucleofinanciero/aplicacion/CU14ReversarTransaccion.java  313 lineas (limite 300)", "test/java/bo/aportaya/nucleofinanciero/CU14ContraAsientoTest.java  595 lineas (limite 300)"]` → `BUILD FAILED`, rc=1. Clasificación (80.4, con evidencia): **no lo introduce la integración** — el merge no toca `servicios/nucleo-financiero` (`git diff --quiet` vacío) y ambos archivos tienen las mismas líneas en nice-mayer `d89dcaed1`, en EJEC-8 y en el merge; vienen de `068f2338c` (REV-7 R7-14..R7-17) ya integrado. Es rojo de base de nice-mayer en el gate de tamaño (dueño: EJEC-7/REV-7). Por la consigna («si algo da rojo NO empujes el merge») el merge queda fuera de nice-mayer y no se empujó a ninguna rama (`907c6614b` solo existió en el clon de la sesión); rehacerlo es repetir `git merge --no-ff origin/claude/mvp-ejec8-apertura-periodo`, que no tuvo conflictos. **Destraba:** partir `CU14ReversarTransaccion` (<300) y `CU14ContraAsientoTest` en nice-mayer (o decisión de Pablo de aceptar el rojo de base), re-correr `:servicios:nucleo-financiero:testBarrido` y entonces reintentar la integración 19. Avance sin cambios, 22/36 (H2.S1.M24 ya estaba HECHO). R12-19 (pacto aportes→notificaciones del lado productor) sigue sin verificar en nice-mayer. Evidencia: `evidencia/integracion-19-*.txt`.
Integración 20 (INTEG-7, 2026-12-03) — **PASS, empujada.** Paso previo `3d79c636c`: `CU14ReversarTransaccion` 313→279 líneas (la carga de los eventos `restitucion_requerida` y `transaccion_reversada` pasa a `EventosDelReverso`, misma carga y mismo orden) y `CU14ContraAsientoTest` 595 → `BaseDeContraAsiento` 186 + `CU14ContraAsientoTest` 192 (4) + `CU14ContraAsientoBordesTest` 121 (3) + `CU14ContraAsientoDuplicadoTest` 149 (4): 11 tests y 65 aserciones antes y después; regresión de núcleo `--rerun-tasks` verde (test 109 · webTest 113 · integrationTest 528, igual que en la integración 19 · testBarrido 4 · spotless y jacoco sin fallo) → `evidencia/integracion-20-paso1-particion-nucleo.txt`. Después, `git merge --no-ff origin/claude/mvp-ejec8-apertura-periodo` (`e3b1d1e68`, REV-8 PASS) → `278ce7db8` **sin conflictos**; `ci_pasos.sh` 15/15 «FALLOS: ninguno»; esquema ×2 exit 0/0 (463 tablas, 1523 NOTICE de idempotencia en la 2.ª) y semillas ×2 (rol_permiso 176→176, 0 INSERT en la 2.ª); regresión `--rerun-tasks` aportes (test 95 · webTest 121 · integrationTest 229 · testBarrido 4) y núcleo (109 · 113 · 528 · 4), 0 fallos, BUILD SUCCESSFUL rc=0. Avance sin cambios, 22/36 (H2.S1.M24 ya estaba HECHO; ahora además integrado). **No cubierto:** R12-19 (pacto aportes→notificaciones del lado productor) sigue sin verificar en nice-mayer; no se corrió front ni E2E en esta integración. Evidencia: `evidencia/integracion-20-*.txt`.
Integración 21 (INTEG-7, 2026-12-03 00:36Z) — **NO integrada, pasa a la tanda 2.** REV-11 PASS (cumple), pero el relevo f de EJEC-11 (`62227bccd`) sigue en WIP («AVANCE 4/10 … CI local y front EN CURSO») y `git merge-tree` de EJEC-11 sobre nice-mayer `f88bb1c58` da **3 conflictos**: `scripts/metadata_enriquecida.json`, `servicios/auditoria/.../catalogo-datos.json` y `servicios/grupos/.../openapi/grupos.yaml`. Contra `3d79c636c` (antes de EJEC-8) da 0: los introduce la integración 20, no el relevo f, así que esperar a que termine no alcanza. **Destraba:** relevo g de EJEC-11 (mezclar nice-mayer `f88bb1c58`; 2 de los 3 archivos son generados y se regeneran), cerrar ci_pasos 15/15, regresión de grupos y transparencia y `yarn test:front`, y reintentar. Evidencia: `evidencia/integracion-21-merge-conflictos.txt`.
2026-12-03T00:18Z: integración 19 (EJEC-8) no empujada por rojo de BASE en testBarrido de núcleo (CU14ReversarTransaccion 313 y CU14ContraAsientoTest 595 líneas). REV-11 PASS (R7-31 cerrado del lado consumidor). REV-10 8.ª FAIL por R10-37 Media (orden RETENIDA que el proveedor confirma pagada no se acredita). INTEG-7 (partir los 2 archivos de núcleo, integrar EJEC-8 y EJEC-11) trig_019xiBmTkhrLSnBWtnf7N7Py · REV-3 vuelta 3 trig_015thmtPg16EqnX5u2t7a6XY · EJEC-10g R10-37 trig_015BWnkaK2wmSmqRXvjvXLFm. Entregas pasa a la tanda 2.
2026-12-03T00:33Z: INTEG-7 partió los 2 archivos de núcleo (3d79c636c) y sigue con EJEC-8 y EJEC-11. EJEC-7d cerró 33/33 (garantia.yaml 1.5.1, contrato productor R7-31) → REV-7 trig_01DAqXKWSDiyRBSMBBLJD4bK. EJEC-15 14/15 (P-12 marcado DECISION_REQUIRED) → REV-15 trig_01HFkaxWvfqvQ1ZmFAZTNGT1.
2026-12-03T02:45Z: **TANDA 1 MERGEADA A DEV**: PR #562 (CI de GitHub 13 pass, 0 fail) → merge `d301ac748`; promoción #561 dev→test con CI en curso. Tanda 2 en la nube: EJEC-3x/3y (app), EJEC-10h + REV-10 10.ª, EJEC-12g (avisos), EJEC-15 (REV-15 PASS), EJEC-11 (REV-11 PASS), EJEC-18 (pasarela simulada). Vigía de ramas WIP >25 min activo.
Quedan para después de esta tanda: revisiones REV-*, integración en `claude/nice-mayer-29szbv`, EJEC-3 (rebase del móvil) y B-59 (el portal migra a step-up v2).

## CIERRE-T1 — CI completa para tanda 1 (2026-12-03, sesión de nube)

- Código verificado: `d467b12a5` (los commits posteriores en la rama solo agregan `docs/trabajo/`). Peldaño: `TESTED` (todos los gates reproducibles en Linux en verde contra esta base; no es `REGRESSION_VERIFIED` por lo de «No cubierto» abajo).
- Commits: `a56851459` merge de `claude/mvp-pre-pr` · `c01c7fa61` fallo 1 · `bb848b5ee` fallo 2 · `d467b12a5` fallo 3.

| Paso | Qué | Resultado | Evidencia |
|---|---|---|---|
| 1 | Merge `origin/claude/mvp-pre-pr` | Conflicto solo en la partición de CU14 (ya partida en `3d79c636c`): se conservó la de nice-mayer y se descartaron `CU14ContraAsientoCasosTest`/`CU14ContraAsientoDuplicadosTest`. `@Test` en `CU14ContraAsiento*Test`: 11 = 11 del original; en la corrida 4+3+4, 0 fallos | `evidencia/cierre-t1-gradle-pruebas.txt` |
| 2 | Fallo 1 (TEST_BUG) CU71 | `contextoDe(titular)` de `BaseDeTransparencia`; ninguna aserción tocada. CU71SnapshotTitularRolRealTest 4/4 | ídem |
| 3 | Fallo 2 (autorización) | El control YA está en el código: `ConsultarObligacionesDelParticipante.abiertas` → `participanteEsDemostradamenteDelUsuario` (falla cerrado, 404 para lo ajeno o inexistente), con negativos en `CU21ObligacionesAbiertasDelParticipanteTest` (6/6). Se declaró `Ambito.control` en `PoliticaDeAcceso.AMBITO`; `elControlDeAmbitoExiste` verifica el patrón en el archivo. Matriz 8/8 | ídem |
| 4 | Fallo 3 humo | Sellos intencionales: `componente_score` R9-08 (`9a9075748`) y `snapshot_reputacion` R9-04 (`7d240746e`), ambos en `APPEND_ONLY` de `scripts/modelo.py`. Aserción 55 → 57 con las dos tablas en el historial | `cierre-t1-base.txt`, `cierre-t1-esquema.txt` |
| 5 | Merge `origin/claude/mvp-ejec3-movil-ciclo` | **NO integrada**: `git merge-tree` da conflicto en `servicios/grupos/src/main/resources/openapi/grupos.yaml` (`version: 1.1.0` en nice-mayer vs `2.0.0` incompatible ADR-059 en la rama, que además retira 6 operaciones con 410). Es contrato/código → tanda 2 | este reporte |
| 6 | CI completa | ver abajo | `cierre-t1-*.txt` |

Corrida de CI (serie, en este contenedor, HEAD `d467b12a5`):
```text
job base (ci.yml 7-11): aplicar.sql ×2 exit 0 · verificaciones exit 0 · humo «OK · R-AUD-01 las 57 tablas append-only están selladas», sin FALLA · semillas ×2 exit 0 · dev ×2 exit 0 · rechazo en producción OK · permisos exit 0
job esquema (boveda-y-esquema.yml, base limpia): aplicar exit 0 · sembrar ×2 exit 0 · guarda dev rechaza · «prueba de humo: 166 OK, 0 FALLA» · cuentas dev ok · canales ok
ci_pasos.sh (boveda + contratos + inventario/limites): 15/15 exit 0 · «FALLOS: ninguno»
job codigo: spotlessCheck · check -x test… · testBarrido · compileJava · erroresCatalogo → 5/5 exit 0
job pruebas: test 1064/0 · webTest 1305/0 · integrationTest 2961/0 · contractTest 72/0 · sagaTest 8/0 · jacocoTestCoverageVerification exit 0
contratos + frontend + app-goldens (Flutter 3.44.8): generateOpenApiClients · verificar_maqueta · f0d builds · yarn lint · yarn typecheck · yarn test:front (backoffice 1459 tests, movil 964) · test:a11y · dart format · movil typecheck/test:front/test:a11y · f4 builds + noindex · f5 web e2e 36 passed · f6 backoffice e2e 398 passed · goldens diseño 20, movil 274 → 16/16 exit 0 · «FALLOS: ninguno»
```

No cubierto (CIERRE-T1):
- `webTest` corrió dentro de `check` del job `codigo` (mismo HEAD); la invocación separada del job `pruebas` quedó UP-TO-DATE (5 s). Los 1305 resultados son de esa corrida, sin fallos.
- Jobs que este contenedor no puede correr: `app-integracion` y `release-ios` (macOS), `imagenes` (docker build + Trivy), `dependencias` (OSV), gitleaks/Trivy de `seguridad`, `e2e` (solo en main), `e2e-financiero`, f7 humo Postman (la CI lo saltea sin backend vivo).
- Testcontainers con Ryuk deshabilitado e imágenes desde `mirror.gcr.io` retaggeadas a su nombre de Docker Hub (mismo contenido).
- La corrida regenera capturas PNG y cabeceras `clientes/dart/*` (deriva ya registrada en el reporte pre-PR, la CI no la compara): se restauraron, no se commitearon.

## CIERRE-T2 — nice-mayer lista para los PR de tanda 2 (2026-12-03, sesión de nube programada)

- Base: `claude/nice-mayer-29szbv` @ `9845599c6`. `git merge --no-ff origin/dev` (6 commits: #573 y #576 gitleaks) → `febc870f7`, sin conflictos, push sin force. Código verificado: `febc870f7` (los commits posteriores solo agregan `docs/trabajo/`). Sin rebase, sin force-push.
- Peldaño: `TESTED` (todos los gates reproducibles en Linux en verde sobre el árbol integrado; no `REGRESSION_VERIFIED` por lo de «No cubierto»).
- Entorno: PostgreSQL 16 en 127.0.0.1:5433 (contenedor), dockerd 29.9.3, `TESTCONTAINERS_RYUK_DISABLED=true`, Flutter 3.44.8, yarn 4.18.0 vía corepack. Un build de Gradle a la vez. Datos sintéticos.

### ORQUESTADORA — tanda 2 a `dev` y `test`, y TestFlight 2 (2026-12-03, Mac)

| Paso | Resultado | Evidencia |
|---|---|---|
| Arreglo OSV (22 avisos HIGH/CRITICAL en `yarn.lock`: cross-spawn 7.0.6, ws 8.21.3, tar 7.5.22) | rama `claude/mvp-osv-t2` (`1be5c9a18`): cross-spawn 7.1.2 y ws 8.23.1 con `yarn up -R`; tar forzado a 8.0.2 por `resolutions` (solo lo trae `node-gyp@latest`, con los build scripts desactivados; 8.1.0 rechazado por la cuarentena de yarn). Mergeado en nice-mayer `012946ead` | Mac: `yarn install --immutable` exit 0, `yarn lint` exit 0; CI del #578: job «Dependencias vulnerables (OSV-Scanner)» **pass** |
| PR #578 `claude/nice-mayer-29szbv` → `dev` | **MERGEADO** (`fc627d869`) con 17 chequeos en verde (formato/compilación, contratos, esquema, base efímera, bóveda, OSV, Trivy, docker, cinco corredores, frontend, goldens Linux). Se mergeó con «navegación en simulador iOS» y «Release iOS» todavía corriendo; el primero terminó en **pass** después | `gh pr checks 578` |
| Promoción a `test` | #579 (cabeza `dev`) **cerrado**: los merges de Kong a `dev` le reiniciaban el CI. Reemplazado por #580 desde `claude/promo-t2-test` (= `dev` fijo en `fc627d869`) | `gh pr view 580` |
| TestFlight 2 | build **202612031525** subido (`Upload succeeded`, `EXPORT SUCCEEDED`), desde el árbol `308379cef` = `origin/test` + `claude/promo-t2-test` (lo mismo que deja el #580), con `API`, `HOSTS_PERMITIDOS` y `PAGOS_DE_PRUEBA=true` | `tf-t2-upload.log` en el scratchpad de la Mac (no versionado) |

**Defecto del TestFlight 1 (build 202612030501), clase `ENVIRONMENT` del build, no del producto:** en el teléfono de Pablo la app abrió «AportaYa no puede arrancar — configuración no válida». Causa: el build se hizo solo con `--dart-define=API=…`; en release `lib/dominio/cliente.dart` exige además `HOSTS_PERMITIDOS` (sin él, `validarGateway` invalida y `main.dart` muestra la pantalla de bloqueo sin llamar a ningún servidor, que es el comportamiento pedido). TestFlight 2 usa los defines de `.github/workflows/apk-de-prueba.yml`. Queda pendiente que Pablo confirme en el teléfono que el build 202612031525 arranca.

**Precompilado del ipa:** `generateOpenApiClients` en paralelo mezcló en la Mac los modelos de `grupos` dentro del cliente de `nucleo-financiero` («Type 'SalidaRecarga' not found»); con `--no-parallel --no-build-cache` y `clientes/` limpio compiló. Es el mismo síntoma ya registrado en TEST (memoria `aportaya-test-contabo`).

**Cerrado después (2026-12-03, 16:00–18:05 UTC):**
- #580 → `test` **MERGEADO** `67b079c3e`; árbol de `origin/test` = `308379cef`, el mismo con que se compiló TestFlight 2. Kong (pasanaku-17) promovió después A, D, I y FLAKY-PII con #583 (`d6d41123c`); `dev` y `test` sin diferencias. Kong no toca `apps/movil` ni `clientes/dart` (`git diff --name-only 67b079c3e d6d41123c -- apps/movil clientes/dart` → 0), así que TestFlight 2 sigue siendo el build vigente.
- FLAKY-PII → `dev` **MERGEADO** (#582, `1ba3122ef`; CI 10 pass, 8 skipping): las aserciones «sin PII» neutralizan UUID/digest antes del `doesNotContain` y conservan una prueba que demuestra que la aserción vieja fallaba.
- **TEST estuvo dos días sin base de datos.** `aportaya-postgres` quedó `Exited (255)` tras el reinicio del VPS del 2026-12-01 y no volvió: al arrancar, `garantia` había tomado su IP fija `172.28.0.10` («Address already in use»). Con autorización de Pablo: `docker network disconnect` de `garantia`, `docker start aportaya-postgres`, `docker network connect` de `garantia` (ningún dato tocado). Causa probable de que la app no tuviera backend útil. Riesgo residual: el siguiente reinicio del VPS puede repetirlo mientras los servicios de Coolify compitan por IP con la base (pendiente: reservar la IP o fijar el orden de arranque; dueño: infraestructura).
- El autodespliegue había marcado `67b079c` como fallido (14 construcciones con «Connection to 172.28.0.10:5432 refused» en `generateJooq`) y no lo reintentaba: marca movida a `/opt/aportaya/ultimo-fallido.67b079c-sin-base`. Segunda corrida: 15 imágenes sin falla, `listo en 67b079c` (13:41:30 hora del VPS); Coolify reemplazó los contenedores; a las 18:03 UTC 16 `Up` + `esquema` `Exited (0)`, `GET /api/v1/version` → 200. Acto seguido el temporizador tomó `d6d4112` (Kong) y reconstruye.
- Espejo PasanakuFrontend sincronizado sin force (`commit-tree` con el árbol de origin y ambos padres): `dev` `d98c9341f`, `test` `a749cd6ab`, árboles iguales a origin.

**Pedido posterior de Pablo (2026-12-03): retomar el alta con solo el correo y alta trabada al volver.**
- Decisión de Pablo (AskUserQuestion): correo + código, más simple (sin código, cualquiera que sepa un correo vería documento y datos de otro alta).
- Sesión de nube ALTA-RETOMAR → #586 a `dev` (`c18e6901f`, solo `apps/movil`), promovido con #587 a `test` (`77444b5b3`; rama fija `claude/promo-alta-test`). CI: Frontend y goldens en verde (iOS seguía en curso al mergear, como en #578/#580). Causa raíz, evidencia y «qué probar» en `docs/trabajo/2026-12-03-alta-retomar/`. Peldaño `TESTED`: verificado contra un doble del servidor, falta TEST real y teléfono.
- **TestFlight 3** build **202612032136** subido (`Upload succeeded`, `EXPORT SUCCEEDED`) desde el árbol `f7a0879b3` = `origin/test` tras el #587. El primer intento falló por DNS a pub.dev (`Failed host lookup`), entorno; reintento verde.
- Corrección: en TEST **no** hay código fijo (`000000` retirado en PR #412; código de correo `SecureRandom`). El correo sale por Gmail en TEST: hace falta un buzón real.
- `dev` = `test`; espejo PasanakuFrontend `dev` `3db906084`, `test` `8be7b386b`.

**Abierto:**
- Que Pablo confirme en TestFlight 202612032136 que arranca, que retoma el alta con solo el correo y que no se traba al volver de segundo plano.
- Verificar el despliegue de `d6d4112` en TEST cuando termine.

## Completado
| ID | Gate | Comando | Resultado |
|---|---|---|---|
| H3.S4.M1 | Merge de dev | `git merge --no-ff origin/dev` | PASS → `febc870f7` |
| H3.S4.M2 | ci_pasos (boveda + contratos + inventario/límites) | `bash docs/trabajo/2026-12-03-ejec20-periodo-recaudado/evidencia/ci_pasos.sh` | PASS 15/15 «FALLOS: ninguno» · `evidencia/cierre-t2-ci_pasos.txt` |
| H3.S4.M3 | Esquema ×2 + semillas ×2 + humo (job `esquema`) | `bash evidencia/cierre-t2-esquema.sh` | PASS: aplicar ×2 exit 0 (466 tablas), 2.ª siembra 0 INSERT, guarda dev rechaza, humo 166 OK / 0 FALLA, 62 append-only selladas, cuentas dev 2, canales 0 · `evidencia/cierre-t2-esquema.txt` |
| H3.S4.M4 | Código | `./gradlew spotlessCheck`, `check -x test -x jacoco…`, `testBarrido` (300 líneas), `compileJava`, `erroresCatalogo`, `verificar_criterios.py` | PASS 6/6 exit 0 · `evidencia/cierre-t2-gradle-codigo.txt` |
| H3.S4.M5 | Regresión completa | `./gradlew --continue --rerun-tasks test webTest integrationTest contractTest sagaTest jacocoTestCoverageVerification` | PASS BUILD SUCCESSFUL 21m47s, 216 tareas ejecutadas: test 1193/0 · webTest 1406/0 · integrationTest 3282/0 · contractTest 95/0 · sagaTest 8/0 · jacoco 22 tareas sin fallo · `evidencia/cierre-t2-gradle-pruebas.txt` |
| H3.S4.M6 | Frontend | `bash evidencia/cierre-t2-frontend.sh` (install --immutable, generateOpenApiClients, builds tokens/simulado/diseño/movil, `yarn lint`, `yarn typecheck`, `yarn test:front`, `flutter test` en apps/movil) | PASS 10/10 exit 0; flutter test «+3162 ~1: All tests passed!» · `evidencia/cierre-t2-frontend.txt` |

### A medias
ninguna (de CIERRE-T2).

### Pendiente
- H3.S3.M6 y H3.S3.M9 (intermitentes preexistentes) siguen `TODO` con su dueño. En esta regresión `CU64TitularYAcuerdoTest` 10/10 y `CU11ServidorRealTest` 5/5 sin fallos, así que no hubo que reproducirlos aislados; no se agregaron reintentos, timeouts ni skips.

### Fallos encontrados y clasificación (regla 80.4)
- `ENVIRONMENT` — 1.ª corrida del gate frontend: corepack no resolvió `repo.yarnpkg.com` (`getaddrinfo ENOTFOUND`) → los pasos de yarn salieron exit 1 y `flutter test` falló por falta de codegen (+347 −210). Se corrigió el entorno, no el código: `COREPACK_NPM_REGISTRY=https://registry.npmjs.org` (mismo yarn 4.18.0) y se re-corrió el gate entero en verde.

### No cubierto (CIERRE-T2)
- Jobs que este contenedor no puede correr: `app-integracion` y `release-ios` (macOS), `imagenes` (docker build + Trivy), `dependencias` (OSV), gitleaks/Trivy de `seguridad` (la configuración de gitleaks de #576 entró con el merge pero no se ejecutó acá), `e2e`/`e2e-financiero`, humo Postman, `test:a11y`, e2e Playwright de web/backoffice y goldens (no estaban en el alcance pedido para T2).
- `flutter test` tiene 1 skip preexistente y condicional (`test/e2e_local/cliente_refresco_backend_test.dart:93`, sin backend vivo).
- La corrida regenera ejemplos de simulado (5 nuevos + `identidad/asignarRolesUsuarioInterno.json`) y `docs/trabajo/2026-10-21-rediseno-bancario/evidencia/antes/registro.tsv`: deriva ya registrada en cierres anteriores, que la CI no compara; quedó en `git stash` del contenedor, no se commiteó.

### Desvíos y decisiones
- La copia de trabajo estaba en `main` con `gradlew.bat` sucio solo por fin de línea (`.gitattributes` `*.bat eol=crlf`); se cambió de rama con `checkout -m` y se tomó la versión de nice-mayer. Sin cambios de código.
- testBarrido se invocó explícitamente pero quedó UP-TO-DATE porque ya había corrido dentro de `check` sobre el mismo árbol.


## INTEG-T2b — integración de tanda 2 en nice-mayer (2026-12-03, sesión de nube)

Relevo de INTEG-T2a (cortada sin push). Base `85c3d8e1f`. Worktree aparte (`gradlew.bat` del checkout con CRLF, intacto).
Entorno: Postgres 16 local en 5433, dockerd 29.9.3, TESTCONTAINERS_RYUK_DISABLED=true, Flutter 3.44.8, yarn 4.18.0.

| n | Rama | Resultado | Evidencia |
|---|---|---|---|
| 22 | `origin/claude/mvp-ejec11-orden-por-calificacion` @ e3449afbf | VERDE — merge sin conflictos; ci_pasos 15/15; esquema ×2 (463 tablas) + semillas ×2 (2.ª: 0 INSERT) + humo 166 OK / 0 FALLA; spotlessCheck/check/testBarrido exit 0; regresión grupos+transparencia+auditoria `--rerun-tasks` con cobertura 1184 tests / 0 fallos; front (generateOpenApiClients → f0d → lint → typecheck → test:front) exit 0 | `evidencia/integracion-22-*.txt` |
| 23 | `origin/claude/mvp-ejec15-portal-stepup-v2` @ 02a607498 | VERDE — merge sin conflictos (solo `apps/backoffice` y docs); ci_pasos 15/15; esquema ×2 + semillas ×2 + humo 0 FALLA; spotlessCheck/check/testBarrido exit 0; front 8/8 exit 0. Regresión Gradle por servicio: N/A (no toca servicios) | `evidencia/integracion-23-*.txt` |
| 24 | `origin/claude/mvp-ejec7-importe-con-moneda` @ 2ee5ba7ff | **ROJO — NO integrada** (merge local descartado, nada empujado). 3 conflictos resueltos (CU14 → partición `CU14ContraAsientoAdopcionTest`; metadata regenerada; plan maestro) + cifras 204 restricciones; ci_pasos 15/15 y esquema verdes; falla `nucleo-financiero:compileJava` (`Map` sin import, perdido en el merge), testBarrido 300 líneas en 10 archivos de EJEC-7 (cumplimiento, garantía, organizador, inversiones, tarifas) y spotless de tarifas. R7-31: productor garantía 6/6 y consumidor grupos 7/7 sobre el mismo pacto (sha256 idéntico), con y sin `montoQueLaLevanta` | `evidencia/integracion-24-NO-integrada.txt` |
| 25 | `origin/claude/mvp-ejec10-entregas-stepup` @ 087dc9588 | **ROJO — NO integrada** (merge local descartado, nada empujado). 6 conflictos resueltos (humo 62 selladas; metadata regenerada; cifras 205 restricciones/366 tablas); ci_pasos 15/15, esquema ×2 + humo, gate de código, regresión entregas+nucleo+auditoria 1409/0, lint, typecheck: verdes. Falla `yarn test:front` simulado 1/433: `entregas/consultarEntrega` `fondeadaPor` no es uuid — causa raíz `uuidDe` (`hex(h1 ^ h2)` con signo) en `packages/simulado/src/muestra.ts` | `evidencia/integracion-25-NO-integrada.txt` |

Hallazgos de entorno (no producto), registrados en la evidencia de la 22:
- `./gradlew check` suelto falla `jacocoTestCoverageVerification` en **todos** los módulos (incluidos no tocados) porque la cobertura suma corredores que `check` no ejecuta; se verifica cobertura en la regresión por servicio (verde).
- `yarn test:front`/`typecheck` exigen antes `generateOpenApiClients` y los `build` de f0d, como en ci.yml.
- Deriva previa (no gateada por CI) en `clientes/dart/*` e `identidad/asignarRolesUsuarioInterno.json` tras regenerar: no se commitea.

## INTEG-T2c — integración de la cola de tanda 2 en nice-mayer (2026-12-03, sesión de nube)

Base `53d7c5f6b`. Worktree aparte `../wt-integ` (`gradlew.bat` del checkout principal con CRLF, intacto y sin commitear). Cola: `origin/claude/mvp-integ-cola:COLA.md`.
Entorno: PostgreSQL 16.15 local en 127.0.0.1:5433 (rol `pasanaku`, base `pasanaku` para jOOQ; una base nueva `integ<n>` por gate de esquema), dockerd 29.9.3, TESTCONTAINERS_RYUK_DISABLED=true, Flutter 3.44.8, yarn 4.18.0 por corepack (`COREPACK_NPM_REGISTRY=https://registry.npmjs.org`: repo.yarnpkg.com no resuelve). Línea base en `53d7c5f6b` antes de integrar: esquema VERDE, gate de código exit 0 ×3, front VERDE.
Notas de método (no producto): el gate de esquema es un script propio equivalente al de INTEG-T2b; la prueba de humo cuenta 165 líneas `OK` ya en la base `53d7c5f6b` (INTEG-T2b anotó 166 con otro conteo); el criterio de gate es `0 FALLA`. «Canales incoherentes» se define acá como canales de las cuentas dev USR000090/91 de tipo WhatsApp/SMS (adaptadores apagados) o no verificados (esperado 0). Tras `generateOpenApiClients` queda la deriva conocida de `clientes/dart/*` y ejemplos de simulado: se restaura, no se commitea.

| n | Rama | Resultado | Evidencia |
|---|---|---|---|
| 26 | `origin/claude/mvp-ejec12-notificaciones` @ 75a5d4429 | VERDE → `df6e9a058` — merge sin conflictos (notificaciones, plataforma/comun-mensajeria/web/dominio, pactos, docs); ci_pasos 15/15 «FALLOS: ninguno»; esquema ×2 (463 tablas) + semillas ×2 (2.ª: 0 INSERT) + guarda dev + humo 0 FALLA; spotlessCheck/check/testBarrido exit 0; regresión `--rerun-tasks` notificaciones + comun-mensajeria + comun-web + comun-dominio 564 pruebas / 0 fallos (notificaciones 278, igual a lo declarado por EJEC-12i); front (clientes → f0d → lint → typecheck → test:front) exit 0 | `evidencia/integracion-26-*.txt` |

## INTEG-T2d — relevo de INTEG-T2c (2026-12-03, sesión de nube)

Base `66e4043a3`. Mismo método que INTEG-T2c (worktree `../wt-integ`, PostgreSQL 16.15 en 127.0.0.1:5433, dockerd 29.9.3 con mirror.gcr.io, Flutter 3.44.8, yarn 4.18.0). Línea base en `66e4043a3`: esquema VERDE (463 tablas, humo 166 OK / 0 FALLA). Nota de método: el gate de esquema usa ahora la consulta literal de canales del job `esquema` de `boveda-y-esquema.yml` (BANDEJA_INTERNA activo, WHATSAPP_BSP/SMS_LOCAL/VOZ_IVR inactivos) y su `PGOPTIONS` de search_path.

| n | Rama | Resultado | Evidencia |
|---|---|---|---|
| 27 | `origin/claude/mvp-ejec7-importe-con-moneda` @ 872c7211c | **ROJO — NO integrada** (merge local descartado, nada empujado). Merge sin conflictos; ci_pasos 15/15, esquema ×2 + semillas ×2 + humo 0 FALLA, spotlessCheck/check/testBarrido exit 0, regresión `--rerun-tasks` 7 servicios 2414 / 0 fallos (`CU11ServidorRealTest.corteAntesDeLlegar` pasó: el intermitente anotado por INTEG-T2c no se reprodujo), `yarn lint` exit 0. Falla, reproducido 2 veces: `yarn typecheck` exit 3 (apps/movil no compila contra el cliente Dart regenerado: `garantia.RestriccionVigente` 1.5.0 exige `moneda` y `porMoneda`; `pantalla_mi_estado.dart:93` String?→String) y `yarn test:front` exit 1 (simulado `ejemplos-contra-esquema` 11/395: ejemplos editados a mano sin la `moneda` ahora requerida). Clase PRODUCT_BUG de contrato introducido por la rama | `evidencia/integracion-27-NO-integrada.txt`, `integracion-27-*.txt` |
| 28 | `origin/claude/mvp-ejec18-pasarela-simulada` @ a8853ec4b | VERDE → `fc310914a` — merge sin conflictos (aportes, auditoria, apps/backoffice, apps/movil, simulado, postman, docs); ci_pasos 15/15 «FALLOS: ninguno»; esquema ×2 (463 tablas) + semillas ×2 (2.ª: 0 INSERT) + guarda dev + humo 166 OK / 0 FALLA; spotlessCheck/check/testBarrido exit 0; regresión `--rerun-tasks` aportes + auditoria 697 pruebas / 0 fallos; front (clientes → f0d → lint → typecheck → test:front) exit 0 | `evidencia/integracion-28-*.txt` |
| 29 | `origin/claude/mvp-ejec19-p16-periodo-con-impagas` @ 14573ba61 | VERDE → `8a37395e3` — merge sin conflictos (aportes, garantia, pacto aportes-garantia-cuota-en-mora, generar_compose + docker-compose.coolify.yml, docs); ci_pasos 15/15 «FALLOS: ninguno»; esquema ×2 (463 tablas) + semillas ×2 (2.ª: 0 INSERT) + guarda dev + humo 166 OK / 0 FALLA; spotlessCheck/check/testBarrido exit 0; regresión `--rerun-tasks` aportes + garantia 719 pruebas / 0 fallos; front exit 0 | `evidencia/integracion-29-*.txt` |
| 30 | `origin/claude/mvp-ejec10-entregas-stepup` @ 41b38f551 | VERDE → `1dcb1cca3` — merge sin conflictos (entregas, nucleo-financiero, auditoria, sql, pactos grupos/identidad→entregas, simulado con `uuidDe` sin signo, docs); ci_pasos 15/15; esquema ×2 (463 tablas) + semillas ×2 + guarda dev + humo 166 OK / 0 FALLA; spotlessCheck/check/testBarrido exit 0; regresión `--rerun-tasks` entregas + nucleo-financiero + auditoria + grupos + identidad 2872 pruebas: 1 fallo en `grupos CU64TitularYAcuerdoTest.mismoAcuerdoEnParalelo` (EJEC-10 no toca grupos), no reproducido 8/8 aislado y 3/3 en la suite de grupos → intermitente PREEXISTENTE registrado (H3.S3.M6); grupos re-corrido completo con cobertura exit 0; front exit 0 (simulado ya sin el uuid inválido de la integración 25) | `evidencia/integracion-30-*.txt` |
| 31 | `origin/claude/mvp-ejec20-periodo-recaudado` @ 5bcc340d2 | **ROJO — NO integrada** (merge local descartado, nada empujado). 1 conflicto de documentación (CU-21, escenarios de EJEC-19 y EJEC-20) resuelto con ambos lados; ci_pasos 15/15, esquema ×2 + humo 0 FALLA, regresión aportes + entregas sin fallos de comportamiento, front exit 0. Falla: `spotlessCheck` (formato de `CU19RecaudoTrasReembolsoTest` y `CU21RecaudoTrasCompensacionTest`, reproducido en la rama sola) y `testBarrido` de aportes (`CU21CobrarAporte.java` 302 líneas: 290 en nice-mayer por EJEC-19 + 288 en EJEC-20 sobre base 276). Clase PRODUCT_BUG de calidad estática | `evidencia/integracion-31-NO-integrada.txt`, `integracion-31-*.txt` |
| 32 | `origin/claude/mvp-ejec7-importe-con-moneda` @ 505a458fd | VERDE → `e117ad31f` — relevo EJEC-7f (movil con `porMoneda` de RestriccionVigente 1.5.0, 11 ejemplos de simulado con moneda); merge sin conflictos; ci_pasos 15/15; esquema ×2 + semillas ×2 + guarda dev + humo 0 FALLA; spotlessCheck/check/testBarrido exit 0; regresión `--rerun-tasks` 7 servicios de EJEC-7 + grupos (consumidor de garantía) 3158 pruebas: 1 fallo `CU11ServidorRealTest.corteAntesDeLlegar` (IOException en el canal de control del arnés), no reproducido 6/6 aislado → intermitente PREEXISTENTE registrado (H3.S3.M9); nucleo-financiero re-corrido completo con cobertura exit 0 (797/0); front exit 0 (lint, typecheck, test:front) | `evidencia/integracion-32-*.txt` |
| 33 | `origin/claude/mvp-ejec3y-cierre` @ a62b8de24 | VERDE → `d2ef5bfd4` — app móvil (apps/movil, packages/diseno_flutter, docs). 1 conflicto en `apps/movil/test/pasanaku/pantalla_mi_estado_montos_test.dart` resuelto conservando ambos lados; choque semántico con la integración 32 (garantía `RestriccionVigente` 1.5.0 exige `moneda`/`porMoneda`): los 3 `RestriccionVigente` sin deudas de los tests de EJEC-3y (montos_test R3-14, `r3_27_reintento_cuotas_test` ×2) llevan `moneda: null, porMoneda: const []`, sin tocar aserciones (declarado en el mensaje del merge). ci_pasos 15/15; esquema ×2 + humo 0 FALLA; spotlessCheck/check/testBarrido exit 0; regresión Gradle por servicio N/A (no toca servicios); front exit 0 (typecheck sin errores; movil test:front +1116 «All tests passed!») | `evidencia/integracion-33-*.txt` |
| 34 | `origin/claude/mvp-ejec20-periodo-recaudado` @ 8ae371fe4 | VERDE → `5d8945b09` — relevo EJEC-20c de la 31 (spotlessApply de los 2 tests, `CU21CobrarAporte` 302 → 258 líneas con `RecargoDeLasVencidas`); merge sin conflictos; ci_pasos 15/15; esquema ×2 + semillas ×2 + guarda dev + humo 166 OK / 0 FALLA; spotlessCheck/check/testBarrido exit 0; regresión `--rerun-tasks` aportes + entregas 895 pruebas / 0 fallos; front exit 0 | `evidencia/integracion-34-*.txt` |

**Cierre INTEG-T2d (2026-12-03 ~12:55Z):** cola `origin/claude/mvp-integ-cola:COLA.md` en `FIN` y todas sus `LISTA` son ancestro de nice-mayer. Último SHA de `claude/nice-mayer-29szbv` con código: `5d8945b09` (merge de la integración 34); le sigue el commit de docs de este cierre. Integradas en verde: 28 EJEC-18, 29 EJEC-19, 30 EJEC-10, 32 EJEC-7 (relevo de la 27), 33 EJEC-3y, 34 EJEC-20 (relevo de la 31). Rojas y no empujadas: 27 y 31, resueltas por sus relevos. Sin force ni rebase, sin PRs, nada tocado en `dev`/`test`/`main`. El aviso de la cola sobre una sesión INTEG-T2d duplicada no afectó: esta es la sesión con los scripts en `/home/user/integ-scripts/`, y cada push fue fast-forward sobre el anterior propio.

Intermitente PREEXISTENTE registrado por INTEG-T2d: `grupos CU64TitularYAcuerdoTest.mismoAcuerdoEnParalelo` devolvió AP-CU64-06 donde espera TRASPASADO o AP-CU64-05 (1 de 4 corridas de la suite de grupos, 0/8 aislado); clase PRODUCT_BUG probable de concurrencia, no de la rama; hipótesis y evidencia en `evidencia/integracion-30-regresion.txt`; dueño grupos (CU-64); microtarea H3.S3.M6. Sin reintentos ni timeouts. El intermitente de INTEG-T2c (`CU11ServidorRealTest.corteAntesDeLlegar`) no apareció en las integraciones 27 ni 30.

Pendiente de EJEC-12 tras integrar: el pacto aportes→notificaciones v2 sigue verificado contra doble hasta integrar el productor real (EJEC-8, R12-19).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | B-01 reembolso negativo → error de contrato (EJEC-1) | `ci_pasos.sh` integración 7 | PASS `evidencia/integracion-7-ci-pasos.txt` |
| H1.S1.M2 | B-02 `clave_idempotencia` en tablas de dinero (EJEC-1) | idem + esquema ×2 | PASS `evidencia/integracion-7-esquema-x2.txt` |
| H1.S1.M3–M7 | B-03..B-07 seguridad/RLS identidad (EJEC-2) | `ci_pasos.sh` integración 2 | PASS `evidencia/integracion-2-ci-pasos.txt` |
| H1.S1.M8–M9 | B-09/B-23 devolución de comisión serializada y con nota de crédito (EJEC-1) | integración 7 | PASS |
| H1.S2.M1 | D-01 13 reportes conciliados con la CI real | `plan_status.py --json` | PASS `evidencia/plan-status-conciliacion.txt` |
| H1.S2.M2 | D-02 0 planes malformados de 2026-11-2x (EJEC-16, 32 trabajos) | `plan_status.py --json` integración 14 | PASS `evidencia/integracion-14-plan-status.txt`, `integracion-14-ci-pasos.txt`, `integracion-14-esquema-x2.txt` |
| H1.S2.M3 | D-03/D-04 TRASPASO/INVENTARIO/PEDIDO traídos | `git show --stat 8aa64aaea e3266406a` | PASS |
| H2.S1.M2/M4/M8/M12 | Portal: KYC, gestión del grupo, conciliación del aporte, invitación (EJEC-4) | integración 5 | PASS `evidencia/integracion-5-ci-pasos.txt` |
| H2.S1.M14 | M-03 recorrido de punta a punta por API en stack real (EJEC-5) | integración 8 | PASS `evidencia/integracion-8-ci-pasos.txt` |
| H2.S1.M15 | B-04b RLS con rol real en grupos/organizador/cumplimiento/transparencia (EJEC-6) | integración 4 | PASS `evidencia/integracion-4-ci-pasos.txt` |
| H2.S1.M18 | UX-P-02 importe con moneda en nucleo-financiero (EJEC-7) | integración 11 | PASS `evidencia/integracion-11-*.txt` |
| H2.S1.M21 | B-08 GRANT DELETE (EJEC-9) | integración 9 | PASS `evidencia/integracion-9-ci-pasos.txt` |
| H2.S1.M24 | B-15 apertura de los periodos 2..N (EJEC-8) | integración 12 | PASS `evidencia/integracion-12-ci-pasos.txt`, `integracion-12-esquema-x2.txt` |
| H2.S1.M19 | R-01 orden por calificación (EJEC-11): aprobado en lo técnico por REV-11 | rama propia, no integrada | ver A medias: falta decisión P-19/P-17 para integrar |

(H2.S1.M19 figura HECHO en el PLAN por la aprobación técnica de REV-11, pero NO está integrado: queda condicionado a P-19/P-17.)

## A medias
Todas las ramas quedaron empujadas sin force; cada una tiene su REPORTE.md/INFORME.md con lo hecho, lo que falta y el estado de las pruebas, y un PR en borrador (ver tabla de PR en el mensaje de cierre).

### EJEC-10 — entregas, step-up y consultas (H2.S1.M10, M23) · `claude/mvp-ejec10-entregas-stepup`
- Qué anda: orden solo a la cuenta del beneficiario (R10-01, REV-10 cerrado con 6 ataques); cuentas autodeclaradas degradadas a PENDIENTE por corrección generada (R10-14 cerrado); control de operador en entregas y núcleo (PASS); RETENIDA no acredita; carreras ×15 PASS.
- Qué no anda: 5.ª pasada de REV-10 (sobre 5d022fee: R10-21 CHECK de acto de anulación y R10-23 anulación solo con cancelación confirmada del proveedor) quedó sin veredicto por la parada.
- Qué falta exactamente: veredicto REV-10 de 5d022fee; B6 de REV-13 (atar la anulación a la orden, no a la entrega); integrar junto con EJEC-13; P-25 (quién verifica cuentas) para que alguien pueda cobrar; P-18/P-28 fechas y variables de corte.
- Dónde quedó: rama propia, compila, regresión entregas/núcleo 0 fallos según la ejecutora.

### EJEC-13 — step-up v2 en identidad · `claude/mvp-ejec13-stepup-v2` — INTEGRADA (integraciones 13 y 18, 2026-12-02)
- Integración 18 (H7): `90d0c0197` (REV-13 4.ª pasada PASS) integrada; acto `VERIFICAR_CUENTA_DESTINO` sin monto, restringido a `aportaya-entregas`; OpenAPI identidad 1.2.0; catálogo del backoffice regenerado sin divergencia. ci_pasos 15/15, regresión de identidad 764 pruebas sin fallos, esquema ×2, vitest 2301 (`evidencia/integracion-18-*.txt`). Quedan B8 y B9 (Bajos de REV-13).
- Qué anda: REV-13 3.ª pasada PASS sobre `7d01687a7` (0 A, 0 M, 3 Bj; informe `1f12319c9` en `claude/mvp-rev13-stepup-v2`): B5 y B7 cerrados y reproducidos. Integrada en `claude/nice-mayer-29szbv` con `merge --no-ff`; réplica de CI «FALLOS: ninguno» y esquema ×2 exit=0/exit=0 en base nueva, 463 tablas (`evidencia/integracion-13-*.txt`).
- Qué no anda: B6 queda DESCARTADO en EJEC-13 (es contrato de EJEC-10: atar la anulación a la orden); los 3 Bajos de REV-13 (B8 runbook/TEST.md, B9 ensayo D3) sin cerrar.
- Qué falta exactamente: integrar EJEC-10 (espera veredicto REV-10) para que el camino del dinero use step-up v2; B-59 (portal migra a step-up v2).
- Dónde quedó: integrada en `claude/nice-mayer-29szbv`; compila y pasa la réplica de CI.

### EJEC-12 — notificaciones del ciclo y plataforma Kafka (B-42, B-53) · `claude/mvp-ejec12-notificaciones` — INTEGRADA (integración 26, 2026-12-03, `df6e9a058`)
- Qué anda: los 13 hallazgos de REV-12 1.ª pasada cerrados y reproducidos con broker real sin auto-create (DLT, tope de reproceso, traza canónica, tipos de cobro).
- Qué no anda: REV-12 2.ª pasada FAIL por 1 rojo de regresión (R12-17 TEST_BUG) + R12-14/15 Media, R12-16 Baja; correcciones en curso al detenerse.
- Qué falta exactamente: cerrar R12-14..17, 3.ª pasada de REV-12; avisos del ciclo apagados hasta B-58 (aportes publique grupoNombre/periodoNumero).
- Dónde quedó: rama propia (estado WIP según su último commit).
- **Integración 17 (INTEG-4, 2026-12-02) — FAIL, no integrada.** REV-12 4.ª pasada PASS sobre `735fa3136`, pero `git merge --no-ff origin/claude/mvp-ejec12-notificaciones` sobre `f398b8eb7` da **CONFLICT (content) en 6 archivos de código**, no de `docs/`: `CU80DespacharNotificacion.java` (1 bloque), `CU83DespacharLote.java` (4), `EnvioRepositorio.java` (1), `NotificacionRepositorio.java` (1), `application.yml` (1) y `CU83DespachoDeLaColaTest.java` (1). Causa: la rama parte de `86e6e903e`, anterior a la integración 9; choca con EJEC-9 R9-07/R9-09 (`91442aadb`: marca del lote, `tiempo-maximo-del-proveedor: PT2S`, ejecutor con timeout, `tanda: 30` atada a «4 × 30 × 2 s < PT5M») frente a B-42/B-58 de EJEC-12 (`max-intentos: 5`, `tanda: 50`, `avisos-del-ciclo.habilitado: true`). Resolverlo es decidir código de CU-83 que ninguna revisión vio junto, así que la integradora no lo resolvió: merge abortado en el clon, nada de código empujado, avance sin cambios. Salida literal: `evidencia/integracion-17-merge-conflictos.txt`. **Destraba:** EJEC-12 fusiona `origin/claude/nice-mayer-29szbv` en su rama (sin rebase), resuelve los 6 conflictos conservando R9-07/R9-09 y B-42/B-58 (y la restricción de la tanda con el tiempo máximo del proveedor), corre la regresión notificaciones + comun-mensajeria y `ci_pasos.sh`; REV-12 revisa ese merge; recién entonces se reintenta la integración 17. No se corrieron `ci_pasos.sh`, regresión, `yarn test:front` ni esquema ×2 (no hay merge que verificar).
- **Pendiente al integrar EJEC-8:** los avisos de B-58 se probaron contra un **doble** del pacto aportes→notificaciones v2; el productor real (aportes, EJEC-8 `claude/mvp-ejec8-apertura-periodo`) no está integrado. Al integrar EJEC-8 hay que verificar el pacto del lado productor (R12-19, Baja, dueño EJEC-8) y el aviso de punta a punta con el productor real.

### EJEC-7 (tanda 7b) — importes sin moneda en otros servicios (H2.S1.M22, B-10) · `claude/mvp-ejec7-importe-con-moneda`
- Qué anda: R7-18 y moneda aditiva en inversiones/garantía/tarifas/cumplimiento/organizador; esquema ×2 sin deriva; regresión de 6 servicios verde (REV-7).
- Qué no anda: REV-7 5.ª pasada FAIL: R7-19..22 Altas (moneda supuesta en organizador; sumas mezcladas previas en garantía; liquidación con dos monedas → P-27), R7-23..26 Medias; correcciones en curso al detenerse.
- Qué falta exactamente: R7-19..26, 6.ª pasada; aportes y grupos (tras EJEC-8/EJEC-11).
- Dónde quedó: rama propia (WIP según su último commit).

### EJEC-8 — tanda posterior a la integración (B-58, B-61) · `claude/mvp-ejec8-apertura-periodo`
- Qué anda: B-15 integrado.
- Qué no anda / falta: R8-20 (comparar contra cupos), R8-21 (acotar reconciliación), R8-22 (chequeo de reversa del guion), B-58 (aportes publica grupoNombre/periodoNumero); en curso al detenerse.
- Dónde quedó: rama propia (WIP según su último commit).

### EJEC-11 — orden de cobro por calificación (R-01, R-03) · `claude/mvp-ejec11-orden-por-calificacion`
- Qué anda: aprobado en lo técnico por REV-11 (3.ª pasada).
- Qué falta: decisiones P-19 y P-17 del usuario; integrar; luego `grupos` emite `titularUsuarioId` (B-56).

### EJEC-3 — app móvil (H2.S1.M1, M3, M5–M7, M9, M11, M13, M16, M20) · `claude/mvp-ejec3-movil-ciclo`
- Qué anda: ciclo central en Flutter web; revisión REV-3 con 11 ítems UX abiertos.
- Qué falta: rebase sobre la integración tras EJEC-10/11; REV-3; Android SDK no disponible en la nube (F-02).
- CIERRE-T1 (2026-12-03): REV-3 vuelta 3 PASS, pero el merge contra nice-mayer `d467b12a5` da conflicto en `servicios/grupos/src/main/resources/openapi/grupos.yaml` (versión 1.1.0 vs 2.0.0, ADR-059): no integrada, pasa a tanda 2. Para destrabarla, quien es dueño de grupos tiene que reconciliar el contrato 2.0.0 con lo que trajo 1.1.0.

### H2.S1.M17 — revisión UX del portal
- Ver PLAN.md: hallazgos de REV-UX-2 parcialmente aplicados por EJEC-4.
- (H1.S2.M2 pasó a HECHO en la integración 14. Fuera de su alcance quedan 25 planes malformados de 2026-10-* y `2026-12-01-ejec6-rls-otros-servicios`, como deuda declarada.)

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| P-17.1..P-17.4, P-27 | DECIDIDAS 2026-12-02 | Ver Decisiones; se implementan en la tanda siguiente (EJEC-11 y EJEC-7b) |
| P-01..P-16, P-18, P-20, P-21, P-23..P-28 | DECISION_REQUIRED (Pablo) | Ver INVENTARIO.md; P-12 urgente (nadie resuelve descargos), P-25 (verificador de cuentas: sin él nadie cobra) |
| B-59 | TODO | Portal migra a step-up v2 tras integrar EJEC-10/13 |
| B-60 | TODO | Hallazgos fuera de alcance de EJEC-7b (sin asignar) |
| PR a `dev` y a `test` + TestFlight | A MEDIAS | Tanda 1: `dev` (#562) y `test` (#561), TestFlight 202612030501 inválido (faltó `HOSTS_PERMITIDOS`). Tanda 2: `dev` (#578) y `test` (#580 `67b079c3e`), desplegada en TEST, TestFlight 202612031525 subido. Falta: confirmación de Pablo de que el build arranca en su teléfono (sin eso no es VERIFIED). |

## Evidencia
```text
$ bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh   (integración 12, tras EJEC-8)
FALLOS: ninguno
$ bash .../ci_pasos.sh   (integración 13, tras EJEC-13 7d01687a7)
FALLOS: ninguno · ci_pasos exit=0
$ psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql   (×2, base nueva integ13, integración 13)
exit=0 / exit=0 · tablas 463
$ bash .../ci_pasos.sh   (integración 14, tras EJEC-16 23b92ed8e)
FALLOS: ninguno · ci_pasos exit=0
$ psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql   (×2, base nueva integ14, integración 14)
exit=0 / exit=0 · tablas 463
$ python3 .claude/hooks/plan_status.py --json   (integración 14)
trabajos 2026-11-2x: 32 · malformados: 0
$ psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql   (×2, Postgres 16 local, integración 12)
exit=0 / exit=0 · tablas 463
$ python3 avance_json.py PLAN.md > avance.json
22 / 36 — 61,1 %   (tras integración 14)
$ bash .../ci_pasos.sh   (integración 15, tras EJEC-17 3ba28bccd, merge e5209741c)
FALLOS: ninguno · ci_pasos exit=0
$ psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql   (×2, base nueva integ15, Postgres 16 local :5433, integración 15)
exit=0 / exit=0 · NOTICE de idempotencia en la 2.ª: 1521 · tablas 463
$ ./gradlew :servicios:garantia:testBarrido :servicios:garantia:spotlessCheck --continue   (integración 15)
1.ª corrida sin base en :5433 → generateJooq FAILED «Connection to 127.0.0.1:5433 refused» (ENVIRONMENT; igual que EJEC-17 antes-gates-sin-base)
con 00-arranque.sql + sql/aplicar.sql en 127.0.0.1:5433/pasanaku → testBarrido + spotlessCheck: BUILD SUCCESSFUL · exit=0
re-ejecución forzada (--rerun) de testBarrido y spotlessJava/spotlessJavaCheck: BUILD SUCCESSFUL · exit=0
22 / 36 — 61,1 %   (tras integración 15: ninguna fila del PLAN corresponde a EJEC-17, sin cambios de estado)
$ bash .../ci_pasos.sh   (integración 16, tras EJEC-14 042144294, merge 548d68842)
FALLOS: ninguno · ci_pasos exit=0
$ psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql   (×2, base nueva integ16, Postgres 16 local :5433, integración 16)
exit=0 / exit=0 · NOTICE de idempotencia en la 2.ª: 1506 · tablas 463
$ psql -v ON_ERROR_STOP=1 -f sql/60_semillas/sembrar.sql   (×2, base pasanaku)
exit=0 / exit=0 · rol_permiso 176 / 176 · INSERT 0 n>0 en la 2.ª: 0 · INCUMPLIMIENTO_RESOLVER → ANALISTA_CUMPLIMIENTO, OFICIAL_CUMPLIMIENTO
$ TESTCONTAINERS_RYUK_DISABLED=true ./gradlew :servicios:garantia:{test,webTest,integrationTest,testBarrido,spotlessCheck} --continue
BUILD SUCCESSFUL in 4m 10s · exit=0 · test 41 · webTest 55 · integrationTest 108 · testBarrido 2 · 0 fallos
$ TESTCONTAINERS_RYUK_DISABLED=true ./gradlew :servicios:cumplimiento:{test,webTest,integrationTest} --continue
BUILD SUCCESSFUL in 1m 30s · exit=0 · test 16 · webTest 92 · integrationTest 356 · 0 fallos
$ yarn test:front --continue   (sin preparar) → exit 127: flutter/dart ausentes; clientes/angular y simulado/generado sin generar (ENVIRONMENT)
$ ./gradlew generateOpenApiClients --no-parallel && yarn workspace @aportaya/{tokens,simulado} build && yarn turbo run test:front --continue sin movil/diseno-flutter
exit=1 solo por simulado (carrera de turbo: ^build reescribe generado/ mientras simulado lee); aislado 5/5 · 430/430 → vitest total 2301 pruebas, 0 fallos
22 / 36 — 61,1 %   (tras integración 16: ninguna fila del PLAN corresponde a EJEC-14, sin cambios de estado)
```
Índice completo: `evidencia/integracion-{2..16}-*.txt`, `evidencia/plan-status-conciliacion.txt`.

## No cubierto
- Integración 16: `flutter test` de `packages/diseno_flutter` y `apps/movil` no corrió (Flutter no instalado en la sesión de nube; ENVIRONMENT). R14-03 (step-up en `INCUMPLIMIENTO_RESOLVER`) y R14-04 (bóveda CU-25 y catálogo `REQUIERE_SESION` desfasados) siguen abiertos como bajas de REV-14.
- Nada fusionado a `dev`: la CI real de GitHub sobre el conjunto no corrió (solo la réplica local `ci_pasos.sh`).
- Móvil sin integrar y sin dispositivo Android real; sin prueba visual del conjunto.
- La 5.ª pasada de REV-10 y las correcciones de EJEC-7/8/12 quedaron sin veredicto por la parada.
- Pagos reales: no hay pasarela (P-04); todo el camino de cobro y desembolso se ejercitó contra dobles.

## Desvíos del plan
- Se subió de 4 a 8 sesiones simultáneas por pedido del usuario (registrado en CLAUDE.md de la rama).
- Se agregó la regla de orden por calificación (C3b) y la reescritura del sorteo, pedidas por el usuario el 2026-12-01.
- Trabajo detenido el 2026-12-02 por pedido del usuario (relayado por otra sesión y confirmado por el usuario en esta).

## Riesgos residuales
- `yarn test:front` vía turbo tiene una carrera preexistente: `web`/`backoffice` dependen de `^build`, que relanza `simulado#build` y reescribe `packages/simulado/generado/*.json` mientras `simulado#test:front` los lee (en integración 16: «Unexpected end of JSON input»; aislado pasa 430/430). Además `generateOpenApiClients` + `simulado#build` dejan deriva en 6 clientes Dart versionados y en ejemplos del simulado, ya presente antes de EJEC-14. Ver `evidencia/integracion-16-test-front.txt`.
- El camino del dinero queda **cerrado** (falla cerrado) hasta: integrar EJEC-10 + EJEC-13 + EJEC-11, P-25 y las variables de corte P-28.
- Desde la fecha de corte del step-up v1, sin el portal migrado (B-59) los operadores no pueden aprobar.
- Sumas multi-moneda preexistentes en garantía (R7-20/21) siguen en `dev` hasta integrar EJEC-7b corregido.

## Decisiones y ambigüedades

### Decisiones de Pablo del 2026-12-02 (sesión local, por AskUserQuestion), vinculantes para todas las sesiones
- **P-25 — verificación de la cuenta bancaria del beneficiario:** la hace un **operador de backoffice con step-up v2** desde el portal, con bitácora. Ni micro-depósito ni proveedor por ahora.
- **P-12 — resolución de descargos (CU-25):** la resuelve el rol **CUMPLIMIENTO** desde el backoffice. El organizador no resuelve descargos. El endpoint deja de exigir `GRUPO_ADMINISTRAR` y pasa a exigir el permiso de cumplimiento, coherente con la RLS de `registro_incumplimiento`.
- **P-19 — empate sin historial en el orden por calificación:** entre quienes no tienen historial, el orden se fija con **sorteo verificable**. Ni fecha de ingreso ni ventaja para el organizador. (P-19b queda resuelta por esto.)
- **P-22 — cuota PAGADA cuyo aporte se reversa (CU-14):** la cuota **vuelve a PENDIENTE**, o a **EN_MORA** si ya venció.
- **P-17.1:** permutas y subastas de turno quedan **prohibidas también** en los grupos viejos que conservan su orden de sorteo.
- **P-17.2:** quien recibe un cupo por traspaso (CU-64) **hereda el turno** del cupo.
- **P-17.3 / P-17.4:** la última firma **no** conforma el grupo; solo `/inicio` fija el orden y arranca. A los grupos CONFORMADOS que nunca se sortearon se les aplica **el orden por calificación al iniciar**.
- **Grupos viejos (aclaración de Pablo, 2026-12-02):** estamos en DEV, **no hay grupos viejos que conservar**. Se elimina todo camino de compatibilidad con grupos de orden por sorteo (permutas/subastas sobre orden viejo, estado CONFORMADO sin orden, migración de grupos legados): un solo modelo, orden por calificación fijado en `/inicio`. Los datos de esos grupos en DEV se descartan **por el mecanismo declarado** (seed/migración/rebuild del esquema), nunca con DELETE manual contra la base (regla 97.1.5). Esto deja sin objeto P-17.1 y P-17.4.
- **P-27:** las tarifas de un mes con dos monedas se liquidan **por separado, una liquidación por moneda** (sin tipo de cambio).
- **Cierre pedido por Pablo (2026-12-02):** al terminar, PR fusionado a `dev` **y a `test`** (sin diferencias entre ambas), y después **build a TestFlight** desde `origin/test` con la API de TEST. La compilación y subida de iOS se hace en la Mac (Xcode, `flutter build ipa` + `xcodebuild -exportArchive` destino upload, como en `docs/trabajo/2026-09-28-testflight-ios/`): es el único paso que no puede correr en la nube Linux.
- **P-25b (Pablo, 2026-12-02, R10-27):** una cuenta destino RECHAZADA puede pedir revisión; la decide un SEGUNDO operador, distinto del que rechazó y con step-up v2. Append-only: la decisión anterior queda.
- **Cierre en dos tandas** (Pablo, 2026-12-02 19:55 La Paz): ~21:00 La Paz se fusiona a `dev` y `test` todo lo que ya pasó revisión e integración (regresión completa + `yarn lint`), y se sube un TestFlight desde `origin/test`; lo que siga en revisión entra en una 2.ª tanda con otro TestFlight.
- **D-15 (Pablo, 2026-12-03):** todo aviso deja fila en la bandeja de la app, salga por correo, push o ambos (la bandeja es el historial completo). Se implementa en EJEC-12 (tanda 2).
- **P-16 (Pablo, 2026-12-03):** se puede abrir el periodo N con cuotas del N-1 impagas; la impaga pasa a EN_MORA y sigue el debido proceso. Se implementa en aportes (tanda 2).
- **P-18 / P-28 (Pablo, 2026-12-03):** corte del step-up viejo de operadores 2026-12-15T00:00:00Z. Cargadas en Coolify TEST (app 13) `IDENTIDAD_STEP_UP_V1_HASTA`, `ENTREGAS_STEP_UP_EXIGIDO_DESDE` y `NUCLEO_STEP_UP_EXIGIDO_DESDE` con ese valor (antes no existían).
- **Destinatarios de avisos (Pablo, 2026-12-03):** notificaciones consulta por API al servicio dueño (grupos, aportes, entregas); no se cambian eventos ajenos (EJEC-12g).
- **Pasarela simulada con botón (Pablo, 2026-12-03):** mientras no haya pasarela real (P-04), botón «Simular pago recibido» en la app y «Cargar pagos simulados» en el backoffice, solo fuera de producción, por el camino CU-100 → webhook firmado → acreditación (EJEC-18).
- Siguen abiertas: las demás P-xx de Pablo listadas en INVENTARIO.md.
- Pablo pidió que todo el trabajo restante corra en **sesiones de nube en paralelo** y que cada sesión **suba su avance en todo momento** (commit + push sin forzar tras cada microtarea, `WIP:` si está a medias).

- «MVP listo» = ciclo central demostrable de punta a punta contra el doble de pasarela. Confirmar con Pablo/Justin.
- Monorepo canónico = PasanakuBackend; PasanakuFrontend como espejo (M-07, decide Pablo).
- Endpoint mínimo `GET /aportes/periodos/{id}/cuotas` solo para SERVICIO_GRUPOS autorizado por la orquestadora (R8-18), y regeneración del catálogo de operaciones del portal con su generador.


## Conciliación 2026-12-04 (orquestadora)

Las ramas detrás de estas filas ya estaban integradas y en `origin/test`; el PLAN las seguía mostrando A MEDIAS con texto de antes de la integración. Se aplicó el DoD de cada fila («revisora PASS» sobre lo integrado), con evidencia en `evidencia/concilia-plan.txt`.

| Fila | Antes | Ahora | Evidencia |
|---|---|---|---|
| H2.S1.M1, M3, M5, M6, M7, M9, M11, M13, M16, M20 | A MEDIAS | HECHO (peldaño TESTED: falta teléfono) | REV-3 vuelta 3 PASS sobre `b471a2a61`, en test |
| H2.S1.M10 | A MEDIAS | HECHO | REV-4 pasada final `3a87419b` aprobado con observaciones, en test |
| H2.S1.M17 | A MEDIAS | HECHO | REV-4: sin Bloqueante/Alta/Media abiertos |
| H2.S1.M23 | A MEDIAS | HECHO | REV-10 10.ª pasada PASS sobre `087dc958`, en test |
| H2.S1.M22 | A MEDIAS | A MEDIAS | REV-7 7.ª pasada FAIL por R7-35 (Media, orden de integración no declarado); falta 8.ª pasada |

Queda abierto: H2.S1.M22 y los intermitentes H3.S3.M6 (grupos CU-64) y H3.S3.M9 (núcleo CU-11). `plan_status.py` cuenta `TODO=3` porque la fila H1.S1.M7 (HECHO) lleva «TODO OK» en su DoD; contando la columna de estado son 2 TODO y 5 DESCARTADO. El total de la primera línea no cambia: 55 HECHO de 63.
