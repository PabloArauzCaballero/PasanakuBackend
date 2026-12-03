> **VEREDICTO (pasada H10, 2026-12-03): PASS — 0 Alta · 0 Media · 3 Baja · 1 Nit** sobre `6284dff4f`. Los 5 hallazgos
> Alta y Media de la pasada H9 (R11H9-01..05) quedan **cerrados con ejecución propia**. **R7-31 queda CERRADO del lado
> consumidor** (`grupos` consume el JSON real de garantía 1.5.0 con y sin monto: sin NPE, AP-CU68-01): EJEC-7 se puede
> integrar en cuanto a R7-31, **siempre que `grupos` @ `6284dff4f` (o posterior) se despliegue antes o junto con garantía 1.5.0**.

# Informe REV-11 · EJEC-11 (modelo único por calificación, P-17.2, P-17.3, P-19)

## Pasada H10 — sobre `origin/claude/mvp-ejec11-orden-por-calificacion` @ `6284dff4f`

- Fecha: 2026-12-03 · Revisora: REV-11 (independiente, sesión de nube, sin interlocutor). Foco: H10
  (`5084658ff..6284dff4f`, 109 archivos) — correcciones de R11H9-01..08/N1 y lado consumidor de R7-31 (informe REV-7,
  `origin/claude/mvp-rev7-moneda`).
- No se modificó ninguna rama revisada ni código de producción. Trabajé en worktrees descartables de EJEC-11
  (`6284dff4f`) y EJEC-7 (`581ca50ba`). Las pruebas propias son temporales; sus fuentes quedan en `evidencia/h10-*.java.txt`.
- Peldaño de esta revisión (regla 30): `grupos` **TESTED** (regresión y pruebas propias contra Postgres 16 real); front
  **TESTED** (`yarn test:front` 14/14, incluido `apps/movil` con Flutter); R7-31 **TESTED** en la frontera con el JSON real
  del controlador de garantía, no con los dos servicios levantados.

### Lo que corrí yo (pasada H10)

| Qué | Comando | Resultado | Evidencia |
|---|---|---|---|
| Regresión de grupos | `./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check` | **PASS** · `BUILD SUCCESSFUL`, rc=0 · test 134 · webTest 180 · integrationTest 341 · testBarrido 2 · 0 fallos. La 1.ª corrida falló en `generateJooq` por `ENVIRONMENT` (no había base en `:5433`); levanté la base, apliqué el esquema y la repetí | `evidencia/h10-regresion.txt` |
| Contratos de grupos | `./gradlew --rerun-tasks :servicios:grupos:contractTest` | **PASS** · `HechosRestriccionGarantiaContratoTest` 7/7, `CalificacionesPorHttpPactoContratoTest` 3/3 | `evidencia/h10-regresion.txt` |
| Réplica de CI | `bash ci_pasos.sh .` | **PASS** · `PASOS 15 · FALLOS: ninguno`, `git status` vacío | `evidencia/h10-ci_pasos.txt` |
| Simulado contra el esquema | `cd packages/simulado && vitest run pruebas/ejemplos-contra-esquema.spec.ts` | **PASS** · `Tests 391 passed (391)` (antes: 8 fallos) | `evidencia/h10-front.txt` |
| Front completo | `yarn test:front --concurrency=1` (yarn 4.18.0 de npm; corepack: `ENOTFOUND repo.yarnpkg.com`) | **PASS** · `Tasks: 14 successful, 14 total`; movil `+959: All tests passed!` | `evidencia/h10-front.txt` |
| App: análisis | `flutter analyze` · `dart analyze --fatal-infos` (Flutter 3.44.8, Dart 3.12.2, clientes Dart regenerados desde los OpenAPI) | **PASS** · `No issues found!` ×2 | `evidencia/h10-flutter.txt` |
| App: tests afectados | `flutter test` de 11 archivos (los que importan lo tocado en `lib` + los 5 tocados) | 83 PASS · 1 FAIL `inventario_test.dart` (4 rutas de octubre sin captura; no atribuible a H10, fuera de `test:front` de CI; deducido, no corrido sobre la base porque la base no compila) | `evidencia/h10-flutter.txt` |
| Esquema ×2 + seeds ×2 + humo | `psql -f aplicar.sql` ×2; `sembrar_dev` + `sembrar_volumen` ×2; `prueba_humo.sql` | **PASS** · rc 0 ×2; seeds idénticos (15 grupos, 78 turnos, 78 fotos, 0 sorteos); humo 166 OK / 0 FALLA | `evidencia/h10-esquema-y-seeds.txt` |
| Deriva | `python3 -I …/evidencia/h10-deriva.py` | **PASS** · `DERIVA: ninguna`; sin `PERMUTA_TURNOS` ni `PERMUTADO` | `evidencia/h10-deriva.txt` |
| Ataques propios | `./gradlew :servicios:grupos:integrationTest --tests '*CU999Revision*' -i` | **PASS** en los 5 escenarios (abajo) | `evidencia/h10-propias.txt` |
| JSON real de garantía 1.5.0 | prueba web temporal en EJEC-7 (controlador + Jackson reales) | capturado: con BOB+USD `"montoQueLaLevanta":null` | `evidencia/h10-captura-garantia-150.txt` |
| Rama de la app | `git merge-tree --write-tree --name-only` EJEC-11 × `mvp-ejec3-movil-ciclo` | 23 conflictos (15 en `apps/movil`) + 6 tests de EJEC-3 que usan API quitada | `evidencia/h10-merge-tree.txt` |

