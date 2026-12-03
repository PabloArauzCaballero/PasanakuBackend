> **AVANCE: 12 / 12 — 100,0 %.** Tres merges `--no-ff` de nice-mayer en ejec11 (d89dcaed1, a56851459 y d467b12a5: nice-mayer avanzó dos veces durante la sesión), todos empujados sin force; 12 conflictos resueltos, ambos comportamientos vivos y probados. `git merge-tree` nice-mayer d467b12a5 ← ejec11: **limpio**. Sobre el 2.º merge: regresión grupos (141/180/366/2) y transparencia (27/55/166/2) 0 fallos, `ci_pasos.sh` 15/15, esquema ×2 sin deriva. Sobre el 3.º: aplicar ×2 rc 0, humo 165 OK / 0 FALLA (58 selladas), tests de transparencia tocados 8/8. `yarn test:front` 14/14 sobre el 1.º. Peldaño TESTED.

# Reporte — EJEC-11 relevo f · merge de nice-mayer en ejec11

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec11-orden-por-calificacion` · Base mezclada: `origin/claude/nice-mayer-29szbv` @ `d89dcaed1`
- Peldaño: **TESTED** (grupos y transparencia: tests dirigidos y regresión contra Postgres 16 real con rol de servicio; `transparencia` es doble en los tests de grupos). Esquema: aplicado ×2 + deriva en verde.

## Archivos resueltos

| Archivo | Resolución |
|---|---|
| `docs/Seguridad.md`, `planes/00`, `planes/05`, `planes/06` | Cifras: **116 CU · 57 ADR** (ejec11 suma CU-137/ADR-059) y **203 restricciones** (194 base +1 ejec11 +8 nice-mayer). Confirmado por `verificar_boveda.py`: «cifras vigentes: 116 casos de uso · 363 tablas · 341 entidades · 203 restricciones · 57 ADR · TODO OK». |
| `scripts/metadata_enriquecida.json` (generado) | No se editó: se tomó cualquier lado y se regeneró con `python3 scripts/generar_semillas.py` (→ `inyectar_metadata.generar()`): `columnas_explicadas` **3965** (base 3960, ejec11 −1 = 3959, nice-mayer +6 = 3966 → 3960−1+6). El resto de lo que escribe el generador (sql/60_semillas, guiones de ensayo) salió idéntico (sin diff). |
| `servicios/grupos/.../aplicacion/CU69IniciarGrupo.java` | ver abajo |
| `servicios/transparencia/.../infraestructura/ReputacionRepositorio.java` | ver abajo |

### `CU69IniciarGrupo.java`, línea por línea (dentro de `iniciarEnTransaccion`)

| Línea(s) | Qué quedó | De qué lado |
|---|---|---|
| 1–150 (firma, constructor con `TransactionTemplate`/`CalificacionesParaOrden`/`CU137AsignarOrdenPorCalificacion`, `iniciar` sin `@Transactional`, `aCalificar`, `iniciarEnTransaccion`) | sin cambios del merge | ejec11 (CU-137, R11-02, R11H9-*) — nice-mayer no tocó esas líneas |
| 187–188 `calendario.generar(dsl, grupoId, reloj.hoy())` + comentario R8-06 | fecha de Bolivia para el calendario | nice-mayer (EJEC-8 R8-06), entró sin conflicto |
| 189–191 comentario B-15/R8-01 | texto de nice-mayer (menciona `grupos.periodo_abierto`) | nice-mayer |
| 192–199 `calendario.abrirElPrimero(dsl, grupoId).ifPresent(periodo -> PublicacionDePeriodoAbierto.emitir(dsl, outbox, periodo, ahora, correlationId))` | el periodo 1 abre y publica `grupos.periodo_abierto` por outbox en la misma transacción | nice-mayer (R8-01) — reemplaza la llamada sin evento de ejec11 |
| 200 `EventoDeInicio.emitir(dsl, outbox, grupoId, g, ocupados, ahora, ctx)` | `grupos.grupo_iniciado` | ejec11 (extrajo `emitirInicio` a `EventoDeInicio`; nice-mayer llamaba `emitirInicio`, que en ejec11 ya no existe y cuyo cuerpo nice-mayer no modificó) |
| 201–209 `orden.asignar(dsl, grupoId, calificadas, ahora, correlationId, usuarioId)` | orden de cobro por calificación con su foto; si falla (AP-CU137-01) revierte todo, **incluido el `periodo_abierto`** | ejec11 (CU-137/ADR-059) |
| 210 `return new Iniciado(...)` | igual en ambos | común |

Orden elegido: periodo_abierto → grupo_iniciado → orden. El payload de `periodo_abierto` (`CalendarioDeAportesRepositorio.deLosCupos`) lee cupos OCUPADO por `numero`, no `grupos.turno`, así que no depende de que el orden ya esté asignado; todo va en una transacción.

### `ReputacionRepositorio.java`, línea por línea

| Línea(s) | Qué quedó | De qué lado |
|---|---|---|
| 166–189 javadoc + `puntajeDe(...).and(vigente_hasta IS NULL)` | solo el puntaje vigente | nice-mayer (R9-01/R9-05), entró sin conflicto |
| 191–202 `componentesDe(dsl, puntajeId)` | componentes de UN puntaje, ordenados por código | ejec11 (ADR-059, lo usa `ConsultarCalificacionesParaOrden`) |
| (movido) `componentesDe` + `record Componente` → `infraestructura/ComponentesDelPuntaje.java` (`de(dsl, puntajeId)`, misma consulta) | la unión de ambos lados dejaba el archivo en 303 líneas y el `testBarrido` exige < 300; único llamador `ConsultarCalificacionesParaOrden` | ejec11, reubicado sin cambiar comportamiento |
| 204–223 `cerrarVigencia(dsl, usuarioId, ahora)` | cierra la vigencia (UPDATE con `vigente_hasta IS NULL` en la escritura), no borra | nice-mayer — reemplaza `borrarPuntaje` (ejec11 no lo usaba en código propio; el único llamador, CU-71, ya llama a `cerrarVigencia` en nice-mayer) |
| 302 `record Componente` | | ejec11 |

Interacción comprobada: `ConsultarCalificacionesParaOrden` (ejec11) lee el puntaje por `ConsultarPuntaje.puntajeVisible → puntajeDe` (ya filtrado por vigente) y los factores con `componentesDe(p.id())` (del puntaje vigente), así que tras un recálculo de CU-71 no mezcla componentes del histórico.

### Tests agregados (ambos lados)
- `servicios/grupos/src/test/java/bo/aportaya/grupos/CU69InicioConPeriodoYOrdenTest.java`: (correcto) un inicio deja 1 `grupos.periodo_abierto` del periodo 1 ABIERTO **y** el orden REPUTACION con 4 fotos **y** 1 `grupos.grupo_iniciado`; (inválido) transparencia caída → AP-CU137-01 y **no** queda `periodo_abierto` ni periodos.
- `CalificacionesParaOrdenRepositorioTest.trasRecalculoElVigenteConSusComponentes`: puntaje 300 → `cerrarVigencia` (=1) → puntaje 640; la calificación para orden entrega 640 con factores que suman 640, y quedan 2 filas (historia).

### Otros archivos tocados por el merge (choques semánticos, no textuales)
- `servicios/grupos/src/test/java/bo/aportaya/grupos/CU69CicloRolRealTest.java` (nuevo de nice-mayer, EJEC-6/9): usaba
  `CU69FirmarReglamento(Datos, Calendario, Reloj)`, `Firmado.grupoConformado()` y el sorteo comprometer/revelar, todo retirado
  por ADR-059 en ejec11. Adaptado al modelo vigente **sin perder lo que prueba** (RLS con `svc_grupos` real): las tres
  firmas dejan el grupo `ABIERTO_A_INSCRIPCION` y el inicio del organizador lo conforma con 3 periodos; el orden sale del
  inicio (3 turnos, sorteo de desempate P-19 REVELADO) y un integrante no organizador ve los turnos 1,2,3 y los tres nombres.
- `servicios/transparencia/src/test/java/bo/aportaya/transparencia/CU71SnapshotTitularRolRealTest.java`: idéntico a nice-mayer
  y **ya roto allí** (pasaba un `UUID` a `disponiblesDelTitular`, que desde REV-6 R6-02 recibe la `ContextoSesion`). Se le
  pasa la sesión PARTICIPANTE del titular; las aserciones no cambian.
- `CU71Test.java`, `CU71RecalcularRolRealTest.java` (de nice-mayer): solo `spotlessApply` (saltos de línea); en nice-mayer
  `spotlessJavaCheck` de transparencia también fallaría por esto.
- `docs/CasosDeUso/CU-69 …md`: los dos escenarios gherkin de `CU69InicioConPeriodoYOrdenTest` (gate `verificar_criterios.py`).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | docs/planes/JSON resueltos | `python3 scripts/verificar_boveda.py` · `python3 scripts/generar_semillas.py` | TODO OK · sin diff residual |
| H1.S1.M2 | CU69IniciarGrupo con ambos lados | regresión grupos | compila; ver H1.S3.M1 |
| H1.S1.M3 | ReputacionRepositorio con ambos lados (+ ComponentesDelPuntaje) | regresión transparencia | compila; barrido 2/2 |
| H1.S2.M1 | `CU69InicioConPeriodoYOrdenTest` (correcto + inválido) | `integrationTest` grupos | 2/2 PASS dentro de 359/0 |
| H1.S2.M2 | `CalificacionesParaOrdenRepositorioTest.trasRecalculoElVigenteConSusComponentes` | `integrationTest` transparencia | PASS dentro de 166/0 (1.ª corrida FAIL por TEST_BUG mío, ver Desvíos) |
| H1.S3.M1 | Regresión grupos + transparencia | `./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check :servicios:transparencia:integrationTest :servicios:transparencia:check` | grupos test 141 · webTest 180 · integrationTest 359 · barrido 2 · 0 fallos; transparencia 27 · 55 · 166 · 2 · 0 fallos; BUILD SUCCESSFUL · `evidencia/regresion.txt` |
| H1.S3.M2 | Réplica de CI | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | 15 pasos · **FALLOS: ninguno** (1.ª corrida: 6d sin escenarios gherkin → agregados) · `evidencia/ci-pasos.txt` |
| H1.S3.M4 | Esquema ×2 sin deriva | `psql -f sql/aplicar.sql` ×2 + `h10-deriva.py` | rc 0 ×2 · **DERIVA: ninguna** · `evidencia/esquema-x2.txt`, `evidencia/deriva.txt` |
| H1.S3.M3 | Front en serie | `yarn test:front --concurrency=1` (yarn 4.18.0, Flutter 3.44.8, tras `generateOpenApiClients` y los builds f0d de ci.yml) | **Tasks: 14 successful, 14 total** · rc 0 (corridas 1–2 en rojo por ENTORNO: sin Flutter y sin `.g.dart`; no del merge) · `evidencia/test-front.txt` |
| H1.S3.M5 | nice-mayer ← ejec11 limpio + push | `git merge-tree --write-tree --name-only origin/claude/nice-mayer-29szbv HEAD` | rc 0, ningún archivo en conflicto (nice-mayer `d89dcaed1` es ancestro de HEAD: el merge sería fast-forward) · pushes sin force |

## A medias
Ninguna. (H1.S4.M1 cerrado: segundo merge — `grupos.yaml` `info.version` **2.0.0** (ejec11 R11-04, incompatible) en vez de 1.1.0 (EJEC-8, aditivo: B-58 `grupoNombre`/`periodoNumero`, que siguen en el contrato); `metadata_enriquecida.json` (3967) y `catalogo-datos.json` regenerados con `generar_semillas.py` y `catalogo_de_datos.py --escribir`; DDL, catálogo de operaciones y Postman regenerados con sus generadores. Evidencia: `evidencia/ci-pasos-2.txt`, `regresion.txt` (corrida 4), `esquema-x2.txt` y `deriva.txt` (sección «segundo merge»).)

### Tercer merge (nice-mayer d467b12a5, CIERRE-T1 fallos 1-3)
- `CU71SnapshotTitularRolRealTest.java`: nice-mayer corrigió el mismo test que yo (pasar la `ContextoSesion`) con su helper `contextoDe`; se tomó **su** versión entera (mismo comportamiento, aserciones intactas). Mi arreglo queda reemplazado.
- `sql/50_verificacion/prueba_humo.sql` (manual, no lo escribe `generar_ddl.py`): ejec11 55→56 (`calificacion_turno`), nice-mayer 55→57 (`componente_score`, `snapshot_reputacion`) → **58**, con ambos motivos en el comentario. Verificado contra base limpia: «OK · R-AUD-01 las 58 tablas append-only están selladas», 165 OK / 0 FALLA · `evidencia/tercer-merge.txt`.

## Pendiente
Ninguna.

## Evidencia
`evidencia/esquema-x2.txt` · `evidencia/deriva.txt` · `evidencia/regresion.txt` · `evidencia/ci-pasos.txt` · `evidencia/test-front.txt`. Clientes Dart y `packages/simulado/ejemplos` regenerados para correr el front NO se versionaron (artefacto de CI).

## No cubierto
- Sobre el 3.º merge no se re-corrió la regresión completa ni `ci_pasos.sh` (corte de la tanda 01:00Z); se corrieron esquema ×2 + humo y los dos tests de transparencia tocados. El 3.º merge solo cambia ese test, la prueba de humo y un test de seguridad de nice-mayer.
- `yarn test:front` no se re-corrió sobre el segundo merge (sin cambios de front en a56851459 más allá de generados verificados por `ci_pasos`).
- 11 de las 14 tareas de la corrida 3 de `test:front` salieron de la caché de turbo de la corrida 2 sobre el mismo árbol (misma entrada, ejecutadas realmente en esa corrida).
Stack entre servicios (grupos→transparencia real por HTTP, broker); `transparencia` es doble en las pruebas de grupos.

## Desvíos del plan
- Regresión 1 no compiló tests: dos tests nuevos de nice-mayer chocaban semánticamente con ejec11 (ver «Otros archivos»). Clasificación: `TEST_BUG` (cambio intencional de ADR-059) y bug preexistente en nice-mayer (R6-02).
- Mi test de vigencia cerraba el puntaje 1 s ANTES de su `vigente_desde` (rango inválido) → `TEST_BUG`, corregido con `clock_timestamp()` de la base; no se debilitó ninguna aserción.
- `ReputacionRepositorio` quedó en 303 líneas al unir ambos lados → `componentesDe` a `ComponentesDelPuntaje`.
- `git pull --rebase` antes del primer push intentó linealizar el merge (reaplicar commits de nice-mayer); se abortó con `git rebase --abort` sin cambios (origin no había avanzado) y el push salió sin force. Desde ahí: `git fetch` + comprobar que origin es ancestro de HEAD en vez de `pull --rebase` sobre un commit de merge.
- `gradlew.bat` aparecía modificado por renormalización CRLF en el checkout; se descartó (no es cambio real) para poder cambiar de rama.

## Riesgos residuales
- nice-mayer por sí sola tiene `CU71SnapshotTitularRolRealTest` sin compilar y `spotlessJavaCheck` de transparencia en rojo (dueño: nice-mayer / EJEC-9); al mezclar esta rama se arregla.
- Clientes Dart versionados (`clientes/dart/*/lib/*.dart` de identidad, aportes, cumplimiento, garantía, notificaciones, tarifas) difieren de lo que genera `generateOpenApiClients`; preexistente en nice-mayer (no son servicios de este trabajo), no se tocaron.

## Decisiones y ambigüedades
- Cifra 203 de restricciones: no elegida, calculada por `verificar_boveda.py`.