### Ataques (dos transacciones reales, Postgres 16)

```text
R11H10|concurrente|vuelta=1..10  -> en las 10: un TRASPASADO y un AP-CU64-06 · traspasos=1 · perdedor INVITADO
                                    · saliente RETIRADO · publicados=[1:SALIENTE, 2:<ganador>]   (antes: los dos pasaban)
R11H10|cruzado|traspaso=esperando-al-inicio -> TRASPASADO titularFinal=X publicados=[1:SALIENTE, 2:X] foto=SALIENTE
R11H10|cesion|resultado=APLICADA filasTraspaso=1 titularFinal=X publicados=[1:SALIENTE, 2:X]          (antes: [1:SALIENTE])
R11H10|cesion-luego-traspaso|traspaso=TRASPASADO publicados=[1:SALIENTE, 2:X, 3:Z]                      (versiones sin huecos)
R11H10|cesion-vs-traspaso|traspaso=AP-CU64-06 cesion=CESION:APLICADA traspasos=1 titularFinal=Y publicados=[1:SALIENTE, 2:Y]
R7-31|dosMonedas|vigente=true monto=null -> AP-CU68-01 detalle={} msg=Tenes una restriccion vigente con deudas en mas de una moneda. …
R7-31|sinRestriccion|vigente=false monto=0.00 -> POSTULADO SalidaPostulacion
R7-31|unaMoneda|vigente=true monto=700.00 -> AP-CU68-01 detalle={montoQueLaLevanta=700.00} msg=Tenes una restriccion vigente.
```

### Estado de los hallazgos de la pasada H9

| Hallazgo | Estado | Evidencia |
|---|---|---|
| R11H9-01 Alta (simulado y app con lo quitado) | **CERRADO** | simulado 391/391; `generar-ejemplos.mjs` borra lo que sobra; `flutter analyze` limpio; `test:front` 14/14 |
| R11H9-02 Alta (traspasos concurrentes) | **CERRADO** | `bloquearCupo` (`FOR UPDATE`) + revalidación + `UPDATE … AND participante_id = saliente` (`CU64TraspasarCupo.java`, `TraspasoRepositorio.traspasar`); 10/10 vueltas con un solo traspaso y un solo `turnos_asignados`; también serializa contra la cesión |
| R11H9-03 Media (cesión no republicaba) | **CERRADO** | `AplicarCesionDeDerecho` llama a `PublicacionDeTurnos.emitirDelCupo` en la misma transacción; publica `2:X` y el traspaso siguiente `3:Z`. REPORTE corregido (`REPORTE.md:266`) |
| R11H9-04 Media (seeds DEV por sorteo) | **CERRADO** | 0 `sorteo_turnos`, 78 fotos; 0 violaciones del comparador, 0 empates, foto = turno = titular; reglamentos sembrados hablan de calificación |
| R11H9-05 Media (votar permuta) | **CERRADO** | `PERMUTA`/`REPETIR_SORTEO` fuera de `grupos.yaml`, de `TipoDeAcuerdo` y de `ck_acuerdo_tipo`; ninguna ruta de controlador para sortear, permutar ni subastar (`entregas /entregas/subastas*` responde 410) |
| R11H9-06 Baja (base DEV existente) | **CERRADO** (declarado) | fila «Recrear las bases DEV compartidas» en Pendiente del REPORTE |
| R11H9-07 Baja (restos de texto/código) | **CERRADO en lo de EJEC-11**; queda N1-H10 | `alcanzaParaPujar` borrado; `SorteoDelDetalle` solo `REVELADO`; `consultarPrimeraCuota` y el comentario del e2e del backoffice declarados como de otro dueño |
| R11H9-08 Baja (REPORTE contradictorio) | **CERRADO** | `REPORTE.md:379-380` tachados y explicados; `ci_pasos.sh` sigue sin versionar (lo anoto, no lo reabro) |
| R11H9-N1 Nit | **CERRADO** | `REPORTE.md:338`, `:345` |
| R11H9-N2 Nit (semilla de la plataforma) | sin cambios: decisión de Pablo | — |

### R7-31 (para integrar EJEC-7)

**CERRADO del lado consumidor.** Con el JSON que de verdad serializa `CobranzaController` de garantía 1.5.0
(`{"vigente":true,"nivel":"TOTAL","montoQueLaLevanta":null,"moneda":null,"porMoneda":[BOB 450.00, USD 30.00]}`), el
cliente real `HechosPorHttp` → `RestriccionDeGarantia.aRestriccion` devuelve `Restriccion(true, null)` y CU-68 rechaza con
**AP-CU68-01** (mensaje propio, sin `montoQueLaLevanta` inventado en el detalle). Sin restricción, la postulación pasa;
con una moneda, AP-CU68-01 con `700.00`. Además falla cerrado ante `null` con `vigente=false` y ante un monto ilegible
(`HechosRestriccionGarantiaContratoTest` 7/7). El único otro consumidor de la respuesta en `grupos`
(`InvitacionesWeb.java:146`) solo lee `vigente`. **Condición de integración:** el orden de despliegue es `grupos` ≥ `6284dff4f`
antes de garantía 1.5.0 (regla 96.4.3); no lo ejercité con los dos servicios levantados.

### Hallazgos nuevos (pasada H10)

#### R11H10-01 · BAJA · La app todavía le explica a la gente que el orden de cobro sale de un sorteo
- `apps/movil/lib/pantallas/pasanaku/textos_detalle_del_grupo.dart`: `queEs` «cobra una vez, en el turno que salga en el
  sorteo», `debesFirmarDetalle` «El sorteo se hace cuando todos firmaron», `esperandoFirmas` «vas a poder iniciar el
  sorteo», `estado('CONFORMADO')` «listo para el sorteo» (los muestra `seccion_del_grupo.dart` a cada integrante);
  `textos_de_refirma_y_etapa.dart:12`, `textos_del_traspaso.dart:46` y el tour (`identidad/textos.dart` «El turno se
  sortea … cualquiera puede repetir el sorteo»). En el portal (`apps/web`: `producto.ts:66` «Se sortea el orden»,
  `primeros-pasos.ts:52,72`, `transparencia.ts:58`) pasa lo mismo.
- Por qué Baja: no cambia ningún importe ni orden, y el sorteo verificable sigue existiendo para desempatar a quienes no
  tienen historial (P-19). Pero contradice el modelo único para quien sí tiene historial, y el REPORTE da la app por
  «HECHA» sin mencionar estos textos (el inventario del portal solo lista rutas).
- Qué lo arregla: reescribir esos textos (calificación al iniciar; sorteo solo como desempate) o declararlos en Pendiente
  con su dueño (EJEC-3 para la app, el portal). Evidencia: `evidencia/h10-residuos.txt`.

#### R11H10-02 · BAJA (preexistente, deducido del código) · El acuerdo que pierde la carrera queda APROBADO y reutilizable
- En las 10 vueltas el acuerdo perdedor queda `APROBADO` (`acuerdoX=APROBADO`). `CU64TraspasarCupo` valida el acuerdo por
  grupo, tipo, estado, cupo y entrante, pero no por saliente: el nuevo titular podría usar ese acuerdo viejo para pasarle
  el cupo al otro entrante sin que el grupo vote su salida. No lo ejercité; es del código anterior a H9, no de H10.
- Qué lo arregla: expirar los acuerdos `ADMISION_REEMPLAZO` abiertos/aprobados del cupo al ejecutar un traspaso, o
  guardar y comprobar el saliente en el acuerdo.

#### R11H10-03 · BAJA (coordinación) · La fusión con la rama de la app tiene 23 conflictos y 6 tests de EJEC-3 rotos
- `git merge-tree` EJEC-11 × `mvp-ejec3-movil-ciclo` (`a2edfe87b`): 15 conflictos en `apps/movil` (incluido
  `pantalla_turno.dart` borrado en EJEC-3 y modificado acá), y además en `grupos.yaml`, `CU69IniciarGrupo.java`,
  `ReputacionRepositorio.java` (transparencia), `docs/Seguridad.md`, tres planes y `scripts/metadata_enriquecida.json`.
- Sin conflicto textual, 6 tests que trae EJEC-3 usan API quitada (`ejec3_capturas_test`, `detalle_ux_del_grupo_test`,
  `pantalla_traspaso_test`, `etapa_y_refirma_del_grupo_test`, `iniciar_grupo_test`, y `detalle_del_grupo_test`).
- Por qué Baja: el REPORTE declara la coordinación con EJEC-3 y lista los archivos de la app que tocó; lo que no anticipa
  son los conflictos en el servidor y esos 6 tests. Quien integre segundo tiene que resolverlos y volver a correr
  `flutter analyze` y `test:front`.

#### R11H10-N1 · NIT · `grupos.yaml:1260` sigue citando `PERMUTA`
`tipo: { type: string, description: Tipo del contrato (TRASPASO_CUPO, PERMUTA, ...) }`. Es solo la descripción.

### Lo que no cubrí (pasada H10)
- No levanté `grupos` y garantía 1.5.0 como servicios: R7-31 está probado con el JSON real del controlador, servido por
  un servidor HTTP local al cliente real de `grupos`.
- No levanté Kafka ni `entregas`: que `entregas` pague al titular de la versión mayor sigue saliendo del pacto, no de una
  corrida.
- La fusión con EJEC-3 la analicé con `merge-tree`; no la compilé ni corrí sus tests.
- `inventario_test.dart` no lo corrí sobre la base (la base no compila la app).
- R11H10-02 es deducido del código.
- `generateOpenApiClients` deja diff en 7 barriles Dart de servicios que H10 no tocó (deriva previa; el de `grupos` no
  cambia). No lo clasifico como hallazgo de esta rama.

### Entorno (pasada H10)
`dockerd` en el contenedor; `postgres:16` de `mirror.gcr.io` re-etiquetada; Postgres descartable en `127.0.0.1:5433`;
`TESTCONTAINERS_RYUK_DISABLED=true`. Flutter 3.44.8 clonado en `$HOME/flutter`. Yarn 4.18.0 desde
`@yarnpkg/cli-dist` (npm). Worktrees `/home/user/ejec11` y `/home/user/ejec7` desacoplados y descartables.

---

## Pasada H9 — sobre `5084658ff` (histórica, reemplazada por la pasada H10)

> **VEREDICTO de la pasada H9 (reemplazado): FAIL — 2 Alta · 3 Media · 3 Baja · 2 Nit.** La regresión de `grupos` está en verde, `ci_pasos.sh` da
> 15/15 y el esquema no tiene deriva, pero el CI de front queda en rojo (los ejemplos de `packages/simulado` siguen
> con las 6 operaciones quitadas: 8 fallos, antes 396/396) y dos traspasos concurrentes del mismo cupo pasan los dos.

- Fecha: 2026-12-02 · Revisora: REV-11 (independiente, sesión de nube, sin interlocutor).
- Revisado: `origin/claude/mvp-ejec11-orden-por-calificacion` @ `5084658ff` contra `origin/claude/nice-mayer-29szbv`.
  Foco: lo nuevo desde mi tercera pasada (sobre `182ac0df`): H8 (P-19, B-56) y H9 (`ec252289d..5084658ff`).
- Decisiones de Pablo tomadas como vinculantes: no hay grupos viejos que conservar (DEV); fuera toda compatibilidad con
  el orden por sorteo; P-17.2 el que recibe un cupo por traspaso hereda el turno; P-17.3 solo `/inicio` conforma;
  P-19 sorteo verificable donde aplique.
- No se modificó la rama de EJEC-11 ni código de producción. Las pruebas propias corrieron en un worktree descartable
  y su fuente queda en `evidencia/CU999RevisionR11H9Test.java.txt`.
- Peldaño de esta revisión (regla 30): **TESTED** en `grupos` (regresión y pruebas propias contra Postgres 16 real);
  front **TESTED** solo en `packages/simulado`; `apps/movil` **BLOCKED** (no hay Flutter en el contenedor).

### Lo que corrí yo

| Qué | Comando | Resultado | Evidencia |
|---|---|---|---|
| Réplica de CI (15 pasos) | `bash ci_pasos.sh` (no está versionado: lo reconstruí con los 15 comandos literales de `evidencia/h9-s4-m1-cierre-relevo-c.txt`) | **PASS** · `PASOS 15 · FALLOS: ninguno`, `git status` vacío | `evidencia/ci_pasos.txt`, `ci_pasos.sh.txt` |
| Regresión de grupos | `./gradlew --no-daemon --continue --rerun-tasks :servicios:grupos:integrationTest :servicios:grupos:check` | **PASS**: test 133 · webTest 177 · integrationTest 329 · testBarrido 2, 0 fallos. El `BUILD FAILED` de esa corrida es `ENVIRONMENT` provocado por mí (spotless indexó mi archivo temporal y lo moví); `check` repetido: `BUILD SUCCESSFUL`, rc=0 | `evidencia/regresion.txt` |
| Esquema ×2 + seeds ×2 + humo | `psql -f sql/aplicar.sql` ×2 en base vacía; `sembrar_dev` + `sembrar_volumen` ×2; `prueba_humo.sql` | **PASS**: rc 0/0; seeds idénticos (15 grupos, 78 turnos); humo 0 FALLA | `evidencia/esquema-y-seeds.txt` |
| Deriva modelo ↔ base ↔ jOOQ | `python3 …/evidencia/h9-deriva.py` | **PASS**: `DERIVA: ninguna` | `evidencia/deriva.txt` |
| Base existente actualizada | esquema de `ec252289d` y después el de `5084658ff` sobre la misma base | quedan `solicitud_permuta`, 3 columnas y `PERMUTADO` (R11H9-06) | `evidencia/esquema-y-seeds.txt` |
| Prueba de contrato del simulado | `vitest run pruebas/ejemplos-contra-esquema.spec.ts` (job f2 `yarn test:front`) | **FAIL**: 8 fallos / 396. En `ec252289d`: 396/396 | `evidencia/simulado-despues-h9.txt`, `simulado-antes-h9.txt` |
| Pruebas propias (traspaso concurrente, traspaso cruzado con `/inicio`, cesión tras `/inicio`) | `./gradlew :servicios:grupos:integrationTest --tests '*CU999RevisionR11H9Test*' -i` | ver R11H9-02 y R11H9-03; el cruce con `/inicio` queda serializado (PASS) | `evidencia/propias.txt` |

### Veredicto por ítem del encargo

| Ítem | Veredicto | Detalle |
|---|---|---|
| Restos del modelo de sorteo | **FAIL** | R11H9-01 (simulado y app), R11H9-05 (acuerdo `PERMUTA` todavía se puede votar), R11H9-07 (OpenAPI, código muerto) |
| Datos viejos borrados con DELETE manual (97.1.5) | **PASS** | En `ec252289d..5084658ff` no hay ningún `DELETE`, `TRUNCATE` ni `DROP` agregado en `sql/`, `seeders/`, `scripts/` o `despliegue/`; los datos se cambiaron en los seeders. Pero esos seeders siguen siendo incoherentes: R11H9-04 |
| Traspaso concurrente del mismo cupo | **FAIL** | R11H9-02 |
| Traspaso después de `/inicio` | **PASS** con observación | Hereda el turno y republica v2 en la misma transacción (`CU64HeredaElTurnoTest` 5/5 en la regresión). Con `/inicio` todavía sin commit, el traspaso espera el bloqueo (`traspaso_cupo`) y después publica `2:X`: `R11H9\|cruzado\|traspaso=esperando-al-inicio -> TRASPASADO … publicados=[1:SALIENTE, 2:X]`. La cesión, que es el otro camino que cambia el titular, no republica: R11H9-03 |
| `/inicio` doble o concurrente | **PASS** | `FOR UPDATE` sobre el grupo y renglón idempotente por clave (`CU69IniciarGrupo.java`, `iniciarEnTransaccion`); `CU137AsignarOrdenPorCalificacion.asignar` rechaza un grupo que ya tiene turnos; `CU69IniciarGrupoConcurrenciaTest` en verde en la regresión |
| Empates de calificación | **PASS** (A8 sigue abierta) | Comparador total en `OrdenPorCalificacion.java` (historial → puntaje desc → posición en el sorteo → fecha de ingreso → número de cupo): no queda ningún empate abierto. Se puede auditar con la foto `calificacion_turno` (puntaje, `fecha_ingreso`, `cupo_id`) y con el sorteo revelado y su snapshot. Que el organizador gane un empate entre personas con historial por haber entrado primero es la ambigüedad A8, `DECISION_REQUIRED` declarada |
| Autorización negativa de `/inicio` y del traspaso | **PASS** | `/inicio`: `CU137AutorizacionYFotoTest` (integrante y ajeno → AP-CU69-07 sin consultar), `GruposInicioYEtapaWebTest` (401/403/400/422). Traspaso: `CU64TitularYAcuerdoTest` (no titular → AP-CU64-06, cupo de otro grupo, acuerdo de otro cupo u otro entrante). Todo en verde en la regresión |
| Evento publicado al cambiar el turno | **PASS** en CU-64 · **FAIL** en la cesión | CU-64 publica `grupos.turnos_asignados` por el outbox en la misma transacción. La cesión no lo publica: R11H9-03 |
| JSON del catálogo regenerado y pantallas del backoffice | **PASS** | El paso de catálogo de `ci_pasos` no deja diff. Ninguna pantalla de `apps/backoffice/src` ni de `apps/web` nombra las 6 operaciones ni los campos quitados (`grep`); solo queda el comentario `apps/backoffice/e2e/aceptacion/f5-pendientes.aceptacion.e2e.ts:12` |
| Tests borrados y su justificación en el REPORTE | **PASS** con 2 nits | 9 archivos borrados (`CU60Test` 12, `CU60SnapshotTest` 10, `CU60RequisitosTest` 4, `CU62Test` 11, `CU64SubastaTest` 9, `PrimerAportePorHttpTest` 8, `GruposSubastaWebTest` 5, `TurnosControllerWebTest` 2, `BaseDeCU62`) y 9 métodos, todos del modelo retirado y listados en el REPORTE, salvo lo de R11H9-N1 |

### Hallazgos

#### R11H9-01 · ALTA · El CI de front queda en rojo: el simulado y la app siguen usando las operaciones quitadas
- **Qué.** H9 quitó 6 operaciones y 4 campos de `grupos.yaml`, pero no tocó sus consumidores generados dentro del
  monorepo:
  - `packages/simulado/ejemplos/grupos/{comprometerSorteo,revelarSorteo,solicitarPermuta,consultarSubastabilidadDelCupo,consultarElegibilidadParaSubasta,traspasarCupoPorSubasta}.json`
    siguen versionados (`generar-ejemplos.mjs` escribe ejemplos pero no borra los que sobran). Además
    `consultarDetalleDelGrupo.json` y `firmarReglamentoDelGrupo.json` todavía traen `puedeSortear` y `grupoConformado`
    (el esquema tiene `additionalProperties: false`).
  - `apps/movil` llama a `DefaultApi(dio).comprometerSorteo` y `revelarSorteo`
    (`apps/movil/lib/pantallas/pasanaku/dominio/cu60_sortear_turnos.dart:31,72`), a `solicitarPermuta`
    (`cu62_solicitar_permuta.dart`), a `EntradaGrupoModalidadTurnosEnum` (`pantalla_crear_grupo.dart:159`) y a
    `d.puedeSortear` (`seccion_del_grupo.dart:111`, `pantalla_sorteo_vista.dart:24`). El cliente
    `aportaya_cliente_grupos` se genera en CI desde `grupos.yaml` (paso f0d, `yarn workspace @aportaya/movil build`):
    después de H9 esos métodos y tipos no existen.
- **Reproducción (ejecutada).**
  `cd packages/simulado && node scripts/contratos-a-json.mjs && vitest run pruebas/ejemplos-contra-esquema.spec.ts`
  → `Tests 8 failed | 388 passed (396)` ·
  `AssertionError: el contrato ya no tiene post /grupos/{grupoId}/sorteo` · `consultarDetalleDelGrupo: data must NOT have
  additional properties`. En `ec252289d`: `Tests 396 passed (396)`. Es el job f2 `yarn test:front` de `ci.yml:354`.
- **App: BLOCKED.** No pude compilarla: no hay `flutter` ni `dart` en el contenedor. El razonamiento sale del código
  (métodos y campos que el cliente regenerado ya no tiene); se confirma con `flutter analyze` en una máquina con
  Flutter.
- **Por qué es Alta.** Fusionar H9 deja en rojo un gate del CI del mismo repositorio (regla 80.5, regla 96.4.3: cuando
  se rompe un contrato con consumidores, se coordina el orden). El «`ci_pasos` 15/15» del REPORTE no cubre el workflow
  de front, así que no sirve como prueba de que el CI quede en verde.
- **Qué lo arregla.** Borrar los 6 ejemplos y regenerar los otros 2 (o hacer que `generar-ejemplos.mjs` borre lo que
  sobra). Para la app, decidir el orden: o se sacan antes los usos de `apps/movil` (está en el «Inventario» del
  REPORTE), o H9 no se fusiona hasta que exista ese cambio.

#### R11H9-02 · ALTA · Dos traspasos simultáneos del mismo cupo pasan los dos (preexistente, agravado por P-17.2)
- **Qué.** `CU64TraspasarCupo.ejecutar` lee el cupo con `TraspasoRepositorio.estadoDelCupo`
  (`TraspasoRepositorio.java:19`, sin `FOR UPDATE`; se llama desde `CU64TraspasarCupo.java:74`), y
  `TraspasoRepositorio.traspasar` (`:83`) hace `UPDATE cupo SET participante_id = entrante WHERE id = ?` sin la
  precondición `participante_id = saliente` (regla 96.3.2). Lo único que se bloquea es el acuerdo, y los acuerdos son
  distintos: `uq_acuerdo_abierto` solo impide dos `EN_VOTACION` a la vez, así que un mismo cupo puede tener dos acuerdos
  `APROBADO` votados uno después del otro. El repositorio ya tiene `bloquearCupo` (`:107`, con `FOR UPDATE`), que usa la
  cesión y no usa CU-64.
- **Reproducción (ejecutada, `CU999RevisionR11H9Test.traspasoConcurrenteDelMismoCupoConDosAcuerdos`).** Un grupo
  iniciado y dos acuerdos aprobados sobre el cupo 2 (entrantes X e Y). El titular dispara los dos traspasos a la vez:
  ```text
  R11H9|concurrente|x=TRASPASADO y=TRASPASADO
  R11H9|concurrente|traspasos=2 titularFinal=X estadoX=ACTIVO estadoY=ACTIVO publicados=[1:SALIENTE, 3:X, 2:Y]
  ```
  Las dos respuestas son 201. Quedan dos filas en `traspaso_cupo`, Y queda `ACTIVO` sin cupo y se publican dos
  `turnos_asignados`. La versión se calcula como `1 + count(traspaso_cupo)`
  (`TurnosAsignadosRepositorio.turnos`): en esta corrida salió 3/2, pero si cada transacción cuenta solo su propia fila
  sin ver la otra, las dos salen con versión 2 y titulares distintos, y `entregas` no tiene con qué elegir. Ese
  entrelazado no lo reproduje.
- **Por qué es Alta.** Desde B-56 y P-17.2, el titular que publica este evento es quien cobra el pozo (regla 91). La
  falta de bloqueo ya existía antes de H9. H9 la vuelve un problema de dinero.
- **Qué lo arregla.** Usar `bloquearCupo` en CU-64 y condicionar el `UPDATE` al saliente (0 filas → rechazo). Agregar
  una prueba con dos acuerdos distintos (la de `CU64TitularYAcuerdoTest.mismoAcuerdoEnParalelo` cubre solo el mismo
  acuerdo).

#### R11H9-03 · MEDIA · La cesión de derecho cambia el titular después de `/inicio` y no republica el turno; el REPORTE la describe mal
- **Qué.** `AplicarCesionDeDerecho.procesar` registra la fila en `traspaso_cupo` y reasigna el cupo, pero no llama a
  `PublicacionDeTurnos.emitirDelCupo`.
- **Reproducción (ejecutada).**
  `R11H9|cesion|resultado=APLICADA filasTraspaso=1 titularFinal=X publicados=[1:SALIENTE]`. `entregas` se queda con la
  versión 1 y el saliente. Como esa fila sí suma a la versión, el traspaso siguiente publica versión 3 y la 2 no existe.
- **El REPORTE dice otra cosa.** En «No cubierto» afirma que la cesión «cambia el titular SIN fila en `traspaso_cupo`».
  La crea.
- **Atenuante.** `entregas` ya no emite `aportaya.entregas.derecho_cedido` (la cesión se retiró en D-L2-1): el
  consumidor `ConsumidorDeCesionesKafka` está dormido, así que esto también cuenta como resto. Queda Media porque P-17.2
  no se cumple en un camino que sigue escuchando y porque el riesgo está documentado con hechos falsos.
- **Qué lo arregla.** Republicar en la cesión o quitar el consumidor, y corregir el REPORTE.

#### R11H9-04 · MEDIA · Los seeds DEV muestran grupos «por calificación» que en realidad se ordenaron por sorteo
- **Qué.** Después de sembrar: 13 grupos `EN_CURSO` con `sorteo_turnos` del modelo viejo (`FISHER_YATES_HMAC`, sin
  snapshot, `resultado = {"orden": [1..6]}`, es decir, por número de cupo). Sus turnos dicen
  `criterio_asignacion = 'REPUTACION'` y hay **0** fotos en `calificacion_turno`. Además:
  - el reglamento sembrado sigue diciendo «El orden de turnos se define por sorteo con semilla verificable»
    (`seeders/dev/03-grupo-demo.json:241`, `16-campania-cu-principales.json:122`);
  - la campaña todavía declara «CU-60 sortear» (`16-campania…json:7`, `:337`).
- **Por qué importa.** H9 solo cambió la etiqueta de los datos de sorteo. Un grupo así no puede existir en el modelo
  único: los turnos no salen de ninguna calificación y su `DetalleDelGrupo.sorteo` apunta a un sorteo que no se
  verifica con `DesempateSorteado` (otro algoritmo, sin snapshot). Regla 97.4.1: no se presentan valores como lo que
  no son. Que no se haya hecho ningún DELETE está bien (ver el ítem 97.1.5).
- **Reproducción.** Está en `evidencia/esquema-y-seeds.txt`.
- **Qué lo arregla.** Sembrar esos grupos con su foto y su sorteo de desempate (o dejarlos abiertos, sin turnos) y
  sacar los textos de sorteo de los reglamentos.

#### R11H9-05 · MEDIA · Un grupo todavía puede votar una permuta de turnos
- **Qué.** El contrato de acuerdos sigue ofreciendo `PERMUTA` y `REPETIR_SORTEO` (`grupos.yaml:404` y `:1238`).
  `TipoDeAcuerdo.deContrato("PERMUTA")` lo mapea a `PERMUTA_TURNOS` (`TipoDeAcuerdo.java:21`, `:35`) y la base lo
  acepta (`ck_acuerdo_tipo` incluye `PERMUTA_TURNOS`). Resultado: se puede proponer y aprobar una permuta que ya nada
  ejecuta. `REPETIR_SORTEO` figura en el contrato y la aplicación lo rechaza.
- **Por qué es Media.** Choca con «se elimina toda compatibilidad con … permutas» y es un camino funcional vivo, no
  solo texto.
- **Qué lo arregla.** Sacar `PERMUTA` y `REPETIR_SORTEO` del enum del contrato (cambio incompatible: `grupos.yaml`
  2.0.0 todavía no se publicó), de `TipoDeAcuerdo` y del `.puml` de `acuerdo`.

#### R11H9-06 · BAJA · Una base DEV que ya existía conserva lo que se retiró, y el REPORTE no lo avisa
- **Qué.** Si a una base creada con el esquema anterior se le aplica el nuevo `aplicar.sql`, quedan
  `solicitud_permuta`, `turno.descuento_subasta`, `turno.permutado_con_turno_id`,
  `configuracion_grupo.permite_permuta_turnos` y `PERMUTADO` dentro de `ck_turno_estado`
  (`evidencia/esquema-y-seeds.txt`).
- **Contexto.** El mecanismo declarado es crear la base desde cero (`sql/README.md`), así que no es un defecto del
  generador.
- **Qué lo arregla.** Que el REPORTE pida recrear las bases DEV compartidas (Coolify). Si no se recrean, la base y la
  fuente quedan divergentes (regla 97.2).

#### R11H9-07 · BAJA · Restos de texto y código muerto del modelo retirado
- `grupos.yaml:857-859`: el detalle «su turno cuando hubo sorteo», «si puede iniciar el sorteo».
- `grupos.yaml:1558`: «grupos sorteados antes del 2026-12-02».
- `SorteoDelDetalle.estado` sigue admitiendo `COMPROMETIDO` (`:1645`), y en el modelo único eso no ocurre.
- `EtapaDelIngreso.alcanzaParaPujar` (`web/EtapaDelIngreso.java:68`) no tiene llamadores.
- `aportes` `consultarPrimeraCuota` se quedó sin consumidor y su descripción todavía dice «La usa CU-60 antes de
  comprometer el sorteo» (`servicios/auditoria/.../catalogo-operaciones.json:1473`).
- El comentario de `apps/backoffice/e2e/aceptacion/f5-pendientes.aceptacion.e2e.ts:12`.

#### R11H9-08 · BAJA · El REPORTE de EJEC-11 se contradice a sí mismo (regla 40.5)
- En «Riesgos residuales» siguen dos frases que H9 dejó falsas:
  - «`CU60Sortear` sigue invocable a nivel de aplicación»: la clase se borró.
  - «Clientes … que manden `modalidadTurnos` siguen funcionando, pero el valor se ignora»: ahora la respuesta es 400.
- A9 sigue describiendo el comportamiento de `CU60Sortear`.
- La cesión está descrita mal (ver R11H9-03).
- `ci_pasos.sh` no está versionado y no cubre el workflow de front; aun así se presenta como el cierre del CI.

#### R11H9-N1 · NIT · El conteo de pruebas borradas del REPORTE no es exacto
- `TurnosControllerWebTest` tenía 2 pruebas y el REPORTE dice 1: `sinSesion` no está listada.
- `OrdenPorCalificacionTest.sinHistorialYEmpates` (H8) se borró sin una línea en el REPORTE. La reemplazan las
  pruebas de P-19, pero hay que decirlo.

#### R11H9-N2 · NIT (informativo, declarado) · El sorteo de desempate se compromete y se revela en la misma transacción
- Permite reproducir el resultado y lo protege de cambios posteriores, pero no del sesgo de quien genera la semilla
  (la plataforma). No entra entropía de los participantes, como sí entraba en el CU-60 viejo.
- ADR-059 y `CU137AsignarOrdenPorCalificacion.publicarSorteo` lo declaran. Queda para que Pablo confirme si eso
  alcanza para «verificable» (P-19).

### Lo que no cubrí
- `apps/movil`: no lo compilé (no hay Flutter). Ese punto de R11H9-01 sale del código, no de una corrida.
- `yarn test:front` completo: no lo corrí (corepack no llega a `repo.yarnpkg.com`). Corrí solo la prueba de contrato
  del simulado, con las dependencias instaladas por npm.
- No levanté el stack entre servicios (gateway, Kafka, `entregas` v2 consumiendo las versiones). Que `entregas` elija
  la versión mayor lo deduzco del pacto; no lo ejercité.
- La colisión de versiones de R11H9-02 la deduje; no logré reproducirla.
- Los contract tests de `transparencia`/`entregas` no los corrí en esta pasada (H9 no tocó `transparencia.yaml` más
  allá de la descripción).

### Entorno
`dockerd` levantado en el contenedor; imágenes de `mirror.gcr.io` re-etiquetadas; Postgres 16 descartable en
`127.0.0.1:5433` (borrado al cerrar); `TESTCONTAINERS_RYUK_DISABLED=true`. Worktree de EJEC-11 en `/home/user/ejec11`
(desacoplado, borrado al cerrar). El checkout principal tenía `gradlew.bat` marcado por fin de línea: se descartó con
`checkout -f` al cambiar a esta rama, sin commit.
